import test from "node:test";
import assert from "node:assert/strict";
import {makeTransactionStore} from "./transaction-store.mjs";
import {DATABASE} from "./firestore-preview.mjs";
import {acceptRequest,reconcileCandidate} from "./live-contract.mjs";
const now=1796490000000,uid="student-one",orderId="a1234567-1234-4123-8123-123456789abc",rid="a".repeat(32),pid="MOJO1234567890123456";
function fixture(){
 const docs=new Map(),snapshot=k=>({exists:docs.has(k),data:()=>structuredClone(docs.get(k))});
 const db={collection:c=>({doc:k=>({key:c+"/"+k,get:async()=>snapshot(c+"/"+k)})}),runTransaction:async fn=>{
 const writes=[];const tx={get:async r=>snapshot(r.key),create:(r,v)=>{assert.ok(!docs.has(r.key));writes.push([r.key,v])},set:(r,v)=>writes.push([r.key,v]),update:(r,v)=>writes.push([r.key,{...docs.get(r.key),...v}])};const result=await fn(tx);for(const [k,v] of writes)docs.set(k,v);return result;}};
 return {docs,db,store:makeTransactionStore(db,{databaseResource:DATABASE,now:()=>now,uuid:()=>orderId})};
}
test("exact database required",()=>assert.throws(()=>makeTransactionStore({}, {databaseResource:"default"})));
test("reservation, recorded request, atomic settlement and duplicate",async()=>{const f=fixture(),s=f.store;const d=await s.reserve(uid);assert.equal(d.kind,"new");assert.equal((await s.reserve(uid)).kind,"pending");const r={success:true,payment_request:{id:rid,amount:"299.00",purpose:"LSA annual "+orderId,allow_repeated_payments:false,longurl:"https://www.instamojo.com/@fixture/"+rid,payments:[{payment_id:pid,status:"Credit"}]}};const o=await s.recordCreated(acceptRequest(d.order,r));assert.equal((await s.reserve(uid)).kind,"existing");const c=reconcileCandidate(o,uid,pid,r,{success:true,payment:{payment_id:pid,status:"Credit",currency:"INR",amount:"299.00"}});assert.equal((await s.settle(c)).status,"verified");const expiry=f.docs.get("instamojoEntitlements/"+uid).expiryMs;assert.equal((await s.settle(c)).status,"already_verified");assert.equal(f.docs.get("instamojoEntitlements/"+uid).expiryMs,expiry);await assert.rejects(s.reserve(uid));assert.equal(f.docs.size,5);});
test("active legacy user not charged again",async()=>{const f=fixture();f.docs.set("lsaMemberships/"+uid,{uid,status:"active",expiryAt:{toMillis:()=>now+1}});/* use serializable snapshot override for Firestore timestamp fixture */const old=f.db.collection;const db={...f.db,runTransaction:async fn=>fn({get:async r=>r.key.startsWith("lsaMemberships/")?{exists:true,data:()=>({uid,status:"active",expiryAt:{toMillis:()=>now+1}})}:{exists:false}})};await assert.rejects(makeTransactionStore(db,{databaseResource:DATABASE,now:()=>now,uuid:()=>orderId}).reserve(uid));});
