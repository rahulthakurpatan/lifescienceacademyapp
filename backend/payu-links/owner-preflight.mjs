// Owner-only, non-mutating configuration check. Never returns credentials or user data.
import {timingSafeEqual} from "node:crypto";
import {makeGoogleAccessToken} from "./google-oauth.mjs";
import {makeProvider,API} from "./provider.mjs";
import {hostedVerifyProbe} from "./hosted-verify-probe.mjs";
import {DATABASE} from "./database.mjs";
import {PROJECT} from "./student-auth.mjs";
import {makeRestFirestore} from "./firestore-rest.mjs";
const reply=(status,data)=>new Response(JSON.stringify(data),{status,headers:{"Content-Type":"application/json; charset=utf-8","Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}});
function authorized(request,env){
 const secret=env?.PREFLIGHT_TOKEN,h=request.headers.get("Authorization")||"";
 if(typeof secret!=="string"||! /^[a-zA-Z0-9_-]{32,128}$/.test(secret)||h.length!==secret.length+7||!h.startsWith("Bearer "))return false;
 const a=Buffer.from(h.slice(7)),b=Buffer.from(secret);
 return a.length===b.length&&timingSafeEqual(a,b);
}
// Independent unauthenticated HTTPS probe: no merchant ID, token, customer data or writes.
export async function probePaymentLinks(transport=globalThis.fetch){
 const d=n=>new Date(n+19800000).toISOString().slice(0,10);
 const q=new URLSearchParams({dateFrom:d(Date.now()-86400000),dateTo:d(Date.now()),pageSize:"1",pageOffset:"0"});
 try{
  const r=await transport(API+"?"+q,{method:"GET",headers:{Accept:"application/json"},redirect:"manual",signal:AbortSignal.timeout(10000)});
  const t=(r.headers.get("content-type")||"").toLowerCase();
  const format=t.includes("json")?"json":t.includes("html")?"html":"other";
  const status=r.status;await r.body?.cancel();
  return {httpStatus:status,format,classification:status===401?"authentication_required":status===403&&format==="html"?"access_denied_html":status===403?"forbidden":status>=300&&status<400?"redirect":status>=200&&status<300?"http_success_unverified":"http_response",authenticated:false};
 }catch(e){return {httpStatus:null,format:null,classification:e?.name==="TimeoutError"?"timeout":"network_error",authenticated:false}}
}
export async function preflight(request,env,transport=globalThis.fetch){
 if(request.method!=="POST"||!authorized(request,env))return reply(404,{error:"not_found"});
 const results={googleOauth:false,firestore:false,authLookup:false,payuOauth:false,payuRead:false};
 let payuError=null,payuDiagnostic=null;
 try{
  const sa=JSON.parse(env.GOOGLE_SERVICE_ACCOUNT_JSON);
  if(sa.type!=="service_account"||sa.project_id!==PROJECT||typeof sa.client_email!=="string"||!sa.client_email.endsWith("@"+PROJECT+".iam.gserviceaccount.com"))throw Error("wrong_project");
  const getToken=makeGoogleAccessToken({clientEmail:sa.client_email,privateKey:sa.private_key,keyId:sa.private_key_id,transport});
  const token=await getToken();results.googleOauth=true;
  const headers={Authorization:"Bearer "+token,Accept:"application/json","Content-Type":"application/json"};
  // Metadata GET verifies exact named database and read permission, not actual transaction writes.
  const db=await transport("https://firestore.googleapis.com/v1/"+DATABASE,{headers,redirect:"error",signal:AbortSignal.timeout(10000)});
  if(db.ok){const d=await db.json();results.firestore=d.name===DATABASE&&d.type==="FIRESTORE_NATIVE";}else await db.body?.cancel();
  // A non-existent fixed account ID tests read-only lookup permission; no real user data returned.
  const auth=await transport("https://identitytoolkit.googleapis.com/v1/projects/"+PROJECT+"/accounts:lookup",{method:"POST",headers,redirect:"error",body:JSON.stringify({localId:["lsa_preflight_nonexistent_3f090e58"]}),signal:AbortSignal.timeout(10000)});
  results.authLookup=auth.ok;await auth.body?.cancel();
 }catch{}
 try{const provider=makeProvider({clientId:env.PAYU_CLIENT_ID,clientSecret:env.PAYU_CLIENT_SECRET,merchantId:env.PAYU_MERCHANT_ID,transport});results.payuOauth=await provider.authorize();results.payuRead=await provider.readCheck()}catch(e){const code=String(e?.message||"");payuError=/^provider_(?:[a-z_]+|http_[0-9]{3})$/.test(code)?code:e?.name==="TimeoutError"?"network_timeout":e?.name==="TypeError"?"network_or_redirect":"provider_unclassified";const d=e?.providerDetails;if(d&&["oauth","read","create"].includes(d.operation)&&Number.isInteger(d.status)&&["json","html","other"].includes(d.format)&&typeof d.challenge==="boolean"&&["unknown","invalid_client","invalid_scope","access_denied","unauthorized_client","invalid_request","unsupported_grant_type","edge_security_page","access_denied_page"].includes(d.reason))payuDiagnostic={operation:d.operation,status:d.status,format:d.format,challenge:d.challenge,reason:d.reason,reference:typeof d.reference==="string"&&/^(?:[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}|[0-9a-f]{1,16}(?:\.[0-9a-f]{1,16}){2,4})$/i.test(d.reference)?d.reference:null};}
 const paymentLinksProbe=await probePaymentLinks(transport);
 const passed=Object.values(results).every(Boolean);
 return reply(passed?200:503,{passed,checks:results,payuError,payuDiagnostic,paymentLinksProbe,checkoutChanged:false,writesChanged:false});
}

 // Owner-only controlled test. No customer, entitlement or payment data is touched.
export async function transactionCheck(request,env,transport=globalThis.fetch){
 if(request.method!=="POST"||!authorized(request,env))return reply(404,{error:"not_found"});
 const checks={create:false,read:false,update:false,rollback:false,cleanup:false};
 let db,ref,attempted=false;
 try{
  const sa=JSON.parse(env.GOOGLE_SERVICE_ACCOUNT_JSON);
  if(sa.type!=="service_account"||sa.project_id!==PROJECT||typeof sa.client_email!=="string"||!sa.client_email.endsWith("@"+PROJECT+".iam.gserviceaccount.com"))throw Error("wrong_project");
  const accessToken=makeGoogleAccessToken({clientEmail:sa.client_email,privateKey:sa.private_key,keyId:sa.private_key_id,transport});
  db=makeRestFirestore({accessToken,transport,allowDiagnostics:true});
  const nonce=crypto.randomUUID();
  ref=db.collection("payuLinkDiagnostics").doc(nonce);
  attempted=true;
  await db.runTransaction(async tx=>{if((await tx.get(ref)).exists)throw Error("diagnostic_collision");tx.create(ref,{nonce,phase:"created",diagnostic:true})});checks.create=true;
  const a=await ref.get();checks.read=a.exists&&a.data().nonce===nonce&&a.data().phase==="created";
  if(!checks.read)throw Error("diagnostic_mismatch");
  await db.runTransaction(async tx=>{const s=await tx.get(ref);if(!s.exists||s.data().nonce!==nonce||s.data().diagnostic!==true)throw Error("diagnostic_mismatch");tx.update(ref,{phase:"updated"})});
  checks.update=(await ref.get()).data()?.phase==="updated";
  try{await db.runTransaction(async tx=>{await tx.get(ref);tx.update(ref,{phase:"rollback_probe"});throw Error("intentional_rollback")})}catch(e){if(e.message!=="intentional_rollback")throw e}
  checks.rollback=(await ref.get()).data()?.phase==="updated";
 }catch{}
 finally{
  if(attempted&&ref&&db)try{
   await db.runTransaction(async tx=>{const s=await tx.get(ref);if(s.exists){if(s.data().nonce!==ref.path.split("/").pop()||s.data().diagnostic!==true)throw Error("diagnostic_mismatch");tx.deleteDiagnostic(ref)}});
   checks.cleanup=!(await ref.get()).exists;
  }catch{}
 }
 const passed=Object.values(checks).every(Boolean);
 return reply(passed?200:503,{passed,checks,scope:"isolated_diagnostic",checkoutChanged:false,writesChanged:false});
}


export async function hostedVerifyCheck(request,env,transport=globalThis.fetch){
 if(request.method!=="POST"||!authorized(request,env))return reply(404,{error:"not_found"});
 const result=await hostedVerifyProbe(env,transport);
 return reply(result.notFound?200:503,{...result,checkoutChanged:false,writesChanged:false});
}
