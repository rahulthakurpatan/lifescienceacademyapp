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
 * Remote display configuration. Premium price is display-only; PayU remains
 * the payment authority. Intro video URL is optional and falls back to the
 * packaged video whenever it is empty or unavailable.
 */
internal object PremiumPricing {
    const val REMOTE_KEY = "india_target_price"
    const val INTRO_VIDEO_URL_KEY = "intro_video_url"
    const val DEFAULT_PRICE_RUPEES = 299L
    private const val MIN_PRICE_RUPEES = 1L
    private const val MAX_PRICE_RUPEES = 100_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutablePrice = MutableStateFlow(DEFAULT_PRICE_RUPEES.toInt())
    val priceRupees: StateFlow<Int> = mutablePrice.asStateFlow()

    private val mutableIntroVideoUrl = MutableStateFlow("")
    val introVideoUrl: StateFlow<String> = mutableIntroVideoUrl.asStateFlow()

    private fun applyCachedConfig(remote: FirebaseRemoteConfig) {
        val value = remote.getLong(REMOTE_KEY)
        if (value in MIN_PRICE_RUPEES..MAX_PRICE_RUPEES) {
            mutablePrice.value = value.toInt()
        }

        mutableIntroVideoUrl.value = remote.getString(INTRO_VIDEO_URL_KEY)
            .trim()
            .takeIf { it.startsWith("https://", ignoreCase = true) && it.length <= 2048 }
            .orEmpty()
    }

    fun initialize() {
        val remote = FirebaseRemoteConfig.getInstance()
        scope.launch {
            try {
                remote.setDefaultsAsync(
                    mapOf(
                        REMOTE_KEY to DEFAULT_PRICE_RUPEES,
                        INTRO_VIDEO_URL_KEY to ""
                    )
                ).await()
                // Apply the last activated values immediately, including offline.
                applyCachedConfig(remote)
                remote.setConfigSettingsAsync(
                    FirebaseRemoteConfigSettings.Builder()
                        .setMinimumFetchIntervalInSeconds(3600)
                        .build()
                ).await()
                remote.fetchAndActivate().await()
                applyCachedConfig(remote)
            } catch (_: Exception) {
                // Keep the last valid cached values or safe defaults.
            }
        }
    }
}
