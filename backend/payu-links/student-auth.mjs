// Production-oriented identity adapter. No pilot UID or email allowlist.
// The trusted server must supply an Admin Auth instance for the same project.
// Admin verifyIdToken(token,true) checks signature, expiry, project, revocation and disabled account.
export const PROJECT="gen-lang-client-0931013854";
export function makeStudentAuth(adminAuth){
 if(typeof adminAuth?.verifyIdToken!=="function")throw Error("auth_unavailable");
 return async function authenticate(header){
  if(typeof header!=="string"||header.length>8192||!/^Bearer [A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+$/.test(header))throw Error("unauthorized");
  let p;try{p=await adminAuth.verifyIdToken(header.slice(7),true)}catch{throw Error("unauthorized")}
  if(p?.aud!==PROJECT||p.iss!=="https://securetoken.google.com/"+PROJECT||typeof p.uid!=="string"||!(/^[A-Za-z0-9_-]{1,128}$/).test(p.uid)||p.sub!==p.uid||p.email_verified!==true||typeof p.email!=="string"||!p.email||p.firebase?.sign_in_provider!=="google.com"||p.firebase?.tenant!==undefined)throw Error("unauthorized");
  // Never accept a UID from body, URL or client-supplied order.
  return Object.freeze({uid:p.uid});
 };
}
