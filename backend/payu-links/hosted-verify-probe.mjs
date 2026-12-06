// Owner diagnostic only. Fixed production endpoint, read-only command, random nonexistent transaction.
import {createHash,randomBytes} from "node:crypto";
export const VERIFY_URL="https://info.payu.in/merchant/postservice.php?form=2";
export async function hostedVerifyProbe(env,transport=globalThis.fetch){
 const key=env.PAYU_HOSTED_KEY,salt=env.PAYU_HOSTED_SALT;
 const valid=v=>typeof v==="string"&&v.length>0&&v.length<=512&&v===v.trim()&&!/[|\r\n\x00]/.test(v);
 if(!valid(key)||!valid(salt))return {classification:"live_credentials_missing_or_invalid",httpStatus:null,format:null,notFound:false};
 const id="LSAV"+randomBytes(10).toString("hex"),command="verify_payment";
 const hash=createHash("sha512").update([key,command,id,salt].join("|"),"utf8").digest("hex");
 try{
  const r=await transport(VERIFY_URL,{method:"POST",headers:{"Content-Type":"application/x-www-form-urlencoded",Accept:"application/json"},body:new URLSearchParams({key,command,var1:id,hash}).toString(),redirect:"manual",signal:AbortSignal.timeout(15000)});
  const ct=(r.headers.get("content-type")||"").toLowerCase(),format=ct.includes("json")?"json":ct.includes("html")?"html":"other";
  const httpStatus=r.status,base={httpStatus,format,notFound:false};
  if(!r.ok){await r.body?.cancel();return {...base,classification:httpStatus===403&&format==="html"?"access_denied_html":httpStatus>=300&&httpStatus<400?"redirect":"http_error"}}
  // Limit parsing; never return provider body, credentials, payment IDs or customer data.
  const reader=r.body?.getReader();if(!reader)return {...base,classification:"empty_response"};
  const decoder=new TextDecoder();let raw="",size=0;
  try{for(;;){const c=await reader.read();if(c.done)break;size+=c.value.byteLength;if(size>65536)return {...base,classification:"response_too_large"};raw+=decoder.decode(c.value,{stream:true})}raw+=decoder.decode()}finally{await reader.cancel().catch(()=>{})}
  let j;try{j=JSON.parse(raw)}catch{return {...base,classification:"non_json_response"}}
  const txn=j?.transaction_details?.[id];
  const notFound=(j?.status===0||j?.status==="0")&&txn?.status==="Not Found"&&txn?.mihpayid==="Not Found";
  return {...base,format:"json",notFound,classification:notFound?"documented_transaction_not_found":"json_response_unconfirmed"};
 }catch(e){return {httpStatus:null,format:null,notFound:false,classification:e?.name==="TimeoutError"?"timeout":"network_error"}}
}
