package com.example.data.remote

import com.example.BuildConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Display-only target India price.
 *
 * This value must never be used to calculate, validate, or submit a payment.
 * Google Play Billing and the Manual UPI payment flow remain independent.
 */
object LsaTargetPriceConfig {
    private const val KEY_INDIA_TARGET_PRICE = "india_target_price"
    private const val DEFAULT_INDIA_TARGET_PRICE = 299L

    private val mutableIndiaTargetPrice = MutableStateFlow(DEFAULT_INDIA_TARGET_PRICE)
    val indiaTargetPrice = mutableIndiaTargetPrice.asStateFlow()

    @Volatile
    private var initialized = false

    fun initialize() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            initialized = true
        }

        val remoteConfig = FirebaseRemoteConfig.getInstance()
        val settings = FirebaseRemoteConfigSettings.Builder()
            .setMinimumFetchIntervalInSeconds(if (BuildConfig.DEBUG) 0 else 3600)
            .build()

        remoteConfig.setConfigSettingsAsync(settings)
            .addOnCompleteListener {
                remoteConfig.setDefaultsAsync(
                    mapOf(KEY_INDIA_TARGET_PRICE to DEFAULT_INDIA_TARGET_PRICE)
                ).addOnCompleteListener {
                    remoteConfig.fetchAndActivate().addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            val fetchedPrice = remoteConfig.getLong(KEY_INDIA_TARGET_PRICE)
                            if (fetchedPrice > 0L) {
                                mutableIndiaTargetPrice.value = fetchedPrice
                            }
                        }
                        // On any failure, retain the safe ₹299 in-app fallback.
                    }
                }
            }
    }

    fun formatRupees(amount: Long): String {
        val formatter = NumberFormat.getNumberInstance(Locale("en", "IN"))
        formatter.maximumFractionDigits = 0
        return "₹${formatter.format(amount)}"
    }
}
