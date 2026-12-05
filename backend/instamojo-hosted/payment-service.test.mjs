import test from "node:test";
import assert from "node:assert/strict";
import {makePaymentService} from "./payment-service.mjs";
import {makeProvider} from "./provider-client.mjs";
import {draftOrder} from "./live-contract.mjs";
const uid="student-one",orderId="a1234567-1234-4123-8123-123456789abc",rid="a".repeat(32),pid="MOJO1234567890123456",now=1796490000000;
const draft=draftOrder(uid,orderId,now);
const r={success:true,payment_request:{id:rid,amount:"299.00",purpose:"LSA annual "+orderId,allow_repeated_payments:false,longurl:"https://www.instamojo.com/@fixture/"+rid,payments:[{payment_id:pid,status:"Credit"}]}};
const payment={success:true,payment:{payment_id:pid,status:"Credit",currency:"INR",amount:"299.00",payment_request_id:rid}};
function fixture(){
 let order=null,creates=0,settles=0;
 const provider=makeProvider({apiKey:"fixture",authToken:"fixture",transport:async(url,init)=>{
  assert.equal(init.redirect,"error");assert.ok(url.startsWith("https://www.instamojo.com/api/1.1/"));
  if(init.method==="POST"){creates++;assert.equal(init.body.get("amount"),"299.00");return Response.json(r)}
  return Response.json(url.includes("/payments/")?payment:r);
 }});
 const store={reserve:async()=>{if(order)return {kind:order.state==="DRAFT"?"pending":"existing",order};order=draft;return {kind:"new",order}},recordCreated:async o=>order=o,getOpen:async()=>order,getOrder:async()=>order,settle:async c=>{settles++;order={...order,state:"VERIFIED",paymentId:c.paymentId};return {status:"verified"}}};
 const deps={authenticate:async h=>{if(h!=="fixture")throw Error("unauthorized");return {uid}},provider,store,restore:async()=>({status:"active"}),origin:"https://example.test",salt:"fixture",enabled:()=>true};
 return {deps,counts:()=>({creates,settles})};
}
test("defaults disabled without provider calls",async()=>{const f=fixture();const s=makePaymentService({...f.deps,enabled:undefined});await assert.rejects(s.create("fixture"));assert.deepEqual(f.counts(),{creates:0,settles:0});});
test("one order, verify once, restore",async()=>{const f=fixture(),s=makePaymentService(f.deps);await assert.rejects(s.create("bad"));const a=await s.create("fixture");assert.equal(a.amountPaise,29900);assert.deepEqual(await s.create("fixture"),a);assert.equal((await s.verify("fixture")).status,"verified");assert.equal((await s.verify("fixture")).status,"already_verified");assert.equal((await s.restore("fixture")).status,"active");assert.deepEqual(f.counts(),{creates:1,settles:1});});
test("ambiguous creation never repeats POST",async()=>{const f=fixture();let calls=0;const s=makePaymentService({...f.deps,provider:{...f.deps.provider,create:async()=>{calls++;throw Error("timeout")}}});await assert.rejects(s.create("fixture"));await assert.rejects(s.create("fixture"));assert.equal(calls,1);});
test("invalid webhook rejected",async()=>{const f=fixture();await assert.rejects(makePaymentService(f.deps).webhook("status=Credit&mac=bad"));assert.equal(f.counts().settles,0);});

test("sales disabled independently of settlement and existing restore",async()=>{const f=fixture(),s=makePaymentService({...f.deps,enabled:()=>false,settlementEnabled:()=>true});await assert.rejects(s.create("fixture"));assert.equal((await s.verify("fixture")).status,"no_order");assert.equal((await s.restore("fixture")).status,"active");const closed=makePaymentService({...f.deps,enabled:()=>false,settlementEnabled:()=>false});assert.equal((await closed.restore("fixture")).status,"active");});
