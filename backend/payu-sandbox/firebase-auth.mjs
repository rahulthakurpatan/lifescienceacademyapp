import {X509Certificate} from "node:crypto";
// Firebase ID-token verification for sandbox requests. No token/PII logging.
// A valid token alone does not authorize a payment: pilot allowlist and order checks are separate.
const PROJECT = "gen-lang-client-0931013854";
const JWKS_URL = "https://www.googleapis.com/service_accounts/v1/jwk/securetoken%40system.gserviceaccount.com";
const deny = (stage="malformed_token") => { console.log("lsa_sandbox_auth_stage",stage); throw new Error("unauthorized"); };
function decodePart(s) {
  if (typeof s !== "string" || !/^[A-Za-z0-9_-]+$/.test(s) || s.length % 4 === 1) deny();
  return Uint8Array.from(atob(s.replace(/-/g,"+").replace(/_/g,"/").padEnd(Math.ceil(s.length/4)*4,"=")),c=>c.charCodeAt(0));
}
function parsePart(s) {
  try { const v=JSON.parse(new TextDecoder("utf-8",{fatal:true}).decode(decodePart(s))); if(!v||typeof v!=="object"||Array.isArray(v))deny();return v; } catch { deny(); }
}
let cached = null;
const CERT_URL="https://www.googleapis.com/robot/v1/metadata/x509/securetoken%40system.gserviceaccount.com";
async function fetchKeys(url,certs){
  const source=certs?"x509":"jwk";
  let res;
  try{res=await globalThis.fetch(url,{method:"GET",redirect:"manual"});}
  catch(e){
    const name=["TypeError","Error","NetworkError","AbortError"].includes(e?.name)?e.name:"unknown";
    const msg=String(e?.message||"");
    const reason=/illegal invocation/i.test(msg)?"illegal_invocation":/network|connect|fetch failed/i.test(msg)?"network":/internal error/i.test(msg)?"internal":/not implemented|not supported/i.test(msg)?"unsupported":/timeout|timed out/i.test(msg)?"timeout":"other";
    console.log("lsa_sandbox_key_transport",source,name,reason);
    throw Error("key_transport");
  }
  console.log("lsa_sandbox_key_http",source,res.status);
  if(!res.ok){await res.body?.cancel();throw Error("key_http");}
  let data;
  try{data=await res.json();}catch{console.log("lsa_sandbox_key_parse_failed",source);throw Error("key_parse");}
  let keys;
  try{
    if(certs){
      const entries=Object.entries(data);
      if(!entries.length||entries.length>30)throw Error("cert_format");
      keys=entries.flatMap(([kid,pem])=>{
        if(typeof pem!=="string"||!pem.startsWith("-----BEGIN CERTIFICATE-----"))return [];
        const cert=new X509Certificate(pem);
        if(Date.parse(cert.validFrom)>Date.now()||Date.parse(cert.validTo)<=Date.now())return [];
        const key=cert.publicKey.export({format:"jwk"});
        return key.kty==="RSA"?[{...key,kid,alg:"RS256",use:"sig"}]:[];
      });
    }else keys=data.keys;
    if(!Array.isArray(keys)||!keys.length||keys.length>30)throw Error("key_format");
  }catch(e){console.log("lsa_sandbox_key_decode_failed",source,["cert_format","key_format"].includes(e?.message)?e.message:"crypto_or_format");throw Error("key_decode");}
  const age=Number((res.headers.get("Cache-Control")||"").match(/(?:^|,\s*)max-age=(\d+)/i)?.[1]||0);
  cached={keys,until:Date.now()+Math.max(0,Math.min(age,3600))*1000};
  console.log("lsa_sandbox_google_keys_ready",source);
  return keys;
}
async function googleKeys(){
  if(cached&&cached.until>Date.now())return cached.keys;
  try{return await fetchKeys(JWKS_URL,false);}
  catch{return await fetchKeys(CERT_URL,true);}
}
export function makeFirebaseVerifier({getKeys=googleKeys,now=()=>Math.floor(Date.now()/1000)}={}) {
  return async function verifyAuthorization(header) {
    if(typeof header!=="string"||header.length>8192||!header.startsWith("Bearer "))deny("missing_or_invalid_bearer");
    const token=header.slice(7), parts=token.split(".");
    if(parts.length!==3)deny();
    const h=parsePart(parts[0]),p=parsePart(parts[1]);
    if(h.alg!=="RS256"||typeof h.kid!=="string"||!h.kid||h.kid.length>128||h.crit!==undefined)deny("jwt_header");
    const t=now();
    if(p.aud!==PROJECT||p.iss!=="https://securetoken.google.com/"+PROJECT)deny("firebase_project_mismatch");
    if(typeof p.sub!=="string"||!p.sub||p.sub.length>128)deny("invalid_subject");
    if(!Number.isSafeInteger(p.exp)||p.exp<=t)deny("token_expired");
    if(!Number.isSafeInteger(p.iat)||p.iat>t||p.iat>=p.exp)deny("invalid_issued_at");
    if(!Number.isSafeInteger(p.auth_time)||p.auth_time>t||p.auth_time>p.iat)deny("invalid_auth_time");
    if(p.nbf!==undefined&&(!Number.isSafeInteger(p.nbf)||p.nbf>t))deny("token_not_yet_valid");
    if(!p.firebase||p.firebase.tenant!==undefined||p.firebase.sign_in_provider==="anonymous")deny("invalid_firebase_provider");
    let keys;try{keys=await getKeys();}catch{deny("google_keys_unavailable");}
    const matches=keys.filter(k=>k.kid===h.kid&&k.kty==="RSA"&&(!k.alg||k.alg==="RS256")&&(!k.use||k.use==="sig"));
    if(matches.length!==1)deny("google_key_id_not_found");
    let verified=false;try{const key=await crypto.subtle.importKey("jwk",matches[0],{name:"RSASSA-PKCS1-v1_5",hash:"SHA-256"},false,["verify"]);
    verified=await crypto.subtle.verify("RSASSA-PKCS1-v1_5",key,decodePart(parts[2]),new TextEncoder().encode(parts[0]+"."+parts[1]));}catch{deny("jwt_crypto_error");}
    if(!verified)deny("invalid_signature");
    console.log("lsa_sandbox_auth_verified");
    return {uid:p.sub,email:typeof p.email==="string"&&p.email_verified===true?p.email:null};
  };
}
// Does not check token revocation. Restrict to a dedicated pilot allowlist and perform
// account status / revocation checks before production. Never use this alone to grant PRO.
export const verifyFirebaseAuthorization=makeFirebaseVerifier();
