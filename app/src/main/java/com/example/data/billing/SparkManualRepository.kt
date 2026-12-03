package com.example.data.billing

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID

internal data class SparkConfig(val enabled: Boolean, val upi: String, val whatsapp: String, val payee: String, val publicCheckout: Boolean = false) {
    val valid: Boolean get() = upi.matches(Regex("^[A-Za-z0-9._-]+@[A-Za-z0-9._-]+$")) &&
        whatsapp.matches(Regex("^91[0-9]{10}$")) && payee.isNotBlank()
}
internal data class SparkOrder(val uid: String, val email: String, val orderId: String, val status: String, val reference: String?)
internal class SparkManualRepository(context: Context, private val uid: String) {
    private val db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
    private val orders = db.collection("lsaPaymentRequests")
    private val grants = db.collection("lsaMemberships")
    private val refs = db.collection("lsaPaymentRefs")
    private val checks = db.collection("lsaLeaseChecks")
    private fun user() = Firebase.auth.currentUser?.takeIf { it.uid == uid && it.isEmailVerified && !it.email.isNullOrBlank() }
        ?: error("Sign in with a verified Google account.")
    private fun order(s: DocumentSnapshot): SparkOrder? {
        if (!s.exists()) return null
        return SparkOrder(s.id, s.getString("email").orEmpty(), s.getString("orderId").orEmpty(),
            s.getString("status").orEmpty(), s.getString("reference"))
    }
    suspend fun config(): SparkConfig {
        user()
        val s = db.collection("lsaPaymentConfig").document("current").get(Source.SERVER).await()
        return SparkConfig(s.getBoolean("enabled") == true,s.getString("upi").orEmpty(),s.getString("whatsapp").orEmpty(),s.getString("payee").orEmpty(),s.getBoolean("publicCheckout")==true)
    }
    suspend fun isPilotAllowed(): Boolean {
        val u=user()
        val s=db.collection("lsaPaymentPilots").document(uid).get(Source.SERVER).await()
        return s.getBoolean("enabled")==true && s.getString("email")==u.email
    }
    suspend fun current(): SparkOrder? { user(); return order(orders.document(uid).get(Source.SERVER).await()) }
    suspend fun isAdmin(): Boolean {
        val u = user()
        val s = db.collection("lsaAdmins").document(uid).get(Source.SERVER).await()
        return s.getBoolean("enabled") == true && s.getString("role") == "admin" && s.getString("email") == u.email
    }
    private suspend fun clock(): Timestamp {
        user()
        val ref = checks.document(uid)
        ref.set(mapOf("checkedAt" to FieldValue.serverTimestamp())).await()
        val s = ref.get(Source.SERVER).await()
        check(!s.metadata.hasPendingWrites() && !s.metadata.isFromCache)
        return s.getTimestamp("checkedAt") ?: error("Server clock unavailable.")
    }
    suspend fun lease(): VerifiedLease? {
        val now = clock().toDate().time
        val s = grants.document(uid).get(Source.SERVER).await()
        if (s.metadata.hasPendingWrites() || s.metadata.isFromCache) error("Online membership verification unavailable.")
        if (s.getString("status") != "active" || s.getString("uid") != uid || s.getString("source") != "manual_upi") return null
        val expiry = s.getTimestamp("expiryAt")?.toDate()?.time ?: return null
        return if (expiry > now) VerifiedLease(expiry,now,minOf(expiry,now+30L*86400000L)) else null
    }
    suspend fun create(): SparkOrder {
        check(!com.example.BuildConfig.DEBUG && com.example.BuildConfig.SPARK_CHECKOUT_ENABLED) { "Candidate build: no real payment." }
        val u = user(); val cfg = config(); check(cfg.enabled && cfg.valid && (cfg.publicCheckout || isPilotAllowed())) { "Checkout not available for this account." }
        val now = clock()
        val ref = orders.document(uid)
        val id = "LSA-"+UUID.randomUUID().toString()
        db.runTransaction { tx ->
            val s = tx.get(ref); val previous = order(s)
            val g = tx.get(grants.document(uid))
            check(g.getString("status") != "active" || (g.getTimestamp("expiryAt")?.compareTo(now) ?: 1) <= 0) { "Already active." }
            if (previous?.status !in listOf("created","reported")) {
                tx.set(ref,mapOf("uid" to uid,"email" to u.email!!,"orderId" to id,"amountPaise" to 29900,
                    "status" to "created","createdAt" to FieldValue.serverTimestamp()))
            }
            Unit
        }.await()
        return current() ?: error("Order unavailable.")
    }
    suspend fun report(orderId: String, reference: String) {
        check(com.example.BuildConfig.SPARK_CHECKOUT_ENABLED && !com.example.BuildConfig.DEBUG) { "Payment reporting disabled." }
        user(); check(reference.matches(Regex("^[0-9]{12}$"))) { "Enter the 12-digit UPI bank reference." }
        val ref = orders.document(uid)
        db.runTransaction { tx ->
            val o = order(tx.get(ref)) ?: error("Order unavailable.")
            check(o.orderId == orderId) { "Order changed." }
            if (o.status == "reported" && o.reference == reference) return@runTransaction Unit
            check(o.status == "created") { "Order already reviewed or reported." }
            tx.update(ref,mapOf("status" to "reported","reference" to reference,"reportedAt" to FieldValue.serverTimestamp()))
            Unit
        }.await()
    }
    suspend fun listOrders(): List<SparkOrder> {
        check(isAdmin()) { "Admin access denied." }
        return orders.orderBy("createdAt",Query.Direction.DESCENDING).limit(100).get(Source.SERVER).await().documents.mapNotNull(::order)
    }
    suspend fun review(o: SparkOrder, action: String, confirmed: Boolean) {
        check(com.example.BuildConfig.SPARK_CHECKOUT_ENABLED && !com.example.BuildConfig.DEBUG) { "Membership changes disabled in candidate." }
        check(isAdmin()) { "Admin access denied." }
        check(action in listOf("approve","reject","revoke"))
        if(action in listOf("approve","revoke")) check(confirmed) { "Verify the actual bank credit first." }
        val now = clock()
        val expiry = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { time=now.toDate(); add(Calendar.YEAR,1) }.time
        val orderRef=orders.document(o.uid); val grantRef=grants.document(o.uid)
        db.runTransaction { tx ->
            val actual=order(tx.get(orderRef)) ?: error("Order unavailable.")
            check(actual.orderId==o.orderId && actual.status==o.status && actual.reference==o.reference) { "Order changed; refresh." }
            val server=FieldValue.serverTimestamp()
            when(action) {
                "approve" -> {
                    val reference=actual.reference?.takeIf { it.matches(Regex("^[0-9]{12}$")) } ?: error("Invalid reference.")
                    check(actual.status=="reported")
                    val used=tx.get(refs.document(reference))
                    val old=tx.get(grantRef)
                    check(!used.exists()) { "Reference already used." }
                    check(old.getString("status")!="active" || (old.getTimestamp("expiryAt")?.compareTo(now) ?: 1)<=0) { "Membership already active." }
                    tx.set(refs.document(reference),mapOf("uid" to o.uid,"orderId" to o.orderId,"amountPaise" to 29900,"usedAt" to server,"verifiedBy" to uid))
                    tx.set(grantRef,mapOf("uid" to o.uid,"orderId" to o.orderId,"reference" to reference,"status" to "active",
                        "source" to "manual_upi","activatedAt" to server,"expiryAt" to Timestamp(expiry),"verifiedBy" to uid))
                    tx.update(orderRef,mapOf("status" to "approved","reviewedAt" to server,"reviewedBy" to uid))
                }
                "reject" -> {
                    check(actual.status in listOf("created","reported"))
                    tx.update(orderRef,mapOf("status" to "rejected","reviewedAt" to server,"reviewedBy" to uid))
                }
                "revoke" -> {
                    val old=tx.get(grantRef)
                    check(actual.status=="approved" && old.getString("orderId")==o.orderId && old.getString("status")=="active")
                    tx.update(grantRef,mapOf("status" to "revoked","revokedAt" to server,"revokedBy" to uid))
                    tx.update(orderRef,mapOf("status" to "revoked","revokedAt" to server,"revokedBy" to uid))
                }
            }
            Unit
        }.await()
    }
    suspend fun pay(context: Context, o: SparkOrder) {
        val cfg=config()
        check(cfg.publicCheckout || isPilotAllowed()) { "Checkout invitation unavailable." }
        check(current()?.let { it.orderId==o.orderId && it.status=="created" }==true) { "Order changed; refresh before paying." }
        check(!com.example.BuildConfig.DEBUG && com.example.BuildConfig.SPARK_CHECKOUT_ENABLED && cfg.enabled && cfg.valid && o.status=="created")
        val uri=Uri.Builder().scheme("upi").authority("pay").appendQueryParameter("pa",cfg.upi)
            .appendQueryParameter("pn",cfg.payee).appendQueryParameter("am","299.00").appendQueryParameter("cu","INR")
            .appendQueryParameter("tr",o.orderId).appendQueryParameter("tn","LSA annual membership").build()
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW,uri),"Pay with UPI"))
    }
    fun whatsapp(context: Context,cfg: SparkConfig,o: SparkOrder) {
        check(cfg.whatsapp.matches(Regex("^91[0-9]{10}$")) && o.status=="reported")
        val msg="Life Science Academy | Premium activation request\nEmail: "+o.email+"\nOrder: "+o.orderId+
            "\nAmount: INR 299\nUPI reference: "+o.reference+"\nPlease verify the bank credit and activate my 12-month membership."
        val uri=Uri.parse("https://wa.me/"+cfg.whatsapp).buildUpon().appendQueryParameter("text",msg).build()
        context.startActivity(Intent(Intent.ACTION_VIEW,uri))
    }
}
