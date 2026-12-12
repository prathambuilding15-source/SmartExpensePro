package com.smartexpense.pro

import android.app.Application
import android.util.Log
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class SmartExpenseApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            // Never log amounts or personal data; class name only.
            Log.e("SmartExpense", "Uncaught ${e.javaClass.simpleName} on ${t.name}")
            previous?.uncaughtException(t, e)
        }
    }
}
