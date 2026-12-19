package com.example

import android.app.Application

class LifeScienceAcademyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // OneSignal is intentionally paused. Do not initialize push for new installs.
    }
}
