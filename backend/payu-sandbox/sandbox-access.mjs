import {sha512} from "./hash-policy.mjs";
import {reconcileSandboxPayment} from "./payment-reconciliation.mjs";

// Fixed sandbox destination, never follows redirects, never uses production credentials.
// No SDK callback data is accepted as proof.
export async function verifyPayuSandboxOrder(order,env,{request=(url,options)=>globalThis.fetch(url,options)}={}){
  if(env.PAYU_MODE!=="test"||env.SANDBOX_CHECKOUT_ENABLED!=="true"||
     order?.mode!=="test"||order.merchantKey!==env.PAYU_KEY||
     !/^LSA[A-Za-z0-9]{1,22}$/.test(order.transactionId))throw Error("sandbox_verification_disabled");
  const command="verify_payment",var1=order.transactionId,key=env.PAYU_KEY;
  const hash=await sha512([key,command,var1,""].join("|"),env.PAYU_SALT);
  const r=await request("https://test.payu.in/merchant/postservice?form=2",{
    method:"POST",redirect:"manual",
    body:new URLSearchParams({key,command,var1,hash})
  });
  console.log("lsa_sandbox_verify_http",r.status);
  if(!r.ok)throw Error("sandbox_verification_unavailable");
  const raw=await r.text();
  if(raw.length>65536)throw Error("sandbox_verification_unavailable");
  let response;try{response=JSON.parse(raw);}catch{throw Error("sandbox_verification_unavailable");}
  return reconcileSandboxPayment(order,response);
}
const YEAR=365*24*60*60*1000;
const LEASE=30*60*1000;
export function activeSandboxAccess(order,uid,now){
  if(!order||order.uid!==uid||order.mode!=="test"||
     !Number.isSafeInteger(order.testAccessExpiryMs)||order.testAccessExpiryMs<=now||
     !/^LSA[A-Za-z0-9]{1,22}$/.test(order.testAccessTxnId||"")||
     !/^\d{5,40}$/.test(order.testAccessPayuId||""))return {status:"inactive",accessKind:"sandbox_only",mode:"test",paymentsEnabled:false};
  return {status:"active",accessKind:"sandbox_only",mode:"test",paymentsEnabled:false,
    expiryMs:order.testAccessExpiryMs,serverNowMs:now,leaseUntilMs:Math.min(order.testAccessExpiryMs,now+LEASE)};
}
export function recordSandboxCapture(order,result,now){
  if(order?.mode!=="test"||!result?.verified||result.state!=="SANDBOX_CAPTURED"||
    result.transactionId!==order.transactionId||result.amountPaise!==29900||
    !/^\d{5,40}$/.test(result.payuId||""))throw Error("unverified_sandbox_payment");
  // Pilot membership is isolated. Rechecking the same payment cannot extend it.
  if(order.testAccessTxnId===result.transactionId)return order;
  if(activeSandboxAccess(order,order.uid,now).status==="active")return order;
  return {...order,testAccessExpiryMs:now+YEAR,testAccessTxnId:result.transactionId,testAccessPayuId:result.payuId};
}
export function carrySandboxAccess(previous,next){
  if(previous?.uid===next.uid&&previous.mode==="test"&&Number.isSafeInteger(previous.testAccessExpiryMs)){
    for(const k of ["testAccessExpiryMs","testAccessTxnId","testAccessPayuId"])if(previous[k]!==undefined)next[k]=previous[k];
  }
  return next;
}
