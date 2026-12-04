package com.example.data.billing

import android.os.SystemClock
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import org.json.JSONObject

/** Debug-only, account-bound, in-memory sandbox lease. Never writes paid billing state. */
internal object SandboxAccess {
    private data class Lease(val uid: String, val deadline: Long)
    private val lease = MutableStateFlow<Lease?>(null)
    fun accept(uid: String, body: JSONObject): Boolean {
        if (FirebaseAuth.getInstance().currentUser?.uid != uid) return false
        val next = runCatching {
            check(body.getString("mode") == "test" && !body.getBoolean("paymentsEnabled"))
            check(body.getString("status") == "active" && body.getString("accessKind") == "sandbox_only")
            val server = body.getLong("serverNowMs")
            val expiry = body.getLong("expiryMs")
            val until = body.getLong("leaseUntilMs")
            check(expiry > server && until > server && until <= expiry)
            val duration = until - server
            check(duration in 1L..1800000L)
            Lease(uid, SystemClock.elapsedRealtime() + duration)
        }.getOrNull()
        if (next == null) return false
        lease.value = next
        return true
    }
    fun clear(uid: String) { if (lease.value?.uid == uid) lease.value = null }
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(uid: String): Flow<Boolean> = lease.flatMapLatest { value ->
        flow {
            val remaining = if (value?.uid == uid && uid.isNotBlank() &&
                FirebaseAuth.getInstance().currentUser?.uid == uid) value.deadline - SystemClock.elapsedRealtime() else 0L
            emit(remaining > 0)
            if (remaining > 0) { delay(remaining); emit(false) }
        }
    }
}
