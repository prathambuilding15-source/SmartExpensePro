package com.smartexpense.pro.ui.screens.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smartexpense.pro.BuildConfig
import com.smartexpense.pro.R
import com.smartexpense.pro.backup.BackupInfo
import com.smartexpense.pro.backup.BackupManager
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.data.db.UserEntity
import com.smartexpense.pro.data.prefs.SettingsStore
import com.smartexpense.pro.data.prefs.ThemeMode
import com.smartexpense.pro.data.repo.AuthService
import com.smartexpense.pro.data.repo.SessionManager
import com.smartexpense.pro.data.repo.TransactionService
import com.smartexpense.pro.domain.Permission
import com.smartexpense.pro.domain.RolePermissions
import com.smartexpense.pro.ui.BaseViewModel
import com.smartexpense.pro.ui.Messenger
import com.smartexpense.pro.ui.components.AppTopBar
import com.smartexpense.pro.ui.components.PasswordField
import com.smartexpense.pro.ui.components.roleLabel
import com.smartexpense.pro.ui.navigation.Routes
import com.smartexpense.pro.ui.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

data class Language(val tag: String, val nativeName: String)

val LANGUAGES = listOf(Language("en", "English"), Language("hi", "हिन्दी"), Language("gu", "ગુજરાતી"))

/** Per-app language via AppCompatDelegate; persisted automatically (autoStoreLocales / system on API 33+). */
@Composable
fun LanguagePicker(modifier: Modifier = Modifier) {
    val current = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-').ifEmpty { "" }
    Column(modifier) {
        Text(stringResource(R.string.language), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = current.isEmpty(), onClick = { AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList()) }, label = { Text(stringResource(R.string.system_default)) })
            LANGUAGES.forEach { l ->
                FilterChip(
                    selected = current == l.tag,
                    onClick = { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(l.tag)) },
                    label = { Text(l.nativeName) },
                )
            }
        }
    }
}

// ---------------- More menu ----------------

@HiltViewModel
class MoreViewModel @Inject constructor(session: SessionManager, tx: TransactionService, messenger: Messenger) : BaseViewModel(messenger) {
    val user: StateFlow<UserEntity?> = session.user
    val pending: StateFlow<Int> = tx.observePendingCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
}

private data class MenuEntry(val label: Int, val icon: ImageVector, val route: String, val permission: Permission?)

private val MENU = listOf(
    MenuEntry(R.string.pending_approvals, Icons.Rounded.HourglassTop, Routes.APPROVALS, null),
    MenuEntry(R.string.outstanding, Icons.Rounded.Payments, Routes.OUTSTANDING, null),
    MenuEntry(R.string.categories, Icons.Rounded.Category, Routes.CATEGORIES, Permission.MANAGE_MASTERS),
    MenuEntry(R.string.payment_methods, Icons.Rounded.AccountBalance, Routes.METHODS, Permission.MANAGE_MASTERS),
    MenuEntry(R.string.parties, Icons.Rounded.Group, Routes.PARTIES, Permission.MANAGE_MASTERS),
    MenuEntry(R.string.budgets, Icons.Rounded.Savings, Routes.BUDGETS, Permission.MANAGE_BUDGETS),
    MenuEntry(R.string.recurring, Icons.Rounded.Repeat, Routes.RECURRING, Permission.MANAGE_RECURRING),
    MenuEntry(R.string.users_roles, Icons.Rounded.AdminPanelSettings, Routes.USERS, Permission.MANAGE_USERS),
    MenuEntry(R.string.audit_log, Icons.Rounded.History, Routes.AUDIT, Permission.VIEW_AUDIT_LOG),
    MenuEntry(R.string.trash, Icons.Rounded.DeleteSweep, Routes.TRASH, null),
    MenuEntry(R.string.settings, Icons.Rounded.Settings, Routes.SETTINGS, null),
)

