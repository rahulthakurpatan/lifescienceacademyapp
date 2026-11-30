const test=require("node:test"),assert=require("node:assert/strict");
const {PRODUCT,BASE,hash,assess}=require("./entitlement");
const now=Date.parse("2026-11-30T00:00:00Z"),expiry=now+365*86400000,uid="student";
const purchase=()=>({subscriptionState:"SUBSCRIPTION_STATE_ACTIVE",externalAccountIdentifiers:{obfuscatedExternalAccountId:hash(uid)},lineItems:[{productId:PRODUCT,offerDetails:{basePlanId:BASE},prepaidPlan:{},expiryTime:new Date(expiry).toISOString()}]});
test("active prepaid, expiry from Play and 30 day offline lease",()=>assert.deepEqual(assess(purchase(),uid,now),{status:"active",expiryMs:expiry,serverNowMs:now,leaseUntilMs:now+30*86400000}));
test("foreign user rejected",()=>assert.equal(assess(purchase(),"other",now).status,"mismatch"));
test("expired and revoked are inactive",()=>{assert.equal(assess(purchase(),uid,expiry).status,"inactive");const p=purchase();p.subscriptionState="SUBSCRIPTION_STATE_EXPIRED";assert.equal(assess(p,uid,now).status,"inactive")});
test("reject auto renewal or wrong plan",()=>{const p=purchase();p.lineItems[0].autoRenewingPlan={};assert.equal(assess(p,uid,now).status,"inactive");delete p.lineItems[0].autoRenewingPlan;p.lineItems[0].offerDetails.basePlanId="monthly";assert.equal(assess(p,uid,now).status,"inactive")});
test("lease cannot extend past expiry",()=>assert.equal(assess(purchase(),uid,expiry-1000).leaseUntilMs,expiry));
