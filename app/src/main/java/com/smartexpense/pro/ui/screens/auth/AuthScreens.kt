package com.smartexpense.pro.ui.screens.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import com.smartexpense.pro.ui.readableWidth
import androidx.compose.ui.semantics.role
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smartexpense.pro.R
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.data.db.UserEntity
import com.smartexpense.pro.data.repo.AuthService
import com.smartexpense.pro.data.repo.LoginResult
import com.smartexpense.pro.data.repo.RecurringService
import com.smartexpense.pro.data.repo.ValidationException
import com.smartexpense.pro.ui.BaseViewModel
import com.smartexpense.pro.ui.Messenger
import com.smartexpense.pro.ui.components.LoadingBox
import com.smartexpense.pro.ui.components.PasswordField
import com.smartexpense.pro.ui.screens.settings.LanguagePicker
import com.smartexpense.pro.ui.components.roleLabel
import com.smartexpense.pro.ui.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val auth: AuthService,
    private val recurring: RecurringService,
    private val backup: com.smartexpense.pro.backup.BackupManager,
    messenger: Messenger,
) : BaseViewModel(messenger) {

    /** New phone: bring back every user and all data from a Google Drive (or any) backup file. */
    fun restoreFirstRun(uri: android.net.Uri, password: String, onDone: () -> Unit) {
        _busy.value = true
        launchSafe(onError = { _busy.value = false }) {
            val info = backup.restoreFirstRun(uri, password.toCharArray())
            _busy.value = false
            messenger.info(R.string.msg_restore_done, info.transactions)
            onDone()
        }
    }

    val users: StateFlow<List<UserEntity>?> = auth.observeActiveUsers().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _setupDone = MutableStateFlow<Boolean?>(null)
    val setupDone: StateFlow<Boolean?> = _setupDone.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _errorRes = MutableStateFlow<Int?>(null)
    val errorRes: StateFlow<Int?> = _errorRes.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun checkSetup() = viewModelScope.launch { _setupDone.value = auth.isSetupDone() }

    fun setup(business: String, name: String, username: String, pin: String, confirm: String, onDone: () -> Unit) {
        if (pin != confirm) { _errorRes.value = R.string.err_pin_mismatch; return }
        _busy.value = true
        launchSafe(onError = { t -> _busy.value = false; _errorRes.value = (t as? ValidationException)?.resId?.takeIf { it != 0 } }) {
            val owner = auth.setupOwner(business, name, username, pin)
            val result = auth.login(owner.id, pin)
            _busy.value = false
            if (result is LoginResult.Success) onDone()
        }
    }

    fun login(user: UserEntity, pin: String, onDone: () -> Unit) {
        _busy.value = true
        _errorRes.value = null
        launchSafe(onError = { _busy.value = false }) {
            when (val r = auth.login(user.id, pin)) {
                is LoginResult.Success -> {
                    _busy.value = false
                    onDone() // open the app at once; due recurring entries are added in the background
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
                        runCatching { recurring.processDue() }.onSuccess { n -> if (n > 0) messenger.info(R.string.msg_recurring_generated, n) }
                    }
                }
                is LoginResult.WrongPin -> _errorRes.value = R.string.err_wrong_pin
                is LoginResult.Locked -> { _errorRes.value = null; _error.value = DateRanges.formatDateTime(r.untilMillis) }
                LoginResult.Inactive -> _errorRes.value = R.string.err_user_inactive
                LoginResult.NotFound -> _errorRes.value = R.string.err_generic
            }
            _busy.value = false
        }
    }

    fun clearError() { _error.value = null; _errorRes.value = null }
}

@Composable
fun SplashScreen(onSetup: () -> Unit, onLogin: () -> Unit, vm: AuthViewModel = hiltViewModel()) {
    val done by vm.setupDone.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.checkSetup() }
    LaunchedEffect(done) {
        when (done) {
            true -> { com.smartexpense.pro.ui.StartupState.ready = true; onLogin() }
            false -> { com.smartexpense.pro.ui.StartupState.ready = true; onSetup() }
            null -> {}
        }
    }
    // Same navy as the system splash and the login header: no flash between them
    Box(Modifier.fillMaxSize().background(com.smartexpense.pro.ui.theme.AppTheme.finance.heroContainer))
}


