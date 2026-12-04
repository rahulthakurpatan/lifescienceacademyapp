import test from "node:test";
import assert from "node:assert/strict";
import { webcrypto, generateKeyPairSync, sign } from "node:crypto";
import { makeFirebaseVerifier } from "./firebase-auth.mjs";
if (!globalThis.crypto) globalThis.crypto=webcrypto;
if (!globalThis.atob) globalThis.atob=s=>Buffer.from(s,"base64").toString("binary");
const {privateKey,publicKey}=generateKeyPairSync("rsa",{modulusLength:2048});
const jwk={...publicKey.export({format:"jwk"}),kid:"test-key",alg:"RS256",use:"sig"};
const clock=1796380000;
const claims={aud:"gen-lang-client-0931013854",iss:"https://securetoken.google.com/gen-lang-client-0931013854",sub:"test-user",iat:clock-30,exp:clock+3600,auth_time:clock-100,email:"test@example.com",email_verified:true,firebase:{sign_in_provider:"google.com"}};
const enc=x=>Buffer.from(JSON.stringify(x)).toString("base64url");
function token(p=claims,h={alg:"RS256",kid:"test-key"}) {
  const msg=enc(h)+"."+enc(p);
  return "Bearer "+msg+"."+sign("RSA-SHA256",Buffer.from(msg),privateKey).toString("base64url");
}
const verify=makeFirebaseVerifier({getKeys:async()=>[jwk],now:()=>clock});
test("valid signed project token",async()=>assert.deepEqual(await verify(token()),{uid:"test-user",email:"test@example.com"}));
test("unverified email not trusted",async()=>assert.deepEqual(await verify(token({...claims,email_verified:false})),{uid:"test-user",email:null}));
const invalid=[
 ["wrong project",()=>token({...claims,aud:"other-project"})],
 ["wrong issuer",()=>token({...claims,iss:"https://example.com"})],
 ["expired",()=>token({...claims,exp:clock})],
 ["future issued",()=>token({...claims,iat:clock+1})],
 ["future auth time",()=>token({...claims,auth_time:clock+1})],
 ["empty subject",()=>token({...claims,sub:""})],
 ["unknown key",()=>token(claims,{alg:"RS256",kid:"unknown"})],
 ["unexpected algorithm",()=>token(claims,{alg:"HS256",kid:"test-key"})],
 ["anonymous account",()=>token({...claims,firebase:{sign_in_provider:"anonymous"}})],
 ["tenant token",()=>token({...claims,firebase:{sign_in_provider:"google.com",tenant:"other"}})],
 ["tampered claims",()=>{const [h,p,s]=token().split(".");return h+"."+enc({...claims,sub:"someone-else"})+"."+s;}],
 ["missing token",()=>null]
];
for(const [name,make] of invalid)test(name,async()=>assert.rejects(verify(make())));
