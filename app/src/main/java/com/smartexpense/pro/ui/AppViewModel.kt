package com.smartexpense.pro.ui

import androidx.lifecycle.viewModelScope
import com.smartexpense.pro.data.db.UserEntity
import com.smartexpense.pro.data.prefs.SettingsStore
import com.smartexpense.pro.data.prefs.ThemeMode
import com.smartexpense.pro.data.repo.AuthService
import com.smartexpense.pro.data.repo.SessionManager
import com.smartexpense.pro.data.security.AttachmentStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    private val session: SessionManager,
    private val auth: AuthService,
    private val settings: SettingsStore,
    private val attachments: AttachmentStore,
    security: com.smartexpense.pro.data.security.SecurityChecker,
    private val drive: com.smartexpense.pro.backup.DriveBackupService,
    private val masters: com.smartexpense.pro.data.repo.MasterRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    val messengerRef: Messenger,
) : BaseViewModel(messengerRef) {
    val user: StateFlow<UserEntity?> = session.user
    init {
        // Existing data: give default categories the new colour-by-category palette (runs once)
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { runCatching { masters.applyCategoryPaletteOnce() } }
        // ...and again at each sign-in, which covers data that was just restored from a backup
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            session.user.collect { u -> if (u != null) runCatching { masters.applyCategoryPaletteOnce() } }
        }
    }

    val themeMode: StateFlow<ThemeMode> = settings.themeMode.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)
    val businessName: StateFlow<String> = settings.businessName.stateIn(viewModelScope, SharingStarted.Eagerly, "")

    private var backgroundedAt = 0L

    /** Integrity, debugger and root checks, run once per launch (local, instant). */
    val securityReport: com.smartexpense.pro.data.security.SecurityReport = security.run()
    private val securityPrefs = appContext.getSharedPreferences("se_security", android.content.Context.MODE_PRIVATE)
    // Shown once: after "I understand" it is not repeated on every launch (still listed in Settings › App protection).
    private val _rootWarningShown = kotlinx.coroutines.flow.MutableStateFlow(securityPrefs.getBoolean("root_ack", false))
    val rootWarningShown: StateFlow<Boolean> = _rootWarningShown
    fun dismissRootWarning() {
        securityPrefs.edit().putBoolean("root_ack", true).apply()
        _rootWarningShown.value = true
    }

    fun onBackground() {
        backgroundedAt = System.currentTimeMillis()
        attachments.clearShareCache()
        // Automatic Google Drive backup (only after someone has signed in this session)
        if (session.user.value != null) drive.onAppBackground()
    }

    /** Auto-lock: signs out when the app returns after the configured idle time. */
    fun onForeground() {
        if (backgroundedAt == 0L || session.user.value == null) return
        // Returning from the Google Drive / file picker that the user opened: stay signed in
        if (ExternalAppGuard.consume()) { backgroundedAt = 0L; return }
        launchSafe {
            val minutes = settings.autoLockMinutes.first().coerceAtLeast(1)
            if (minutes >= 0 && System.currentTimeMillis() - backgroundedAt >= minutes * 60_000L) auth.logout()
            backgroundedAt = 0L
        }
    }

    fun logout() = launchSafe { auth.logout() }
}
