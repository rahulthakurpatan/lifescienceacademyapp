// Owner-approved redirect-only launch mode. Not proof of payment.
// Authenticated callers can forge a success report. Never record this as a verified PayU transaction.
import {TERM_MS} from "./provider.mjs";
export const DEFAULT_REDIRECT_PRICE_PAISE=29900;
export const REDIRECT_PRICE_PAISE=DEFAULT_REDIRECT_PRICE_PAISE;
export function redirectPricePaise(env={}) {
 const raw=env.PAYU_REDIRECT_PRICE_PAISE;
 if(raw===undefined||raw==="")return DEFAULT_REDIRECT_PRICE_PAISE;
 if(typeof raw!=="string"||!/^\\d+$/.test(raw))return null;
 const amount=Number(raw);
 return Number.isSafeInteger(amount)&&amount>=100&&amount<=100000000?amount:null;
}
export function productionButton(env,amountPaise=redirectPricePaise(env)){
 if(!Number.isSafeInteger(amountPaise)||amountPaise<100||env.PAYU_BUTTON_PRICE_CONFIRMED!==String(amountPaise))return null;
 try{const u=new URL(env.PAYU_PRODUCTION_BUTTON_URL);return u.origin==="https://u.payu.in"&&!u.username&&!u.password&&!u.hash&&!u.search&&/^\/PAYUMN\/[A-Za-z0-9_-]+$/.test(u.pathname)?u.href:null}catch{return null}
}
const validUid=x=>typeof x==="string"&&/^[A-Za-z0-9_-]{1,128}$/.test(x);
const validSession=x=>typeof x==="string"&&/^[a-f0-9]{32}$/.test(x);
const read=s=>s.exists?s.data():null;
export function makeRedirectStore(db,{now=Date.now,session=()=>crypto.randomUUID().replace(/-/g,""),pricePaise=DEFAULT_REDIRECT_PRICE_PAISE}={}){
 if(!Number.isSafeInteger(pricePaise)||pricePaise<100||pricePaise>100000000)throw Error("price_configuration");
 const ref=(c,uid)=>db.collection(c).doc(uid),pending=uid=>ref("payuRedirectSessions",uid),access=uid=>ref("payuRedirectEntitlements",uid);
 const old=uid=>ref("payuLinkEntitlements",uid),legacy=uid=>ref("lsaMemberships",uid);
 function active(m,uid,t){if(!m)return false;if(m.uid!==uid||!["active","expired","revoked"].includes(m.status)||!Number.isSafeInteger(m.expiryMs))throw Error("membership_review");if(m.status==="revoked")throw Error("membership_review");return m.status==="active"&&m.expiryMs>t}
 function legacyActive(l,uid,t){if(!l)return false;const expiry=l.expiryAt?.toMillis?.();if(l.uid!==uid||!["active","expired","revoked"].includes(l.status)||!Number.isSafeInteger(expiry)||l.status==="revoked")throw Error("membership_review");return l.status==="active"&&expiry>t}
 return {
 async membership(uid){if(!validUid(uid))throw Error("unauthorized");const m=read(await access(uid).get());if(m&&(m.uid!==uid||m.source!=="payu-redirect"||m.paymentEvidence!=="unverified_redirect"||!Number.isSafeInteger(m.expiryMs)||!["active","expired","revoked"].includes(m.status)))throw Error("membership_review");return m},
 async start(uid){if(!validUid(uid))throw Error("unauthorized");const t=now(),id=session();if(!validSession(id))throw Error("order_review");return db.runTransaction(async tx=>{
  const [p,m,o,l]=await Promise.all([pending(uid),access(uid),old(uid),legacy(uid)].map(r=>tx.get(r)));
  if(active(read(m),uid,t)||active(read(o),uid,t)||legacyActive(read(l),uid,t))throw Error("already_active");
  const prior=read(p);if(prior?.uid===uid&&prior.status==="pending"&&validSession(prior.session)&&prior.expiresAtMs>t){
   if(prior.amountPaise!==pricePaise)throw Error("order_review");
   return {session:prior.session};
  }
  tx.set(pending(uid),{uid,session:id,status:"pending",createdAtMs:t,expiresAtMs:t+30*60000,amountPaise:pricePaise});return {session:id};
 })},
 async finish(uid,id){if(!validUid(uid)||!validSession(id))throw Error("order_review");return db.runTransaction(async tx=>{
  const [p,m,o,l]=await Promise.all([pending(uid),access(uid),old(uid),legacy(uid)].map(r=>tx.get(r)));
  const t=now(),s=read(p),membership=read(m);
  if(s?.uid!==uid||s.session!==id||s.amountPaise!==pricePaise)throw Error("order_review");
  if(s.status==="completed"&&membership?.session===id&&active(membership,uid,t))return membership;
  if(s.status!=="pending"||!Number.isSafeInteger(s.expiresAtMs)||s.expiresAtMs<=t)throw Error("order_review");
  if(active(membership,uid,t)||active(read(o),uid,t)||legacyActive(read(l),uid,t))throw Error("already_active");
  const grant={uid,session:id,status:"active",source:"payu-redirect",paymentEvidence:"unverified_redirect",expectedAmountPaise:pricePaise,activatedAtMs:t,expiryMs:t+TERM_MS};
  tx.set(access(uid),grant);tx.update(pending(uid),{status:"completed",completedAtMs:t});return grant;
 })}
 };
}
export const lease=(m,t=Date.now())=>m?.status==="active"&&m.expiryMs>t?{status:"active",source:m.source,expiryMs:m.expiryMs,serverNow:t,leaseUntil:Math.min(m.expiryMs,t+30*86400000)}:{status:"inactive",serverNow:t};
