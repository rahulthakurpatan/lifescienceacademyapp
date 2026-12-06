import test from "node:test";
import assert from "node:assert/strict";
import {generateKeyPairSync,verify} from "node:crypto";
import {makeGoogleAccessToken} from "./google-oauth.mjs";
const {privateKey,publicKey}=generateKeyPairSync("rsa",{modulusLength:2048});
const pem=privateKey.export({type:"pkcs8",format:"pem"}).toString();
const email="fixture@example-project.iam.gserviceaccount.com";
test("signs scoped OAuth assertion, caches and refreshes without duplicate calls",async()=>{
 let calls=0,clock=1800000000000;
 const access=makeGoogleAccessToken({clientEmail:email,privateKey:pem,keyId:"fixture",now:()=>clock,transport:async(url,init)=>{
  calls++;assert.equal(url,"https://oauth2.googleapis.com/token");assert.equal(init.redirect,"error");
  assert.equal(init.body.get("grant_type"),"urn:ietf:params:oauth:grant-type:jwt-bearer");
  const [h,p,s]=init.body.get("assertion").split(".");
  assert.equal(verify("RSA-SHA256",Buffer.from(h+"."+p),publicKey,Buffer.from(s,"base64url")),true);
  const head=JSON.parse(Buffer.from(h,"base64url"));const claims=JSON.parse(Buffer.from(p,"base64url"));
  assert.equal(head.alg,"RS256");assert.equal(head.kid,"fixture");assert.equal(claims.iss,email);assert.equal(claims.aud,url);assert.equal(claims.exp-claims.iat,3600);
  assert.equal(claims.scope,"https://www.googleapis.com/auth/datastore https://www.googleapis.com/auth/identitytoolkit");
  return Response.json({access_token:"fixture-"+calls,token_type:"Bearer",expires_in:3600});
 }});
 assert.deepEqual(await Promise.all([access(),access()]),["fixture-1","fixture-1"]);assert.equal(calls,1);
 clock+=3541000;assert.equal(await access(),"fixture-2");assert.equal(calls,2);
});
test("rejects invalid secrets, sanitized provider failure, then retries on later call",async()=>{
 assert.throws(()=>makeGoogleAccessToken({clientEmail:email,privateKey:"not a key"}),/oauth_configuration_invalid/);
 let calls=0;
 const access=makeGoogleAccessToken({clientEmail:email,privateKey:pem,transport:async()=>{
  calls++;return calls===1?new Response("private diagnostic",{status:403}):Response.json({access_token:"fixture",token_type:"Bearer",expires_in:3600});
 }});
 await assert.rejects(access(),{message:"oauth_unavailable"});
 assert.equal(await access(),"fixture");
});
test("rejects malformed or expired token response",async()=>{
 const access=makeGoogleAccessToken({clientEmail:email,privateKey:pem,transport:async()=>Response.json({access_token:"bad token",token_type:"Bearer",expires_in:10})});
 await assert.rejects(access(),{message:"oauth_unavailable"});
});
