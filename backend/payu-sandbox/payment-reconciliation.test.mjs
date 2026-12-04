import test from "node:test";
import assert from "node:assert/strict";
import {reconcileSandboxPayment} from "./payment-reconciliation.mjs";
const order={mode:"test",amount:"299.00",productInfo:"LSA Annual Premium",transactionId:"LSATEST001",firstName:"Test",email:"test@example.com"};
const payment={txnid:order.transactionId,productinfo:order.productInfo,firstname:order.firstName,email:order.email,amt:"299.00",transaction_amount:"299.00",net_amount_debit:299,disc:"0.00",status:"success",unmappedstatus:"captured",mihpayid:"1234567890"};
const response=(p=payment)=>({status:1,transaction_details:{[order.transactionId]:p}});
test("full-price captured sandbox transaction verified without membership grant",()=>assert.deepEqual(reconcileSandboxPayment(order,response()),{verified:true,state:"SANDBOX_CAPTURED",transactionId:order.transactionId,payuId:payment.mihpayid,amountPaise:29900,entitlementGranted:false}));
for(const [name,changes] of Object.entries({pending:{status:"pending"},failure:{status:"failure"},authorized_only:{unmappedstatus:"auth"},wrong_order:{txnid:"LSATEST002"},wrong_product:{productinfo:"Other"},wrong_amount:{amt:"1.00"},wrong_debit:{net_amount_debit:1},wrong_gross:{transaction_amount:"1.00"},discount:{disc:"100.00"},wrong_email:{email:"other@example.com"},missing_reference:{mihpayid:""},wrong_name:{firstname:"Other"}})){
  test("reject "+name,()=>assert.equal(reconcileSandboxPayment(order,response({...payment,...changes})).verified,false));
}
test("reject missing payment response",()=>assert.equal(reconcileSandboxPayment(order,{status:0,transaction_details:{}}).verified,false));
test("reject live order",()=>assert.equal(reconcileSandboxPayment({...order,mode:"live"},response()).verified,false));
test("reject SDK callback masquerading as verification response",()=>assert.equal(reconcileSandboxPayment(order,payment).verified,false));
