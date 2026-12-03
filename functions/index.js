const {onRequest}=require("firebase-functions/v2/https");
const {initializeApp}=require("firebase-admin/app");
const {getAuth}=require("firebase-admin/auth");
const {getFirestore}=require("firebase-admin/firestore");
const {GoogleAuth}=require("google-auth-library");
const {PRODUCT,hash,assess}=require("./entitlement");
const {manualLease}=require("./manual-upi-logic");
const {manualHandler}=require("./manual-upi");
initializeApp();
const db=getFirestore("ai-studio-android-lifescie-0d2324f2-b312-4f96-8e28-d3cd0470cf1c");
const PACKAGE="com.aistudio.lifescienceacademy.kqvzbm";
const play=new GoogleAuth({scopes:["https://www.googleapis.com/auth/androidpublisher"]});
exports.verifyAnnualAccess=onRequest({region:"us-central1",maxInstances:5,timeoutSeconds:30},async(req,res)=>{
  res.set("Cache-Control","no-store");
  if(req.method!=="POST") return res.status(405).json({error:"method"});
  let uid;
  try { uid=(await getAuth().verifyIdToken((req.headers.authorization||"").replace(/^Bearer /,""),true)).uid; }
  catch { return res.status(401).json({error:"authentication"}); }
  const ref=db.collection("billingEntitlements").doc(uid);
  try {
    const saved=(await ref.get()).data();
    const supplied=req.body?.purchaseToken;
    if(supplied!==undefined && (typeof supplied!=="string" || supplied.length<10 || supplied.length>4096)) return res.status(400).json({error:"token"});
    const manualGrant=(await db.collection("manualEntitlements").doc(uid).get()).data();
    const manual=manualLease(manualGrant,Date.now());
    // Manual access does not require Google Play API permissions. New Play purchases still undergo Play verification.
    if(manual && !supplied && !saved?.token) return res.json(manual);
    const token=supplied||saved?.token;
    if(!token) {
      if(!manualGrant && process.env.MANUAL_UPI_ENABLED!=="true" && process.env.PAYMENTS_ENABLED!=="true") return res.status(503).json({error:"payments-not-enabled"});
      return res.json({status:"inactive"});
    }
    const client=await play.getClient();
    const path="https://androidpublisher.googleapis.com/androidpublisher/v3/applications/"+PACKAGE+"/purchases/";
    const encoded=encodeURIComponent(token);
    let purchase;
    try { purchase=(await client.request({url:path+"subscriptionsv2/tokens/"+encoded})).data; }
    catch(e) {
      if(!supplied && manual) return res.json(manual);
      if([404,410].includes(e.response?.status) && !supplied) return res.json({status:"inactive"});
      throw e;
    }
    const result=assess(purchase,uid,Date.now());
    if(result.status==="mismatch" || result.status==="test-disabled") return res.status(403).json({error:"purchase-account-or-test-policy"});
    if(result.status!=="active") {
      // An expired unrelated token must not replace the current active token.
      if(supplied && saved?.token && saved.token!==supplied) return res.status(409).json({error:"restore-current-purchase"});
      return res.json(manual||result);
    }
    const owner=db.collection("billingTokenOwners").doc(hash(token));
    await db.runTransaction(async tx=>{
      const [bound,existing]=await Promise.all([tx.get(owner),tx.get(ref)]);
      if(bound.exists && bound.data().uid!==uid) throw Error("owner mismatch");
      if(existing.exists && existing.data().expiryMs>result.expiryMs && existing.data().token!==token) throw Error("older token");
      tx.set(owner,{uid});
      tx.set(ref,{uid,token,expiryMs:result.expiryMs,verifiedAt:Date.now()});
    });
    // Only acknowledge after Play verification and account binding.
    if(purchase.acknowledgementState==="ACKNOWLEDGEMENT_STATE_PENDING"){
      await client.request({url:path+"subscriptions/"+PRODUCT+"/tokens/"+encoded+":acknowledge",method:"POST",data:{}});
    }
    return res.json(manual && manual.expiryMs>result.expiryMs?manual:result);
  } catch(e) {
    // Do not log purchase tokens, authorization headers, or upstream response payloads.
    console.error("Annual verification failure",e.response?.status||e.code||"internal");
    return res.status(503).json({error:"verification-unavailable"});
  }
});

exports.manualUpi=onRequest({region:"us-central1",maxInstances:3,timeoutSeconds:30},manualHandler(db,getAuth));
