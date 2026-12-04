// Server-only sandbox primitives. No endpoint, client access, or entitlement grant.
// UID must come from verified Firebase ID token; order must be loaded from server-owned storage.
// Never accept a client-provided order object or arbitrary V2 string. V2 primitive is intentionally not exposed by issueOrderHash.
export function createOrder({uid,merchantKey,firstName,email,phone,transactionId,now=Date.now()}){
  if(!/^[A-Za-z0-9_-]{1,128}$/.test(uid)||!/^[A-Za-z0-9_-]{1,64}$/.test(merchantKey)||!/^LSA[A-Za-z0-9]{1,22}$/.test(transactionId))throw Error("invalid_order_identity");
  const safe=(v,n)=>typeof v==="string"&&v.length>0&&v.length<=n&&!/[|\u0000-\u001f\u007f]/.test(v);
  if(!safe(firstName,60)||!safe(email,200)||!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)||!/^\d{10}$/.test(phone))throw Error("invalid_billing_details");
  return {uid,merchantKey,transactionId,firstName,email,phone,amount:"299.00",productInfo:"LSA Annual Premium",userCredential:merchantKey+":"+uid,userToken:uid,mode:"test",state:"CREATED",expiresAt:now+15*60*1000};
}

export function allowedHashInput(order,uid,request,now=Date.now()){
  if(!order||order.mode!=="test"||order.state!=="CREATED"||order.uid!==uid||order.expiresAt<=now||order.amount!=="299.00"||order.productInfo!=="LSA Annual Premium"||request.transactionId!==order.transactionId)throw Error("order_not_authorized");
  if(request.postSalt||!([undefined,null,"","V1"].includes(request.type)))throw Error("unsupported_hash_type");
  const key=order.merchantKey;
  const payment=[key,order.transactionId,order.amount,order.productInfo,order.firstName,order.email,"","","","",""].join("|")+"||||||";
  const allowed={Payment:payment,payment:payment,payment_hash:payment,vas_for_mobile_sdk:[key,"vas_for_mobile_sdk","default",""].join("|"),payment_related_details_for_mobile_sdk:[key,"payment_related_details_for_mobile_sdk",order.userCredential,""].join("|")};
  if(!Object.prototype.hasOwnProperty.call(allowed,request.name)||request.data!==allowed[request.name])throw Error("hash_not_authorized");
  return allowed[request.name];
}

export async function sha512(data,salt){
  if(typeof salt!=="string"||!salt||salt!==salt.trim())throw Error("invalid_salt");
  const bytes=await crypto.subtle.digest("SHA-512",new TextEncoder().encode(data+salt));
  return Array.from(new Uint8Array(bytes),x=>x.toString(16).padStart(2,"0")).join("");
}

export async function hmacSha256Base64(data,salt){
  if(typeof salt!=="string"||!salt||salt!==salt.trim())throw Error("invalid_salt");
  const enc=new TextEncoder();
  const key=await crypto.subtle.importKey("raw",enc.encode(salt),{name:"HMAC",hash:"SHA-256"},false,["sign"]);
  return btoa(String.fromCharCode(...new Uint8Array(await crypto.subtle.sign("HMAC",key,enc.encode(data)))));
}

export async function issueOrderHash({order,uid,request,salt,now=Date.now()}){
  return sha512(allowedHashInput(order,uid,request,now),salt);
}
