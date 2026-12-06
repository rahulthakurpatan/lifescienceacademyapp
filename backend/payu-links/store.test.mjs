import test from "node:test";import assert from "node:assert/strict";import {makeStore} from "./store.mjs";
const id="LSA"+"a".repeat(22),url="https://pp72.pmny.in/x",uid="student",time=1796500000000;
function fixture(){
 const docs=new Map(),snap=path=>({exists:docs.has(path),data:()=>docs.get(path)});
 const db={collection:c=>({doc:k=>({path:c+"/"+k,get:async()=>snap(c+"/"+k)})}),async runTransaction(fn){
  const changes=[];const tx={get:async r=>snap(r.path),create:(r,v)=>{if(docs.has(r.path))throw Error("conflict");changes.push([r.path,v])},set:(r,v)=>changes.push([r.path,v]),update:(r,v)=>changes.push([r.path,{...docs.get(r.path),...v}])};
  const result=await fn(tx);for(const [p,v] of changes)docs.set(p,v);return result;
 }};
 return {docs,store:makeStore(db,{now:()=>time,invoiceFactory:()=>id})};
}
test("one live order, one verified transaction, one 365 day grant",async()=>{const {store,docs}=fixture();const x=await store.reserve(uid);assert.equal(x.kind,"new");assert.equal(x.order.amountPaise,100);assert.equal((await store.reserve(uid)).kind,"existing");const ready=await store.record(x.order,url);assert.equal((await store.settle(ready,"123")).status,"verified");const m=await store.membership(uid);assert.equal(m.expiryMs,time+365*86400000);assert.equal((await store.settle(ready,"123")).status,"already_verified");assert.equal((await store.membership(uid)).expiryMs,m.expiryMs);await assert.rejects(store.settle(ready,"124"));await assert.rejects(store.reserve(uid));assert.equal(docs.size,5)});
test("draft and wrong ownership cannot settle",async()=>{const {store}=fixture();const x=await store.reserve(uid);await assert.rejects(store.settle(x.order,"123"));assert.equal(await store.membership(uid),null);const ready=await store.record(x.order,url);await assert.rejects(store.settle({...ready,uid:"different"},"123"))});