@Composable
private fun BrandHeader(subtitle: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Surface(color = MaterialTheme.colorScheme.primary, shape = MaterialTheme.shapes.large, modifier = Modifier.size(64.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(32.dp))
            }
        }
        Spacer(Modifier.height(Spacing.md))
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
fun SetupScreen(onDone: () -> Unit, onRestored: () -> Unit = {}, vm: AuthViewModel = hiltViewModel()) {
    var business by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var pin by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    val errorRes by vm.errorRes.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var restorePw by remember { mutableStateOf("") }
    val openBackup = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { restoreUri = uri; restorePw = "" }
    }

    Column(
        Modifier.fillMaxSize().windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars).verticalScroll(rememberScrollState()).padding(Spacing.xl).readableWidth(560.dp),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        BrandHeader(stringResource(R.string.setup_subtitle))
        // Returning user on a new phone: restore everything from Google Drive first
        androidx.compose.material3.Card(
            colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = MaterialTheme.shapes.large,
        ) {
            Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.setup_restore_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                androidx.compose.material3.OutlinedButton(onClick = { openBackup.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.setup_restore))
                }
            }
        }
        LanguagePicker()
        OutlinedTextField(business, { business = it }, label = { Text(stringResource(R.string.business_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.owner_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(username, { username = it.trim() }, label = { Text(stringResource(R.string.username)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        PasswordField(pin, { if (it.length <= 6 && it.all(Char::isDigit)) pin = it }, stringResource(R.string.pin_hint), numeric = true)
        PasswordField(confirm, { if (it.length <= 6 && it.all(Char::isDigit)) confirm = it }, stringResource(R.string.confirm_pin), numeric = true)
        errorRes?.let {
            Text(stringResource(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        Text(stringResource(R.string.offline_promise), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        restoreUri?.let { uri ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { restoreUri = null },
                title = { Text(stringResource(R.string.setup_restore)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Text(stringResource(R.string.restore_password_hint), style = MaterialTheme.typography.bodySmall)
                        PasswordField(restorePw, { restorePw = it }, stringResource(R.string.backup_password))
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(enabled = restorePw.length >= 8, onClick = {
                        val pw = restorePw
                        restoreUri = null
                        vm.restoreFirstRun(uri, pw, onRestored)
                    }) { Text(stringResource(R.string.restore)) }
                },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { restoreUri = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        Button(
            onClick = { vm.setup(business, name, username, pin, confirm, onDone) },
            enabled = !busy && business.isNotBlank() && name.isNotBlank() && username.length >= 3 && pin.length >= 4,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            if (busy) androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            else Text(stringResource(R.string.create_account))
        }
    }
}

@Composable
fun LoginScreen(onLoggedIn: () -> Unit, vm: AuthViewModel = hiltViewModel()) {
    val users by vm.users.collectAsStateWithLifecycle()
    val errorRes by vm.errorRes.collectAsStateWithLifecycle()
    val lockedUntil by vm.error.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pin by rememberSaveable { mutableStateOf("") }

    val navy = com.smartexpense.pro.ui.theme.AppTheme.finance.heroContainer
    val list = users ?: run { Box(Modifier.fillMaxSize().background(navy)); return }
    val selected = list.firstOrNull { it.id == selectedId } ?: list.singleOrNull()

    val window = com.smartexpense.pro.ui.LocalWindowInfo.current
    val brand: @Composable (Boolean) -> Unit = { compactHeader ->
        Column(
            Modifier.fillMaxWidth().padding(top = if (compactHeader) 16.dp else 40.dp, bottom = if (compactHeader) 16.dp else 28.dp, start = Spacing.xl, end = Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(color = Color.White.copy(alpha = 0.12f), shape = MaterialTheme.shapes.large, modifier = Modifier.size(if (compactHeader) 44.dp else 60.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = Color.White, modifier = Modifier.size(if (compactHeader) 22.dp else 30.dp))
                }
            }
            Spacer(Modifier.height(Spacing.md))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, color = Color.White, textAlign = TextAlign.Center)
            Text(stringResource(R.string.login_subtitle), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center)
        }
    }
    // Phone landscape: profiles move to the left (navy) side so the right side is just the PIN pad
    val profilesLeft = window.twoPane && window.isShort
    val profiles: @Composable (Boolean) -> Unit = { onDark ->
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.md), modifier = Modifier.fillMaxWidth()) {
            items(list, key = { it.id }) { u ->
                ProfileAvatar(u, selected?.id == u.id, onDark) { selectedId = u.id; pin = ""; vm.clearError() }
            }
        }
    }
    val panel: @Composable (Modifier) -> Unit = { mod ->
        Column(
            mod.verticalScroll(rememberScrollState()).padding(horizontal = Spacing.xl, vertical = if (window.isShort) Spacing.sm else Spacing.xl).readableWidth(460.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (window.isShort) Spacing.xs else Spacing.lg),
        ) {
                if (!profilesLeft) {
                    Text(stringResource(R.string.choose_profile), style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
                    profiles(false)
                }
                if (selected != null) {
                    val submit = {
                        if (pin.length >= 4 && !busy) {
                            val entered = pin
                            pin = ""
                            vm.login(selected, entered, onLoggedIn)
                        }
                    }
                    PinDots(pin.length, busy)
                    // Fixed-height message line: the keypad never jumps when an error appears
                    Box(Modifier.fillMaxWidth().heightIn(min = if (window.isShort) 20.dp else 40.dp), contentAlignment = Alignment.Center) {
                        val msg = lockedUntil?.let { stringResource(R.string.err_locked_until, it) } ?: errorRes?.let { stringResource(it) }
                        if (msg != null) Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                    }
                    PinPad(
                        enabled = !busy,
                        canSubmit = pin.length >= 4,
                        onDigit = { d ->
                            if (pin.length < 6) {
                                pin += d
                                vm.clearError()
                                if (pin.length == 6) submit() // longest PIN: no need to press ✓
                            }
                        },
                        onBackspace = { pin = pin.dropLast(1) },
                        onSubmit = submit,
                    )
                }
        }
    }

    if (window.twoPane) {
        // Tablet / foldable / phone landscape: brand on the left, profiles and keypad on the right
        Row(Modifier.fillMaxSize().background(navy).windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars)) {
            Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    brand(window.isShort)
                    if (profilesLeft) {
                        Column(Modifier.padding(horizontal = Spacing.xl)) {
                            Text(stringResource(R.string.choose_profile), style = MaterialTheme.typography.titleSmall, color = Color.White, modifier = Modifier.padding(bottom = Spacing.sm))
                            profiles(true)
                        }
                    }
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp),
                modifier = Modifier.weight(if (window.width == com.smartexpense.pro.ui.WidthClass.EXPANDED) 1.2f else 1.4f).fillMaxSize(),
            ) {
                Box(contentAlignment = Alignment.Center) { panel(Modifier.fillMaxWidth()) }
            }
        }
    } else {
        Column(Modifier.fillMaxSize().background(navy).windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars)) {
            brand(window.isShort)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                modifier = Modifier.fillMaxSize(),
            ) { panel(Modifier.fillMaxSize()) }
        }
    }
}

@Composable
private fun ProfileAvatar(u: UserEntity, selected: Boolean, onDark: Boolean = false, onClick: () -> Unit) {
    val initials = u.displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() }
    Column(
        Modifier.width(76.dp).clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(vertical = 4.dp)
            .semantics { this.selected = selected },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
            shape = CircleShape,
            border = if (selected) androidx.compose.foundation.BorderStroke(3.dp, MaterialTheme.colorScheme.primaryContainer) else null,
            modifier = Modifier.size(56.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(initials, style = MaterialTheme.typography.titleMedium, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(u.displayName, style = MaterialTheme.typography.labelLarge, color = if (onDark) Color.White else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text(roleLabel(u.role), style = MaterialTheme.typography.labelSmall, color = if (onDark) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun PinDots(count: Int, busy: Boolean) {
    val desc = stringResource(R.string.cd_pin_entered, count)
    Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) {
        if (busy) {
            androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.semantics { contentDescription = desc }) {
                repeat(6) { i ->
                    val filled = i < count
                    val size by androidx.compose.animation.core.animateDpAsState(if (filled) 16.dp else 12.dp, label = "dot")
                    Box(
                        Modifier.size(16.dp), contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(size).background(
                                if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                CircleShape,
                            )
                        )
                    }
                }
            }
        }
    }
}

/**
 * Phone-style keypad: 3 equal columns of round keys, sized to the screen (max 72 dp).
 * Bottom row: backspace, 0, and a ✓ submit key that turns solid blue once 4+ digits are entered.
 */
@Composable
private fun PinPad(enabled: Boolean, canSubmit: Boolean, onDigit: (Char) -> Unit, onBackspace: () -> Unit, onSubmit: () -> Unit) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val short = com.smartexpense.pro.ui.LocalWindowInfo.current.isShort
        val gap = if (short) 16.dp else 20.dp
        // Width-based, and smaller on short screens (phone landscape) so the keypad fits without scrolling
        val key = minOf(if (short) 46.dp else 72.dp, (maxWidth - gap * 2) / 3)
        Column(verticalArrangement = Arrangement.spacedBy(if (short) 6.dp else 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            listOf("123", "456", "789").forEach { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    r.forEach { c -> PinKey(c.toString(), key, enabled) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); onDigit(c) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                val backDesc = stringResource(R.string.cd_backspace)
                Box(
                    Modifier.size(key).clip(CircleShape).clickable(enabled = enabled) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); onBackspace() }
                        .semantics { contentDescription = backDesc; role = androidx.compose.ui.semantics.Role.Button },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Backspace, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(26.dp)) }
                PinKey("0", key, enabled) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); onDigit('0') }
                val okDesc = stringResource(R.string.ok)
                val bg by androidx.compose.animation.animateColorAsState(
                    if (canSubmit && enabled) MaterialTheme.colorScheme.secondary else androidx.compose.ui.graphics.Color.Transparent, label = "ok",
                )
                val fg = if (canSubmit && enabled) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                Box(
                    Modifier.size(key).clip(CircleShape).background(bg)
                        .border(1.dp, if (canSubmit && enabled) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f), CircleShape)
                        .clickable(enabled = enabled && canSubmit) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); onSubmit() }
                        .semantics { contentDescription = okDesc; role = androidx.compose.ui.semantics.Role.Button },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Check, contentDescription = null, tint = fg, modifier = Modifier.size(30.dp)) }
            }
        }
    }
}

@Composable
private fun PinKey(label: String, size: androidx.compose.ui.unit.Dp, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics(mergeDescendants = true) { role = androidx.compose.ui.semantics.Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.displaySmall.copy(fontSize = androidx.compose.ui.unit.TextUnit(if (size < 56.dp) 22f else 28f, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = androidx.compose.ui.text.font.FontWeight.Light), color = MaterialTheme.colorScheme.onSurface)
    }
}
