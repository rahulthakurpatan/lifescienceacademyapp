import test from "node:test";import assert from "node:assert/strict";import {makeRedirectStore,lease,REDIRECT_PRICE_PAISE,redirectPricePaise,productionButton} from "./redirect-store.mjs";
const uid="student",id="a".repeat(32);function fixture(pricePaise=REDIRECT_PRICE_PAISE){let t=1796500000000;const docs=new Map(),snap=p=>({exists:docs.has(p),data:()=>docs.get(p)});const db={collection:c=>({doc:k=>({path:c+"/"+k,get:async()=>snap(c+"/"+k)})}),async runTransaction(fn){const changes=[];const r=await fn({get:async x=>snap(x.path),set:(x,v)=>changes.push([x.path,v]),update:(x,v)=>changes.push([x.path,{...docs.get(x.path),...v}])});for(const [p,v] of changes)docs.set(p,v);return r}};return {docs,store:makeRedirectStore(db,{now:()=>t,session:()=>id,pricePaise}),advance:ms=>t+=ms,now:()=>t}}
test("redirect grant is explicitly unverified, UID scoped, idempotent and 365 days",async()=>{const {store,now,docs}=fixture();await assert.rejects(store.finish(uid,id));assert.equal((await store.start(uid)).session,id);await assert.rejects(store.finish("other",id));const m=await store.finish(uid,id);assert.equal(m.paymentEvidence,"unverified_redirect");assert.equal(m.expectedAmountPaise,29900);assert.equal(m.expiryMs,now()+365*86400000);assert.deepEqual(await store.finish(uid,id),m);assert.equal(lease(m,now()).source,"payu-redirect");assert.equal(docs.size,2);await assert.rejects(store.start(uid));});
test("expired session does not activate",async()=>{const {store,advance}=fixture();await store.start(uid);advance(31*60000);await assert.rejects(store.finish(uid,id));assert.equal(await store.membership(uid),null)});
test("existing verified membership is not overwritten",async()=>{const {store,docs,now}=fixture();docs.set("payuLinkEntitlements/"+uid,{uid,status:"active",expiryMs:now()+10000});await assert.rejects(store.start(uid));assert.equal(docs.size,1)});

test("redirect price is configurable and payment link requires matching owner confirmation",async()=>{
 assert.equal(REDIRECT_PRICE_PAISE,29900);
 assert.equal(redirectPricePaise({}),29900);
 assert.equal(redirectPricePaise({PAYU_REDIRECT_PRICE_PAISE:"49900"}),49900);
 assert.equal(redirectPricePaise({PAYU_REDIRECT_PRICE_PAISE:"49.99"}),null);
 assert.equal(redirectPricePaise({PAYU_REDIRECT_PRICE_PAISE:"0"}),null);
 assert.equal(productionButton({}),null);
 assert.equal(productionButton({PAYU_PRODUCTION_BUTTON_URL:"https://u.payu.in/PAYUMN/fixture",PAYU_BUTTON_PRICE_CONFIRMED:"100"}),null);
 assert.equal(productionButton({PAYU_PRODUCTION_BUTTON_URL:"https://u.payu.in/PAYUMN/fixture",PAYU_BUTTON_PRICE_CONFIRMED:"29900"}),"https://u.payu.in/PAYUMN/fixture");
 assert.equal(productionButton({PAYU_PRODUCTION_BUTTON_URL:"https://u.payu.in/PAYUMN/fixture",PAYU_REDIRECT_PRICE_PAISE:"49900",PAYU_BUTTON_PRICE_CONFIRMED:"49900"}),"https://u.payu.in/PAYUMN/fixture");
 assert.equal(productionButton({PAYU_PRODUCTION_BUTTON_URL:"https://u.payu.in/PAYUMN/fixture",PAYU_REDIRECT_PRICE_PAISE:"49900",PAYU_BUTTON_PRICE_CONFIRMED:"29900"}),null);
 assert.equal(productionButton({PAYU_PRODUCTION_BUTTON_URL:"https://u.payu.in.evil.test/PAYUMN/fixture",PAYU_BUTTON_PRICE_CONFIRMED:"29900"}),null);
 const {store,docs}=fixture(49900);await store.start(uid);
 assert.equal(docs.get("payuRedirectSessions/"+uid).amountPaise,49900);
 assert.equal((await store.finish(uid,id)).expectedAmountPaise,49900);
});
