// Owner-only, non-mutating configuration check. Never returns credentials or user data.
import {timingSafeEqual} from "node:crypto";
import {makeGoogleAccessToken} from "./google-oauth.mjs";
import {checkLiveApi} from "./live-readiness.mjs";
import {DATABASE} from "./firestore-preview.mjs";
import {PROJECT} from "./student-auth.mjs";
import {makeRestFirestore} from "./firestore-rest.mjs";
import {compactPurpose} from "./live-contract.mjs";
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

 // Owner-only read-only recovery inventory. Return no UID, customer data, payment link or credential.
export async function draftInventory(request,env,transport=globalThis.fetch){
 if(request.method!=="POST"||!authorized(request,env))return reply(404,{error:"not_found"});
 try{
  const sa=JSON.parse(env.GOOGLE_SERVICE_ACCOUNT_JSON);
  if(sa.type!=="service_account"||sa.project_id!==PROJECT||!sa.client_email?.endsWith("@"+PROJECT+".iam.gserviceaccount.com"))throw Error("wrong_project");
  const getToken=makeGoogleAccessToken({clientEmail:sa.client_email,privateKey:sa.private_key,keyId:sa.private_key_id,transport});
  const token=await getToken();
  const q=await transport("https://firestore.googleapis.com/v1/"+DATABASE+"/documents:runQuery",{method:"POST",headers:{Authorization:"Bearer "+token,"Content-Type":"application/json"},body:JSON.stringify({structuredQuery:{from:[{collectionId:"instamojoOrders"}],where:{fieldFilter:{field:{fieldPath:"state"},op:"EQUAL",value:{stringValue:"DRAFT"}}},select:{fields:[{fieldPath:"orderId"},{fieldPath:"createdAt"}]},limit:21}}),redirect:"error",signal:AbortSignal.timeout(10000)});
  if(!q.ok){await q.body?.cancel();return reply(503,{error:"draft_query_failed",httpStatus:q.status})}
  const rows=await q.json();if(!Array.isArray(rows))throw Error("draft_query_invalid");
  const drafts=rows.filter(r=>r.document).map(r=>({orderId:r.document.fields?.orderId?.stringValue,createdAt:Number(r.document.fields?.createdAt?.integerValue)}));
  if(drafts.length>20)return reply(409,{error:"too_many_drafts"});
  for(const d of drafts)compactPurpose(d.orderId);
  if(!drafts.length)return reply(200,{drafts:[],providerScanComplete:true});
  const matches=new Map(drafts.map(d=>[d.orderId,[]]));
  let count=null,pages=null,seen=0,complete=false;
  for(let page=1;page<=10;page++){
   const r=await transport("https://www.instamojo.com/api/1.1/payment-requests/?page="+page+"&limit=100",{method:"GET",redirect:"error",headers:{"X-Api-Key":env.INSTAMOJO_API_KEY,"X-Auth-Token":env.INSTAMOJO_AUTH_TOKEN,Accept:"application/json"},signal:AbortSignal.timeout(10000)});
   if(!r.ok){await r.body?.cancel();return reply(503,{error:"provider_scan_failed",httpStatus:r.status})}
   const ct=r.headers.get("total_count"),pg=r.headers.get("pages"),j=await r.json();
   if(j.success!==true||!Array.isArray(j.payment_requests))throw Error("provider_scan_invalid");
   if(ct===null||pg===null||!/^\d+$/.test(ct)||!/^\d+$/.test(pg))throw Error("provider_pagination_unknown");
   if(count===null){count=Number(ct);pages=Number(pg)}
   if(count!==Number(ct)||pages!==Number(pg)||pages>10)throw Error("provider_scan_unstable");
   seen+=j.payment_requests.length;
   for(const p of j.payment_requests){for(const d of drafts){if(p.purpose===compactPurpose(d.orderId)||p.purpose==="LSA annual "+d.orderId)matches.get(d.orderId).push({requestId:typeof p.id==="string"&&/^[a-f0-9]{32}$/i.test(p.id)?p.id:null,status:["Pending","Sent","Failed","Completed"].includes(p.status)?p.status:"unknown"})}}
   if(page>=Math.max(1,pages)){complete=seen===count;break}
  }
  return reply(complete?200:503,{providerScanComplete:complete,drafts:drafts.map(d=>({...d,matches:matches.get(d.orderId)})),writesChanged:false});
 }catch{return reply(503,{error:"inventory_unavailable",writesChanged:false})}
}

 // Explicit owner recovery: only stale drafts absent from a freshly completed provider scan.
export async function recoverDrafts(request,env,transport=globalThis.fetch){
 if(request.method!=="POST"||!authorized(request,env))return reply(404,{error:"not_found"});
 try{
  const raw=await request.text();if(raw.length>2048)return reply(400,{error:"invalid_selection"});
  const ids=JSON.parse(raw).orderIds;
  if(!Array.isArray(ids)||ids.length<1||ids.length>20||new Set(ids).size!==ids.length)return reply(400,{error:"invalid_selection"});
  for(const id of ids)compactPurpose(id);
  const inventory=await draftInventory(request,env,transport),data=await inventory.json();
  if(!inventory.ok||data.providerScanComplete!==true)return reply(409,{error:"fresh_inventory_required"});
  if(!ids.every(id=>data.drafts.some(d=>d.orderId===id&&d.matches.length===0&&Number.isSafeInteger(d.createdAt)&&Date.now()-d.createdAt>=120000)))return reply(409,{error:"draft_not_eligible"});
  const sa=JSON.parse(env.GOOGLE_SERVICE_ACCOUNT_JSON);
  const accessToken=makeGoogleAccessToken({clientEmail:sa.client_email,privateKey:sa.private_key,keyId:sa.private_key_id,transport});
  const db=makeRestFirestore({accessToken,transport});
  const recovered=await db.runTransaction(async tx=>{
   const items=[];
   for(const id of ids){
    const ref=db.collection("instamojoOrders").doc(id),snap=await tx.get(ref),d=snap.data();
    if(!snap.exists||d.state!=="DRAFT"||d.orderId!==id||d.mode!=="live"||d.amountPaise!==29900||d.requestId!==undefined||d.paymentId!==undefined||d.checkoutUrl!==undefined||!Number.isSafeInteger(d.createdAt)||Date.now()-d.createdAt<120000)throw Error("draft_changed");
    const slot=await tx.get(db.collection("instamojoOpenOrders").doc(d.uid));
    if(!slot.exists||slot.data().uid!==d.uid||slot.data().orderId!==id)throw Error("draft_changed");
    items.push(ref);
   }
   for(const ref of items)tx.update(ref,{state:"CREATE_REJECTED",recoveredAtMs:Date.now(),recoveryReason:"owner_confirmed_no_provider_request"});
   return items.length;
  });
  return reply(200,{passed:true,recovered,ordersPreserved:true,checkoutChanged:false});
 }catch{return reply(409,{error:"recovery_not_confirmed",checkoutChanged:false})}
}
