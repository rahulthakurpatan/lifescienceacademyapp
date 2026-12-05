// Server-side Instamojo V1.1 transport. Never call from Android or expose credentials.
import {planRequest,acceptRequest,planRead,reconcileCandidate} from "./live-contract.mjs";
const BASE="https://www.instamojo.com/api/1.1/";
export function makeProvider({apiKey,authToken,transport=(url,init)=>globalThis.fetch(url,init)}){
 if(![apiKey,authToken].every(v=>typeof v==="string"&&v.length>0&&v===v.trim()&&!/[\r\n]/.test(v)))throw Error("provider_unavailable");
 async function send(url,method="GET",body){
  if(!url.startsWith(BASE))throw Error("invalid_provider_url");
  const r=await transport(url,{method,body,redirect:"error",headers:{"X-Api-Key":apiKey,"X-Auth-Token":authToken,Accept:"application/json"},signal:AbortSignal.timeout(15000)});
  if(!r.ok){
   // Allowlisted status and field names only: never log provider payloads or PII.
   const status=r.status;let fields=[];
   try{const raw=await r.text();if(raw.length<=16384){const j=JSON.parse(raw);const m=j.message??j.errors??j;const allowed=["amount","purpose","buyer_name","email","phone","redirect_url","webhook","allow_repeated_payments","send_email","send_sms","expires_at","non_field_errors"];if(m&&typeof m==="object")fields=allowed.filter(k=>Object.hasOwn(m,k));}}catch{}
   console.warn("lsa_provider_rejection",JSON.stringify({method,status,fields}));throw Error("provider_unavailable")
  }
  const raw=await r.text();if(raw.length>262144)throw Error("provider_response_too_large");
  return JSON.parse(raw);
 }
 return {
  async create(order,origin){const p=planRequest(order,origin);return acceptRequest(order,await send(p.url,p.method,p.fields));},
  async candidate(order,paymentId){
   const p=planRead(order,paymentId,order.uid);
   const [r,v]=await Promise.all([send(p.requestUrl),send(p.paymentUrl)]);
   return reconcileCandidate(order,order.uid,paymentId,r,v);
  },
  async creditedPayments(order){
   // Provider response is the only source of payment IDs for restore.
   if(order?.state!=="REQUEST_RECORDED"||!/^[a-f0-9]{32}$/i.test(order.requestId))throw Error("invalid_order");
   const r=await send(BASE+"payment-requests/"+order.requestId+"/");
   if(r?.success!==true||r.payment_request?.id!==order.requestId||!Array.isArray(r.payment_request.payments))throw Error("invalid_provider_response");
   const ids=r.payment_request.payments.filter(x=>x?.status==="Credit").map(x=>x.payment_id);
   if(ids.length>1||ids.some(id=>!/^MOJO[a-z0-9]{12,32}$/i.test(id)))throw Error("ambiguous_payment");
   return ids;
  }
 };
}
