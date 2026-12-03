package com.example.data.billing

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal fun accountHash(uid: String): String = MessageDigest.getInstance("SHA-256")
    .digest(uid.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }

internal data class VerifiedLease(val expiry: Long, val serverNow: Long, val leaseUntil: Long)

internal class AnnualEntitlement(private val context: Context, private val uid: String) {
    private val prefs = context.getSharedPreferences(if (com.example.BuildConfig.SPARK_MANUAL_UPI) "spark_verified_lease" else "annual_verified_lease", Context.MODE_PRIVATE)
    private val slot = accountHash(uid)
    private val client = OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS).build()

    private fun bootCount(): Int = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT)
    }.getOrDefault(-1)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey("lsa_annual_lease_v1", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("lsa_annual_lease_v1",
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    private fun write(data: JSONObject) {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        c.updateAAD(uid.toByteArray(Charsets.UTF_8))
        val ciphertext = c.doFinal(data.toString().toByteArray(Charsets.UTF_8))
        prefs.edit().putString(slot, Base64.encodeToString(c.iv + ciphertext, Base64.NO_WRAP)).apply()
    }
    private fun read(): JSONObject? = runCatching {
        val raw = Base64.decode(prefs.getString(slot, null) ?: return null, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw.copyOfRange(0, 12)))
        c.updateAAD(uid.toByteArray(Charsets.UTF_8))
        JSONObject(String(c.doFinal(raw.copyOfRange(12, raw.size)), Charsets.UTF_8))
    }.getOrNull()

    fun clear() { prefs.edit().remove(slot).apply() }

    fun cache(lease: VerifiedLease) {
        if (lease.expiry <= lease.serverNow || lease.leaseUntil <= lease.serverNow) { clear(); return }
        runCatching { write(JSONObject().put("expiry", lease.expiry).put("server", lease.serverNow)
            .put("until", minOf(lease.expiry, lease.leaseUntil))
            .put("wall", System.currentTimeMillis()).put("elapsed", SystemClock.elapsedRealtime())
            .put("boot", bootCount()).put("high", lease.serverNow)) }
    }

    fun activeExpiry(): Long? = runCatching {
        if (Firebase.auth.currentUser?.uid != uid) return null
        val j = read() ?: return null
        val wallDelta = System.currentTimeMillis() - j.getLong("wall")
        val elapsedDelta = SystemClock.elapsedRealtime() - j.getLong("elapsed")
        val boot = bootCount()
        val sameBoot = boot >= 0 && boot == j.getInt("boot") && elapsedDelta >= 0
        if (com.example.BuildConfig.SPARK_MANUAL_UPI && !sameBoot) return null
        if (!sameBoot && wallDelta < 0) return null
        val estimate = j.getLong("server") + if (sameBoot) maxOf(elapsedDelta, wallDelta) else wallDelta
        if (estimate < j.getLong("high") - 120000L) return null
        val now = maxOf(estimate, j.getLong("high"))
        if (now >= j.getLong("until")) return null
        if (now - j.getLong("high") > 60000L) { j.put("high", now); write(j) }
        j.getLong("expiry")
    }.getOrNull()

    suspend fun verify(token: String?): VerifiedLease? = withContext(Dispatchers.IO) {
        val user = Firebase.auth.currentUser ?: error("Sign in required")
        check(user.uid == uid)
        val idToken = user.getIdToken(false).await().token ?: error("Sign in required")
        val payload = JSONObject()
        if (token != null) payload.put("purchaseToken", token)
        val req = Request.Builder()
            .url("https://us-central1-gen-lang-client-0931013854.cloudfunctions.net/verifyAnnualAccess")
            .header("Authorization", "Bearer $idToken")
            .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("Purchase verification unavailable (${response.code})")
            val body = JSONObject(response.body?.string() ?: error("Empty verification response"))
            if (body.optString("status") == "inactive") return@withContext null
            check(body.getString("status") == "active")
            val lease = VerifiedLease(body.getLong("expiryMs"), body.getLong("serverNowMs"), body.getLong("leaseUntilMs"))
            check(lease.expiry > lease.serverNow && lease.leaseUntil in (lease.serverNow + 1)..lease.expiry)
            lease
        }
    }
}
