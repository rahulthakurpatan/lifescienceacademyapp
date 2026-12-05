// Deployable production candidate. No secret values in source.
import disabled from "./worker.mjs";
import {makeGoogleAccessToken} from "./google-oauth.mjs";
import {makeFirebaseAuth} from "./firebase-auth-rest.mjs";
import {makeRestFirestore} from "./firestore-rest.mjs";
import {makeRateLimit} from "./rate-limit.mjs";
import {makeRuntime} from "./runtime-factory.mjs";
import {DATABASE} from "./firestore-preview.mjs";
import {PROJECT} from "./student-auth.mjs";
import {preflight,transactionCheck,draftInventory,recoverDrafts} from "./owner-preflight.mjs";
const required=["GOOGLE_SERVICE_ACCOUNT_JSON","INSTAMOJO_API_KEY","INSTAMOJO_AUTH_TOKEN","INSTAMOJO_SALT","BACKEND_ORIGIN"];
const configured=env=>required.every(k=>typeof env?.[k]==="string"&&env[k].trim()!=="");
const safeJson=(status,data)=>new Response(JSON.stringify(data),{status,headers:{"Content-Type":"application/json; charset=utf-8","Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}});
export function makeEdgeWorker({transport=(url,init)=>fetch(url,init),compose=makeRuntime}={}){
 return {async fetch(request,env={}){
  const url=new URL(request.url);
  if(url.pathname==="/owner/preflight"){
   if(url.origin!==env.BACKEND_ORIGIN)return safeJson(404,{error:"not_found"});
   return preflight(request,env,transport);
  }
  if(url.pathname==="/owner/transaction-check"){
   if(url.origin!==env.BACKEND_ORIGIN)return safeJson(404,{error:"not_found"});
   return transactionCheck(request,env,transport);
  }
  if(url.pathname==="/owner/draft-inventory"){
   if(url.origin!==env.BACKEND_ORIGIN)return safeJson(404,{error:"not_found"});
   return draftInventory(request,env,transport);
  }
  if(url.pathname==="/owner/recover-drafts"){
   if(url.origin!==env.BACKEND_ORIGIN)return safeJson(404,{error:"not_found"});
   return recoverDrafts(request,env,transport);
  }
  const ready=configured(env);
  // An independent gate must remain off until integration has been verified.
  const writes=ready&&env.PRODUCTION_REVIEWED==="true"&&env.WRITES_ENABLED==="true";
  const sales=writes&&env.CHECKOUT_ENABLED==="true";
  if(url.pathname==="/health"){
   if(request.method!=="GET")return safeJson(405,{error:"method_not_allowed"});
   return safeJson(200,{service:"lsa-instamojo",mode:"live",configurationPresent:ready,checkoutEnabled:sales,writesEnabled:writes});
  }
  if(!writes)return disabled.fetch(request);
  try{
   const origin=new URL(env.BACKEND_ORIGIN);
   if(origin.protocol!=="https:"||origin.origin!==env.BACKEND_ORIGIN||url.origin!==origin.origin) return safeJson(404,{error:"not_found"});
   const sa=JSON.parse(env.GOOGLE_SERVICE_ACCOUNT_JSON);
   if(sa.type!=="service_account"||sa.project_id!==PROJECT||typeof sa.client_email!=="string"||!sa.client_email.endsWith("@"+PROJECT+".iam.gserviceaccount.com"))throw Error("runtime_unavailable");
   const accessToken=makeGoogleAccessToken({clientEmail:sa.client_email,privateKey:sa.private_key,keyId:sa.private_key_id,transport});
   const adminAuth=makeFirebaseAuth({accessToken,transport});
   const db=makeRestFirestore({accessToken,transport});
   const handler=compose({adminAuth,db,databaseResource:DATABASE,providerSecrets:{apiKey:env.INSTAMOJO_API_KEY,authToken:env.INSTAMOJO_AUTH_TOKEN,salt:env.INSTAMOJO_SALT},origin:origin.origin,rateLimit:makeRateLimit(db),readiness:()=>({checkoutEnabled:sales,writesEnabled:writes}),transport});
   return await handler(request);
  }catch{return safeJson(503,{error:"service_unavailable"});}
 }};
}
export default makeEdgeWorker();