@Composable
fun MoreScreen(navigate: (String) -> Unit, onLogout: () -> Unit, vm: MoreViewModel = hiltViewModel()) {
    val user by vm.user.collectAsStateWithLifecycle()
    val pending by vm.pending.collectAsStateWithLifecycle()
    val u = user ?: return
    Column(Modifier.fillMaxSize()) {
        AppTopBar(stringResource(R.string.tab_more), eyebrow = stringResource(R.string.title_light_more))
        LazyColumn(contentPadding = PaddingValues(bottom = Spacing.xl)) {
            item {
                ListItem(
                    headlineContent = { Text(u.displayName, style = MaterialTheme.typography.titleMedium) },
                    supportingContent = { Text("@" + u.username + " · " + roleLabel(u.role)) },
                    leadingContent = { Icon(Icons.Rounded.Shield, contentDescription = null) },
                )
                HorizontalDivider()
            }
            MENU.filter { it.permission == null || RolePermissions.has(u.role, it.permission) }
                .filter { it.route != Routes.APPROVALS || RolePermissions.has(u.role, Permission.APPROVE_AS_MANAGER) || RolePermissions.has(u.role, Permission.APPROVE_AS_OWNER) }
                .forEach { e ->
                    item(key = e.route) {
                        ListItem(
                            headlineContent = { Text(stringResource(e.label)) },
                            leadingContent = { Icon(e.icon, contentDescription = null) },
                            trailingContent = { if (e.route == Routes.APPROVALS && pending > 0) Badge { Text(pending.toString()) } },
                            modifier = Modifier.clickable { navigate(e.route) },
                        )
                    }
                }
            item {
                HorizontalDivider()
                ListItem(
                    headlineContent = { Text(stringResource(R.string.logout), color = MaterialTheme.colorScheme.error) },
                    leadingContent = { Icon(Icons.Rounded.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    modifier = Modifier.clickable(onClick = onLogout),
                )
                Text(
                    "SMART EXPENSE PRO v" + BuildConfig.VERSION_NAME + " · " + stringResource(R.string.offline_badge),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(Spacing.lg),
                )
            }
        }
    }
}

// ---------------- Settings: language, theme, security, backup ----------------

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsStore,
    private val auth: AuthService,
    private val backup: BackupManager,
    private val session: SessionManager,
    security: com.smartexpense.pro.data.security.SecurityChecker,
    private val drive: com.smartexpense.pro.backup.DriveBackupService,
    messenger: Messenger,
) : BaseViewModel(messenger) {
    val securityReport = security.run()
    val driveStatus: StateFlow<com.smartexpense.pro.backup.DriveStatus> = drive.status

    val driveAppInstalled: Boolean get() = drive.isDriveAppInstalled()
    private val _driveBusy = kotlinx.coroutines.flow.MutableStateFlow(false)
    val driveBusy: StateFlow<Boolean> = _driveBusy

    /** Second step: the Drive folder is already picked; set the password and make the first backup. */
    fun finishDrive(password: String) {
        if (password.length < 8) { messenger.error(R.string.err_password_short); return }
        _driveBusy.value = true
        launchSafe(onError = { _driveBusy.value = false }) {
            session.require(Permission.BACKUP_RESTORE)
            drive.finishConnect(password.toCharArray())
                .onSuccess { messenger.info(R.string.msg_drive_connected) }
                .onFailure { messenger.error(R.string.drive_first_backup_failed) }
            _driveBusy.value = false
        }
    }
    fun cancelDriveSetup() = drive.cancelPending()
    fun driveBackupNow() = launchSafe {
        drive.backupNow().onSuccess { messenger.info(R.string.msg_drive_backup_ok) }.onFailure { messenger.error(it) }
    }
    fun disconnectDrive() = launchSafe { session.require(Permission.BACKUP_RESTORE); drive.disconnect() }
    val theme: StateFlow<ThemeMode> = settings.themeMode.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.SYSTEM)
    val autoLock: StateFlow<Int> = settings.autoLockMinutes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 2)
    val businessName: StateFlow<String> = settings.businessName.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")
    val canBackup: Boolean get() = session.has(Permission.BACKUP_RESTORE)
    val isOwnerOrAdmin: Boolean get() = session.has(Permission.MANAGE_USERS)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _restorePreview = MutableStateFlow<Pair<Uri, BackupInfo>?>(null)
    val restorePreview: StateFlow<Pair<Uri, BackupInfo>?> = _restorePreview.asStateFlow()

    fun setTheme(t: ThemeMode) = launchSafe { settings.setThemeMode(t) }
    fun setAutoLock(m: Int) = launchSafe { settings.setAutoLockMinutes(m) }
    fun setBusinessName(n: String) = launchSafe {
        session.require(Permission.MANAGE_USERS)
        if (n.isNotBlank()) { settings.setBusinessName(n); messenger.info(R.string.msg_saved) }
    }
    fun changePin(old: String, new: String, confirm: String, onDone: () -> Unit) {
        if (new != confirm) { messenger.error(R.string.err_pin_mismatch); return }
        launchSafe { auth.changeOwnPin(old, new); messenger.info(R.string.msg_pin_changed); onDone() }
    }

    fun backup(uri: Uri, password: String) {
        if (password.length < 8) { messenger.error(R.string.err_password_short); return }
        _busy.value = true
        launchSafe(onError = { _busy.value = false }) {
            val info = backup.createBackup(uri, password.toCharArray())
            _busy.value = false
            messenger.info(R.string.msg_backup_done, info.transactions, info.attachments)
        }
    }

    fun inspect(uri: Uri, password: String) {
        _busy.value = true
        launchSafe(onError = { _busy.value = false }) {
            val info = backup.inspect(uri, password.toCharArray())
            _busy.value = false
            _restorePreview.value = uri to info
        }
    }

    fun confirmRestore(password: String) {
        val (uri, _) = _restorePreview.value ?: return
        _restorePreview.value = null
        _busy.value = true
        launchSafe(onError = { _busy.value = false }) {
            val info = backup.restore(uri, password.toCharArray())
            _busy.value = false
            messenger.info(R.string.msg_restore_done, info.transactions)
            auth.logout() // sign in again with the restored users
        }
    }

    fun cancelRestore() { _restorePreview.value = null }
}

