// Minimal Firestore REST transaction adapter for existing SDK-shaped store.
import {DATABASE} from "./database.mjs";
const BASE="https://firestore.googleapis.com/v1/"+DATABASE+"/documents";
const PREFIX=DATABASE+"/documents/";
const safe=v=>typeof v==="string"&&/^[A-Za-z0-9_-]{1,128}$/.test(v);
const collections=new Set(["payuLinkOrders","payuLinkOpenOrders","payuLinkEntitlements","payuLinkPayments","payuLinkInvoiceOwners","lsaMemberships","payuLinkRateLimits","payuRedirectSessions","payuRedirectEntitlements"]);
const encode=v=>{
 if(typeof v==="string")return {stringValue:v};
 if(Number.isSafeInteger(v))return {integerValue:String(v)};
 if(typeof v==="boolean")return {booleanValue:v};
 throw Error("unsupported_field");
};
const decode=v=>{
 if(typeof v?.stringValue==="string")return v.stringValue;
 if(typeof v?.integerValue==="string"&&/^-?\d+$/.test(v.integerValue)&&Number.isSafeInteger(Number(v.integerValue)))return Number(v.integerValue);
 if(typeof v?.booleanValue==="boolean")return v.booleanValue;
 if(typeof v?.timestampValue==="string"&&Number.isFinite(Date.parse(v.timestampValue)))return {toMillis:()=>Date.parse(v.timestampValue)};
 throw Error("unsupported_field");
};
const fields=v=>Object.fromEntries(Object.entries(v).map(([k,x])=>{if(!safe(k))throw Error("invalid_field");return [k,encode(x)]}));
const snapshot=(name,d)=>{if(d&&d.name!==name)throw Error("document_mismatch");return {exists:!!d,data:()=>d?Object.fromEntries(Object.entries(d.fields??{}).map(([k,x])=>[k,decode(x)])):undefined}};
export function makeRestFirestore({accessToken,allowDiagnostics=false,transport=(url,init)=>globalThis.fetch(url,init)}){
 if(typeof accessToken!=="function")throw Error("store_unavailable");
 async function send(url,method="GET",body,allowMissing=false){
  const token=await accessToken();if(typeof token!=="string"||!token||/[\r\n]/.test(token))throw Error("store_unavailable");
  const res=await transport(url,{method,redirect:"error",headers:{Authorization:"Bearer "+token,Accept:"application/json","Content-Type":"application/json"},body:body===undefined?undefined:JSON.stringify(body),signal:AbortSignal.timeout(15000)});
  if(allowMissing&&res.status===404){await res.body?.cancel();return null}
  const raw=await res.text();if(raw.length>1048576)throw Error("store_response_too_large");
  const j=JSON.parse(raw);
  if(!res.ok){if(j?.error?.status==="ABORTED")throw Error("transaction_aborted");throw Error("store_unavailable")}
  return j;
 }
 const owned=new WeakSet();
 const assertRef=r=>{if(!owned.has(r))throw Error("invalid_reference");return r};
 function collection(c){
  if(!collections.has(c)&&!(allowDiagnostics===true&&c==="payuLinkDiagnostics"))throw Error("invalid_collection");
  return {doc(k){if(!safe(k))throw Error("invalid_id");const path=c+"/"+k,name=PREFIX+path;
   const r={name,path,get:async()=>snapshot(name,await send(BASE+"/"+path,"GET",undefined,true))};owned.add(r);return Object.freeze(r);
  }};
 }
 async function runTransaction(fn){
  for(let attempt=0;attempt<3;attempt++){
   const start=await send(BASE+":beginTransaction","POST",{options:{readWrite:{}}}),transaction=start?.transaction;
   if(typeof transaction!=="string"||!transaction)throw Error("invalid_transaction");
   const writes=[],seen=new Set();let writing=false,commitStarted=false;
   const add=(r,data,kind)=>{
    assertRef(r);if(r.path.startsWith("lsaMemberships/"))throw Error("legacy_read_only");
    if(seen.has(r.name))throw Error("duplicate_write");seen.add(r.name);writing=true;
    const update={name:r.name,fields:fields(data)},w={update};
    if(kind==="create")w.currentDocument={exists:false};
    if(kind==="update"){w.currentDocument={exists:true};w.updateMask={fieldPaths:Object.keys(data)}}
    writes.push(w);
   };
   const tx={
    async get(r){assertRef(r);if(writing)throw Error("read_after_write");const d=await send(BASE+"/"+r.path+"?transaction="+encodeURIComponent(transaction),"GET",undefined,true);return snapshot(r.name,d)},
    create:(r,d)=>add(r,d,"create"),set:(r,d)=>add(r,d,"set"),update:(r,d)=>add(r,d,"update"),
    deleteDiagnostic(r){assertRef(r);if(allowDiagnostics!==true||!r.path.startsWith("payuLinkDiagnostics/")||seen.has(r.name))throw Error("invalid_reference");seen.add(r.name);writing=true;writes.push({delete:r.name,currentDocument:{exists:true}})}
   };
   try{
    const result=await fn(tx);
    if(!writes.length){await send(BASE+":rollback","POST",{transaction});return result}
    commitStarted=true;const c=await send(BASE+":commit","POST",{transaction,writes});
    if(!Array.isArray(c?.writeResults)||c.writeResults.length!==writes.length)throw Error("commit_outcome_unknown");
    return result;
   }catch(e){
    // Retry explicit ABORTED only. Ambiguous commit/network failure is never retried blindly.
    if(!commitStarted||e?.message==="transaction_aborted"){try{await send(BASE+":rollback","POST",{transaction})}catch{}}
    if(e?.message==="transaction_aborted"&&attempt<2)continue;
    throw e;
   }
  }
  throw Error("transaction_aborted");
 }
 return Object.freeze({collection,runTransaction});
}
