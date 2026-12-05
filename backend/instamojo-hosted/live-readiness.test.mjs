import test from "node:test";
import assert from "node:assert/strict";
import {checkLiveApi} from "./live-readiness.mjs";
const fixture={INSTAMOJO_API_KEY:"fixture-key",INSTAMOJO_AUTH_TOKEN:"fixture-token",INSTAMOJO_SALT:"fixture-salt"};
test("read-only, fixed production destination, no redirects, no personal response body",async()=>{
  const result=await checkLiveApi(fixture,async(url,opts)=>{
    assert.equal(url,"https://www.instamojo.com/api/1.1/payment-requests/?page=1&limit=1");
    assert.equal(opts.method,"GET");assert.equal(opts.redirect,"error");
    assert.equal(opts.headers["X-Api-Key"],fixture.INSTAMOJO_API_KEY);
    return new Response("private fixture data",{status:200});
  });
  assert.deepEqual(result,{status:"authentication_read_passed",httpStatus:200,checkoutEnabled:false});
});
test("missing secret never calls provider",async()=>{let called=false;const result=await checkLiveApi({},async()=>{called=true;});assert.equal(called,false);assert.equal(result.checkoutEnabled,false);});
test("reject provider denial and exceptions without leaking errors",async()=>{
 for(const status of [401,403,500]) {const result=await checkLiveApi(fixture,async()=>new Response(null,{status}));assert.equal(result.checkoutEnabled,false);assert.notEqual(result.status,"authentication_read_passed");}
 assert.deepEqual(await checkLiveApi(fixture,async()=>{throw Error("fixture-secret");}),{status:"network_or_provider_error",checkoutEnabled:false});
});
