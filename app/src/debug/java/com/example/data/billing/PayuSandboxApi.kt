package com.example.data.billing

import com.google.firebase.auth.FirebaseAuth
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Test-only transport. Never logs Firebase tokens, hashes, or billing details. */
internal class PayuSandboxApi(private val uid: String) : PayuSandboxCheckout.Backend {
    private val auth = FirebaseAuth.getInstance()
    private val http = OkHttpClient.Builder()
        .followRedirects(false).followSslRedirects(false)
        .callTimeout(20, TimeUnit.SECONDS).build()

    private fun post(path: String, data: JSONObject, complete: (JSONObject?, String) -> Unit) {
        val user = auth.currentUser
        if (user == null || user.uid != uid) { complete(null, "Sign in again."); return }
        user.getIdToken(false).addOnCompleteListener { task ->
            val token = if (task.isSuccessful) task.result?.token else null
            if (token.isNullOrBlank() || auth.currentUser?.uid != uid) {
                complete(null, "Sign in again."); return@addOnCompleteListener
            }
            val req = Request.Builder().url(BASE + path)
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/json")
                .post(data.toString().toRequestBody("application/json".toMediaType())).build()
            http.newCall(req).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = complete(null, "Network unavailable.")
                override fun onResponse(call: Call, response: Response) {
                    response.use { r ->
                        if (auth.currentUser?.uid != uid) { complete(null, "Account changed."); return }
                        if (!r.isSuccessful) {
                            complete(null, when (r.code) {
                                401 -> "Sign in again."
                                403 -> "Pilot account or hash not authorized."
                                409 -> "Existing test session conflict. Try again later."
                                503 -> "Sandbox disabled or temporarily unavailable."
                                else -> "Sandbox request failed (" + r.code + ")."
                            })
                            return
                        }
                        val parsed = runCatching {
                            val body = r.body ?: error("empty")
                            if (body.source().request(65537)) error("too_large")
                            JSONObject(body.string()).also {
                                check(it.optString("mode") == "test" && it.has("paymentsEnabled") && !it.getBoolean("paymentsEnabled"))
                            }
                        }.getOrNull()
                        complete(parsed, if (parsed == null) "Unexpected sandbox response." else "")
                    }
                }
            })
        }
    }

    fun session(firstName: String, phone: String, complete: (PayuSandboxCheckout.Session?, String) -> Unit) {
        post("/sandbox/session", JSONObject().put("firstName", firstName).put("phone", phone)) { body, msg ->
            if (body == null) { complete(null, msg); return@post }
            val session = runCatching {
                check(body.getString("amount") == "299.00" && body.getString("productInfo") == "LSA Annual Premium")
                check(body.getLong("expiresAt") > System.currentTimeMillis())
                val hashes = body.getJSONObject("staticHashes")
                val params = hashMapOf<String, Any?>()
                for (name in listOf("vas_for_mobile_sdk", "payment_related_details_for_mobile_sdk")) {
                    val hash = hashes.getString(name)
                    check(hash.matches(Regex("[a-f0-9]{128}")))
                    params[name] = hash
                }
                PayuSandboxCheckout.Session(body.getString("transactionId"), body.getString("merchantKey"),
                    body.getString("firstName"), body.getString("email"), body.getString("phone"),
                    body.getString("userCredential"), "https://cbjs.payu.in/sdk/success",
                    "https://cbjs.payu.in/sdk/failure", params)
            }.getOrNull()
            complete(session, if (session == null) "Invalid or expired test session." else "")
        }
    }

    fun refreshAccess(verifyPayment: Boolean, complete: (Boolean, String) -> Unit) {
        post(if (verifyPayment) "/sandbox/verify" else "/sandbox/access", JSONObject()) { body, msg ->
            if (body == null) { complete(false, msg); return@post }
            val granted = SandboxAccess.accept(uid, body)
            if (!granted && body.optString("status") == "inactive") SandboxAccess.clear(uid)
            complete(granted, if (granted) "TEST Premium active · Units 2–14 unlocked for sandbox testing." else "Test payment not verified; no access granted.")
        }
    }

    override fun requestHash(request: PayuSandboxCheckout.HashRequest, complete: (String?) -> Unit) {
        val body = JSONObject().put("transactionId", request.transactionId).put("name", request.name)
            .put("data", request.data).put("type", request.type ?: JSONObject.NULL)
            .put("postSalt", request.postSalt ?: JSONObject.NULL)
        post("/sandbox/hash", body) { result, _ ->
            val hash = result?.optString("hash")
            complete(hash?.takeIf { result?.optString("name") == request.name && it.matches(Regex("[a-f0-9]{128}")) })
        }
    }

    companion object {
        private const val BASE = "https://lsa-payment-test.rahulyouthakuryou.workers.dev"
    }
}
