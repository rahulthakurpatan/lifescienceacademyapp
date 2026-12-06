// PayU Payment Links production API, OAuth2 only. Never expose credentials or trust browser callbacks.
export const PRICE_PAISE=100,TERM_MS=365*86400000;
export const TOKEN_URL="https://accounts.payu.in/oauth/token",API="https://oneapi.payu.in/payment-links";
export const validInvoice=v=>typeof v==="string"&&/^LSA[a-f0-9]{22}$/.test(v);
export const validTransaction=v=>typeof v==="string"&&/^[A-Za-z0-9_-]{1,128}$/.test(v);
export const price=v=>/^(1|1\.0|1\.00)$/.test(String(v));
export const description=id=>"Life Science Academy annual "+id;
export function validLink(value){
 try{const u=new URL(value);return u.protocol==="https:"&&!u.username&&!u.password&&!u.port&&!u.hash&&u.pathname!=="/"&&(u.hostname==="u.payu.in"||/^pp[0-9]+\.pmny\.in$/.test(u.hostname))?u.href:null}catch{return null}
}
export function planLink(invoice,origin){
 if(!validInvoice(invoice)||new URL(origin).origin!==origin||!origin.startsWith("https://"))throw Error("invalid_order");
 return {subAmount:1,description:description(invoice),source:"API",invoiceNumber:invoice,currency:"INR",tax:0,shippingCharge:0,discount:0,maxPaymentsAllowed:1,isAmountFilledByCustomer:false,isPartialPaymentAllowed:false,viaEmail:false,viaSms:false,viaWhatsapp:false,successURL:origin+"/payu/return",failureURL:origin+"/payu/return"};
}
function linkRecord(invoice,j){
 const r=j?.result;
 if(j?.status!==0||r?.invoiceNumber!==invoice||!price(r.subAmount)||!price(r.totalAmount)||r.description!==description(invoice)||r.isPartialPaymentAllowed!==false||r.isAmountFilledByCustomer===true||(r.currency!==undefined&&r.currency!=="INR"))throw Error("provider_schema");
 const url=validLink(r.paymentLink);if(!url)throw Error("provider_link_host");
 return {url,active:r.active===true,collected:r.totalAmountCollected,requested:r.summary?.amountRequested};
}
export function makeProvider({clientId,clientSecret,merchantId,transport=globalThis.fetch}){
 if(![clientId,clientSecret,merchantId].every(v=>typeof v==="string"&&v.length>0&&v===v.trim()&&!/[\r\n]/.test(v))||!/^\d+$/.test(merchantId))throw Error("provider_configuration");
 let token,deadline=0;
 async function json(r,operation){
  if(!r.ok){
   const type=(r.headers.get("content-type")||"").toLowerCase();
   const details={operation,status:r.status,format:type.includes("json")?"json":type.includes("html")?"html":"other",challenge:r.headers.get("cf-mitigated")==="challenge",reason:"unknown",reference:null};
   const requestId=r.headers.get("x-request-id");if(requestId&&/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(requestId))details.reference=requestId;
   // Read only a bounded prefix and return fixed classifications, never provider text, headers, or credentials.
   try{
    const reader=r.body?.getReader();let size=0,raw="";const decoder=new TextDecoder();
    if(reader){try{while(size<8192){const c=await reader.read();if(c.done)break;const v=c.value.subarray(0,8192-size);size+=v.byteLength;raw+=decoder.decode(v,{stream:true})}raw+=decoder.decode()}finally{await reader.cancel().catch(()=>{})}}
    if(details.format==="json"){try{const j=JSON.parse(raw);if(["invalid_client","invalid_scope","access_denied","unauthorized_client","invalid_request","unsupported_grant_type"].includes(j?.error))details.reason=j.error}catch{}}
    else if(/cloudflare|cf-error-details|cf-challenge/i.test(raw))details.reason="edge_security_page";
    else if(/akamai|reference\s*#[0-9a-f.]+|errors\.edgesuite\.net/i.test(raw))details.reason="edge_security_page";
    else if(/access denied|request blocked|request rejected|forbidden/i.test(raw))details.reason="access_denied_page";
    if(details.format==="html"&&!details.reference){const m=raw.match(/Reference\s*#\s*([0-9a-f]{1,16}(?:\.[0-9a-f]{1,16}){2,4})\b/i);if(m)details.reference=m[1]}
   }catch{}
   console.warn("lsa_payu_rejection",JSON.stringify(details));
   const e=Error("provider_http_"+r.status);e.providerDetails=details;throw e;
  }
  const raw=await r.text();if(raw.length>262144)throw Error("provider_response_size");
  let j;try{j=JSON.parse(raw)}catch{throw Error("provider_non_json")}
  return j;
 }
 async function authorize(){
  if(token&&Date.now()<deadline)return token;
  const r=await transport(TOKEN_URL,{method:"POST",redirect:"error",headers:{"Content-Type":"application/x-www-form-urlencoded",Accept:"application/json"},body:new URLSearchParams({client_id:clientId,client_secret:clientSecret,grant_type:"client_credentials",scope:"create_payment_links update_payment_links read_payment_links"}).toString(),signal:AbortSignal.timeout(15000)});
  const j=await json(r,"oauth");if(typeof j.access_token!=="string"||!j.access_token||/\s/.test(j.access_token)||String(j.token_type).toLowerCase()!=="bearer"||!Number.isFinite(Number(j.expires_in))||Number(j.expires_in)<=60)throw Error("provider_oauth");
  token=j.access_token;deadline=Date.now()+(Number(j.expires_in)-60)*1000;return token;
 }
 async function request(path,method="GET",payload){
  const r=await transport(API+path,{method,redirect:"error",headers:{Authorization:"Bearer "+await authorize(),merchantId,Accept:"application/json",...(payload===undefined?{}:{"Content-Type":"application/json"})},body:payload===undefined?undefined:JSON.stringify(payload),signal:AbortSignal.timeout(15000)});
  return json(r,method==="POST"?"create":"read");
 }
 return {
  authorize:async()=>{await authorize();return true},
  async readCheck(){const d=n=>new Date(n+19800000).toISOString().slice(0,10);const q=new URLSearchParams({dateFrom:d(Date.now()-7*86400000),dateTo:d(Date.now()),pageSize:"1",pageOffset:"0"});const j=await request("?"+q);if(j?.status!==0)throw Error("provider_read_rejected");if(!Array.isArray(j.result?.paymentLinksList)||!Number.isSafeInteger(j.result?.rows))throw Error("provider_read_schema");return true},
  async create(invoice,origin){const r=linkRecord(invoice,await request("","POST",planLink(invoice,origin)));if(!r.active)throw Error("provider_inactive");return r.url},
  async lookup(invoice){if(!validInvoice(invoice))throw Error("invalid_order");return linkRecord(invoice,await request("/"+invoice))},
  async verifiedPayment(order){
   if(!validInvoice(order?.invoice)||order.amountPaise!==PRICE_PAISE||!Number.isSafeInteger(order.createdAt))throw Error("invalid_order");
   const r=await this.lookup(order.invoice);
   // Require the invoice's gross collected amount and an independently fetched successful transaction.
   // If actual provider fields differ, fail closed; do not infer gross amount from net settlement.
   if(!price(r.collected)||!price(r.requested))return null;
   const d=n=>new Date(n+19800000).toISOString().slice(0,10);
   const q=new URLSearchParams({dateFrom:d(order.createdAt-86400000),dateTo:d(Date.now()+86400000),pageSize:"10"});
   const j=await request("/"+order.invoice+"/txns?"+q);
   if(j?.status!==0||!Array.isArray(j.result?.data)||!Number.isSafeInteger(j.result.pages)||j.result.pages>1||j.result.rows!==j.result.data.length)throw Error("provider_transactions_schema");
   const successes=j.result.data.filter(x=>x.status==="success");
   if(successes.length!==1)return null;
   const p=successes[0];if(!validTransaction(p.transactionId)||!price(p.settledAmount))throw Error("provider_amount_review");
   return p.transactionId;
  }
 };
}
