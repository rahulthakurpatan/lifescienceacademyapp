// Server-only named Firestore database; never touches live memberships.
const PROJECT="gen-lang-client-0931013854";
const BASE="https://firestore.googleapis.com/v1/projects/"+PROJECT+"/databases/ai-studio-android-lifescie-0d2324f2-b312-4f96-8e28-d3cd0470cf1c/documents";
const COLLECTION="lsaPayuSandboxOrders";
const TOKEN_URL="https://oauth2.googleapis.com/token";
const enc=new TextEncoder();
const b64=bytes=>btoa(String.fromCharCode(...new Uint8Array(bytes))).replace(/=/g,"").replace(/\+/g,"-").replace(/\//g,"_");
const part=v=>b64(enc.encode(JSON.stringify(v)));
const safeUid=uid=>typeof uid==="string"&&/^[A-Za-z0-9_-]{1,128}$/.test(uid);
const fieldsOf=order=>Object.fromEntries(Object.entries(order).map(([k,v])=>{
  if(typeof v==="string")return [k,{stringValue:v}];
  if(Number.isSafeInteger(v))return [k,{integerValue:String(v)}];
  throw Error("invalid_order_field");
}));
const orderOf=fields=>Object.fromEntries(Object.entries(fields).map(([k,v])=>{
  if(typeof v.stringValue==="string")return [k,v.stringValue];
  if(typeof v.integerValue==="string"&&Number.isSafeInteger(Number(v.integerValue)))return [k,Number(v.integerValue)];
  throw Error("invalid_record");
}));
export function makeFirestoreOrderStore(env,{request=(url,options)=>globalThis.fetch(url,options),now=Date.now}={}){
  let token=null,until=0;
  async function send(stage,url,options){
    try{const res=await request(url,{...options,redirect:"manual"});console.log("lsa_sandbox_store_http",stage,res.status);return res;}
    catch(e){const msg=String(e?.message||"");const reason=/illegal invocation/i.test(msg)?"illegal_invocation":/network|connect|fetch failed/i.test(msg)?"network":/not implemented|not supported/i.test(msg)?"unsupported":"other";console.log("lsa_sandbox_store_transport",stage,reason);throw Error(stage+"_transport");}
  }
  async function accessToken(){
    if(token&&until>now())return token;
    let a;try{a=JSON.parse(env.FIREBASE_SERVICE_ACCOUNT);}catch{console.log("lsa_sandbox_store_config_invalid");throw Error("account_mismatch");}
    if(a.project_id!==PROJECT||a.client_email!=="lsa-payment-backend@"+PROJECT+".iam.gserviceaccount.com")throw Error("account_mismatch");
    const der=Uint8Array.from(atob(a.private_key.replace(/-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\s/g,"")),c=>c.charCodeAt(0));
    const key=await crypto.subtle.importKey("pkcs8",der,{name:"RSASSA-PKCS1-v1_5",hash:"SHA-256"},false,["sign"]);
    const t=Math.floor(now()/1000);
    const msg=part({alg:"RS256",typ:"JWT"})+"."+part({iss:a.client_email,scope:"https://www.googleapis.com/auth/datastore",aud:TOKEN_URL,iat:t,exp:t+300});
    const assertion=msg+"."+b64(await crypto.subtle.sign("RSASSA-PKCS1-v1_5",key,enc.encode(msg)));
    const r=await send("oauth",TOKEN_URL,{method:"POST",body:new URLSearchParams({grant_type:"urn:ietf:params:oauth:grant-type:jwt-bearer",assertion})});
    if(!r.ok)throw Error("oauth_unavailable");
    const data=await r.json();
    if(typeof data.access_token!=="string"||!data.access_token||!Number.isFinite(data.expires_in))throw Error("invalid_oauth");
    token=data.access_token;until=now()+Math.max(0,Math.min(data.expires_in-60,240))*1000;return token;
  }
  const url=uid=>{if(!safeUid(uid))throw Error("invalid_uid");return BASE+"/"+COLLECTION+"/"+encodeURIComponent(uid);};
  async function call(path,options={}){
    return send(options.method==="PATCH"?"firestore_write":"firestore_read",path,{...options,headers:{Authorization:"Bearer "+await accessToken(),"Content-Type":"application/json",Accept:"application/json"}});
  }
  return {
    async get(uid){
      const r=await call(url(uid));
      if(r.status===404)return null;
      if(!r.ok)throw Error("store_read_failed");
      const d=await r.json();
      if(typeof d.updateTime!=="string"||!d.fields)throw Error("invalid_record");
      return {order:orderOf(d.fields),revision:d.updateTime};
    },
    async save(uid,order,revision){
      if(order.uid!==uid||order.mode!=="test"||order.state!=="CREATED"||order.amount!=="299.00")throw Error("invalid_order");
      const condition=revision===null?"currentDocument.exists=false":"currentDocument.updateTime="+encodeURIComponent(revision);
      const r=await call(url(uid)+"?"+condition,{method:"PATCH",body:JSON.stringify({fields:fieldsOf(order)})});
      if(r.ok){await r.body?.cancel();return true;}
      // Retry only a known precondition conflict; never blind overwrite.
      const data=await r.json().catch(()=>null);
      if(["FAILED_PRECONDITION","ALREADY_EXISTS","ABORTED"].includes(data?.error?.status))return false;
      throw Error("store_write_failed");
    }
  };
}
