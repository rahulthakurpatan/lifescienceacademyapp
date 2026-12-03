const {randomUUID}=require("node:crypto");
const {AMOUNT_PAISE,normalizeReference,annualExpiry,manualLease,isAdmin}=require("./manual-upi-logic");
const {hash}=require("./entitlement");
function failure(code,status=400){const e=new Error(code);e.publicCode=code;e.httpStatus=status;throw e;}
function refId(s){if(typeof s!=="string"||!/^LSA-[a-f0-9-]{36}$/.test(s)) failure("invalid-order");return s;}
function publicOrder(d){if(!d)return null;return {orderId:d.orderId,status:d.status,amountPaise:d.amountPaise,createdMs:d.createdMs,reference:d.reference||null,expiryMs:d.expiryMs||null};}
function paymentConfig(){
  const upi=process.env.MANUAL_UPI_VPA||"", whatsapp=process.env.MANUAL_UPI_WHATSAPP||"";
  if(process.env.MANUAL_UPI_ENABLED!=="true"||! /^[a-zA-Z0-9._-]+@[a-zA-Z0-9._-]+$/.test(upi)||! /^91[0-9]{10}$/.test(whatsapp)) return null;
  return {upi,whatsapp,payee:"Life Science Academy",amountPaise:AMOUNT_PAISE};
}
function manualHandler(db,getAuth){
  const orders=db.collection("manualUpiOrders"), pointers=db.collection("manualUpiCurrent"), grants=db.collection("manualEntitlements"), refs=db.collection("manualUpiReferences");
  return async(req,res)=>{
    res.set("Cache-Control","no-store");
    if(req.method!=="POST") return res.status(405).json({error:"method"});
    let identity;
    try{identity=await getAuth().verifyIdToken((req.headers.authorization||"").replace(/^Bearer /,""),true);}catch{return res.status(401).json({error:"authentication"});}
    if(!identity.email_verified||!identity.email) return res.status(403).json({error:"verified-email-required"});
    const uid=identity.uid, body=req.body||{}, action=body.action;
    try{
      if(action==="status"){
        const ptr=(await pointers.doc(uid).get()).data();
        const order=ptr?(await orders.doc(ptr.orderId).get()).data():null;
        const grant=(await grants.doc(uid).get()).data();
        return res.json({order:publicOrder(order),entitlement:manualLease(grant,Date.now()),checkoutAvailable:!!paymentConfig()});
      }
      if(action==="create"){
        const cfg=paymentConfig();if(!cfg) failure("checkout-disabled",503);
        const order=await db.runTransaction(async tx=>{
          const pointer=pointers.doc(uid), grantRef=grants.doc(uid);
          const [p,g]=await Promise.all([tx.get(pointer),tx.get(grantRef)]);
          if(manualLease(g.data(),Date.now())) failure("already-active",409);
          if(p.exists){
            const old=(await tx.get(orders.doc(p.data().orderId))).data();
            if(old&&["created","reported"].includes(old.status)) return old;
          }
          const orderId="LSA-"+randomUUID(), d={orderId,uid,email:identity.email,amountPaise:AMOUNT_PAISE,status:"created",createdMs:Date.now()};
          tx.create(orders.doc(orderId),d);tx.set(pointer,{orderId});return d;
        });
        return res.json({order:publicOrder(order),payment:order.status==="created"?cfg:null});
      }
      if(action==="report"){
        const orderId=refId(body.orderId);let reference;
        try{reference=normalizeReference(body.reference);}catch{failure("invalid-reference");}
        const order=await db.runTransaction(async tx=>{
          const doc=orders.doc(orderId), s=await tx.get(doc), d=s.data();
          if(!d||d.uid!==uid)failure("order-not-found",404);
          if(d.status==="reported"&&d.reference===reference)return d;
          if(d.status!=="created")failure("order-not-editable",409);
          const updated={status:"reported",reference,reportedMs:Date.now()};tx.update(doc,updated);return {...d,...updated};
        });
        return res.json({order:publicOrder(order),whatsapp:process.env.MANUAL_UPI_WHATSAPP||null});
      }
      if(!["adminList","approve","reject","revoke"].includes(action)) failure("invalid-action");
      if(!isAdmin(identity,process.env.MANUAL_ADMIN_EMAIL))failure("admin-required",403);
      if(action==="adminList"){
        const s=await orders.orderBy("createdMs","desc").limit(100).get();
        return res.json({orders:s.docs.map(x=>({...publicOrder(x.data()),email:x.data().email,uid:x.data().uid}))});
      }
      const orderId=refId(body.orderId);
      if(action==="approve"&&body.bankCreditConfirmed!==true)failure("bank-credit-confirmation-required");
      const result=await db.runTransaction(async tx=>{
        const doc=orders.doc(orderId), s=await tx.get(doc), d=s.data();
        if(!d)failure("order-not-found",404);
        if(action==="reject"){
          if(!["created","reported"].includes(d.status))failure("order-not-editable",409);
          tx.update(doc,{status:"rejected",reviewedBy:uid,reviewedMs:Date.now()});return {status:"rejected"};
        }
        const grantRef=grants.doc(d.uid), g=(await tx.get(grantRef)).data();
        if(action==="revoke"){
          if(d.status!=="approved"||g?.orderId!==orderId)failure("not-current-grant",409);
          tx.update(doc,{status:"revoked",revokedBy:uid,revokedMs:Date.now()});tx.update(grantRef,{status:"revoked",revokedMs:Date.now()});return {status:"revoked"};
        }
        if(d.status==="approved")return {status:"approved",expiryMs:d.expiryMs};
        if(d.status!=="reported"||d.amountPaise!==AMOUNT_PAISE)failure("order-not-reported",409);
        let reference;try{reference=normalizeReference(d.reference);}catch{failure("invalid-reference");}
        const ref=refs.doc(hash(reference)), used=await tx.get(ref);
        if(used.exists)failure("reference-already-used",409);
        const now=Date.now();if(manualLease(g,now))failure("already-active",409);
        const expiryMs=annualExpiry(now);
        tx.create(ref,{orderId,uid:d.uid,usedMs:now});
        tx.set(grantRef,{uid:d.uid,orderId,status:"active",source:"manual_upi",expiryMs,activatedMs:now,verifiedBy:uid});
        tx.update(doc,{status:"approved",expiryMs,reviewedBy:uid,reviewedMs:now});
        return {status:"approved",expiryMs};
      });
      return res.json(result);
    }catch(e){
      if(e.publicCode)return res.status(e.httpStatus).json({error:e.publicCode});
      console.error("Manual UPI request failed",e.code||"internal");return res.status(503).json({error:"request-unavailable"});
    }
  };
}
module.exports={manualHandler};
