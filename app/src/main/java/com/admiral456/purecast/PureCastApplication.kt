package com.admiral456.purecast

import android.app.Application

class PureCastApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        PureCastCrashReport.install(this)
    }
}
