// Offline, production-shaped contract. No requests, writes, or activation.
import {priceMatches,verifyWebhook} from "./contract.mjs";
export const TERM_MS=365*86400000;
const BASE="https://www.instamojo.com/api/1.1/";
const oid=/^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/i;
const rid=/^[a-f0-9]{32}$/i, pid=/^MOJO[a-z0-9]{12,32}$/i;
const valid=o=>o?.mode==="live"&&typeof o.orderId==="string"&&oid.test(o.orderId)&&typeof o.uid==="string"&&o.uid.length>0&&o.uid.length<=128&&o.amountPaise===29900;
// Instamojo limits purpose to 30 characters; preserve all 128 UUID bits.
export function compactPurpose(orderId){
 if(!oid.test(orderId))throw Error("invalid_order");
 const bytes=Uint8Array.from(orderId.replace(/-/g,"").match(/../g),s=>parseInt(s,16));
 return "LSA-"+btoa(String.fromCharCode(...bytes)).replace(/\+/g,"-").replace(/\//g,"_").replace(/=+$/,"");
}
export function orderIdFromPurpose(p){
 if(typeof p!=="string")return null;
 if(p.startsWith("LSA annual ")&&oid.test(p.slice(11)))return p.slice(11);
 if(!/^LSA-[A-Za-z0-9_-]{22}$/.test(p))return null;
 try{
  const hex=Array.from(atob(p.slice(4).replace(/-/g,"+").replace(/_/g,"/")+"=="),x=>x.charCodeAt(0).toString(16).padStart(2,"0")).join("");
  const id=hex.slice(0,8)+"-"+hex.slice(8,12)+"-"+hex.slice(12,16)+"-"+hex.slice(16,20)+"-"+hex.slice(20);
  return oid.test(id)&&compactPurpose(id)===p?id:null;
 }catch{return null}
}
const purpose=o=>compactPurpose(o.orderId);
const matchesPurpose=(o,p)=>p===purpose(o)||p==="LSA annual "+o.orderId;
export function draftOrder(uid,orderId,now){
 const o={mode:"live",uid,orderId,amountPaise:29900,state:"DRAFT",createdAt:now};
 if(!valid(o)||!Number.isSafeInteger(now)||now<=0)throw Error("invalid_order");
 return o;
}
export function planRequest(o,origin){
 if(!valid(o)||o.state!=="DRAFT")throw Error("invalid_order");
 const u=new URL(origin);
 if(u.protocol!=="https:"||u.username||u.password||u.port||u.pathname!=="/"||u.search||u.hash)throw Error("invalid_origin");
 return {method:"POST",url:BASE+"payment-requests/",fields:new URLSearchParams({amount:"299.00",purpose:purpose(o),allow_repeated_payments:"False",send_email:"False",send_sms:"False",redirect_url:u.origin+"/instamojo/return",webhook:u.origin+"/instamojo/webhook"}),checkoutEnabled:false};
}
export function acceptRequest(o,response){
 const r=response?.payment_request;
 if(!valid(o)||o.state!=="DRAFT"||response?.success!==true||!rid.test(r?.id)||!priceMatches(r?.amount)||!matchesPurpose(o,r.purpose)||r.allow_repeated_payments!==false)throw Error("invalid_request");
 const u=new URL(r.longurl);
 if(u.origin!=="https://www.instamojo.com"||u.username||u.password||u.search||u.hash||!u.pathname.endsWith("/"+r.id))throw Error("invalid_url");
 return {...o,state:"REQUEST_RECORDED",requestId:r.id,checkoutUrl:u.href};
}
export function planRead(o,paymentId,uid){
 if(!valid(o)||o.uid!==uid||o.state!=="REQUEST_RECORDED"||!rid.test(o.requestId)||!pid.test(paymentId))throw Error("invalid_read");
 return {method:"GET",requestUrl:BASE+"payment-requests/"+o.requestId+"/",paymentUrl:BASE+"payments/"+paymentId,checkoutEnabled:false};
}
export const authenticatedWebhook=verifyWebhook;
// Strict schema assumptions require validation against real merchant responses.
// Inputs must eventually come from trusted server API retrieval, never client payloads.
export function reconcileCandidate(o,uid,paymentId,requestResponse,paymentResponse){
 try{planRead(o,paymentId,uid)}catch{return null}
 const r=requestResponse?.payment_request,p=paymentResponse?.payment;
 if(requestResponse?.success!==true||paymentResponse?.success!==true||r?.id!==o.requestId||!matchesPurpose(o,r.purpose)||!priceMatches(r.amount)||r.allow_repeated_payments!==false||!Array.isArray(r.payments)||r.payments.filter(x=>x?.payment_id===paymentId&&x.status==="Credit").length!==1||p?.payment_id!==paymentId||p.status!=="Credit"||p.currency!=="INR"||!priceMatches(p.amount))return null;
 if(p.payment_request_id!==undefined&&p.payment_request_id!==o.requestId)return null;
 return {status:"VERIFICATION_CANDIDATE",mode:"live",uid:o.uid,orderId:o.orderId,requestId:o.requestId,paymentId,amountPaise:29900,checkoutEnabled:false,grantAllowed:false};
}
// Preview only. Future storage must atomically enforce all three ownership records.
export function previewEntitlement(c,{paymentOwner=null,requestOwner=null,orderOwner=null,currentExpiry=0,now}={}){
 if(c?.status!=="VERIFICATION_CANDIDATE"||c.grantAllowed!==false||!valid(c)||!rid.test(c.requestId)||!pid.test(c.paymentId)||!Number.isSafeInteger(now)||now<=0||!Number.isSafeInteger(currentExpiry)||currentExpiry<0)return {decision:"reject",writesAllowed:false};
 const matches=x=>x?.uid===c.uid&&x?.orderId===c.orderId&&x?.requestId===c.requestId&&x?.paymentId===c.paymentId;
 if(paymentOwner||requestOwner||orderOwner)return {decision:matches(paymentOwner)&&matches(requestOwner)&&matches(orderOwner)?"duplicate":"conflict",writesAllowed:false};
 const expiry=Math.max(now,currentExpiry)+TERM_MS;
 return Number.isSafeInteger(expiry)?{decision:"preview_only",proposedExpiry:expiry,writesAllowed:false}:{decision:"reject",writesAllowed:false};
}
