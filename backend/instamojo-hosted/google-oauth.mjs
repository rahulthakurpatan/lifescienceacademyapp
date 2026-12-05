// Server-only Google OAuth access token provider for Workers Web Crypto.
// Never expose the service account key or token to Android, logs or HTTP clients.
const ENDPOINT="https://oauth2.googleapis.com/token";
const SCOPE="https://www.googleapis.com/auth/datastore https://www.googleapis.com/auth/identitytoolkit";
const utf8=new TextEncoder();
const b64url=bytes=>btoa(String.fromCharCode(...new Uint8Array(bytes))).replace(/\+/g,"-").replace(/\//g,"_").replace(/=+$/,"");
const jsonPart=value=>b64url(utf8.encode(JSON.stringify(value)));
function privateKeyBytes(pem){
 if(typeof pem!=="string"||pem.length>16384||!/^-----BEGIN PRIVATE KEY-----\s+[A-Za-z0-9+/=\s]+-----END PRIVATE KEY-----\s*$/.test(pem))throw Error("oauth_configuration_invalid");
 return Uint8Array.from(atob(pem.replace(/-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\s/g,"")),c=>c.charCodeAt(0));
}
export function makeGoogleAccessToken({clientEmail,privateKey,keyId,transport=globalThis.fetch,now=Date.now,cryptoImpl=globalThis.crypto}={}){
 if(typeof clientEmail!=="string"||! /^[A-Za-z0-9._-]+@[A-Za-z0-9.-]+\.iam\.gserviceaccount\.com$/.test(clientEmail)||typeof transport!=="function"||!cryptoImpl?.subtle)throw Error("oauth_configuration_invalid");
 if(keyId!==undefined&&(typeof keyId!=="string"||! /^[A-Za-z0-9_-]{1,128}$/.test(keyId)))throw Error("oauth_configuration_invalid");
 const keyBytes=privateKeyBytes(privateKey);
 let keyPromise,cached,pending;
 async function exchange(){
  keyPromise??=cryptoImpl.subtle.importKey("pkcs8",keyBytes,{name:"RSASSA-PKCS1-v1_5",hash:"SHA-256"},false,["sign"]);
  const key=await keyPromise;
  const iat=Math.floor(now()/1000);
  const header={alg:"RS256",typ:"JWT",...(keyId?{kid:keyId}:{})};
  const input=jsonPart(header)+"."+jsonPart({iss:clientEmail,scope:SCOPE,aud:ENDPOINT,iat,exp:iat+3600});
  const signature=await cryptoImpl.subtle.sign("RSASSA-PKCS1-v1_5",key,utf8.encode(input));
  const assertion=input+"."+b64url(signature);
  const started=now();
  const r=await transport(ENDPOINT,{method:"POST",redirect:"error",headers:{"Content-Type":"application/x-www-form-urlencoded",Accept:"application/json"},body:new URLSearchParams({grant_type:"urn:ietf:params:oauth:grant-type:jwt-bearer",assertion}),signal:AbortSignal.timeout(10000)});
  if(!r.ok){await r.body?.cancel();throw Error("oauth_unavailable")}
  const raw=await r.text();
  if(raw.length>32768)throw Error("oauth_unavailable");
  const j=JSON.parse(raw);
  if(typeof j.access_token!=="string"||!j.access_token||j.access_token.length>8192||/\s/.test(j.access_token)||String(j.token_type).toLowerCase()!=="bearer"||!Number.isInteger(j.expires_in)||j.expires_in<=60||j.expires_in>3600)throw Error("oauth_unavailable");
  const expires=started+j.expires_in*1000-60000;
  if(expires<=now())throw Error("oauth_unavailable");
  cached={token:j.access_token,expires};
  return cached.token;
 }
 return async function accessToken(){
  if(cached&&now()<cached.expires)return cached.token;
  if(!pending)pending=exchange().catch(()=>{throw Error("oauth_unavailable")}).finally(()=>{pending=undefined});
  return pending;
 };
}
