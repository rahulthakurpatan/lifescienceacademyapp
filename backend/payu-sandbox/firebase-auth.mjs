// Firebase ID-token verification for sandbox requests. No token/PII logging.
// A valid token alone does not authorize a payment: pilot allowlist and order checks are separate.
const PROJECT = "gen-lang-client-0931013854";
const JWKS_URL = "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
const deny = () => { throw new Error("unauthorized"); };
function decodePart(s) {
  if (typeof s !== "string" || !/^[A-Za-z0-9_-]+$/.test(s) || s.length % 4 === 1) deny();
  return Uint8Array.from(atob(s.replace(/-/g,"+").replace(/_/g,"/").padEnd(Math.ceil(s.length/4)*4,"=")),c=>c.charCodeAt(0));
}
function parsePart(s) {
  try { const v=JSON.parse(new TextDecoder("utf-8",{fatal:true}).decode(decodePart(s))); if(!v||typeof v!=="object"||Array.isArray(v))deny();return v; } catch { deny(); }
}
let cached = null;
let pending = null;
async function googleKeys() {
  if(cached && cached.until>Date.now())return cached.keys;
  if(pending)return pending;
  pending=(async()=>{
    const res=await fetch(JWKS_URL,{redirect:"error",signal:AbortSignal.timeout(5000),headers:{Accept:"application/json"}});
    if(!res.ok)deny();
    const data=await res.json();
    if(!Array.isArray(data.keys)||!data.keys.length||data.keys.length>30)deny();
    const age=Number((res.headers.get("Cache-Control")||"").match(/(?:^|,\s*)max-age=(\d+)/i)?.[1]||0);
    cached={keys:data.keys,until:Date.now()+Math.max(0,Math.min(age,3600))*1000};
    return cached.keys;
  })();
  try{return await pending;}finally{pending=null;}
}
export function makeFirebaseVerifier({getKeys=googleKeys,now=()=>Math.floor(Date.now()/1000)}={}) {
  return async function verifyAuthorization(header) {
    if(typeof header!=="string"||header.length>8192||!header.startsWith("Bearer "))deny();
    const token=header.slice(7), parts=token.split(".");
    if(parts.length!==3)deny();
    const h=parsePart(parts[0]),p=parsePart(parts[1]);
    if(h.alg!=="RS256"||typeof h.kid!=="string"||!h.kid||h.kid.length>128||h.crit!==undefined)deny();
    const t=now();
    if(p.aud!==PROJECT||p.iss!=="https://securetoken.google.com/"+PROJECT||
       typeof p.sub!=="string"||!p.sub||p.sub.length>128||
       !Number.isSafeInteger(p.exp)||p.exp<=t||
       !Number.isSafeInteger(p.iat)||p.iat>t||p.iat>=p.exp||
       !Number.isSafeInteger(p.auth_time)||p.auth_time>t||p.auth_time>p.iat||
       (p.nbf!==undefined&&(!Number.isSafeInteger(p.nbf)||p.nbf>t))||
       !p.firebase||p.firebase.tenant!==undefined||p.firebase.sign_in_provider==="anonymous")deny();
    const keys=await getKeys();
    const matches=keys.filter(k=>k.kid===h.kid&&k.kty==="RSA"&&(!k.alg||k.alg==="RS256")&&(!k.use||k.use==="sig"));
    if(matches.length!==1)deny();
    const key=await crypto.subtle.importKey("jwk",matches[0],{name:"RSASSA-PKCS1-v1_5",hash:"SHA-256"},false,["verify"]);
    const verified=await crypto.subtle.verify("RSASSA-PKCS1-v1_5",key,decodePart(parts[2]),new TextEncoder().encode(parts[0]+"."+parts[1]));
    if(!verified)deny();
    return {uid:p.sub,email:typeof p.email==="string"&&p.email_verified===true?p.email:null};
  };
}
// Does not check token revocation. Restrict to a dedicated pilot allowlist and perform
// account status / revocation checks before production. Never use this alone to grant PRO.
export const verifyFirebaseAuthorization=makeFirebaseVerifier();
