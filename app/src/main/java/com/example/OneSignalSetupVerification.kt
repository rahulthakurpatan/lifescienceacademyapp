package com.example

/**
 * No-op while OneSignal push notifications are intentionally paused.
 * This also prevents debug builds from requesting notification permission.
 */
object OneSignalSetupVerification {
    fun installIfDebug() = Unit
}
