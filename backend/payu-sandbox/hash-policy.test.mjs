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

const checkoutData=(value)=>"fixtureKey|get_checkout_details|"+JSON.stringify(value)+"|";
const details={requestId:"test_123",transactionDetails:{amount:"299.00"},customerDetails:{mobile:order.phone},useCase:{checkDownStatus:true,getAdditionalCharges:true}};
test("documented checkout metadata bound to order",()=>{const data=checkoutData(details);assert.equal(allowedHashInput(order,order.uid,{...req,name:"get_checkout_details",data},1001),data);});
test("reject foreign checkout mobile",()=>assert.throws(()=>allowedHashInput(order,order.uid,{...req,name:"get_checkout_details",data:checkoutData({...details,customerDetails:{mobile:"1111111111"}})},1001)));
test("reject checkout altered amount",()=>assert.throws(()=>allowedHashInput(order,order.uid,{...req,name:"get_checkout_details",data:checkoutData({...details,transactionDetails:{amount:1}})},1001)));
test("reject arbitrary checkout fields",()=>assert.throws(()=>allowedHashInput(order,order.uid,{...req,name:"get_checkout_details",data:checkoutData({...details,other:"x"})},1001)));
test("merchant metadata hash exact match",()=>{const data="fixtureKey|get_merchant_ibibo_codes|default|";assert.equal(allowedHashInput(order,order.uid,{...req,name:"get_merchant_ibibo_codes_hash",data},1001),data);});
test("reject other user saved cards",()=>assert.throws(()=>allowedHashInput(order,order.uid,{...req,name:"get_user_cards",data:"fixtureKey|get_user_cards|fixtureKey:studentB|"},1001)));

const sdkDetails={...details,transactionDetails:{amount:"299.00",txnId:order.transactionId,source:"checkoutpro"},isSITxn:false};
test("observed SDK checkout fields",()=>{const data=checkoutData(sdkDetails);assert.equal(allowedHashInput(order,order.uid,{...req,name:"get_checkout_details",data},1001),data);});
test("reject foreign SDK transaction id",()=>assert.throws(()=>allowedHashInput(order,order.uid,{...req,name:"get_checkout_details",data:checkoutData({...sdkDetails,transactionDetails:{...sdkDetails.transactionDetails,txnId:"LSATEST999"}})},1001)));
test("reject recurring SDK checkout",()=>assert.throws(()=>allowedHashInput(order,order.uid,{...req,name:"get_checkout_details",data:checkoutData({...sdkDetails,isSITxn:true})},1001)));
test("configuration hash confined to read-only command",()=>{const data="fixtureKey|get_sdk_configuration|checkoutpro|";assert.equal(allowedHashInput(order,order.uid,{...req,name:"get_sdk_configuration",data},1001),data);assert.throws(()=>allowedHashInput(order,order.uid,{...req,name:"get_sdk_configuration",data:"fixtureKey|cancel_refund_transaction|checkoutpro|"},1001));});

test("observed payment_source matches exact 17-field payment hash",async()=>{
  assert.equal(data.split("|").length,17);
  assert.equal(await issueOrderHash({order,uid:order.uid,request:{...req,name:"payment_source"},salt,now:1001}),createHash("sha512").update(data+salt).digest("hex"));
});
test("payment_source rejects altered amount, transaction and arbitrary input",()=>{
  for(const changed of [data.replace("299.00","1.00"),data.replace("LSATEST001","LSATEST002"),"fixtureKey|cancel_refund_transaction|default|",data+"|"]){
    assert.throws(()=>allowedHashInput(order,order.uid,{...req,name:"payment_source",data:changed},1001));
  }
});

const metadataData=(body,time=1001)=>JSON.stringify(body)+"|"+new Date(time).toUTCString()+"|";
const event={amount:"299.00",userToken:"",phone:"",requestId:"request_1",requestType:"checkout",deviceId:"test_device",userCredential:order.userCredential};
for(const [name,body] of [["get_all_offer_details",{amount:"299.00"}],["quickPayEvent",event]]){
  test(name+" matches independent SHA512",async()=>{
    const data=metadataData(body);
    assert.equal(await issueOrderHash({order,uid:order.uid,request:{...req,name,data},salt,now:1001}),createHash("sha512").update(data+salt).digest("hex"));
  });
  test(name+" rejects other amount and stale date",()=>{
    for(const data of [metadataData({...body,amount:"1.00"}),metadataData(body,1001-600000)]){
      assert.throws(()=>allowedHashInput(order,order.uid,{...req,name,data},1001));
    }
  });
}
test("offer rejects extra fields and duplicate JSON keys",()=>{
  for(const data of [metadataData({amount:299,other:"x"}),'{"amount":1,"amount":299}|'+new Date(1001).toUTCString()+"|"]){
    assert.throws(()=>allowedHashInput(order,order.uid,{...req,name:"get_all_offer_details",data},1001));
  }
});
test("event rejects other identity or extra fields",()=>{
  for(const body of [{...event,userCredential:"fixtureKey:studentB"},{...event,phone:"1111111111"},{...event,userToken:"studentB"},{...event,other:"x"}]){
    assert.throws(()=>allowedHashInput(order,order.uid,{...req,name:"quickPayEvent",data:metadataData(body)},1001));
  }
});
