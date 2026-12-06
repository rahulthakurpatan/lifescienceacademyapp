// Diagnostic only: no Firestore writes, entitlements, or outbound PayU requests.
import {createHash,timingSafeEqual} from "node:crypto";
const reply=(status,body)=>new Response(JSON.stringify(body),{status,headers:{"Content-Type":"application/json","Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}});
const signed=["status","udf5","udf4","udf3","udf2","udf1","email","firstname","productinfo","amount","txnid","key"];
export async function permanentWebhook(request,env,emit=console.log){
 if(request.method!=="POST")return reply(405,{error:"method_not_allowed"});
 const secret=env.PAYU_CLIENT_SECRET;
 if(typeof secret!=="string"||!secret||/[|\r\n]/.test(secret))return reply(503,{error:"not_configured"});
 const report=(code,details={})=>{emit("lsa_permanent_webhook",JSON.stringify({code,...details,activationEnabled:false}));};
 if(!/^application\/x-www-form-urlencoded(?:;|$)/i.test(request.headers.get("Content-Type")||"")){report("unsupported_content_type");return reply(415,{error:"unsupported_content_type"})}
 if(Number(request.headers.get("Content-Length"))>16384)return reply(413,{error:"too_large"});
 let raw="",size=0;const reader=request.body?.getReader(),decoder=new TextDecoder("utf-8",{fatal:true});
 if(!reader)return reply(400,{error:"missing_body"});
 try{for(;;){const c=await reader.read();if(c.done)break;size+=c.value.byteLength;if(size>16384){await reader.cancel();return reply(413,{error:"too_large"})}raw+=decoder.decode(c.value,{stream:true})}raw+=decoder.decode()}catch{return reply(400,{error:"malformed_body"})}
 const p=new URLSearchParams(raw),seen=new Set();
 for(const [k] of p){if(seen.has(k))return reply(400,{error:"duplicate_field"});seen.add(k);}
 const value=k=>p.get(k)||"";
 const shape={emailPresent:/^[^\s@|]+@[^\s@|]+\.[^\s@|]+$/.test(value("email"))&&value("email").length<=254,amountOneRupee:/^1(?:\.0{1,2})?$/.test(value("amount")),statusSuccess:value("status")==="success",captured:value("unmappedstatus")==="captured",transactionIdPresent:!!value("txnid"),providerIdPresent:!!value("mihpayid"),productPresent:!!value("productinfo"),productMatchesSuggested:value("productinfo")==="Life Science Academy Premium",invoiceFieldPresent:["invoiceNumber","invoice_number","paymentLinkId","payment_link_id"].some(k=>p.has(k)),signedUdfPresent:["udf1","udf2","udf3","udf4","udf5"].some(k=>!!value(k)),extraChargesPresent:["additionalCharges","additional_charges","splitInfo","split_info"].some(k=>!!value(k))};
 // The documented basic Payment Links hash authenticates only its listed fields.
 if(shape.extraChargesPresent||signed.some(k=>/[|\r\n\x00]/.test(value(k)))||!["status","email","firstname","productinfo","amount","txnid","key","hash"].every(k=>p.has(k))||! /^[a-fA-F0-9]{128}$/.test(value("hash"))){report("unsupported_or_missing_signed_fields",shape);return reply(400,{error:"unsupported_or_missing_signed_fields"})}
 const fields=[secret,value("status"),"","","","","",value("udf5"),value("udf4"),value("udf3"),value("udf2"),value("udf1"),value("email"),value("firstname"),value("productinfo"),value("amount"),value("txnid"),value("key")];
 const expected=createHash("sha512").update(fields.join("|"),"utf8").digest();
 if(!timingSafeEqual(expected,Buffer.from(value("hash"),"hex"))){report("signature_mismatch",shape);return reply(400,{error:"signature_mismatch"})}
 report("signature_valid",shape);
 // Even a valid event is only acknowledged for diagnostics: no payment or entitlement is recorded.
 return reply(200,{received:true,signatureValid:true,activationEnabled:false});
}
