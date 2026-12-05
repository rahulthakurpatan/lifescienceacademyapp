// Pure transaction planning, NO commits, network or credential handling.
// Production records must be read in one trusted Firestore transaction and rechecked
// before future activation. This module is deliberately incapable of granting membership.
import {previewEntitlement} from "./live-contract.mjs";
export const DATABASE="projects/gen-lang-client-0931013854/databases/ai-studio-android-lifescie-0d2324f2-b312-4f96-8e28-d3cd0470cf1c";
const safeId=v=>typeof v==="string"&&/^[A-Za-z0-9_-]{1,128}$/.test(v);
export function documentNames(c){
 if(!safeId(c?.uid)||!safeId(c?.orderId)||!safeId(c?.requestId)||!safeId(c?.paymentId))throw Error("invalid_id");
 const prefix=DATABASE+"/documents/";
 return {order:prefix+"instamojoOrders/"+c.orderId,payment:prefix+"instamojoPayments/"+c.paymentId,request:prefix+"instamojoRequestOwners/"+c.requestId,entitlement:prefix+"instamojoEntitlements/"+c.uid,legacy:prefix+"lsaMemberships/"+c.uid};
}
export function planTransaction(c,snapshot,now){
 const reject=reason=>({decision:"reject",reason,writesAllowed:false});
 if(!snapshot||!Number.isSafeInteger(now)||now<=0)return reject("invalid_snapshot");
 let names;try{names=documentNames(c)}catch{return reject("invalid_id")}
 const {order,paymentOwner,requestOwner,entitlement,legacy}=snapshot;
 // An existing order is mandatory; no order recreation after a webhook.
 if(!order||order.mode!=="live"||order.uid!==c.uid||order.orderId!==c.orderId||order.requestId!==c.requestId||order.amountPaise!==29900)return reject("order_mismatch");
 if(!["REQUEST_RECORDED","VERIFIED"].includes(order.state))return reject("order_state");
 const owner=order.state==="VERIFIED"?{uid:order.uid,orderId:order.orderId,requestId:order.requestId,paymentId:order.paymentId}:null;
 if(entitlement&&(entitlement.uid!==c.uid||entitlement.source!=="instamojo"||!["active","expired","revoked"].includes(entitlement.status)||!Number.isSafeInteger(entitlement.expiryMs)))return reject("entitlement_mismatch");
 if(legacy&&(legacy.uid!==c.uid||!["active","revoked","expired"].includes(legacy.status)||!Number.isSafeInteger(legacy.expiryMs)))return reject("legacy_mismatch");
 // No stacking or overwriting a still-active manual grant without a product decision.
 if(legacy?.status==="active"&&legacy.expiryMs>now)return reject("active_legacy_membership");
 if(entitlement?.status==="revoked")return reject("revoked_membership_review_required");
 const p=previewEntitlement(c,{paymentOwner,requestOwner,orderOwner:owner,currentExpiry:entitlement?.status==="active"?entitlement.expiryMs:0,now});
 if(p.decision!=="preview_only")return {...p};
 // Descriptive preview, not a REST commit payload.
 return {decision:"preview_only",writesAllowed:false,documents:[names.order,names.payment,names.request,names.entitlement],proposedExpiry:p.proposedExpiry,amountPaise:29900};
}
