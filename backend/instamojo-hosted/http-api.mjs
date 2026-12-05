// Fetch-compatible route adapter. Not a deployed Worker. Only trusted runtime injects service.
const headers={"Content-Type":"application/json; charset=utf-8","Cache-Control":"no-store","X-Content-Type-Options":"nosniff","Referrer-Policy":"no-referrer"};
const json=(status,body)=>new Response(JSON.stringify(body),{status,headers});
const verbs=new Map([["/health","GET"],["/instamojo/return","GET"],["/instamojo/orders","POST"],["/instamojo/verify","POST"],["/instamojo/restore","GET"],["/instamojo/webhook","POST"]]);
async function body(request,max){
 const reader=request.body?.getReader();if(!reader)return "";
 const chunks=[];let size=0;
 try{for(;;){const {done,value}=await reader.read();if(done)break;size+=value.byteLength;if(size>max){await reader.cancel();throw Error("body_too_large")}chunks.push(value)}}finally{reader.releaseLock()}
 const bytes=new Uint8Array(size);let offset=0;for(const c of chunks){bytes.set(c,offset);offset+=c.byteLength}
 return new TextDecoder("utf-8",{fatal:true}).decode(bytes);
}
export function makeHttpApi({service,authenticate,limit,readiness=()=>({checkoutEnabled:false,writesEnabled:false})}={}){
 if(typeof authenticate!=="function"||typeof limit!=="function"||!service)throw Error("runtime_unavailable");
 return async function handle(request){
  try{
   const u=new URL(request.url),path=u.pathname,method=verbs.get(path);
   if(!method)return json(404,{error:"not_found"});
   if(request.method!==method)return new Response(JSON.stringify({error:"method_not_allowed"}),{status:405,headers:{...headers,Allow:method}});
   if(path==="/health"){
    const r=await readiness();return json(200,{service:"lsa-instamojo",mode:"live",checkoutEnabled:r?.checkoutEnabled===true&&r?.writesEnabled===true,writesEnabled:r?.writesEnabled===true});
   }
   if(path==="/instamojo/return"){
    return new Response("Return to Life Science Academy and select Restore / Verify purchase. Do not pay again if debited.",{status:200,headers:{...headers,"Content-Type":"text/plain; charset=utf-8","Content-Security-Policy":"default-src 'none'; frame-ancestors 'none'"}});
   }
   // Webhook is not Firebase-authenticated; the payment service must authenticate its MAC.
   if(path==="/instamojo/webhook"){
    if(!/^application\/x-www-form-urlencoded(?:;|$)/i.test(request.headers.get("Content-Type")||""))return json(415,{error:"invalid_content_type"});
    const form=await body(request,16384);
    if(!await limit({scope:"webhook",request}))return json(429,{error:"rate_limited"});
    await service.webhook(form);return json(200,{received:true});
   }
   const authorization=request.headers.get("Authorization"),identity=await authenticate(authorization);
   if(typeof identity?.uid!=="string"||!identity.uid)throw Error("unauthorized");
   if(!await limit({scope:path,uid:identity.uid,request}))return json(429,{error:"rate_limited"});
   if(method==="POST"){
    if(!/^application\/json(?:;|$)/i.test(request.headers.get("Content-Type")||""))return json(415,{error:"invalid_content_type"});
    let b;try{b=JSON.parse(await body(request,1024))}catch{throw Error("invalid_body")}
    if(!b||Array.isArray(b)||typeof b!=="object"||Object.keys(b).length!==0)throw Error("invalid_body");
   }
   const r=await readiness();
   if(path==="/instamojo/orders"&&(r?.checkoutEnabled!==true||r?.writesEnabled!==true))return json(503,{error:"integration_disabled"});
   const result=path==="/instamojo/orders"?await service.create(authorization):path==="/instamojo/verify"?await service.verify(authorization):await service.restore(authorization);
   return json(200,result);
  }catch(e){
   const code=e?.message;
   const known=new Set(["unauthorized","invalid_body","invalid_webhook","body_too_large","order_review","ownership_conflict","membership_review","settlement_review","already_active","provider_unavailable","invalid_request","invalid_url","store_unavailable","transaction_aborted","payment_not_verified","integration_disabled","unsupported_field","invalid_provider_response"]);
   console.warn("lsa_checkout_error",JSON.stringify({path:new URL(request.url).pathname.split("/").slice(0,3).join("/"),reason:known.has(code)?code:"unclassified"}));
   if(code==="unauthorized")return json(401,{error:"unauthorized"});
   if(["invalid_body","invalid_webhook","body_too_large"].includes(code))return json(400,{error:"invalid_request"});
   if(["order_review","ownership_conflict","membership_review","settlement_review","already_active"].includes(code))return json(409,{error:"review_required"});
   // Never disclose secrets, raw provider payloads, stack traces or database details.
   return json(503,{error:"service_unavailable"});
  }
 };
}
