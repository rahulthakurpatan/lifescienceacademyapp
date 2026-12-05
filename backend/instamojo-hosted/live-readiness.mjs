// Read-only authentication preflight; no order creation or charge.
const URL = "https://www.instamojo.com/api/1.1/payment-requests/?page=1&limit=1";
export async function checkLiveApi(env, transport = fetch) {
  const key = env?.INSTAMOJO_API_KEY, token = env?.INSTAMOJO_AUTH_TOKEN, salt = env?.INSTAMOJO_SALT;
  if (![key,token,salt].every(v=>typeof v==="string" && v.trim()!=="" && v===v.trim() && !/[\r\n]/.test(v))) {
    return {status:"configuration_missing_or_invalid",checkoutEnabled:false};
  }
  try {
    const r=await transport(URL,{method:"GET",redirect:"error",headers:{"X-Api-Key":key,"X-Auth-Token":token,"Accept":"application/json"},signal:AbortSignal.timeout(10000)});
    // Discard potentially personal payment history; never return the body.
    if(r.body) await r.body.cancel().catch(()=>{});
    return {status:r.status===200?"authentication_read_passed":r.status===401||r.status===403?"authentication_or_permission_failed":"provider_unavailable_or_unexpected",httpStatus:r.status,checkoutEnabled:false};
  } catch {
    return {status:"network_or_provider_error",checkoutEnabled:false};
  }
}
