const {before,after,beforeEach,test}=require("node:test");
const fs=require("node:fs");
const path=require("node:path");
const assert=require("node:assert/strict");
const {initializeTestEnvironment,assertFails,assertSucceeds}=require("@firebase/rules-unit-testing");
const {doc,getDoc,setDoc,updateDoc,writeBatch,serverTimestamp,Timestamp}=require("firebase/firestore");
let env;
const adminId="owner-admin", studentId="student-1", otherId="student-2";
const email=id=>id+"@example.test";
const client=id=>env.authenticatedContext(id,{email:email(id),email_verified:true}).firestore();
const orderId=n=>"LSA-00000000-0000-4000-8000-00000000000"+n;
const order=(uid,n)=>({uid,email:email(uid),orderId:orderId(n),amountPaise:29900,status:"created",createdAt:serverTimestamp()});
const orderDoc=(db,uid)=>doc(db,"lsaPaymentRequests",uid);
const grantDoc=(db,uid)=>doc(db,"lsaMemberships",uid);
const refDoc=(db,ref)=>doc(db,"lsaPaymentRefs",ref);
before(async()=>{env=await initializeTestEnvironment({projectId:"demo-lsa-spark",firestore:{rules:fs.readFileSync(path.resolve(__dirname,"../../docs/firestore-spark-stage4-release.rules"),"utf8")}});});
after(async()=>{if(env)await env.cleanup();});
beforeEach(async()=>{
 await env.clearFirestore();
 await env.withSecurityRulesDisabled(async c=>{
 const db=c.firestore();
 await setDoc(doc(db,"lsaAdmins",adminId),{email:email(adminId),role:"admin",enabled:true});
 await setDoc(doc(db,"lsaPaymentConfig","current"),{enabled:true,upi:"demo@example",whatsapp:"910000000000",payee:"Example"});
 for(const id of [studentId,otherId]) await setDoc(doc(db,"lsaPaymentPilots",id),{enabled:true,email:email(id)});
 });
});
async function report(uid,n,ref="123456789012"){
 const db=client(uid);await assertSucceeds(setDoc(orderDoc(db,uid),order(uid,n)));
 await assertSucceeds(updateDoc(orderDoc(db,uid),{status:"reported",reference:ref,reportedAt:serverTimestamp()}));
}
function approval(db,uid,n,ref="123456789012",opts={}){
 const b=writeBatch(db);
 const stamp=serverTimestamp();
 if(!opts.omitGrant)b.set(grantDoc(db,uid),{uid,orderId:orderId(n),reference:ref,status:"active",source:"manual_upi",activatedAt:stamp,expiryAt:Timestamp.fromMillis(Date.now()+(opts.days||365)*86400000),verifiedBy:opts.actor||adminId});
 if(!opts.omitRef)b.set(refDoc(db,ref),{uid,orderId:orderId(n),amountPaise:29900,usedAt:stamp,verifiedBy:opts.actor||adminId});
 b.update(orderDoc(db,uid),{status:"approved",reviewedAt:stamp,reviewedBy:opts.actor||adminId});return b.commit();
}
test("student cannot create allowlist or change own premium, nor read another member",async()=>{
 const db=client(studentId);
 await assertFails(setDoc(doc(db,"lsaAdmins",studentId),{role:"admin",enabled:true,email:email(studentId)}));
 await assertFails(setDoc(grantDoc(db,studentId),{status:"active"}));
 await assertFails(getDoc(grantDoc(db,otherId)));
 await assertSucceeds(getDoc(doc(db,"lsaAdmins",studentId)));
 await assertFails(getDoc(doc(db,"lsaAdmins",adminId)));
});
test("checkout configuration disabled blocks new orders and student cannot change config",async()=>{
 const db=client(studentId);
 await assertFails(updateDoc(doc(db,"lsaPaymentConfig","current"),{enabled:false}));
 await env.withSecurityRulesDisabled(async c=>updateDoc(doc(c.firestore(),"lsaPaymentConfig","current"),{enabled:false}));
 await assertFails(setDoc(orderDoc(db,studentId),order(studentId,1)));
});
test("student order uses exact price, owner, and reference format",async()=>{
 const db=client(studentId);
 await assertFails(setDoc(orderDoc(db,studentId),{...order(studentId,1),amountPaise:1}));
 await assertFails(setDoc(orderDoc(db,otherId),order(otherId,2)));
 await assertSucceeds(setDoc(orderDoc(db,studentId),order(studentId,1)));
 await assertFails(updateDoc(orderDoc(db,studentId),{status:"reported",reference:"123",reportedAt:serverTimestamp()}));
 await assertSucceeds(updateDoc(orderDoc(db,studentId),{status:"reported",reference:"123456789012",reportedAt:serverTimestamp()}));
 await assertFails(updateDoc(orderDoc(db,studentId),{status:"approved",reviewedAt:serverTimestamp(),reviewedBy:studentId}));
 await assertFails(getDoc(orderDoc(client(otherId),studentId)));
});
test("approval is admin-only, atomic and bounded to annual expiry",async()=>{
 await report(studentId,1);
 const db=client(adminId);
 await assertFails(approval(client(studentId),studentId,1,"123456789012",{actor:studentId}));
 await assertFails(approval(db,studentId,1,"123456789012",{omitRef:true}));
 await assertFails(approval(db,studentId,1,"123456789012",{omitGrant:true}));
 await assertFails(approval(db,studentId,1,"123456789012",{days:730}));
 await assertSucceeds(approval(db,studentId,1));
 const g=await assertSucceeds(getDoc(grantDoc(client(studentId),studentId)));
 assert.equal(g.data().status,"active");
 await assertFails(updateDoc(grantDoc(client(studentId),studentId),{expiryAt:Timestamp.fromMillis(Date.now()+730*86400000)}));
});
test("reference is immutable and cannot activate a second account",async()=>{
 await report(studentId,1);await assertSucceeds(approval(client(adminId),studentId,1));
 await report(otherId,2);
 await assertFails(approval(client(adminId),otherId,2));
 await assertFails(updateDoc(refDoc(client(adminId),"123456789012"),{uid:otherId}));
});
test("revocation needs both records in same transaction; reference remains",async()=>{
 await report(studentId,1);const db=client(adminId);await assertSucceeds(approval(db,studentId,1));
 const update={status:"revoked",revokedAt:serverTimestamp(),revokedBy:adminId};
 await assertFails(updateDoc(grantDoc(db,studentId),update));
 const b=writeBatch(db);b.update(grantDoc(db,studentId),update);b.update(orderDoc(db,studentId),update);
 await assertSucceeds(b.commit());assert.equal((await getDoc(refDoc(db,"123456789012"))).data().uid,studentId);
});
test("server-clock record must belong to caller and use request time",async()=>{
 const db=client(studentId);
 await assertFails(setDoc(doc(db,"lsaLeaseChecks",studentId),{checkedAt:Timestamp.fromMillis(1)}));
 await assertFails(setDoc(doc(db,"lsaLeaseChecks",otherId),{checkedAt:serverTimestamp()}));
 await assertSucceeds(setDoc(doc(db,"lsaLeaseChecks",studentId),{checkedAt:serverTimestamp()}));
});

