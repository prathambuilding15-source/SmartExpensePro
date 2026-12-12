package com.smartexpense.pro.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.smartexpense.pro.data.repo.Clock
import com.smartexpense.pro.data.security.KeyManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

data class DriveStatus(
    val connected: Boolean,
    val fileName: String?,
    val lastBackupAt: Long,
    val lastOk: Boolean,
    val running: Boolean = false,
    val permissionLost: Boolean = false,
    /** A Drive location was picked but the backup password is not set yet. */
    val pendingName: String? = null,
)

/**
 * Google Drive backup without giving this app internet access.
 *
 * The user picks a file location once in Android's file picker and chooses "Drive" (their Gmail
 * account). Android grants this app lasting write access to that one file; the Google Drive app on
 * the phone uploads every new version. Each backup is the same AES-256-GCM encrypted file as a
 * manual backup, protected by a password the user sets (stored on the phone wrapped by the
 * Android Keystore so automatic backups need no typing).
 */
@Singleton
class DriveBackupService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backup: BackupManager,
    private val keys: KeyManager,
    private val clock: Clock,
) {
    private val prefs = context.getSharedPreferences("se_drive", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val _status = MutableStateFlow(readStatus())
    val status: StateFlow<DriveStatus> = _status.asStateFlow()

    private fun readStatus() = DriveStatus(
        connected = prefs.getString(KEY_URI, null) != null,
        fileName = prefs.getString(KEY_NAME, null),
        lastBackupAt = prefs.getLong(KEY_LAST_AT, 0),
        lastOk = prefs.getBoolean(KEY_LAST_OK, true),
        permissionLost = prefs.getBoolean(KEY_LOST, false),
        pendingName = if (prefs.getString(KEY_PENDING, null) != null) prefs.getString(KEY_PENDING_NAME, null) ?: "SmartExpensePro_backup.sepbak" else null,
    )

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    /**
     * Step 1: the location the user picked in the Drive picker. Saved straight away (with lasting
     * access) so nothing is lost if the app is locked or closed before the password is set.
     */
    fun setPendingLocation(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        prefs.edit().putString(KEY_PENDING, uri.toString()).putString(KEY_PENDING_NAME, displayName(uri) ?: uri.lastPathSegment).apply()
        _status.value = readStatus()
    }

    fun cancelPending() {
        prefs.getString(KEY_PENDING, null)?.let { u ->
            if (u != prefs.getString(KEY_URI, null)) runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(u), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        }
        prefs.edit().remove(KEY_PENDING).remove(KEY_PENDING_NAME).apply()
        _status.value = readStatus()
    }

    /** Step 2: password set, finish connecting the picked location and make the first backup. */
    suspend fun finishConnect(password: CharArray): Result<BackupInfo> {
        val uri = prefs.getString(KEY_PENDING, null)?.let(Uri::parse)
            ?: return Result.failure(IllegalStateException("Choose a Google Drive folder first"))
        val result = connect(uri, password)
        if (result.isSuccess) prefs.edit().remove(KEY_PENDING).remove(KEY_PENDING_NAME).apply()
        _status.value = readStatus()
        return result
    }

    /** Called with the file the user created in the picker (ideally on Google Drive). */
    suspend fun connect(uri: Uri, password: CharArray): Result<BackupInfo> {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        val name = displayName(uri)
        prefs.edit()
            .putString(KEY_URI, uri.toString())
            .putString(KEY_NAME, name ?: uri.lastPathSegment)
            .putString(KEY_PW, Base64.encodeToString(keys.encrypt(String(password).toByteArray(Charsets.UTF_8)), Base64.NO_WRAP))
            .putBoolean(KEY_LOST, false)
            .apply()
        _status.value = readStatus()
        return backupNow()
    }

    fun disconnect() {
        prefs.getString(KEY_URI, null)?.let { u ->
            runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(u), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        }
        prefs.edit().clear().apply()
        _status.value = readStatus()
    }

    private fun password(): CharArray? = prefs.getString(KEY_PW, null)?.let {
        runCatching { String(keys.decrypt(Base64.decode(it, Base64.NO_WRAP)), Charsets.UTF_8).toCharArray() }.getOrNull()
    }

    suspend fun backupNow(): Result<BackupInfo> {
        return lock.withLock { doBackup() }
    }

    private suspend fun doBackup(): Result<BackupInfo> {
        val uri = prefs.getString(KEY_URI, null)?.let(Uri::parse) ?: return Result.failure(IllegalStateException("Google Drive is not connected"))
        val pw = password() ?: return Result.failure(IllegalStateException("Backup password missing"))
        _status.value = _status.value.copy(running = true)
        val result = runCatching { backup.writeBackup(uri, pw) }
        pw.fill(' ')
        val lost = result.exceptionOrNull() is SecurityException
        prefs.edit()
            .putLong(KEY_LAST_AT, if (result.isSuccess) clock.now() else prefs.getLong(KEY_LAST_AT, 0))
            .putBoolean(KEY_LAST_OK, result.isSuccess)
            .putBoolean(KEY_LOST, lost)
            .apply()
        _status.value = readStatus()
        return result
    }

    /** Automatic backup each time the app goes to the background, at most every 10 minutes. */
    fun onAppBackground() {
        val st = _status.value
        if (!st.connected || st.permissionLost) return
        if (clock.now() - st.lastBackupAt < MIN_INTERVAL_MS && st.lastOk) return
        scope.launch { backupNow() }
    }

    /** True when the Google Drive app is installed (it is what uploads the file with the user's Gmail). */
    fun isDriveAppInstalled(): Boolean = runCatching { context.packageManager.getPackageInfo(DRIVE_PACKAGE, 0); true }.getOrDefault(false)

    companion object {
        private const val KEY_URI = "uri"
        private const val KEY_NAME = "name"
        private const val KEY_PW = "pw"
        private const val KEY_LAST_AT = "last_at"
        private const val KEY_LAST_OK = "last_ok"
        private const val KEY_LOST = "lost"
        private const val KEY_PENDING = "pending_uri"
        private const val KEY_PENDING_NAME = "pending_name"
        const val DRIVE_PACKAGE = "com.google.android.apps.docs"
        const val MIN_INTERVAL_MS = 10 * 60_000L
    }
}
