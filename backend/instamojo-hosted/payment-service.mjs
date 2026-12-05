// Production business logic, intentionally not wired to the disabled Worker yet.
// Only a separately reviewed trusted runtime may provide real adapters.
import {authenticatedWebhook} from "./live-contract.mjs";
export function makePaymentService({authenticate,provider,store,restore,origin,salt,enabled=()=>false,settlementEnabled=enabled}){
 if(typeof authenticate!=="function"||typeof restore!=="function"||typeof enabled!=="function")throw Error("service_unavailable");
 const guard=()=>{if(enabled()!==true)throw Error("integration_disabled")};
 const settleGuard=()=>{if(settlementEnabled()!==true)throw Error("integration_disabled")};
 const owner=async header=>(await authenticate(header)).uid;
 async function verifyOrder(order,paymentId){
  if(!order||!["REQUEST_RECORDED","VERIFIED"].includes(order.state))throw Error("order_review");
  if(order.state==="VERIFIED"){
   if(order.paymentId!==paymentId)throw Error("ownership_conflict");
   // Duplicate signal does not extend or regrant an existing membership.
   return {status:"already_verified"};
  }
  const c=await provider.candidate(order,paymentId);
  if(!c)throw Error("payment_not_verified");
  return store.settle(c);
 }
 return {
  async create(header){
   guard();const uid=await owner(header);
   const result=await store.reserve(uid);
   if(result.kind==="pending")throw Error("order_review");
   let order=result.order;
   if(result.kind==="new"){
    // Never automatically retry a POST after an ambiguous timeout.
    // Reservation stays DRAFT for merchant reconciliation.
    order=await store.recordCreated(await provider.create(order,origin));
   }
   if(order.uid!==uid||order.state!=="REQUEST_RECORDED")throw Error("ownership_conflict");
   return {status:"checkout_ready",amountPaise:29900,requestId:order.requestId,checkoutUrl:order.checkoutUrl};
  },
  async verify(header){
   settleGuard();const uid=await owner(header),order=await store.getOpen(uid);
   if(!order)return {status:"no_order"};
   if(order.uid!==uid)throw Error("ownership_conflict");
   if(order.state==="VERIFIED")return {status:"already_verified"};
   if(order.state!=="REQUEST_RECORDED")return {status:"pending_review"};
   const ids=await provider.creditedPayments(order);
   if(ids.length!==1)return {status:"pending"};
   return verifyOrder(order,ids[0]);
  },
  async webhook(form){
   settleGuard();const s=await authenticatedWebhook(form,salt);
   if(!s||typeof s.purpose!=="string"||!/^LSA annual [a-f0-9-]{36}$/i.test(s.purpose))throw Error("invalid_webhook");
   const order=await store.getOrder(s.purpose.slice(11));
   if(!order||order.requestId!==s.requestId)throw Error("ownership_conflict");
   return verifyOrder(order,s.paymentId);
  },
  async restore(header){
   // Closing sales must not prevent already-paid students from restoring access.
   if(settlementEnabled()===true)await this.verify(header);
   return restore(header);
  }
 };
}
