package com.example.data.billing

import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import java.util.concurrent.TimeUnit

internal class PayuLinksClient(private val uid: String) {
    private val origin = BuildConfig.PAYU_LINKS_ORIGIN.toHttpUrlOrNull()?.takeIf {
        it.isHttps && it.encodedPath == "/" && it.query == null && it.fragment == null &&
            it.username.isEmpty() && it.password.isEmpty() && it.port == 443
    }
    val configured: Boolean get() = BuildConfig.PAYU_LINKS && origin != null
    var expectedPricePaise: Int? = null
        private set
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS).callTimeout(25, TimeUnit.SECONDS).build()
    private suspend fun call(path: String, post: Boolean = false, authenticated: Boolean = true, payload: String = "{}"): JSONObject =
        withContext(Dispatchers.IO) {
            check(configured && !BuildConfig.DEBUG) { "Payment service unavailable." }
            val url = requireNotNull(origin).newBuilder().encodedPath(path).build()
            val b = Request.Builder().url(url).header("Accept", "application/json").header("Cache-Control", "no-store")
            if (authenticated) {
                val user = Firebase.auth.currentUser ?: error("Sign in required.")
                check(user.uid == uid && user.isEmailVerified)
                val token = user.getIdToken(false).await().token ?: error("Sign in required.")
                b.header("Authorization", "Bearer $token")
            }
            if (post) b.post(payload.toRequestBody("application/json".toMediaType()))
            client.newCall(b.build()).execute().use { response ->
                val body = response.peekBody(65537).string()
                check(body.length <= 65536)
                if (!response.isSuccessful) {
                    val code = runCatching { JSONObject(body).optString("error") }.getOrDefault("")
                    error(when(code) {
                        "provider_http_403" -> "Checkout is temporarily unavailable."
                        "already_active" -> "Access already active. Restore your membership."
                        "order_review", "restore_or_review_required", "settlement_review", "provider_amount_review" -> "Order requires verification. Restore or contact support; do not pay again if debited."
                        "unauthorized" -> "Sign in again with your verified Google account."
                        "rate_limited" -> "Too many requests. Try again shortly."
                        else -> "Payment service unavailable. If debited, do not pay again."
                    })
                }
                if (authenticated) check(Firebase.auth.currentUser?.uid == uid)
                JSONObject(body)
            }
        }
    suspend fun available(): Boolean {
        val j = call("/health", authenticated = false)
        val amount = j.optInt("amountPaise", -1)
        val valid = j.optString("service") == "lsa-payu-links" && j.optString("mode") == "redirect" &&
            amount in 100..100_000_000 && j.optBoolean("checkoutEnabled", false) && j.optBoolean("writesEnabled", false)
        expectedPricePaise = if (valid) amount else null
        return valid
    }
    data class Checkout(val url: String, val session: String)
    suspend fun checkout(): Checkout {
        val j = call("/payu/redirect/start", post = true)
        check(j.getString("status") == "checkout_ready" && j.getInt("amountPaise") == expectedPricePaise)
        val url = j.getString("checkoutUrl")
        val session = j.getString("session")
        val link = url.toHttpUrlOrNull()
        check(link != null && link.isHttps && link.host == "u.payu.in" && link.port == 443 && link.username.isEmpty() && link.password.isEmpty() && link.fragment == null && link.encodedPath.startsWith("/PAYUMN/") && session.matches(Regex("[a-f0-9]{32}")))
        return Checkout(url, session)
    }
    suspend fun complete(session: String) {
        check(session.matches(Regex("[a-f0-9]{32}")))
        val j = call("/payu/redirect/complete", post = true, payload = JSONObject().put("session", session).toString())
        check(j.getString("status") == "active" && j.getString("source") == "payu-redirect")
    }
    suspend fun restore(): VerifiedLease? {
        val j = call("/payu/restore")
        if (j.getString("status") == "inactive") return null
        check(j.getString("status") == "active" && j.getString("source") in setOf("payu-links", "payu-redirect"))
        val lease = VerifiedLease(j.getLong("expiryMs"), j.getLong("serverNow"), j.getLong("leaseUntil"))
        check(lease.serverNow > 0 && lease.expiry > lease.serverNow &&
            lease.leaseUntil > lease.serverNow && lease.leaseUntil <= lease.expiry &&
            lease.leaseUntil - lease.serverNow <= 30L * 86400000L)
        return lease
    }
}
