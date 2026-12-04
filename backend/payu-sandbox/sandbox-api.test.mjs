import test from "node:test";
import assert from "node:assert/strict";
import {webcrypto} from "node:crypto";
import {makeSandboxApi} from "./sandbox-api.mjs";
if(!globalThis.crypto)globalThis.crypto=webcrypto;
const env={PAYU_MODE:"test",SANDBOX_ACCESS:"all_verified",SANDBOX_CHECKOUT_ENABLED:"true",PAYU_KEY:"fixtureKey",PAYU_SALT:"fixtureSalt"};
function fixture(){
  const records=new Map();let count=0,revision=0;
  const store={get:async uid=>records.get(uid)||null,save:async(uid,order,rev)=>{if((records.get(uid)?.revision??null)!==rev)return false;records.set(uid,{order,revision:String(++revision)});return true;}};
  const verify=async header=>{const uid=header?.replace("Bearer ","");if(!["studentA","studentB"].includes(uid))throw Error("unauthorized");return {uid,email:uid+"@example.com"};};
  const api=makeSandboxApi({store,verify,now:()=>1000,newTxid:()=>"LSATEST"+(++count)});
  const post=(path,body,uid="studentA",config=env)=>api(new Request("https://example.test/sandbox/"+path,{method:"POST",headers:{Authorization:"Bearer "+uid,"Content-Type":"application/json"},body:JSON.stringify(body)}),config);
  const session=async(uid="studentA")=>{const r=await post("session",{firstName:"Test",phone:"9999999999"},uid);assert.equal(r.status,200);return r.json();};
  return {records,post,session};
}
test("each explicit checkout issues fresh transaction and retains previous reference",async()=>{
 const f=fixture(),a=await f.session(),b=await f.session();
 assert.notEqual(a.transactionId,b.transactionId);assert.equal(f.records.get("studentA").order.previousTransactionId,a.transactionId);assert.equal(b.amount,"299.00");assert.equal(b.paymentsEnabled,false);
});
test("old transaction cannot obtain hashes after a fresh order",async()=>{
 const f=fixture(),a=await f.session();await f.session();
 const r=await f.post("hash",{transactionId:a.transactionId,name:"payment_source",data:"irrelevant"});assert.equal(r.status,403);
});
test("verified accounts have separate sandbox orders",async()=>{
 const f=fixture(),a=await f.session("studentA"),b=await f.session("studentB");assert.notEqual(a.transactionId,b.transactionId);assert.equal(f.records.size,2);
 const r=await f.post("hash",{transactionId:a.transactionId,name:"payment_source",data:"irrelevant"},"studentB");assert.equal(r.status,403);
});
test("disabled or production mode never creates orders",async()=>{
 const f=fixture();for(const config of [{...env,PAYU_MODE:"live"},{...env,SANDBOX_CHECKOUT_ENABLED:"false"}]){const r=await f.post("session",{firstName:"Test",phone:"9999999999"},"studentA",config);assert.equal(r.status,503);}assert.equal(f.records.size,0);
});
test("unverified identity cannot create orders",async()=>{
 const f=fixture(),r=await f.post("session",{firstName:"Test",phone:"9999999999"},"anonymous");assert.equal(r.status,401);assert.equal(f.records.size,0);
});
