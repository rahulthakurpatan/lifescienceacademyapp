// onesignal:managed v1
package com.example

import android.app.Application

class LifeScienceAcademyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        OneSignalManager.initialize(
            this,
            "1bda3a1c-da77-4cd6-88fc-3c813dd37995"
        )
        PremiumPricing.initialize()
    }
}
