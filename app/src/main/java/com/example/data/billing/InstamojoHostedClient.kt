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

internal class InstamojoHostedClient(private val uid: String) {
    private val origin = BuildConfig.INSTAMOJO_ORIGIN.toHttpUrlOrNull()?.takeIf {
        it.isHttps && it.encodedPath == "/" && it.query == null && it.fragment == null &&
            it.username.isEmpty() && it.password.isEmpty() && it.port == 443
    }
    val configured: Boolean get() = BuildConfig.INSTAMOJO_HOSTED && origin != null
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS).callTimeout(25, TimeUnit.SECONDS).build()
    private suspend fun call(path: String, post: Boolean = false, authenticated: Boolean = true): JSONObject =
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
            if (post) b.post("{}".toRequestBody("application/json".toMediaType()))
            client.newCall(b.build()).execute().use { response ->
                check(response.isSuccessful) { "Payment service unavailable." }
                val body = response.peekBody(65537).string()
                check(body.length <= 65536)
                if (authenticated) check(Firebase.auth.currentUser?.uid == uid)
                JSONObject(body)
            }
        }
    suspend fun available(): Boolean {
        val j = call("/health", authenticated = false)
        return j.optString("service") == "lsa-instamojo" && j.optString("mode") == "live" &&
            j.optBoolean("checkoutEnabled", false) && j.optBoolean("writesEnabled", false)
    }
    suspend fun checkout(): String {
        check(available()) { "Checkout is not yet available." }
        val j = call("/instamojo/orders", post = true)
        check(j.getString("status") == "checkout_ready" && j.getInt("amountPaise") == 29900)
        val url = j.getString("checkoutUrl").toHttpUrlOrNull() ?: error("Invalid payment link.")
        val requestId = j.getString("requestId")
        check(requestId.matches(Regex("^[a-fA-F0-9]{32}$")))
        check(url.isHttps && url.host == "www.instamojo.com" && url.port == 443 &&
            url.username.isEmpty() && url.password.isEmpty() && url.query == null &&
            url.fragment == null && url.pathSegments.lastOrNull() == requestId)
        return url.toString()
    }
    suspend fun restore(): VerifiedLease? {
        val j = call("/instamojo/restore")
        if (j.getString("status") == "inactive") return null
        check(j.getString("status") == "active" && j.getString("source") == "instamojo")
        val lease = VerifiedLease(j.getLong("expiryMs"), j.getLong("serverNow"), j.getLong("leaseUntil"))
        check(lease.serverNow > 0 && lease.expiry > lease.serverNow &&
            lease.leaseUntil > lease.serverNow && lease.leaseUntil <= lease.expiry &&
            lease.leaseUntil - lease.serverNow <= 30L * 86400000L)
        return lease
    }
}
