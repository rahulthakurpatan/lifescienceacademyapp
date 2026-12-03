const AMOUNT_PAISE = 29900;
const DAY = 86400000;
function normalizeReference(value) {
  const ref = typeof value === "string" ? value.trim() : "";
  if (!/^[0-9]{12}$/.test(ref)) throw new Error("invalid-reference");
  return ref;
}
function annualExpiry(now) {
  const d = new Date(now);
  const month = d.getUTCMonth();
  d.setUTCFullYear(d.getUTCFullYear() + 1);
  if (d.getUTCMonth() !== month) d.setUTCDate(0);
  return d.getTime();
}
function manualLease(grant, now) {
  if (!grant || grant.status !== "active" || !Number.isSafeInteger(grant.expiryMs) || grant.expiryMs <= now) return null;
  return {status:"active", expiryMs:grant.expiryMs, serverNowMs:now, leaseUntilMs:Math.min(grant.expiryMs, now+30*DAY)};
}
function isAdmin(identity, configuredEmail) {
  return !!configuredEmail && identity.email_verified === true && identity.email === configuredEmail && identity.lsaAdmin === true;
}
module.exports = {AMOUNT_PAISE, normalizeReference, annualExpiry, manualLease, isAdmin};
