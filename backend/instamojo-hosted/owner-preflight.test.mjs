import test from "node:test";
import assert from "node:assert/strict";
import {generateKeyPairSync} from "node:crypto";
import {preflight,transactionCheck,draftInventory,recoverDrafts} from "./owner-preflight.mjs";
import {DATABASE} from "./firestore-preview.mjs";
const {privateKey}=generateKeyPairSync("rsa",{modulusLength:2048});
const secret="fixture_token_0123456789_abcdefghijk";
const env={PREFLIGHT_TOKEN:secret,GOOGLE_SERVICE_ACCOUNT_JSON:JSON.stringify({type:"service_account",project_id:"gen-lang-client-0931013854",client_email:"fixture@gen-lang-client-0931013854.iam.gserviceaccount.com",private_key:privateKey.export({type:"pkcs8",format:"pem"}).toString()}),INSTAMOJO_API_KEY:"fixture",INSTAMOJO_AUTH_TOKEN:"fixture",INSTAMOJO_SALT:"fixture"};
const req=(token=secret,method="POST")=>new Request("https://worker.example/owner/preflight",{method,headers:{Authorization:"Bearer "+token}});
test("unauthorized requests cannot access external services",async()=>{for(const r of [req("wrong"),req(secret,"GET")])assert.equal((await preflight(r,env,()=>{throw Error("unexpected")})).status,404)});
test("owner checks exact database and provider using read-only operations",async()=>{const calls=[];const r=await preflight(req(),env,async(url,init)=>{calls.push(url);if(url.includes("oauth2.googleapis.com"))return Response.json({access_token:"fixture",token_type:"Bearer",expires_in:3600});if(url.includes("firestore.googleapis.com")){assert.equal(url,"https://firestore.googleapis.com/v1/"+DATABASE);return Response.json({name:DATABASE,type:"FIRESTORE_NATIVE"})}if(url.includes("identitytoolkit.googleapis.com"))return Response.json({users:[]});assert.equal(init.method,"GET");return Response.json({private:"not exposed"})});assert.equal(r.status,200);assert.deepEqual(await r.json(),{passed:true,checks:{oauth:true,firestore:true,authLookup:true,instamojoRead:true},checkoutChanged:false,writesChanged:false});assert.equal(calls.length,4)});
test("failed checks never enable sales",async()=>{const r=await preflight(req(),env,async()=>new Response("private diagnostic",{status:403}));assert.equal(r.status,503);const b=await r.json();assert.equal(b.passed,false);assert.equal(b.writesChanged,false);assert.equal(b.checkoutChanged,false)});

test("transaction diagnostic confines writes to isolated collection and cleans up",async()=>{
 let doc=null,serial=0;const base="https://firestore.googleapis.com/v1/"+DATABASE+"/documents";
 const r=await transactionCheck(req(),env,async(url,init)=>{
  if(url.includes("oauth2.googleapis.com"))return Response.json({access_token:"fixture",token_type:"Bearer",expires_in:3600});
  if(url===base+":beginTransaction")return Response.json({transaction:"tx"+(++serial)});
  if(url===base+":rollback")return Response.json({});
  if(url===base+":commit"){
   const writes=JSON.parse(init.body).writes;assert.equal(writes.length,1);const w=writes[0];
   assert.ok((w.update?.name??w.delete).startsWith(DATABASE+"/documents/instamojoDiagnostics/"));
   if(w.delete)doc=null;else doc={name:w.update.name,fields:{...doc?.fields,...w.update.fields}};
   return Response.json({writeResults:[{}]});
  }
  assert.ok(url.startsWith(base+"/instamojoDiagnostics/"));return doc?Response.json(doc):new Response(null,{status:404});
 });
 assert.equal(r.status,200);assert.deepEqual((await r.json()).checks,{create:true,read:true,update:true,rollback:true,cleanup:true});assert.equal(doc,null);
});
test("transaction check is owner-only",async()=>{assert.equal((await transactionCheck(req("wrong"),env,()=>{throw Error("unexpected")})).status,404)});

test("draft inventory requires owner and checks full pagination without writes",async()=>{
 const id="12345678-1234-4234-8234-123456789abc";let calls=0;
 assert.equal((await draftInventory(req("wrong"),env,()=>{throw Error("unexpected")})).status,404);
 const result=await draftInventory(req(),env,async(url,init)=>{
  calls++;
  if(url.includes("oauth2.googleapis.com"))return Response.json({access_token:"fixture",token_type:"Bearer",expires_in:3600});
  if(url.includes("documents:runQuery"))return Response.json([{document:{fields:{orderId:{stringValue:id},createdAt:{integerValue:"123"}}}}]);
  assert.equal(init.method,"GET");return Response.json({success:true,payment_requests:[{purpose:"LSA annual "+id,id:"a".repeat(32),status:"Pending",buyer:"private"}]},{headers:{total_count:"1",pages:"1"}});
 });
 assert.equal(result.status,200);const b=await result.json();assert.equal(b.providerScanComplete,true);assert.equal(b.drafts[0].matches.length,1);assert.equal(JSON.stringify(b).includes("private"),false);assert.equal(calls,3);
});

test("owner recovery preserves old order and changes only eligible unmatched stale draft",async()=>{
 const id="12345678-1234-4234-8234-123456789abc",uid="fixture-user",createdAt=Date.now()-300000,base="https://firestore.googleapis.com/v1/"+DATABASE+"/documents";
 const fields={orderId:{stringValue:id},uid:{stringValue:uid},state:{stringValue:"DRAFT"},mode:{stringValue:"live"},amountPaise:{integerValue:"29900"},createdAt:{integerValue:String(createdAt)}};
 let commits=0,matched=false;
 const transport=async(url,init)=>{
  if(url.includes("oauth2.googleapis.com"))return Response.json({access_token:"fixture",token_type:"Bearer",expires_in:3600});
  if(url.includes("documents:runQuery"))return Response.json([{document:{fields}}]);
  if(url.includes("instamojo.com"))return Response.json({success:true,payment_requests:matched?[{purpose:"LSA annual "+id,id:"a".repeat(32)}]:[]},{headers:{total_count:matched?"1":"0",pages:matched?"1":"0"}});
  if(url===base+":beginTransaction")return Response.json({transaction:"tx"});
  if(url===base+":rollback")return Response.json({});
  if(url===base+":commit"){const w=JSON.parse(init.body).writes;assert.equal(w.length,1);assert.equal(w[0].update.fields.state.stringValue,"CREATE_REJECTED");assert.equal(w[0].update.name,DATABASE+"/documents/instamojoOrders/"+id);commits++;return Response.json({writeResults:[{}]})}
  const path=url.split("?")[0].slice(base.length+1);
  return Response.json({name:DATABASE+"/documents/"+path,fields:path.startsWith("instamojoOrders/")?fields:{uid:{stringValue:uid},orderId:{stringValue:id}}});
 };
 const reqFor=()=>new Request("https://example.test/owner/recover-drafts",{method:"POST",headers:{Authorization:"Bearer "+env.PREFLIGHT_TOKEN},body:JSON.stringify({orderIds:[id]})});
 matched=true;assert.equal((await recoverDrafts(reqFor(),env,transport)).status,409);assert.equal(commits,0);
 matched=false;const result=await recoverDrafts(reqFor(),env,transport);assert.equal(result.status,200);assert.equal((await result.json()).recovered,1);assert.equal(commits,1);
});
