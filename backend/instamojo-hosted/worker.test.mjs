import test from "node:test";
import assert from "node:assert/strict";
import worker from "./worker.mjs";
const hit=(path,method="GET")=>worker.fetch(new Request("https://example.test"+path,{method}),{CHECKOUT_ENABLED:"true",WRITES_ENABLED:"true"});
test("health cannot be activated by environment",async()=>{const r=await hit("/health");assert.equal(r.status,200);assert.equal((await r.json()).checkoutEnabled,false);assert.equal(r.headers.get("Cache-Control"),"no-store");});
test("payment mutation routes remain disabled",async()=>{for(const p of ["orders","verify","webhook"]){const r=await hit("/instamojo/"+p,"POST");assert.equal(r.status,503);assert.equal((await r.json()).checkoutEnabled,false);}assert.equal((await hit("/instamojo/restore")).status,503);});
test("redirect cannot unlock membership",async()=>{const r=await hit("/instamojo/return?payment_status=Credit&payment_id=MOJO123");assert.equal(r.status,503);assert.ok(!(await r.text()).includes("MOJO123"));});
test("unknown and incorrect method",async()=>{assert.equal((await hit("/unknown")).status,404);assert.equal((await hit("/instamojo/orders")).status,405);});
