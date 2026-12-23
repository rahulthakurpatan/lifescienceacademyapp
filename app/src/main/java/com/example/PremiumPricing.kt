package com.example

import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Display-only premium price. PayU remains the payment authority.
 * Fetch is requested once per app process; Firebase's minimum interval caches
 * successful fetches for one hour and does not schedule background polling.
 */
internal object PremiumPricing {
    const val REMOTE_KEY = "india_target_price"
    const val DEFAULT_PRICE_RUPEES = 299L
    private const val MIN_PRICE_RUPEES = 1L
    private const val MAX_PRICE_RUPEES = 100_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutablePrice = MutableStateFlow(DEFAULT_PRICE_RUPEES.toInt())
    val priceRupees: StateFlow<Int> = mutablePrice.asStateFlow()

    private fun applyCachedPrice(remote: FirebaseRemoteConfig) {
        val value = remote.getLong(REMOTE_KEY)
        if (value in MIN_PRICE_RUPEES..MAX_PRICE_RUPEES) {
            mutablePrice.value = value.toInt()
        }
    }

    fun initialize() {
        val remote = FirebaseRemoteConfig.getInstance()
        scope.launch {
            try {
                remote.setDefaultsAsync(mapOf(REMOTE_KEY to DEFAULT_PRICE_RUPEES)).await()
                // Apply the last activated value immediately, even when the device is offline.
                applyCachedPrice(remote)
                remote.setConfigSettingsAsync(
                    FirebaseRemoteConfigSettings.Builder()
                        .setMinimumFetchIntervalInSeconds(3600)
                        .build()
                ).await()
                remote.fetchAndActivate().await()
                applyCachedPrice(remote)
            } catch (_: Exception) {
                // Keep the last valid cached value or the safe ₹299 default.
            }
        }
    }
}
