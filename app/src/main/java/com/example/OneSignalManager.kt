package com.example

/**
 * OneSignal is temporarily disabled. Keep these no-op methods so existing
 * authentication flows remain unchanged while no push subscription is created.
 */
object OneSignalManager {
    fun initialize(context: android.content.Context, appId: String) = Unit
    fun login(externalId: String) = Unit
    fun logout() = Unit
    fun setEmail(email: String) = Unit
    fun setSmsNumber(number: String) = Unit
    fun setTag(key: String, value: String) = Unit
}
