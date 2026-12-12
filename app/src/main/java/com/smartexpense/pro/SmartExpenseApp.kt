package com.smartexpense.pro

import android.app.Application
import android.util.Log
import com.smartexpense.pro.di.WarmUpEntryPoint
import dagger.hilt.android.EntryPointAccessors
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
        // Startup speed: load SQLCipher, unwrap the key and open the encrypted database in the
        // background while the first screen draws, instead of blocking the main thread later.
        Thread({
            runCatching {
                EntryPointAccessors.fromApplication(this, WarmUpEntryPoint::class.java)
                    .database().openHelper.writableDatabase
            }
        }, "db-warmup").apply { priority = Thread.NORM_PRIORITY }.start()
    }
}
