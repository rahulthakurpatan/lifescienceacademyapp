import {makeGoogleAccessToken} from "./google-oauth.mjs";
import {makeFirebaseAuth} from "./firebase-auth-rest.mjs";
import {makeStudentAuth,PROJECT} from "./student-auth.mjs";
import {makeRestFirestore} from "./firestore-rest.mjs";
import {makeRateLimit} from "./rate-limit.mjs";
import {makeProvider,PRICE_PAISE,validLink} from "./provider.mjs";
import {makeStore} from "./store.mjs";
import {preflight,transactionCheck,hostedVerifyCheck} from "./owner-preflight.mjs";
import {permanentWebhook} from "./permanent-webhook.mjs";
import {paymentButtonReturn} from "./payment-button-return.mjs";
import {makeRedirectStore,DEFAULT_REDIRECT_PRICE_PAISE,redirectPricePaise,productionButton,lease} from "./redirect-store.mjs";
const headers={"Content-Type":"application/json; charset=utf-8","Cache-Control":"no-store","X-Content-Type-Options":"nosniff","Referrer-Policy":"no-referrer"};
const json=(status,value)=>new Response(JSON.stringify(value),{status,headers});
export default {async fetch(request,env){
 const u=new URL(request.url),p=u.pathname,redirectPrice=redirectPricePaise(env),button=productionButton(env,redirectPrice);
 const configured=["GOOGLE_SERVICE_ACCOUNT_JSON","PAYU_CLIENT_ID","PAYU_CLIENT_SECRET","PAYU_MERCHANT_ID","BACKEND_ORIGIN"].every(k=>typeof env[k]==="string"&&env[k].trim());
 const writes=!!configured&&env.PRODUCTION_REVIEWED==="true"&&env.WRITES_ENABLED==="true",sales=writes&&env.CHECKOUT_ENABLED==="true";
 if(u.origin!==env.BACKEND_ORIGIN)return json(404,{error:"not_found"});
 if(p==="/payu/permanent/webhook")return permanentWebhook(request,env);
 if(p==="/owner/preflight")return preflight(request,env);
 if(p==="/owner/hosted-verify-check")return hostedVerifyCheck(request,env);
 if(p==="/owner/transaction-check")return transactionCheck(request,env);
 if(env.PAYU_REDIRECT_MODE==="true"&&p==="/health"&&request.method==="GET")return json(200,{service:"lsa-payu-links",mode:"redirect",amountPaise:redirectPrice??0,checkoutEnabled:!!button&&env.REDIRECT_CHECKOUT_ENABLED==="true"&&env.REDIRECT_WRITES_ENABLED==="true",writesEnabled:env.REDIRECT_WRITES_ENABLED==="true",configurationPresent:!!env.GOOGLE_SERVICE_ACCOUNT_JSON,paymentEvidence:"unverified_redirect"});
 if(p==="/health"&&request.method==="GET")return json(200,{service:"lsa-payu-links",mode:"live",amountPaise:PRICE_PAISE,checkoutEnabled:sales,writesEnabled:writes,configurationPresent:!!configured});
 if(p==="/payu/return")return paymentButtonReturn(request,env);
 if(env.PAYU_REDIRECT_MODE==="true"&&["/payu/redirect/start","/payu/redirect/complete","/payu/restore"].includes(p)){
  const restore=p==="/payu/restore";
  if(request.method!==(restore?"GET":"POST"))return json(405,{error:"method_not_allowed"});
  if(!restore&&(!button||env.REDIRECT_WRITES_ENABLED!=="true"||env.REDIRECT_CHECKOUT_ENABLED!=="true"))return json(503,{error:"integration_disabled"});
  try{
   const sa=JSON.parse(env.GOOGLE_SERVICE_ACCOUNT_JSON);if(sa.type!=="service_account"||sa.project_id!==PROJECT||!sa.client_email?.endsWith("@"+PROJECT+".iam.gserviceaccount.com"))throw Error("configuration");
   const accessToken=makeGoogleAccessToken({clientEmail:sa.client_email,privateKey:sa.private_key,keyId:sa.private_key_id});
   const {uid}=await makeStudentAuth(makeFirebaseAuth({accessToken}))(request.headers.get("Authorization"));
   const db=makeRestFirestore({accessToken}),store=makeRedirectStore(db,{pricePaise:redirectPrice??DEFAULT_REDIRECT_PRICE_PAISE});
   if(!await makeRateLimit(db)({scope:p,uid}))return json(429,{error:"rate_limited"});
   if(restore){const m=await store.membership(uid),prior=await makeStore(db).membership(uid);const t=Date.now();return json(200,lease([m,prior].filter(x=>x?.status==="active"&&x.expiryMs>t).sort((a,b)=>b.expiryMs-a.expiryMs)[0],t))}
   if(!/^application\/json(?:;|$)/i.test(request.headers.get("Content-Type")||"")||Number(request.headers.get("Content-Length"))>128)return json(400,{error:"invalid_request"});
   const reader=request.body?.getReader();if(!reader)return json(400,{error:"invalid_request"});let raw="",size=0;const decoder=new TextDecoder();for(;;){const c=await reader.read();if(c.done)break;size+=c.value.byteLength;if(size>128){await reader.cancel();return json(400,{error:"invalid_request"})}raw+=decoder.decode(c.value,{stream:true})}raw+=decoder.decode();let data;try{data=JSON.parse(raw)}catch{return json(400,{error:"invalid_request"})}if(!data||typeof data!=="object"||Array.isArray(data))return json(400,{error:"invalid_request"});
   if(p==="/payu/redirect/start"){if(Object.keys(data).length)return json(400,{error:"invalid_request"});const s=await store.start(uid);return json(200,{status:"checkout_ready",amountPaise:redirectPrice,checkoutUrl:button,session:s.session})}
   if(Object.keys(data).length!==1||typeof data.session!=="string")return json(400,{error:"invalid_request"});
   const grant=await store.finish(uid,data.session);console.log("lsa_redirect_activation",JSON.stringify({stage:"complete",result:"active"}));return json(200,lease(grant));
  }catch(e){const msg=String(e?.message||"");const code=/^(order_review|membership_review|already_active|unauthorized|store_unavailable|transaction_aborted)$/.test(msg)?msg:"service_unavailable";console.warn("lsa_redirect_activation",JSON.stringify({stage:p==="/payu/redirect/complete"?"complete":p==="/payu/redirect/start"?"start":"restore",result:code}));return json(code==="unauthorized"?401:code==="already_active"||code.endsWith("_review")?409:503,{error:code})}
 }
 if(env.PAYU_REDIRECT_MODE==="true")return json(404,{error:"not_found"});
 if(!["/payu/orders","/payu/restore"].includes(p))return json(404,{error:"not_found"});
 if(request.method!==(p==="/payu/orders"?"POST":"GET"))return json(405,{error:"method_not_allowed"});
 if(!writes||(p==="/payu/orders"&&!sales))return json(503,{error:"integration_disabled"});
 try{
  const sa=JSON.parse(env.GOOGLE_SERVICE_ACCOUNT_JSON);if(sa.type!=="service_account"||sa.project_id!==PROJECT||!sa.client_email?.endsWith("@"+PROJECT+".iam.gserviceaccount.com"))throw Error("configuration");
  const accessToken=makeGoogleAccessToken({clientEmail:sa.client_email,privateKey:sa.private_key,keyId:sa.private_key_id});
  const auth=makeStudentAuth(makeFirebaseAuth({accessToken})),{uid}=await auth(request.headers.get("Authorization"));
  const db=makeRestFirestore({accessToken}),store=makeStore(db),limit=makeRateLimit(db);
  if(!await limit({scope:p,uid}))return json(429,{error:"rate_limited"});
  const provider=makeProvider({clientId:env.PAYU_CLIENT_ID,clientSecret:env.PAYU_CLIENT_SECRET,merchantId:env.PAYU_MERCHANT_ID});
  if(p==="/payu/orders"){
   if(!/^application\/json(?:;|$)/i.test(request.headers.get("Content-Type")||"")||Number(request.headers.get("Content-Length"))>128)return json(400,{error:"invalid_request"});
   const reader=request.body?.getReader();if(!reader)return json(400,{error:"invalid_request"});
   let raw="",size=0;const decoder=new TextDecoder();for(;;){const c=await reader.read();if(c.done)break;size+=c.value.byteLength;if(size>128){await reader.cancel();return json(400,{error:"invalid_request"})}raw+=decoder.decode(c.value,{stream:true})}raw+=decoder.decode();const b=JSON.parse(raw);if(!b||Array.isArray(b)||typeof b!=="object"||Object.keys(b).length)return json(400,{error:"invalid_request"});
   const {kind,order}=await store.reserve(uid);let current=order;
   if(current.state==="DRAFT"){
    // Never retry a POST for an ambiguous previously reserved invoice. Recover via authoritative GET.
    const url=kind==="new"?await provider.create(order.invoice,u.origin):(await provider.lookup(order.invoice)).url;
    current=await store.record(order,url);
   }
   const link=await provider.lookup(current.invoice);
   if(!link.active||Number(link.collected)!==0||link.url!==current.url||!validLink(current.url))return json(409,{error:"restore_or_review_required"});
   return json(200,{status:"checkout_ready",amountPaise:PRICE_PAISE,invoice:current.invoice,checkoutUrl:current.url});
  }
  let m=await store.membership(uid);const order=await store.current(uid);
  if(order&&order.state==="DRAFT"){
   // An accepted-but-interrupted POST may still have created a link.
   const link=await provider.lookup(order.invoice);await store.record(order,link.url);
  }
  const current=await store.current(uid);
  if(current?.state==="READY"){const tx=await provider.verifiedPayment(current);if(tx){await store.settle(current,tx);m=await store.membership(uid)}}
  const t=Date.now();
  return json(200,m?.status==="active"&&m.expiryMs>t?{status:"active",source:"payu-links",expiryMs:m.expiryMs,serverNow:t,leaseUntil:Math.min(m.expiryMs,t+30*86400000)}:{status:"inactive",serverNow:t});
 }catch(e){const message=String(e?.message||"");const code=/^(provider_[a-z_]+|provider_http_[0-9]{3}|order_review|membership_review|settlement_review|already_active|unauthorized|store_unavailable|transaction_aborted)$/.test(message)?message:"service_unavailable";console.warn("lsa_payu_error",JSON.stringify({path:p,code}));return json(code==="unauthorized"?401:code==="already_active"||code.endsWith("_review")?409:503,{error:code});}
}};
