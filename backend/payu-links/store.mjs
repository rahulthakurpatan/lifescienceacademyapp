import {PRICE_PAISE,TERM_MS,validInvoice,validTransaction} from "./provider.mjs";
const validUid=v=>typeof v==="string"&&/^[A-Za-z0-9_-]{1,128}$/.test(v);
const read=s=>s.exists?s.data():null;
const newInvoice=()=>"LSA"+crypto.randomUUID().replace(/-/g,"").slice(0,22);
export function makeStore(db,{now=Date.now,invoiceFactory=newInvoice}={}){
 const ref=(c,k)=>db.collection(c).doc(k),orders=k=>ref("payuLinkOrders",k),slots=k=>ref("payuLinkOpenOrders",k),access=k=>ref("payuLinkEntitlements",k),legacy=k=>ref("lsaMemberships",k);
 function validateOrder(o,uid,invoice){if(!o||o.uid!==uid||o.invoice!==invoice||o.amountPaise!==PRICE_PAISE||o.mode!=="live"||!Number.isSafeInteger(o.createdAt))throw Error("order_review");return o}
 function validateMembership(m,uid){if(m&&(m.uid!==uid||m.source!=="payu-links"||!["active","expired","revoked"].includes(m.status)||!Number.isSafeInteger(m.expiryMs)))throw Error("membership_review");return m}
 return {
 async reserve(uid){
  if(!validUid(uid))throw Error("unauthorized");const invoice=invoiceFactory(),t=now();if(!validInvoice(invoice))throw Error("invalid_order");
  return db.runTransaction(async tx=>{
   const [s,m,l]=await Promise.all([slots(uid),access(uid),legacy(uid)].map(x=>tx.get(x)));
   const existing=validateMembership(read(m),uid),prior=read(l);
   if(existing?.status==="revoked")throw Error("membership_review");
   if(existing?.status==="active"&&existing.expiryMs>t)throw Error("already_active");
   if(prior){if(prior.uid!==uid||!["active","expired","revoked"].includes(prior.status)||!Number.isSafeInteger(prior.expiryAt?.toMillis?.()))throw Error("membership_review");if(prior.status==="active"&&prior.expiryAt.toMillis()>t)throw Error("already_active")}
   if(s.exists){const p=s.data();if(p.uid!==uid||!validInvoice(p.invoice))throw Error("order_review");const o=validateOrder(read(await tx.get(orders(p.invoice))),uid,p.invoice);if(o.state==="DRAFT"||o.state==="READY")return {kind:"existing",order:o};if(o.state!=="VERIFIED")throw Error("order_review")}
   const o={uid,invoice,amountPaise:PRICE_PAISE,mode:"live",state:"DRAFT",createdAt:t};
   tx.create(orders(invoice),o);tx.set(slots(uid),{uid,invoice});return {kind:"new",order:o};
  })
 },
 async record(o,url){return db.runTransaction(async tx=>{
  const [s,d]=await Promise.all([tx.get(slots(o.uid)),tx.get(orders(o.invoice))]);const old=validateOrder(read(d),o.uid,o.invoice);
  if(read(s)?.invoice!==o.invoice||read(s)?.uid!==o.uid)throw Error("order_review");
  if(old.state==="READY"&&old.url===url)return old;
  if(old.state!=="DRAFT")throw Error("order_review");
  tx.update(orders(o.invoice),{state:"READY",url});return {...old,state:"READY",url};
 })},
 async current(uid){const p=read(await slots(uid).get());if(!p)return null;if(p.uid!==uid||!validInvoice(p.invoice))throw Error("order_review");return validateOrder(read(await orders(p.invoice).get()),uid,p.invoice)},
 async membership(uid){return validateMembership(read(await access(uid).get()),uid)},
 async settle(o,transactionId){
  if(!validTransaction(transactionId)||!validInvoice(o.invoice))throw Error("settlement_review");
  return db.runTransaction(async tx=>{
   const p=ref("payuLinkPayments",transactionId),i=ref("payuLinkInvoiceOwners",o.invoice);
   const [d,ps,is,ms,ls]=await Promise.all([orders(o.invoice),p,i,access(o.uid),legacy(o.uid)].map(x=>tx.get(x)));
   const old=validateOrder(read(d),o.uid,o.invoice),m=validateMembership(read(ms),o.uid),l=read(ls);
   const match=x=>x?.uid===o.uid&&x.invoice===o.invoice&&x.transactionId===transactionId&&x.amountPaise===PRICE_PAISE;
   if(old.state==="VERIFIED"&&old.transactionId===transactionId&&match(read(ps))&&match(read(is)))return {status:"already_verified"};
   if(old.state!=="READY"||ps.exists||is.exists||m?.status==="revoked"||(m?.status==="active"&&m.expiryMs>now()))throw Error("settlement_review");
   if(l&&(l.uid!==o.uid||!["active","expired","revoked"].includes(l.status)||!Number.isSafeInteger(l.expiryAt?.toMillis?.())||(l.status==="active"&&l.expiryAt.toMillis()>now())))throw Error("settlement_review");
   const t=now(),owner={uid:o.uid,invoice:o.invoice,transactionId,amountPaise:PRICE_PAISE};
   tx.create(p,{...owner,verifiedAtMs:t});tx.create(i,owner);tx.update(orders(o.invoice),{state:"VERIFIED",transactionId,verifiedAtMs:t});
   tx.set(access(o.uid),{...owner,source:"payu-links",status:"active",expiryMs:t+TERM_MS,verifiedAtMs:t});
   return {status:"verified"};
  })
 }
 }
}
