// Durable per-UID fixed-window limiter on existing Firestore. No client-selected UID.
const rules={"/payu/orders":4,"/payu/verify":12,"/payu/restore":12,"/payu/redirect/start":4,"/payu/redirect/complete":8,webhook:120};
export function makeRateLimit(db,{now=Date.now}={}){
 return async ({scope,uid})=>{
  const max=rules[scope];if(!Number.isSafeInteger(max))return false;
  if(scope!=="webhook"&&(typeof uid!=="string"||!/^[A-Za-z0-9_-]{1,128}$/.test(uid)))return false;
  const t=now();if(!Number.isSafeInteger(t)||t<=0)return false;
  const window=Math.floor(t/60000),key=scope==="webhook"?"webhook":scope.split("/").pop()+"_"+uid;
  const digest=await crypto.subtle.digest("SHA-256",new TextEncoder().encode(key));
  const ref=db.collection("payuLinkRateLimits").doc(Array.from(new Uint8Array(digest),b=>b.toString(16).padStart(2,"0")).join(""));
  return db.runTransaction(async tx=>{
   const s=await tx.get(ref),v=s.exists?s.data():null;
   if(v&&(!Number.isSafeInteger(v.window)||!Number.isSafeInteger(v.count)||v.count<0||v.window>window))return false;
   const count=v?.window===window?v.count:0;if(count>=max)return false;
   tx.set(ref,{window,count:count+1});return true;
  });
 };
}
