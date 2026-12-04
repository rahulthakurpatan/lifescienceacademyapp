// Server-only sandbox reconciliation. No network call, entitlement change or client endpoint.
// Call only on an authenticated response from PayU's Verify Payment API.
const object=v=>v!==null&&typeof v==="object"&&!Array.isArray(v);
const fullAmount=v=>[299,"299","299.0","299.00"].includes(v);
const invalid=()=>({verified:false,state:"UNVERIFIED"});
export function reconcileSandboxPayment(order,response){
  if(!object(order)||order.mode!=="test"||order.amount!=="299.00"||
    order.productInfo!=="LSA Annual Premium"||!/^LSA[A-Za-z0-9]{1,22}$/.test(order.transactionId))return invalid();
  if(!object(response)||![1,"1"].includes(response.status)||!object(response.transaction_details)||
    !Object.hasOwn(response.transaction_details,order.transactionId))return invalid();
  const payment=response.transaction_details[order.transactionId];
  if(!object(payment)||payment.txnid!==order.transactionId||payment.productinfo!==order.productInfo)return invalid();
  // A successful API call is not itself a successful transaction.
  if(payment.status!=="success"||payment.unmappedstatus!=="captured")return invalid();
  if(!fullAmount(payment.amt)||!fullAmount(payment.net_amount_debit)||
    (Object.hasOwn(payment,"transaction_amount")&&!fullAmount(payment.transaction_amount)))return invalid();
  // Strictly reconcile only full-price sandbox payments. Discounts require separate policy.
  if(Object.hasOwn(payment,"disc")&&![0,"0","0.0","0.00"].includes(payment.disc))return invalid();
  if(Object.hasOwn(payment,"email")&&payment.email!==order.email)return invalid();
  if(Object.hasOwn(payment,"firstname")&&payment.firstname!==order.firstName)return invalid();
  if(typeof payment.mihpayid!=="string"||!/^\d{5,40}$/.test(payment.mihpayid))return invalid();
  return {verified:true,state:"SANDBOX_CAPTURED",transactionId:order.transactionId,payuId:payment.mihpayid,amountPaise:29900,entitlementGranted:false};
}
