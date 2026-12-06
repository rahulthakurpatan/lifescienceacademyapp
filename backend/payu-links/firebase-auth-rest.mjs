// Verify Firebase ID tokens using Google's published signing certificates and
// authoritative account lookup. Compatible with Workers nodejs_compat.
import {X509Certificate,verify as verifySignature} from "node:crypto";
import {PROJECT} from "./student-auth.mjs";
const CERTS="https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com";
const LOOKUP="https://identitytoolkit.googleapis.com/v1/projects/"+PROJECT+"/accounts:lookup";
const validId=v=>typeof v==="string"&&/^[A-Za-z0-9_-]{1,128}$/.test(v);
const deny=()=>{throw Error("unauthorized")};
async function readJson(r,max){if(!r.ok){await r.body?.cancel();deny()}const raw=await r.text();if(raw.length>max)deny();return JSON.parse(raw)}
export function makeFirebaseAuth({accessToken,transport=globalThis.fetch,now=Date.now,parseCertificate=pem=>new X509Certificate(pem).publicKey}={}){
 if(typeof accessToken!=="function")throw Error("auth_unavailable");
 // Only memoize within this request-scoped instance; never share I/O across requests.
 let cachedToken,cachedVerification;
 async function verify(token){
  if(typeof token!=="string"||token.length>8192||!/^[-\w]+\.[-\w]+\.[-\w]+$/.test(token))deny();
  const [h,p,s]=token.split(".");
  const head=JSON.parse(Buffer.from(h,"base64url").toString("utf8")),claims=JSON.parse(Buffer.from(p,"base64url").toString("utf8"));
  const t=Math.floor(now()/1000);
  if(head.alg!=="RS256"||!validId(head.kid)||claims.aud!==PROJECT||claims.iss!=="https://securetoken.google.com/"+PROJECT||!validId(claims.sub)||claims.firebase?.tenant!==undefined||
     ![claims.iat,claims.exp,claims.auth_time].every(Number.isSafeInteger)||claims.exp<=t||claims.iat>t||claims.auth_time>t||claims.auth_time>claims.iat||claims.exp<=claims.iat)deny();
  const certs=await readJson(await transport(CERTS,{redirect:"error",signal:AbortSignal.timeout(10000)}),131072);
  if(!Object.hasOwn(certs,head.kid)||typeof certs[head.kid]!=="string")deny();
  if(!verifySignature("RSA-SHA256",Buffer.from(h+"."+p),parseCertificate(certs[head.kid]),Buffer.from(s,"base64url")))deny();
  const bearer=await accessToken();
  if(typeof bearer!=="string"||!bearer||/\s/.test(bearer))deny();
  const data=await readJson(await transport(LOOKUP,{method:"POST",redirect:"error",headers:{Authorization:"Bearer "+bearer,"Content-Type":"application/json",Accept:"application/json"},body:JSON.stringify({localId:[claims.sub]}),signal:AbortSignal.timeout(10000)}),131072);
  if(!Array.isArray(data.users)||data.users.length!==1)deny();
  const u=data.users[0],since=u.validSince===undefined?0:Number(u.validSince);
  if(u.localId!==claims.sub||u.disabled===true||(u.disabled!==undefined&&u.disabled!==false)||!Number.isSafeInteger(since)||since<0||claims.auth_time<since||u.emailVerified!==true||u.email!==claims.email||!Array.isArray(u.providerUserInfo)||!u.providerUserInfo.some(x=>x.providerId==="google.com"))deny();
  return Object.freeze({...claims,uid:claims.sub});
 }
 return {async verifyIdToken(token,checkRevoked){
  if(checkRevoked!==true)deny();
  if(token!==cachedToken||!cachedVerification){cachedToken=token;cachedVerification=verify(token).catch(()=>deny())}
  return cachedVerification;
 }};
}
