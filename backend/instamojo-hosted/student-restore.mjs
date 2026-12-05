// Read-only REST-backed restore. Requires server OAuth token provider and authenticated UID.
// No write methods, no public endpoint, no checkout, no access to another UID by request parameter.
import {DATABASE} from "./firestore-preview.mjs";
const validUid=uid=>typeof uid==="string"&&/^[A-Za-z0-9_-]{1,128}$/.test(uid);
const MAX_LEASE=30*86400000;
export function makeMembershipReader({accessToken,transport=(url,init)=>globalThis.fetch(url,init)}){
 if(typeof accessToken!=="function")throw Error("store_unavailable");
 return async function read(uid){
  if(!validUid(uid))throw Error("invalid_uid");
  const name=DATABASE+"/documents/instamojoEntitlements/"+uid;
  const token=await accessToken();
  if(typeof token!=="string"||!token||/[\r\n]/.test(token))throw Error("store_unavailable");
  const r=await transport("https://firestore.googleapis.com/v1/"+name,{method:"GET",redirect:"error",headers:{Authorization:"Bearer "+token,Accept:"application/json"},signal:AbortSignal.timeout(10000)});
  if(r.status===404){await r.body?.cancel();return null}
  if(!r.ok){await r.body?.cancel();throw Error("store_unavailable")}
  const d=await r.json(),f=d.fields;
  if(d.name!==name||!f||f.uid?.stringValue!==uid||f.source?.stringValue!=="instamojo"||!["active","expired","revoked"].includes(f.status?.stringValue)||!/^\d+$/.test(f.expiryMs?.integerValue??""))throw Error("invalid_membership");
  const expiryMs=Number(f.expiryMs.integerValue);
  if(!Number.isSafeInteger(expiryMs)||expiryMs<0)throw Error("invalid_membership");
  return {uid,source:"instamojo",status:f.status.stringValue,expiryMs};
 };
}
export function makeRestore({authenticate,readMembership,now=Date.now}){
 if(typeof authenticate!=="function"||typeof readMembership!=="function")throw Error("restore_unavailable");
 return async function restore(header){
  const identity=await authenticate(header);
  if(!validUid(identity?.uid))throw Error("unauthorized");
  const m=await readMembership(identity.uid),t=now();
  if(!Number.isSafeInteger(t)||t<=0)throw Error("invalid_clock");
  if(m!==null&&(m?.uid!==identity.uid||m.source!=="instamojo"||!["active","expired","revoked"].includes(m.status)||!Number.isSafeInteger(m.expiryMs)||m.expiryMs<0))throw Error("invalid_membership");
  if(!m||m.status!=="active"||m.expiryMs<=t)return {status:"inactive",serverNow:t};
  return {status:"active",source:"instamojo",expiryMs:m.expiryMs,serverNow:t,leaseUntil:Math.min(m.expiryMs,t+MAX_LEASE)};
 };
}
