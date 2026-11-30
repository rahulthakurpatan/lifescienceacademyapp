const {createHash}=require("node:crypto");
const PRODUCT="lsa_premium_annual", BASE="annual-prepaid";
const hash=s=>createHash("sha256").update(s).digest("hex");
function assess(p, uid, now) {
  if(p.externalAccountIdentifiers?.obfuscatedExternalAccountId!==hash(uid)) return {status:"mismatch"};
  if(p.testPurchase && process.env.ALLOW_PLAY_TEST_PURCHASES!=="true") return {status:"test-disabled"};
  const items=(p.lineItems||[]).filter(i=>i.productId===PRODUCT && i.offerDetails?.basePlanId===BASE && i.prepaidPlan && !i.autoRenewingPlan);
  const expiry=Math.max(0,...items.map(i=>Date.parse(i.expiryTime)||0));
  if(p.subscriptionState!=="SUBSCRIPTION_STATE_ACTIVE" || expiry<=now) return {status:"inactive"};
  return {status:"active",expiryMs:expiry,serverNowMs:now,leaseUntilMs:Math.min(expiry,now+30*86400000)};
}
module.exports={PRODUCT,BASE,hash,assess};
