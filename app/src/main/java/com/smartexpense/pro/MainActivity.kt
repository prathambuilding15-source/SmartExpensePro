package com.smartexpense.pro

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartexpense.pro.data.prefs.ThemeMode
import com.smartexpense.pro.ui.AppRoot
import com.smartexpense.pro.ui.AppViewModel
import com.smartexpense.pro.ui.theme.SmartExpenseTheme
import dagger.hilt.android.AndroidEntryPoint

/** AppCompatActivity (a ComponentActivity) so AppCompatDelegate per-app locales work on all API levels. */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val appVm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Financial data: hide content from the recents screen and block screenshots/screen recording.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        // Overlay (tapjacking) defence: ignore touches while another app draws over this one,
        // and on Android 12+ hide other apps' floating windows entirely while we are open.
        window.decorView.filterTouchesWhenObscured = true
        if (android.os.Build.VERSION.SDK_INT >= 31) window.setHideOverlayWindows(true)
        setContent {
            val theme by appVm.themeMode.collectAsStateWithLifecycle()
            val dark = when (theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            SmartExpenseTheme(darkTheme = dark) { AppRoot(appVm) }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) appVm.onBackground()
    }

    override fun onStart() {
        super.onStart()
        appVm.onForeground()
    }
}
