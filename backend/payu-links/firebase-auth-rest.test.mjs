import test from "node:test";
import assert from "node:assert/strict";
import {generateKeyPairSync,sign} from "node:crypto";
import {makeFirebaseAuth} from "./firebase-auth-rest.mjs";
import {makeStudentAuth,PROJECT} from "./student-auth.mjs";
const {privateKey,publicKey}=generateKeyPairSync("rsa",{modulusLength:2048});
const t=1800000000;
const claims={sub:"student_1",aud:PROJECT,iss:"https://securetoken.google.com/"+PROJECT,iat:t-10,auth_time:t-20,exp:t+3600,email:"student@example.com",email_verified:true,firebase:{sign_in_provider:"google.com"}};
const enc=x=>Buffer.from(JSON.stringify(x)).toString("base64url");
function token(overrides={},head={alg:"RS256",kid:"fixture"}){const data=enc(head)+"."+enc({...claims,...overrides});return data+"."+sign("RSA-SHA256",Buffer.from(data),privateKey).toString("base64url")}
function setup(user={}){let calls=0;const a=makeFirebaseAuth({now:()=>t*1000,accessToken:async()=>"fixture",parseCertificate:()=>publicKey,transport:async(url,init)=>{
 calls++;if(url.includes("/metadata/x509/"))return Response.json({fixture:"fixture-cert"});
 assert.equal(url,"https://identitytoolkit.googleapis.com/v1/projects/"+PROJECT+"/accounts:lookup");
 assert.deepEqual(JSON.parse(init.body),{localId:["student_1"]});
 return Response.json({users:[{localId:"student_1",validSince:String(t-100),emailVerified:true,email:claims.email,providerUserInfo:[{providerId:"google.com"}],...user}]});
 }});return {auth:makeStudentAuth(a),calls:()=>calls}}
test("accepts signed same-project Google identity and avoids repeated lookup in same request",async()=>{const s=setup(),h="Bearer "+token();assert.deepEqual(await s.auth(h),{uid:"student_1"});assert.deepEqual(await s.auth(h),{uid:"student_1"});assert.equal(s.calls(),2)});
test("rejects revoked, disabled, email mismatch and removed provider",async()=>{for(const u of [{validSince:String(t-19)},{disabled:true},{email:"other@example.com"},{providerUserInfo:[]}])await assert.rejects(setup(u).auth("Bearer "+token()),/unauthorized/)});
test("rejects invalid audience, expiry, signature and algorithm",async()=>{for(const v of [token({aud:"other"}),token({exp:t}),token({}, {alg:"none",kid:"fixture"}),token().replace(/\.[^.]+$/,".AAAA")])await assert.rejects(setup().auth("Bearer "+v),/unauthorized/)});
