import test from "node:test";
import assert from "node:assert/strict";
import {webcrypto} from "node:crypto";
import {verifyPayuSandboxOrder,activeSandboxAccess,recordSandboxCapture,carrySandboxAccess} from "./sandbox-access.mjs";
if(!globalThis.crypto)globalThis.crypto=webcrypto;
const now=1700000000000,year=365*86400000;
const order={uid:"studentA",mode:"test",merchantKey:"fixtureKey",amount:"299.00",productInfo:"LSA Annual Premium",transactionId:"LSATEST001",firstName:"Test",email:"test@example.com"};
const capture={verified:true,state:"SANDBOX_CAPTURED",transactionId:order.transactionId,payuId:"1234567890",amountPaise:29900,entitlementGranted:false};
const env={PAYU_MODE:"test",SANDBOX_CHECKOUT_ENABLED:"true",PAYU_KEY:"fixtureKey",PAYU_SALT:"fixtureSalt"};
test("sandbox verified capture yields 365 day test access, short lease",()=>{
 const saved=recordSandboxCapture(order,capture,now),access=activeSandboxAccess(saved,order.uid,now);
 assert.equal(access.status,"active");assert.equal(access.accessKind,"sandbox_only");assert.equal(access.expiryMs,now+year);assert.equal(access.leaseUntilMs,now+1800000);assert.equal(access.paymentsEnabled,false);
 assert.equal(activeSandboxAccess(saved,"studentB",now).status,"inactive");assert.equal(activeSandboxAccess(saved,order.uid,now+year).status,"inactive");
 assert.equal(recordSandboxCapture(saved,capture,now+1000).testAccessExpiryMs,now+year);
});
test("carry test membership to next checkout without extension",()=>{
 const saved=recordSandboxCapture(order,capture,now),next=carrySandboxAccess(saved,{...order,transactionId:"LSATEST002"});
 assert.equal(activeSandboxAccess(next,order.uid,now+1000).expiryMs,now+year);
});
test("unverified or foreign transaction cannot grant access",()=>{
 for(const r of [{...capture,verified:false},{...capture,transactionId:"LSATEST002"},{...capture,amountPaise:100}])assert.throws(()=>recordSandboxCapture(order,r,now));
});
test("verified response adapter never calls production",async()=>{
 const request=async(url,options)=>{assert.equal(url,"https://test.payu.in/merchant/postservice?form=2");assert.equal(options.redirect,"manual");assert.equal(options.body.get("var1"),order.transactionId);
 return Response.json({status:1,transaction_details:{[order.transactionId]:{txnid:order.transactionId,productinfo:order.productInfo,firstname:order.firstName,amt:"299.00",net_amount_debit:299,status:"success",unmappedstatus:"captured",mihpayid:"1234567890"}}});};
 assert.equal((await verifyPayuSandboxOrder(order,env,{request})).verified,true);
 await assert.rejects(verifyPayuSandboxOrder(order,{...env,PAYU_MODE:"live"},{request:()=>{throw Error("must not call");}}),/sandbox_verification_disabled/);
});
test("HTTP 403 never grants access",async()=>assert.rejects(verifyPayuSandboxOrder(order,env,{request:async()=>new Response("",{status:403})}),/sandbox_verification_unavailable/));
