// Isolated sandbox-only request/verification primitives. No network, storage or entitlement mutations.
export const PRICE_PAISE = 29900;
export const SANDBOX_BASE = "https://test.instamojo.com/api/1.1/";
const encoder = new TextEncoder();
const validRequest = id => typeof id === "string" && /^[a-f0-9]{32}$/i.test(id);
const validPayment = id => typeof id === "string" && /^MOJO[a-z0-9]{8,64}$/i.test(id);
const validOrder = id => typeof id === "string" && /^[a-f0-9-]{36}$/i.test(id);
export function priceMatches(value) {
  return /^(299|299\.0|299\.00)$/.test(String(value));
}
export function requestFields(orderId, callbackOrigin) {
  if (!validOrder(orderId)) throw Error("invalid_order");
  const origin = new URL(callbackOrigin);
  if (origin.protocol !== "https:" || origin.username || origin.password || origin.pathname !== "/" || origin.search || origin.hash) throw Error("invalid_callback_origin");
  return new URLSearchParams({
    amount:"299.00", purpose:"LSA annual "+orderId,
    allow_repeated_payments:"False", send_email:"False", send_sms:"False",
    redirect_url:origin.origin+"/instamojo/return",
    webhook:origin.origin+"/instamojo/webhook"
  });
}
export function paymentDetailsPath(requestId,paymentId) {
  if (!validRequest(requestId) || !validPayment(paymentId)) throw Error("invalid_provider_id");
  return SANDBOX_BASE+"payment-requests/"+requestId+"/"+paymentId+"/";
}
export function validateCreatedRequest(payload,orderId) {
  const r=payload?.payment_request;
  if (payload?.success!==true || !validOrder(orderId) || !validRequest(r?.id) || !priceMatches(r?.amount) || r.purpose!=="LSA annual "+orderId) throw Error("invalid_request_response");
  const url=new URL(r.longurl);
  if(url.protocol!=="https:" || url.hostname!=="test.instamojo.com" || url.port || url.username || url.password) throw Error("unexpected_checkout_origin");
  return {requestId:r.id,checkoutUrl:url.href};
}
export async function verifyWebhook(form,salt) {
  if(typeof form!=="string" || form.length>16384 || typeof salt!=="string" || !salt) return null;
  const fields=new Map(),seen=new Set();
  for(const [key,value] of new URLSearchParams(form)) {
    const lower=key.toLowerCase();
    if(!/^[a-z_]+$/.test(key) || seen.has(lower) || value.includes("|")) return null;
    seen.add(lower); fields.set(key,value);
  }
  const mac=fields.get("mac");fields.delete("mac");
  if(!mac || !/^[0-9a-f]{40}$/i.test(mac)) return null;
  const message=[...fields].sort(([a],[b])=>a<b?-1:a>b?1:0).map(([,v])=>v).join("|");
  const key=await crypto.subtle.importKey("raw",encoder.encode(salt),{name:"HMAC",hash:"SHA-1"},false,["verify"]);
  const bytes=Uint8Array.from(mac.match(/../g),v=>parseInt(v,16));
  if(!await crypto.subtle.verify("HMAC",key,bytes,encoder.encode(message))) return null;
  const result=Object.fromEntries(fields);
  if(result.status!=="Credit" || result.currency!=="INR" || !priceMatches(result.amount) || !validRequest(result.payment_request_id) || !validPayment(result.payment_id)) return null;
  return {requestId:result.payment_request_id,paymentId:result.payment_id,purpose:result.purpose};
}
// Candidate only. An authenticated server must independently retrieve both the request and its payment,
// validate response schema against real sandbox responses, and bind them to its persisted order.
// This function does not grant access or authorize a payment.
export function verifyCandidate({order,request,payment,signal}) {
  if(order?.mode!=="test" || !validOrder(order?.orderId) || typeof order.uid!=="string" || !order.uid ||
     order.amountPaise!==PRICE_PAISE || !validRequest(order.requestId) ||
     !validPayment(signal?.paymentId) || signal.requestId!==order.requestId ||
     signal.purpose!=="LSA annual "+order.orderId ||
     request?.id!==order.requestId || request.purpose!==signal.purpose || !priceMatches(request.amount) ||
     payment?.payment_id!==signal.paymentId || payment.status!=="Credit" ||
     payment.currency!=="INR" || !priceMatches(payment.amount)) return null;
  return {status:"SANDBOX_VERIFICATION_CANDIDATE",mode:"test",uid:order.uid,orderId:order.orderId,requestId:order.requestId,paymentId:signal.paymentId,paymentsEnabled:false};
}