test("uninvited or mismatched-email users cannot open checkout or self-invite",async()=>{
 const id="uninvited",db=client(id);
 await assertSucceeds(getDoc(doc(db,"lsaPaymentPilots",id)));
 await assertFails(setDoc(doc(db,"lsaPaymentPilots",id),{enabled:true,email:email(id)}));
 await assertFails(setDoc(orderDoc(db,id),order(id,3)));
 await assertFails(getDoc(doc(db,"lsaPaymentPilots",studentId)));
 await env.withSecurityRulesDisabled(async c=>setDoc(doc(c.firestore(),"lsaPaymentPilots",id),{enabled:true,email:"wrong@example.test"}));
 await assertFails(setDoc(orderDoc(db,id),order(id,3)));
});
test("disable checkout and invitation still permits reporting an already-created order",async()=>{
 const db=client(studentId);
 await assertSucceeds(setDoc(orderDoc(db,studentId),order(studentId,1)));
 await env.withSecurityRulesDisabled(async c=>{const d=c.firestore();await updateDoc(doc(d,"lsaPaymentConfig","current"),{enabled:false});await updateDoc(doc(d,"lsaPaymentPilots",studentId),{enabled:false});});
 await assertSucceeds(updateDoc(orderDoc(db,studentId),{status:"reported",reference:"123456789012",reportedAt:serverTimestamp()}));
 await assertFails(setDoc(orderDoc(client(otherId),otherId),order(otherId,2)));
});

test("public mode requires explicit enable plus verified student and never allows self-grant",async()=>{
 const uid="new-public-student",db=client(uid);
 await assertFails(setDoc(orderDoc(db,uid),order(uid,4)));
 await assertFails(updateDoc(doc(db,"lsaPaymentConfig","current"),{publicCheckout:true}));
 await env.withSecurityRulesDisabled(async c=>updateDoc(doc(c.firestore(),"lsaPaymentConfig","current"),{publicCheckout:true}));
 const unverified=env.authenticatedContext(uid,{email:email(uid),email_verified:false}).firestore();
 await assertFails(setDoc(orderDoc(unverified,uid),order(uid,4)));
 await assertSucceeds(setDoc(orderDoc(db,uid),order(uid,4)));
 await assertFails(setDoc(grantDoc(db,uid),{status:"active"}));
 await env.withSecurityRulesDisabled(async c=>updateDoc(doc(c.firestore(),"lsaPaymentConfig","current"),{enabled:false}));
 const another="new-public-student-2";await assertFails(setDoc(orderDoc(client(another),another),order(another,5)));
});
