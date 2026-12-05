// Owner-only, non-mutating configuration check. Never returns credentials or user data.
import {timingSafeEqual} from "node:crypto";
import {makeGoogleAccessToken} from "./google-oauth.mjs";
import {checkLiveApi} from "./live-readiness.mjs";
import {DATABASE} from "./firestore-preview.mjs";
import {PROJECT} from "./student-auth.mjs";
import {makeRestFirestore} from "./firestore-rest.mjs";
const reply=(status,data)=>new Response(JSON.stringify(data),{status,headers:{"Content-Type":"application/json; charset=utf-8","Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}});
function authorized(request,env){
 const secret=env?.PREFLIGHT_TOKEN,h=request.headers.get("Authorization")||"";
 if(typeof secret!=="string"||! /^[a-zA-Z0-9_-]{32,128}$/.test(secret)||h.length!==secret.length+7||!h.startsWith("Bearer "))return false;
 const a=Buffer.from(h.slice(7)),b=Buffer.from(secret);
 return a.length===b.length&&timingSafeEqual(a,b);
}
export async function preflight(request,env,transport=globalThis.fetch){
 if(request.method!=="POST"||!authorized(request,env))return reply(404,{error:"not_found"});
 const results={oauth:false,firestore:false,authLookup:false,instamojoRead:false};
 try{
  const sa=JSON.parse(env.GOOGLE_SERVICE_ACCOUNT_JSON);
  if(sa.type!=="service_account"||sa.project_id!==PROJECT||typeof sa.client_email!=="string"||!sa.client_email.endsWith("@"+PROJECT+".iam.gserviceaccount.com"))throw Error("wrong_project");
  const getToken=makeGoogleAccessToken({clientEmail:sa.client_email,privateKey:sa.private_key,keyId:sa.private_key_id,transport});
  const token=await getToken();results.oauth=true;
  const headers={Authorization:"Bearer "+token,Accept:"application/json","Content-Type":"application/json"};
  // Metadata GET verifies exact named database and read permission, not actual transaction writes.
  const db=await transport("https://firestore.googleapis.com/v1/"+DATABASE,{headers,redirect:"error",signal:AbortSignal.timeout(10000)});
  if(db.ok){const d=await db.json();results.firestore=d.name===DATABASE&&d.type==="FIRESTORE_NATIVE";}else await db.body?.cancel();
  // A non-existent fixed account ID tests read-only lookup permission; no real user data returned.
  const auth=await transport("https://identitytoolkit.googleapis.com/v1/projects/"+PROJECT+"/accounts:lookup",{method:"POST",headers,redirect:"error",body:JSON.stringify({localId:["lsa_preflight_nonexistent_3f090e58"]}),signal:AbortSignal.timeout(10000)});
  results.authLookup=auth.ok;await auth.body?.cancel();
 }catch{}
 try{results.instamojoRead=(await checkLiveApi(env,transport)).status==="authentication_read_passed"}catch{}
 const passed=Object.values(results).every(Boolean);
 return reply(passed?200:503,{passed,checks:results,checkoutChanged:false,writesChanged:false});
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
  ref=db.collection("instamojoDiagnostics").doc(nonce);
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
