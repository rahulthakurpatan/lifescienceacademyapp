// Trusted server transaction adapter. SDK dependency injected; no credentials here.
// db must be the exact named Firestore database, not the default database.
// Firestore automatically retries transaction conflicts. Provider calls are OUTSIDE transactions.
import {DATABASE,planTransaction} from "./firestore-preview.mjs";
import {draftOrder} from "./live-contract.mjs";
const id=v=>{if(typeof v!=="string"||!(/^[A-Za-z0-9_-]{1,128}$/).test(v))throw Error("invalid_id");return v};
const val=s=>s.exists?s.data():null;
export function makeTransactionStore(db,{databaseResource,now=Date.now,uuid=()=>crypto.randomUUID()}={}){
 if(databaseResource!==DATABASE||typeof db?.runTransaction!=="function")throw Error("wrong_database");
 const ref=(c,k)=>db.collection(c).doc(id(k));
 const order=k=>ref("instamojoOrders",k),slot=k=>ref("instamojoOpenOrders",k),membership=k=>ref("instamojoEntitlements",k),legacy=k=>ref("lsaMemberships",k);
 const isActive=(m,t)=>m?.status==="active"&&m.expiryMs>t;
 const oldMembership=m=>m===null?null:{uid:m.uid,status:m.status,expiryMs:m.expiryAt?.toMillis?.()??-1};
 return {
  async reserve(uid){
   const draft=draftOrder(id(uid),uuid(),now());
   return db.runTransaction(async tx=>{
    const [s,m,l]=await Promise.all([tx.get(slot(uid)),tx.get(membership(uid)),tx.get(legacy(uid))]);
    const legacyGrant=oldMembership(val(l)),own=val(m);
    if(own&&(own.uid!==uid||own.source!=="instamojo"||!Number.isSafeInteger(own.expiryMs)||!["active","expired","revoked"].includes(own.status)))throw Error("membership_review");
    if(legacyGrant&&(legacyGrant.uid!==uid||!Number.isSafeInteger(legacyGrant.expiryMs)||legacyGrant.expiryMs<0||!["active","expired","revoked"].includes(legacyGrant.status)))throw Error("membership_review");
    if(isActive(own,draft.createdAt)||isActive(legacyGrant,draft.createdAt))throw Error("already_active");
    if(own?.status==="revoked")throw Error("membership_review");
    if(s.exists){
     const pointer=s.data();if(pointer.uid!==uid)throw Error("ownership_conflict");
     const old=val(await tx.get(order(pointer.orderId)));
     if(!old||old.uid!==uid||old.orderId!==pointer.orderId)throw Error("ownership_conflict");
     if(old.state==="DRAFT")return {kind:"pending",order:old};
     if(old.state==="REQUEST_RECORDED")return {kind:"existing",order:old};
     if(old.state!=="VERIFIED"&&old.state!=="CREATE_REJECTED")throw Error("order_review");
    }
    tx.create(order(draft.orderId),draft);tx.set(slot(uid),{uid,orderId:draft.orderId});
    return {kind:"new",order:draft};
   });
  },
  async recordCreated(created){
   return db.runTransaction(async tx=>{
    const [s,o]=await Promise.all([tx.get(slot(created.uid)),tx.get(order(created.orderId))]);
    const current=val(o);
    if(val(s)?.orderId!==created.orderId||val(s)?.uid!==created.uid||current?.uid!==created.uid||current?.state!=="DRAFT"||created.state!=="REQUEST_RECORDED"||current.amountPaise!==29900||created.amountPaise!==29900)throw Error("ownership_conflict");
    tx.update(order(created.orderId),{state:created.state,requestId:created.requestId,checkoutUrl:created.checkoutUrl});
    return created;
   });
  },
  async getOpen(uid){
   const s=val(await slot(uid).get());if(!s)return null;
   if(s.uid!==uid)throw Error("ownership_conflict");
   const o=val(await order(s.orderId).get());if(!o||o.uid!==uid||o.orderId!==s.orderId)throw Error("ownership_conflict");
   return o;
  },
  async getOrder(orderId){return val(await order(orderId).get())},
  async readMembership(uid){return val(await membership(uid).get())},
  async settle(c){
   // Called ONLY with a candidate returned by authenticated provider transport.
   const t=now(),o=order(c.orderId),p=ref("instamojoPayments",c.paymentId),r=ref("instamojoRequestOwners",c.requestId),m=membership(c.uid),l=legacy(c.uid);
   return db.runTransaction(async tx=>{
    const [os,ps,rs,ms,ls]=await Promise.all([o,p,r,m,l].map(x=>tx.get(x)));
    const current=val(os);
    const plan=planTransaction(c,{order:current,paymentOwner:val(ps),requestOwner:val(rs),entitlement:val(ms),legacy:oldMembership(val(ls))},t);
    if(plan.decision==="duplicate")return {status:"already_verified"};
    if(plan.decision!=="preview_only")throw Error("settlement_review");
    const owner={uid:c.uid,orderId:c.orderId,requestId:c.requestId,paymentId:c.paymentId,amountPaise:29900};
    tx.create(p,{...owner,verifiedAtMs:t});tx.create(r,owner);
    tx.update(o,{state:"VERIFIED",paymentId:c.paymentId,verifiedAtMs:t});
    tx.set(m,{...owner,source:"instamojo",status:"active",expiryMs:plan.proposedExpiry,verifiedAtMs:t});
    return {status:"verified",expiryMs:plan.proposedExpiry};
   });
  }
 };
}
