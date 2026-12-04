import test from "node:test";
import assert from "node:assert/strict";
import { createHash, createHmac, webcrypto } from "node:crypto";
import { createOrder, allowedHashInput, issueOrderHash, sha512, hmacSha256Base64 } from "./hash-policy.mjs";
if (!globalThis.crypto) globalThis.crypto = webcrypto;
if (!globalThis.btoa) globalThis.btoa = s => Buffer.from(s, "binary").toString("base64");
const order = createOrder({uid:"studentA",merchantKey:"fixtureKey",firstName:"Test",email:"test@example.com",phone:"9999999999",transactionId:"LSATEST001",now:1000});
const data = "fixtureKey|LSATEST001|299.00|LSA Annual Premium|Test|test@example.com" + "|||||||||||";
const req = {transactionId:order.transactionId,name:"Payment",data};
const salt = "synthetic-unit-test-fixture";
test("payment hash is identical to independent Node crypto",async()=>{
  assert.equal(await issueOrderHash({order,uid:order.uid,request:req,salt,now:1001}),createHash("sha512").update(data+salt).digest("hex"));
});
test("V2 primitive matches independent HMAC SHA256",async()=>{
  assert.equal(await hmacSha256Base64("test payload",salt),createHmac("sha256",salt).update("test payload").digest("base64"));
});
test("static payment methods hash",()=>{
  const data="fixtureKey|payment_related_details_for_mobile_sdk|fixtureKey:studentA|";
  assert.equal(allowedHashInput(order,order.uid,{...req,name:"payment_related_details_for_mobile_sdk",data},1001),data);
});
for(const [name,run] of [
  ["changed amount",()=>allowedHashInput(order,order.uid,{...req,data:data.replace("299.00","1.00")},1001)],
  ["foreign UID",()=>allowedHashInput(order,"studentB",req,1001)],
  ["expired order",()=>allowedHashInput(order,order.uid,req,order.expiresAt)],
  ["other order",()=>allowedHashInput(order,order.uid,{...req,transactionId:"LSATEST002"},1001)],
  ["unsupported V2",()=>allowedHashInput(order,order.uid,{...req,type:"V2"},1001)],
  ["unsupported postSalt",()=>allowedHashInput(order,order.uid,{...req,postSalt:"x"},1001)],
  ["production",()=>allowedHashInput({...order,mode:"live"},order.uid,req,1001)],
  ["refund command",()=>allowedHashInput(order,order.uid,{...req,name:"cancel_refund_transaction"},1001)],
  ["prototype property",()=>allowedHashInput(order,order.uid,{...req,name:"__proto__"},1001)],
  ["pipe injection",()=>createOrder({...order,firstName:"A|B",now:1001})]
]) test(name,()=>assert.throws(run));
test("invalid salt",async()=>assert.rejects(sha512(data,"  ")));
