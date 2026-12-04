import {createOrder,issueOrderHash,sha512} from "./hash-policy.mjs";
import {verifyFirebaseAuthorization} from "./firebase-auth.mjs";
import {verifyPayuSandboxOrder,activeSandboxAccess,recordSandboxCapture,carrySandboxAccess} from "./sandbox-access.mjs";

const json=(body,status=200)=>Response.json(body,{status,headers:{"Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}});
const fail=(error,status)=>{console.log("lsa_sandbox_failure",error,status);return json({error,paymentsEnabled:false},status);};
const isUid=s=>typeof s==="string"&&/^[A-Za-z0-9_-]{1,128}$/.test(s);
async function bodyObject(req){
  if(!/^application\/json(?:;|$)/i.test(req.headers.get("Content-Type")||""))throw Error("invalid_body");
  const reader=req.body?.getReader();
  if(!reader)throw Error("invalid_body");
  const chunks=[];let size=0;
  try{
    while(true){const {value,done}=await reader.read();if(done)break;size+=value.byteLength;
      if(size>8192){await reader.cancel();throw Error("invalid_body");}chunks.push(value);}
  }finally{reader.releaseLock();}
  const bytes=new Uint8Array(size);let pos=0;for(const c of chunks){bytes.set(c,pos);pos+=c.length;}
  const value=JSON.parse(new TextDecoder("utf-8",{fatal:true}).decode(bytes));
  if(!value||typeof value!=="object"||Array.isArray(value))throw Error("invalid_body");return value;
}
function only(obj,keys){return Object.keys(obj).every(k=>keys.includes(k));}
const txid=()=> "LSA"+crypto.randomUUID().replace(/-/g,"").slice(0,22);

// store.get(uid) returns null or {order,revision}; store.save(uid,order,revision)
// must atomically require either a nonexisting document or matching revision.
export function makeSandboxApi({store,verify=verifyFirebaseAuthorization,now=Date.now,newTxid=txid,sign=issueOrderHash,staticSign=sha512,verifyPayment=verifyPayuSandboxOrder}){
  return async function handle(req,env){
    const path=new URL(req.url).pathname;
    if(!["/sandbox/session","/sandbox/hash","/sandbox/verify","/sandbox/access"].includes(path))return null;
    if(req.method!=="POST")return fail("method_not_allowed",405);
    const allVerified=env.SANDBOX_ACCESS==="all_verified";
    if(env.PAYU_MODE!=="test"||env.SANDBOX_CHECKOUT_ENABLED!=="true"||(!allVerified&&!isUid(env.SANDBOX_PILOT_UID)))return fail("sandbox_disabled",503);
    let identity;
    try{identity=await verify(req.headers.get("Authorization"));}catch{return fail("unauthorized",401);}
    if(!isUid(identity?.uid)||!identity.email||(!allVerified&&identity.uid!==env.SANDBOX_PILOT_UID))return fail("sandbox_access_denied",403);
    if(typeof env.PAYU_KEY!=="string"||!env.PAYU_KEY||typeof env.PAYU_SALT!=="string"||!env.PAYU_SALT||env.PAYU_SALT!==env.PAYU_SALT.trim())return fail("configuration_unavailable",503);
    let b;try{b=await bodyObject(req);}catch{return fail("invalid_body",400);}
    try{
      const record=await store.get(identity.uid);
      if(path==="/sandbox/session"){
        if(!only(b,["firstName","phone"]))return fail("invalid_fields",400);
        // Each explicit checkout session gets a new sandbox transaction ID.
        // Never treat a previous order as unpaid just because its local TTL has not expired.
        const previous=record?.order;
        if(previous&&(previous.uid!==identity.uid||previous.email!==identity.email||previous.merchantKey!==env.PAYU_KEY||previous.mode!=="test"||previous.state!=="CREATED"))return fail("order_conflict",409);
        let order;
        try{order=createOrder({uid:identity.uid,merchantKey:env.PAYU_KEY,firstName:b.firstName,email:identity.email,phone:b.phone,transactionId:newTxid(),now:now()});}
        catch{return fail("invalid_billing_details",400);}
        if(previous){
          if(order.transactionId===previous.transactionId)return fail("retry_session",409);
          order.previousTransactionId=previous.transactionId;
        }
        carrySandboxAccess(previous,order);
        if(!await store.save(identity.uid,order,record?.revision??null))return fail("retry_session",409);
        console.log("lsa_sandbox_fresh_order_created");
        const vas=await staticSign(order.merchantKey+"|vas_for_mobile_sdk|default|",env.PAYU_SALT);
        const details=await staticSign(order.merchantKey+"|payment_related_details_for_mobile_sdk|"+order.userCredential+"|",env.PAYU_SALT);
        console.log("lsa_sandbox_session_ready");
        return json({mode:"test",paymentsEnabled:false,transactionId:order.transactionId,merchantKey:order.merchantKey,amount:order.amount,productInfo:order.productInfo,firstName:order.firstName,email:order.email,phone:order.phone,userCredential:order.userCredential,expiresAt:order.expiresAt,staticHashes:{vas_for_mobile_sdk:vas,payment_related_details_for_mobile_sdk:details}});
      }
      if(path==="/sandbox/access"||path==="/sandbox/verify"){
        if(!only(b,[]))return fail("invalid_fields",400);
        const order=record?.order;
        if(!order)return json(activeSandboxAccess(null,identity.uid,now()));
        if(order.uid!==identity.uid||order.email!==identity.email||order.merchantKey!==env.PAYU_KEY||order.mode!=="test")return fail("order_not_authorized",403);
        if(path==="/sandbox/access")return json(activeSandboxAccess(order,identity.uid,now()));
        let result;try{result=await verifyPayment(order,env);}catch{return fail("sandbox_verification_unavailable",503);}
        if(!result.verified)return json({status:"unverified",accessKind:"sandbox_only",mode:"test",paymentsEnabled:false});
        const updated=recordSandboxCapture(order,result,now());
        if(updated!==order&&!await store.save(identity.uid,updated,record.revision))return fail("retry_verification",409);
        return json(activeSandboxAccess(updated,identity.uid,now()));
      }
      if(!only(b,["transactionId","name","data","type","postSalt"])||typeof b.name!=="string"||typeof b.data!=="string"||b.data.length>4096)return fail("invalid_fields",400);
      if(!record||record.order?.email!==identity.email||record.order?.merchantKey!==env.PAYU_KEY)return fail("order_not_authorized",403);
      try{const hash=await sign({order:record.order,uid:identity.uid,request:b,salt:env.PAYU_SALT,now:now()});console.log("lsa_sandbox_hash_ready");return json({name:b.name,hash,mode:"test",paymentsEnabled:false});}
      catch(e){
        const known=["Payment","payment","payment_hash","vas_for_mobile_sdk","vas_for_mobile_sdk_hash","payment_related_details_for_mobile_sdk","payment_related_details_for_mobile_sdk_hash","get_merchant_ibibo_codes","get_merchant_ibibo_codes_hash","get_checkout_details","get_checkout_details_hash","eligibleBinsForEMI","getEmiAmountAccordingToInterest","emi_hash","get_payment_instrument","get_user_cards","get_user_cards_hash","get_payment_details","validateVPA","getBinInfo","mcpLookup","get_eligible_payment_options","getPaymentOptions","getCheckoutDetails","getSdkDetails","get_sdk_details"];
        const type=["V1","V2",""].includes(b.type)?b.type:b.type==null?"missing":"other";
        const reason=["order_not_authorized","unsupported_hash_type","hash_not_authorized","invalid_salt"].includes(e?.message)?e.message:"other";
        const identifier=s=>typeof s==="string"&&/^[A-Za-z_][A-Za-z_]{0,63}$/.test(s)?s:"redacted";
        const fields=b.data.split("|");
        const o=record.order;
        const shape=fields.slice(0,24).map((v,i)=>v===""?"empty":v===o.merchantKey?"merchant_key":v===o.transactionId?"order_id":v===o.userCredential?"own_credential":v===o.uid?"own_uid":v===o.email?"own_email":v===o.phone?"own_phone":v===o.firstName?"own_name":v===o.productInfo?"product":/^(299|299\.0|299\.00)$/.test(v)?"order_amount":v==="default"?"default":v.startsWith("{")?"json":i===1&&fields.length===4?identifier(v):"redacted");
        let jsonShape=null;
        if(fields.length===4&&fields[2].startsWith("{")){
          try{const v=JSON.parse(fields[2]);const keys=x=>x&&typeof x==="object"&&!Array.isArray(x)?Object.keys(x).slice(0,25).map(identifier):[];
            jsonShape={top:keys(v),transaction:keys(v.transactionDetails),customer:keys(v.customerDetails),useCase:keys(v.useCase),filters:keys(v.filters),amountMatches:[299,"299","299.0","299.00"].includes(v.transactionDetails?.amount),hasRequestId:typeof v.requestId==="string"};
          }catch{}
        }
        if(fields.length===3&&fields[0].startsWith("{")&&fields[2]===""){
          try{
            const v=JSON.parse(fields[0]);
            const classify=(x,depth=0)=>{if(depth>2)return "nested";if(x===null)return "null";if(x===o.merchantKey)return "own_key";if(x===o.uid||x===o.userCredential)return "own_user";if(x===o.transactionId)return "own_order";if([299,"299","299.0","299.00"].includes(x))return "own_amount";if(x===o.phone||x===o.email||x===o.firstName)return "own_contact";if(typeof x==="boolean")return x?"true":"false";if(typeof x==="string")return x===""?"empty":"string";if(typeof x==="number")return "number";if(Array.isArray(x))return {arrayLength:x.length};if(typeof x==="object")return Object.fromEntries(Object.keys(x).slice(0,25).map(k=>[identifier(k),classify(x[k],depth+1)]));return "other";};
            const suffix=fields[1];
            jsonShape={body:classify(v),suffix:/^(Mon|Tue|Wed|Thu|Fri|Sat|Sun), \d{2} [A-Za-z]{3} \d{4} \d{2}:\d{2}:\d{2} GMT$/.test(suffix)?"http_date":/^\d{10,13}$/.test(suffix)?"epoch":/^\d{4}-\d{2}-\d{2}T/.test(suffix)?"iso_date":"other"};
          }catch{}
        }
        console.log("lsa_sandbox_hash_rejected",identifier(b.name),type,Boolean(b.postSalt),reason,JSON.stringify({count:fields.length,shape,jsonShape}));
        return fail("hash_not_authorized",403);
      }
    }catch(e){const known=["account_mismatch","oauth_unavailable","invalid_oauth","store_read_failed","store_write_failed","invalid_record","invalid_order","invalid_order_field"];const stage=known.includes(e?.message)?e.message:"unexpected_backend_error";console.log("lsa_sandbox_backend_stage",stage);return fail("backend_unavailable",503);}
  };
}