@Composable
private fun Header(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = Spacing.lg, top = Spacing.lg, bottom = Spacing.xs).semantics { heading() })
}

@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val theme by vm.theme.collectAsStateWithLifecycle()
    val autoLock by vm.autoLock.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val preview by vm.restorePreview.collectAsStateWithLifecycle()
    val business by vm.businessName.collectAsStateWithLifecycle()
    var showPin by remember { mutableStateOf(false) }
    var passwordFor by remember { mutableStateOf<String?>(null) } // "backup" | "restore"
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var password by remember { mutableStateOf("") }
    var editBusiness by remember { mutableStateOf(false) }

    val drive by vm.driveStatus.collectAsStateWithLifecycle()
    val driveBusy by vm.driveBusy.collectAsStateWithLifecycle()
    val openDrivePicker = com.smartexpense.pro.ui.LocalDrivePicker.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var driveGuide by remember { mutableStateOf(false) }
    var driveMissing by remember { mutableStateOf(false) }
    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) { pendingUri = uri; password = ""; passwordFor = "backup" }
    }
    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { pendingUri = uri; password = ""; passwordFor = "restore" }
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar(stringResource(R.string.settings), onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(bottom = Spacing.xl)) {
            item {
                Header(stringResource(R.string.language))
                LanguagePicker(Modifier.padding(horizontal = Spacing.lg))
                Header(stringResource(R.string.appearance))
                Row(Modifier.padding(horizontal = Spacing.lg), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { t ->
                        FilterChip(selected = theme == t, onClick = { vm.setTheme(t) }, label = {
                            Text(stringResource(when (t) { ThemeMode.SYSTEM -> R.string.system_default; ThemeMode.LIGHT -> R.string.theme_light; ThemeMode.DARK -> R.string.theme_dark }))
                        })
                    }
                }
                if (vm.isOwnerOrAdmin) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.business_name)) },
                        supportingContent = { Text(business) },
                        trailingContent = { TextButton(onClick = { editBusiness = true }) { Text(stringResource(R.string.edit)) } },
                    )
                }

                Header(stringResource(R.string.security))
                ListItem(
                    headlineContent = { Text(stringResource(R.string.change_pin)) },
                    trailingContent = { TextButton(onClick = { showPin = true }) { Text(stringResource(R.string.change)) } },
                )
                Text(stringResource(R.string.auto_lock), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = Spacing.lg))
                Row(Modifier.padding(horizontal = Spacing.lg), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Minimum 1 minute: the receipt/backup file pickers briefly background the app.
                    listOf(1, 2, 5, 15).forEach { m ->
                        FilterChip(selected = autoLock == m, onClick = { vm.setAutoLock(m) }, label = { Text(stringResource(R.string.n_min, m)) })
                    }
                }
                Text(stringResource(R.string.security_summary), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(Spacing.lg))

                if (vm.canBackup) {
                    Header(stringResource(R.string.drive_backup))
                    DriveCard(
                        status = drive,
                        onConnect = { if (vm.driveAppInstalled) driveGuide = true else driveMissing = true },
                        onBackupNow = vm::driveBackupNow,
                        onRestore = { com.smartexpense.pro.ui.ExternalAppGuard.begin(); openDoc.launch(arrayOf("*/*")) },
                        onDisconnect = vm::disconnectDrive,
                    )
                    Header(stringResource(R.string.backup_restore))
                    Text(stringResource(R.string.backup_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Spacing.lg))
                    Row(Modifier.padding(Spacing.lg), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        OutlinedButton(enabled = !busy, onClick = { com.smartexpense.pro.ui.ExternalAppGuard.begin(); createDoc.launch("SmartExpensePro_${LocalDate.now()}.sepbak") }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Backup, contentDescription = null); Text(" " + stringResource(R.string.create_backup))
                        }
                        OutlinedButton(enabled = !busy, onClick = { com.smartexpense.pro.ui.ExternalAppGuard.begin(); openDoc.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.restore_backup))
                        }
                    }
                    if (busy) Text(stringResource(R.string.working), modifier = Modifier.padding(horizontal = Spacing.lg))
                }
                Header(stringResource(R.string.app_protection))
                ProtectionList(vm.securityReport)
                Text(stringResource(R.string.sec_virus_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm))

                Header(stringResource(R.string.privacy))
                Text(stringResource(R.string.offline_promise), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.lg))
            }
        }
    }

    // Google Drive app missing: it is what signs in with Gmail and uploads the backup
    if (driveMissing) {
        AlertDialog(
            onDismissRequest = { driveMissing = false },
            icon = { Icon(Icons.Rounded.CloudUpload, contentDescription = null) },
            title = { Text(stringResource(R.string.drive_app_needed)) },
            text = { Text(stringResource(R.string.drive_app_needed_hint)) },
            confirmButton = {
                TextButton(onClick = {
                    driveMissing = false
                    val id = com.smartexpense.pro.backup.DriveBackupService.DRIVE_PACKAGE
                    com.smartexpense.pro.ui.ExternalAppGuard.begin()
                    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=$id"))) }
                        .recoverCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/apps/details?id=$id"))) }
                }) { Text(stringResource(R.string.drive_install)) }
            },
            dismissButton = { TextButton(onClick = { driveMissing = false; driveGuide = true }) { Text(stringResource(R.string.drive_continue_anyway)) } },
        )
    }

    // Step 1 of 2: short picture-free guide, then Android's Drive picker
    if (driveGuide) {
        AlertDialog(
            onDismissRequest = { driveGuide = false },
            icon = { Icon(Icons.Rounded.CloudUpload, contentDescription = null) },
            title = { Text(stringResource(R.string.drive_connect)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Text(stringResource(R.string.drive_guide_intro), style = MaterialTheme.typography.bodyMedium)
                    listOf(R.string.drive_step_1, R.string.drive_step_2, R.string.drive_step_3).forEachIndexed { i, res ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.foundation.layout.Box(
                                Modifier.size(28.dp).background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { Text("${i + 1}", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge) }
                            Spacer(Modifier.width(Spacing.md))
                            Text(stringResource(res), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.Button(onClick = { driveGuide = false; openDrivePicker() }) { Text(stringResource(R.string.drive_open_picker)) }
            },
            dismissButton = { TextButton(onClick = { driveGuide = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    // Step 2 of 2: folder picked (kept safely even if the app was locked meanwhile); set password
    drive.pendingName?.let { picked ->
        var pw by remember { mutableStateOf("") }
        var confirm by remember { mutableStateOf("") }
        val mismatch = confirm.isNotEmpty() && pw != confirm
        AlertDialog(
            onDismissRequest = { },
            icon = { Icon(Icons.Rounded.CloudUpload, contentDescription = null) },
            title = { Text(stringResource(R.string.drive_almost_done)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(stringResource(R.string.drive_connected_to, picked), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.drive_password_hint), style = MaterialTheme.typography.bodySmall)
                    PasswordField(pw, { pw = it }, stringResource(R.string.backup_password))
                    PasswordField(confirm, { confirm = it }, stringResource(R.string.confirm_password), error = if (mismatch) stringResource(R.string.err_password_mismatch) else null)
                    if (driveBusy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                androidx.compose.material3.Button(enabled = !driveBusy && pw.length >= 8 && pw == confirm, onClick = { vm.finishDrive(pw) }) {
                    Text(stringResource(R.string.drive_finish))
                }
            },
            dismissButton = { TextButton(enabled = !driveBusy, onClick = { vm.cancelDriveSetup() }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (showPin) ChangePinDialog(onDismiss = { showPin = false }) { o, n, c -> vm.changePin(o, n, c) { showPin = false } }

    passwordFor?.let { mode ->
        AlertDialog(
            onDismissRequest = { passwordFor = null },
            title = { Text(stringResource(if (mode == "backup") R.string.create_backup else R.string.restore_backup)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(stringResource(if (mode == "backup") R.string.backup_password_hint else R.string.restore_password_hint), style = MaterialTheme.typography.bodySmall)
                    PasswordField(password, { password = it }, stringResource(R.string.backup_password))
                }
            },
            confirmButton = {
                TextButton(enabled = password.length >= 8, onClick = {
                    val u = pendingUri
                    passwordFor = null
                    if (u != null) { if (mode == "backup") vm.backup(u, password) else vm.inspect(u, password) }
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { passwordFor = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    preview?.let { (_, info) ->
        AlertDialog(
            onDismissRequest = vm::cancelRestore,
            title = { Text(stringResource(R.string.confirm_restore)) },
            text = { Text(stringResource(R.string.confirm_restore_msg, DateRanges.formatDateTime(info.createdAt), info.transactions, info.users, info.attachments)) },
            confirmButton = { TextButton(onClick = { vm.confirmRestore(password) }) { Text(stringResource(R.string.restore), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = vm::cancelRestore) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (editBusiness) {
        var name by remember { mutableStateOf(business) }
        AlertDialog(
            onDismissRequest = { editBusiness = false },
            title = { Text(stringResource(R.string.business_name)) },
            text = { androidx.compose.material3.OutlinedTextField(name, { name = it.take(60) }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { vm.setBusinessName(name); editBusiness = false }) { Text(stringResource(R.string.save)) } },
            dismissButton = { TextButton(onClick = { editBusiness = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ChangePinDialog(onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val digits: (String) -> Boolean = { it.length <= 6 && it.all(Char::isDigit) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.change_pin)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                PasswordField(old, { if (digits(it)) old = it }, stringResource(R.string.current_pin), numeric = true)
                PasswordField(new, { if (digits(it)) new = it }, stringResource(R.string.new_pin), numeric = true)
                PasswordField(confirm, { if (digits(it)) confirm = it }, stringResource(R.string.confirm_pin), numeric = true)
            }
        },
        confirmButton = { TextButton(enabled = old.length >= 4 && new.length >= 4 && confirm.length >= 4, onClick = { onSave(old, new, confirm) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ProtectionList(report: com.smartexpense.pro.data.security.SecurityReport) {
    val names = mapOf(
        com.smartexpense.pro.data.security.SecurityCheck.SIGNATURE to R.string.sec_signature,
        com.smartexpense.pro.data.security.SecurityCheck.DEBUGGER to R.string.sec_debugger,
        com.smartexpense.pro.data.security.SecurityCheck.ROOT to R.string.sec_root,
        com.smartexpense.pro.data.security.SecurityCheck.OVERLAY to R.string.sec_overlay,
        com.smartexpense.pro.data.security.SecurityCheck.ENCRYPTION to R.string.sec_encryption,
        com.smartexpense.pro.data.security.SecurityCheck.NO_INTERNET to R.string.sec_no_internet,
        com.smartexpense.pro.data.security.SecurityCheck.SCREENSHOTS to R.string.sec_screenshots,
    )
    val finance = com.smartexpense.pro.ui.theme.AppTheme.finance
    Column(Modifier.padding(horizontal = Spacing.lg)) {
        report.results.forEach { (check, status) ->
            val (label, color) = when (status) {
                com.smartexpense.pro.data.security.CheckStatus.PASS -> stringResource(R.string.sec_pass) to finance.income
                com.smartexpense.pro.data.security.CheckStatus.WARN -> stringResource(R.string.sec_warn) to finance.pending
                com.smartexpense.pro.data.security.CheckStatus.FAIL -> stringResource(R.string.sec_fail) to finance.expense
                com.smartexpense.pro.data.security.CheckStatus.NOT_CHECKED -> stringResource(R.string.sec_not_checked) to MaterialTheme.colorScheme.onSurfaceVariant
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = color, modifier = Modifier.padding(end = Spacing.md))
                Text(stringResource(names.getValue(check)), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(label, style = MaterialTheme.typography.labelLarge, color = color)
            }
        }
    }
}

@Composable
private fun DriveCard(
    status: com.smartexpense.pro.backup.DriveStatus,
    onConnect: () -> Unit,
    onBackupNow: () -> Unit,
    onRestore: () -> Unit,
    onDisconnect: () -> Unit,
) {
    androidx.compose.material3.Card(
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.padding(horizontal = Spacing.lg).fillMaxWidth(),
    ) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                com.smartexpense.pro.ui.components.IconBadge(
                    Icons.Rounded.CloudUpload,
                    tint = if (status.connected) com.smartexpense.pro.ui.theme.AppTheme.finance.income else MaterialTheme.colorScheme.primary,
                    container = MaterialTheme.colorScheme.primaryContainer,
                )
                Spacer(Modifier.width(Spacing.md))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.drive_backup), style = MaterialTheme.typography.titleSmall)
                    Text(
                        when {
                            status.running -> stringResource(R.string.working)
                            status.permissionLost -> stringResource(R.string.drive_permission_lost)
                            !status.connected -> stringResource(R.string.drive_not_connected)
                            !status.lastOk -> stringResource(R.string.drive_backup_failed)
                            status.lastBackupAt == 0L -> stringResource(R.string.drive_never)
                            else -> stringResource(R.string.drive_last_backup, DateRanges.formatDateTime(status.lastBackupAt))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status.permissionLost || !status.lastOk) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (status.connected) {
                Text(stringResource(R.string.drive_connected_to, status.fileName ?: "—"), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.drive_auto_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    androidx.compose.material3.Button(onClick = onBackupNow, enabled = !status.running, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.drive_backup_now)) }
                    OutlinedButton(onClick = onRestore, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.drive_restore)) }
                }
                TextButton(onClick = onDisconnect) { Text(stringResource(R.string.drive_disconnect), color = MaterialTheme.colorScheme.error) }
                if (status.permissionLost) OutlinedButton(onClick = onConnect, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.drive_connect)) }
            } else {
                Text(stringResource(R.string.drive_intro), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                androidx.compose.material3.Button(onClick = onConnect, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null); Spacer(Modifier.width(Spacing.sm)); Text(stringResource(R.string.drive_connect))
                }
                OutlinedButton(onClick = onRestore, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.drive_restore)) }
            }
        }
    }
}
