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
    val messengerRef: Messenger,
) : BaseViewModel(messengerRef) {
    val user: StateFlow<UserEntity?> = session.user
    val themeMode: StateFlow<ThemeMode> = settings.themeMode.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)
    val businessName: StateFlow<String> = settings.businessName.stateIn(viewModelScope, SharingStarted.Eagerly, "")

    private var backgroundedAt = 0L

    /** Integrity, debugger and root checks, run once per launch (local, instant). */
    val securityReport: com.smartexpense.pro.data.security.SecurityReport = security.run()
    private val _rootWarningShown = kotlinx.coroutines.flow.MutableStateFlow(false)
    val rootWarningShown: StateFlow<Boolean> = _rootWarningShown
    fun dismissRootWarning() { _rootWarningShown.value = true }

    fun onBackground() {
        backgroundedAt = System.currentTimeMillis()
        attachments.clearShareCache()
    }

    /** Auto-lock: signs out when the app returns after the configured idle time. */
    fun onForeground() {
        if (backgroundedAt == 0L || session.user.value == null) return
        launchSafe {
            val minutes = settings.autoLockMinutes.first().coerceAtLeast(1)
            if (minutes >= 0 && System.currentTimeMillis() - backgroundedAt >= minutes * 60_000L) auth.logout()
            backgroundedAt = 0L
        }
    }

    fun logout() = launchSafe { auth.logout() }
}
