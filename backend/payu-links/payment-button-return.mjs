// Browser return is never authoritative. No Firestore writes, no premium activation.
// POST diagnostic reuses the bounded parser and records only fixed boolean fields, separately from S2S.
import {permanentWebhook} from "./permanent-webhook.mjs";
const headers={"Content-Type":"text/html; charset=utf-8","Cache-Control":"no-store","X-Content-Type-Options":"nosniff","Referrer-Policy":"no-referrer","Content-Security-Policy":"default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'; form-action 'none'"};
export async function paymentButtonReturn(request,env,emit=console.log){
 if(!["GET","POST"].includes(request.method))return new Response("Method not allowed",{status:405,headers:{Allow:"GET, POST","Cache-Control":"no-store"}});
 const route=new URL(request.url).searchParams.get("status"),hint=["success","failed","cancelled"].includes(route)?route:"unknown";
 let signedResponse=false;
 if(request.method==="POST"&&env.PAYU_REDIRECT_MODE!=="true"){
  try{
   const r=await permanentWebhook(request,env,(_tag,details)=>emit("lsa_payment_button_return_payload",details));
   signedResponse=r.status===200;
  }catch{}
 }
 emit("lsa_payment_button_return",JSON.stringify({method:request.method,hint,signedResponse,activationEnabled:false}));
 const heading=hint==="failed"?"Payment not completed":hint==="cancelled"?"Checkout closed":env.PAYU_REDIRECT_MODE==="true"?"Return to Life Science Academy":"Payment verification pending";
 const text=hint==="failed"||hint==="cancelled"?"If any money was debited, do not pay again until the transaction has been checked.":env.PAYU_REDIRECT_MODE==="true"?"Return to the app to finish activation. This return page does not verify payment.":"Returning from checkout does not confirm that your payment has been captured. We will only activate access after verification.";
 // All rendered text is fixed; never echo provider fields, query values, secrets or personal data.
 return new Response('<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Life Science Academy — Payment status</title><style>body{margin:0;background:#f2f5f6;color:#18312c;font:16px system-ui,sans-serif;line-height:1.55}main{max-width:28rem;margin:12vh auto 0;padding:1.75rem;background:white;border:1px solid #dbe5e2;border-radius:18px}small{font-weight:650;letter-spacing:.04em;color:#32685a}h1{font-size:1.55rem;line-height:1.25}p{margin:1rem 0}strong{color:#173d32}@media(max-width:520px){main{margin:8vh 1rem 0}}</style></head><body><main><small>LIFE SCIENCE ACADEMY</small><h1>'+heading+'</h1><p>'+text+'</p><p><strong>Return to the Life Science Academy app</strong> using your Android Back button and select Restore / Verify purchase.</p><p>Do not make another payment if you have already been debited.</p></main></body></html>',{status:200,headers});
}
