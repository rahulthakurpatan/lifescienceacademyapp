// Disabled checkout Worker entrypoint; no provider requests or database mutations.
const headers={"Content-Type":"application/json; charset=utf-8","Cache-Control":"no-store","X-Content-Type-Options":"nosniff","Referrer-Policy":"no-referrer"};
const json=(status,body)=>new Response(JSON.stringify(body),{status,headers});
const routes=new Map([["/instamojo/orders","POST"],["/instamojo/verify","POST"],["/instamojo/webhook","POST"],["/instamojo/restore","GET"]]);
export default {
 async fetch(request){
  const url=new URL(request.url);
  if(url.pathname==="/health"){
   if(request.method!=="GET")return json(405,{error:"method_not_allowed"});
   return json(200,{service:"lsa-instamojo",version:"0.1.0",mode:"development",checkoutEnabled:false,writesEnabled:false});
  }
  if(url.pathname==="/instamojo/return"){
   if(request.method!=="GET")return json(405,{error:"method_not_allowed"});
   // Query strings from a browser are not proof of payment.
   return new Response("Payment verification is unavailable. Return to Life Science Academy. Do not pay again if you were debited.",{status:503,headers:{...headers,"Content-Type":"text/plain; charset=utf-8","Content-Security-Policy":"default-src 'none'; frame-ancestors 'none'"}});
  }
  if(routes.has(url.pathname)){
   if(request.method!==routes.get(url.pathname))return json(405,{error:"method_not_allowed"});
   return json(503,{error:"integration_disabled",checkoutEnabled:false});
  }
  return json(404,{error:"not_found"});
 }
};
