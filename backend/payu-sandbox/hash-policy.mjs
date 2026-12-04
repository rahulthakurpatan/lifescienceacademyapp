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
  const command=(name,value)=>[key,name,value,""].join("|");
  const allowed={Payment:[payment],payment:[payment],payment_hash:[payment],payment_source:[payment],
    vas_for_mobile_sdk:[command("vas_for_mobile_sdk","default"),command("vas_for_mobile_sdk",order.amount),command("vas_for_mobile_sdk","299")],
    payment_related_details_for_mobile_sdk:[command("payment_related_details_for_mobile_sdk",order.userCredential),command("payment_related_details_for_mobile_sdk","default")],
    get_merchant_ibibo_codes:[command("get_merchant_ibibo_codes","default")],
    eligibleBinsForEMI:[command("eligibleBinsForEMI","default")],
    getEmiAmountAccordingToInterest:[command("getEmiAmountAccordingToInterest",order.amount),command("getEmiAmountAccordingToInterest","299")],
    get_payment_instrument:[command("get_payment_instrument",order.userCredential)],
    get_user_cards:[command("get_user_cards",order.userCredential)]};
  const aliases={vas_for_mobile_sdk_hash:"vas_for_mobile_sdk",payment_related_details_for_mobile_sdk_hash:"payment_related_details_for_mobile_sdk",get_merchant_ibibo_codes_hash:"get_merchant_ibibo_codes",get_user_cards_hash:"get_user_cards",emi_hash:"getEmiAmountAccordingToInterest",get_checkout_details_hash:"get_checkout_details"};
  const name=Object.hasOwn(aliases,request.name)?aliases[request.name]:request.name;
  // Observed CheckoutPro sandbox JSON/date requests. No general-purpose signing.
  if(name==="get_all_offer_details"||name==="quickPayEvent"){
    const fields=request.data.split("|");
    if(fields.length!==3||fields[2]!==""||fields[0].length>1024)throw Error("hash_not_authorized");
    const timestamp=Date.parse(fields[1]);
    if(!Number.isFinite(timestamp)||new Date(timestamp).toUTCString()!==fields[1]||Math.abs(timestamp-now)>5*60*1000)throw Error("hash_not_authorized");
    let value;try{value=JSON.parse(fields[0]);}catch{throw Error("hash_not_authorized");}
    // Exact compact JSON rejects duplicate keys, hidden whitespace and alternative encodings.
    if(!value||typeof value!=="object"||Array.isArray(value)||JSON.stringify(value)!==fields[0]||![299,"299","299.0","299.00"].includes(value.amount))throw Error("hash_not_authorized");
    if(name==="get_all_offer_details"){
      if(Object.keys(value).length!==1||!Object.hasOwn(value,"amount"))throw Error("hash_not_authorized");
    }else{
      const keys=["amount","phone","requestId","requestType","deviceId","userCredential","userToken"];
      const identifier=(v,n)=>typeof v==="string"&&v.length<=n&&/^[-A-Za-z0-9_.:]+$/.test(v);
      if(!Object.keys(value).every(k=>keys.includes(k))||
         value.userCredential!==order.userCredential||
         !["",order.phone].includes(value.phone)||
         (Object.hasOwn(value,"userToken")&&!["",order.uid].includes(value.userToken))||
         !identifier(value.requestId,100)||!identifier(value.requestType,64)||!identifier(value.deviceId,128))throw Error("hash_not_authorized");
    }
    return request.data;
  }
  if(name==="get_sdk_configuration"){
    const f=request.data.split("|");
    if(f.length!==4||f[0]!==key||f[1]!==name||f[3]!==""||!/^[-A-Za-z0-9_.:]{1,128}$/.test(f[2]))throw Error("hash_not_authorized");
    return request.data;
  }
  if(name==="get_checkout_details"){
    const fields=request.data.split("|");
    if(fields.length!==4||fields[0]!==key||fields[1]!==name||fields[3]!=="")throw Error("hash_not_authorized");
    let value;try{value=JSON.parse(fields[2]);}catch{throw Error("hash_not_authorized");}
    const only=(v,keys)=>v!==null&&typeof v==="object"&&!Array.isArray(v)&&Object.keys(v).every(k=>keys.includes(k));
    const useCases=["getExtendedPaymentDetails","getTaxSpecification","checkDownStatus","getAdditionalCharges","getOfferDetails","getPgIdForEachOption","checkCustomerEligibility","getMerchantDetails","getPaymentDetailsWithExtraFields","getSdkDetails"];
    if(!only(value,["requestId","transactionDetails","customerDetails","useCase","isSITxn"])||typeof value.requestId!=="string"||!/^[-A-Za-z0-9_]{1,100}$/.test(value.requestId)||
       !only(value.transactionDetails,["amount","txnid","txnId","source"])||![299,"299","299.0","299.00"].includes(value.transactionDetails.amount)||
       (Object.hasOwn(value.transactionDetails,"txnid")&&value.transactionDetails.txnid!==order.transactionId)||
       (Object.hasOwn(value.transactionDetails,"txnId")&&value.transactionDetails.txnId!==order.transactionId)||
       (Object.hasOwn(value.transactionDetails,"source")&&(typeof value.transactionDetails.source!=="string"||!/^[-A-Za-z0-9_.]{1,64}$/.test(value.transactionDetails.source)))||
       (Object.hasOwn(value,"isSITxn")&&![false,"false",0,"0"].includes(value.isSITxn))||
       !only(value.useCase,useCases)||!Object.keys(value.useCase).length||!Object.values(value.useCase).every(v=>typeof v==="boolean")||
       (Object.hasOwn(value,"customerDetails")&&(!only(value.customerDetails,["mobile"])||value.customerDetails.mobile!==order.phone)))throw Error("hash_not_authorized");
    return request.data;
  }
  if(!Object.hasOwn(allowed,name)||!allowed[name].includes(request.data))throw Error("hash_not_authorized");
  return request.data;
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
