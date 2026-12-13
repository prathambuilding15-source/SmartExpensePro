package com.smartexpense.pro.ui.screens.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smartexpense.pro.R
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.data.db.AuditDao
import com.smartexpense.pro.data.db.AuditLogEntity
import com.smartexpense.pro.data.db.TxRow
import com.smartexpense.pro.data.db.UserEntity
import com.smartexpense.pro.data.repo.AuthService
import com.smartexpense.pro.data.repo.SessionManager
import com.smartexpense.pro.data.repo.TransactionService
import com.smartexpense.pro.domain.ApprovalPolicy
import com.smartexpense.pro.domain.Decision
import com.smartexpense.pro.domain.Permission
import com.smartexpense.pro.domain.Role
import com.smartexpense.pro.domain.RolePermissions
import com.smartexpense.pro.ui.BaseViewModel
import com.smartexpense.pro.ui.Messenger
import com.smartexpense.pro.ui.components.AppTopBar
import com.smartexpense.pro.ui.components.EmptyState
import com.smartexpense.pro.ui.components.PasswordField
import com.smartexpense.pro.ui.components.SelectField
import com.smartexpense.pro.ui.components.TxListItem
import com.smartexpense.pro.ui.components.roleLabel
import com.smartexpense.pro.ui.navigation.Routes
import com.smartexpense.pro.ui.screens.transactions.DecisionDialog
import com.smartexpense.pro.ui.screens.transactions.SwitchRow
import com.smartexpense.pro.ui.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

// ---------------- Approvals inbox ----------------

@HiltViewModel
class ApprovalsViewModel @Inject constructor(
    private val tx: TransactionService,
    private val session: SessionManager,
    messenger: Messenger,
) : BaseViewModel(messenger) {
    val inbox: StateFlow<List<TxRow>?> = tx.observeApprovalInbox().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    fun canAct(r: TxRow): Boolean = session.user.value?.let { ApprovalPolicy.canAct(it.role, it.id, r.tx.createdBy, r.tx.status) } ?: false
    val hasInbox: Boolean get() = session.user.value?.let { ApprovalPolicy.inboxStatuses(it.role).isNotEmpty() } ?: false
    fun decide(id: Long, d: Decision, comment: String, onDone: () -> Unit) = launchSafe {
        tx.decide(id, d, comment)
        messenger.info(if (d == Decision.APPROVE) R.string.msg_approved else R.string.msg_rejected)
        onDone()
    }
}

@Composable
fun ApprovalsScreen(onBack: () -> Unit, navigate: (String) -> Unit, vm: ApprovalsViewModel = hiltViewModel()) {
    val inbox by vm.inbox.collectAsStateWithLifecycle()
    var pending by remember { mutableStateOf<Pair<Long, Decision>?>(null) }
    Column(Modifier.fillMaxSize()) {
        AppTopBar(stringResource(R.string.pending_approvals), onBack = onBack)
        Text(
            stringResource(R.string.approval_flow_hint), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Spacing.lg),
        )
        if (!vm.hasInbox) { EmptyState(R.string.access_denied); return@Column }
        LazyColumn(contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.lg)) {
            if (inbox?.isEmpty() == true) item { EmptyState(R.string.no_pending) }
            items(inbox.orEmpty(), key = { it.tx.id }) { r ->
                Column {
                    TxListItem(r, onClick = { navigate(Routes.txDetail(r.tx.id)) })
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.by_user, r.creatorName ?: "—"), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        if (vm.canAct(r)) {
                            TextButton(onClick = { pending = r.tx.id to Decision.REJECT }) {
                                Icon(Icons.Rounded.Cancel, contentDescription = null); Text(stringResource(R.string.reject))
                            }
                            TextButton(onClick = { pending = r.tx.id to Decision.APPROVE }) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null); Text(stringResource(R.string.approve))
                            }
                        } else {
                            Text(stringResource(R.string.cannot_approve_own), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
        }
    }
    pending?.let { (id, d) -> DecisionDialog(d, onConfirm = { c -> vm.decide(id, d, c) { pending = null } }, onDismiss = { pending = null }) }
}

// ---------------- Users & roles ----------------

@HiltViewModel
class UsersViewModel @Inject constructor(
    private val auth: AuthService,
    private val session: SessionManager,
    messenger: Messenger,
) : BaseViewModel(messenger) {
    val users: StateFlow<List<UserEntity>> = auth.observeAllUsers().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val me: UserEntity? get() = session.user.value
    fun assignableRoles(): List<Role> = Role.entries.filter { r -> me?.let { RolePermissions.canManageRole(it.role, r) } ?: false }
    fun canManage(u: UserEntity) = me?.let { RolePermissions.canManageRole(it.role, u.role) } ?: false

    fun create(name: String, username: String, role: Role, pin: String, onDone: () -> Unit) = launchSafe {
        auth.createUser(name, username, role, pin); messenger.info(R.string.msg_saved); onDone()
    }
    fun update(u: UserEntity, name: String, role: Role, active: Boolean, pin: String?, onDone: () -> Unit) = launchSafe {
        auth.updateUser(u.id, name, role, active, pin); messenger.info(R.string.msg_saved); onDone()
    }
    fun unlock(u: UserEntity) = launchSafe { auth.unlockUser(u.id); messenger.info(R.string.msg_saved) }
}

@Composable
fun UsersScreen(onBack: () -> Unit, vm: UsersViewModel = hiltViewModel()) {
    val users by vm.users.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<UserEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    Scaffold(
        topBar = { AppTopBar(stringResource(R.string.users_roles), onBack = onBack) },
        floatingActionButton = { FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add_user)) } },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = 88.dp)) {
            item { RoleMatrix() }
            items(users, key = { it.id }) { u ->
                val locked = u.lockedUntil > System.currentTimeMillis()
                ListItem(
                    leadingContent = { Icon(Icons.Rounded.Person, contentDescription = null) },
                    headlineContent = { Text(u.displayName + if (u.id == vm.me?.id) " (" + stringResource(R.string.you) + ")" else "") },
                    supportingContent = {
                        Text(listOfNotNull("@" + u.username, roleLabel(u.role), if (!u.active) stringResource(R.string.inactive) else null, if (locked) stringResource(R.string.locked) else null).joinToString(" · "))
                    },
                    trailingContent = { if (locked && vm.canManage(u)) TextButton(onClick = { vm.unlock(u) }) { Text(stringResource(R.string.unlock)) } },
                    modifier = Modifier.clickable(enabled = vm.canManage(u)) { editing = u },
                )
            }
        }
    }
    if (creating) UserDialog(null, vm.assignableRoles(), onDismiss = { creating = false }) { name, username, role, _, pin ->
        vm.create(name, username, role, pin ?: "") { creating = false }
    }
    editing?.let { u ->
        UserDialog(u, vm.assignableRoles(), onDismiss = { editing = null }) { name, _, role, active, pin -> vm.update(u, name, role, active, pin) { editing = null } }
    }
}

@Composable
private fun UserDialog(
    existing: UserEntity?,
    roles: List<Role>,
    onDismiss: () -> Unit,
    onSave: (name: String, username: String, role: Role, active: Boolean, pin: String?) -> Unit,
) {
    var name by remember { mutableStateOf(existing?.displayName ?: "") }
    var username by remember { mutableStateOf(existing?.username ?: "") }
    var role by remember { mutableStateOf(existing?.role ?: roles.lastOrNull() ?: Role.EMPLOYEE) }
    var active by remember { mutableStateOf(existing?.active ?: true) }
    var pin by remember { mutableStateOf("") }
    val roleNames = Role.entries.associateWith { roleLabel(it) }
    val pinOk = if (existing == null) pin.length in 4..6 else pin.isEmpty() || pin.length in 4..6
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.add_user else R.string.edit_user)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(username, { username = it.trim().take(20) }, label = { Text(stringResource(R.string.username)) }, singleLine = true, enabled = existing == null, modifier = Modifier.fillMaxWidth())
                SelectField(stringResource(R.string.role), roles.ifEmpty { listOf(role) }, role, { roleNames[it] ?: it.name }, { if (it != null) role = it })
                PasswordField(pin, { if (it.length <= 6 && it.all(Char::isDigit)) pin = it }, stringResource(if (existing == null) R.string.pin_hint else R.string.reset_pin_optional), numeric = true)
                if (existing != null) SwitchRow(stringResource(R.string.active), active) { active = it }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && username.length >= 3 && pinOk, onClick = { onSave(name, username, role, active, pin.ifEmpty { null }) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Shows what each role can do, generated from RolePermissions so the UI never drifts from enforcement. */
@Composable
private fun RoleMatrix() {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.padding(vertical = Spacing.sm)) {
        TextButton(onClick = { expanded = !expanded }) { Text(stringResource(if (expanded) R.string.hide_permissions else R.string.show_permissions)) }
        if (expanded) {
            Role.entries.forEach { r ->
                Text(roleLabel(r), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Spacing.sm))
                Text(
                    RolePermissions.of(r).map { permissionLabel(it) }.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun permissionLabel(p: Permission): String = stringResource(
    when (p) {
        Permission.VIEW_DASHBOARD -> R.string.p_view_dashboard
        Permission.VIEW_ALL_TRANSACTIONS -> R.string.p_view_all
        Permission.CREATE_TRANSACTION -> R.string.p_create
        Permission.EDIT_OWN_TRANSACTION -> R.string.p_edit_own
        Permission.EDIT_ANY_TRANSACTION -> R.string.p_edit_any
        Permission.DELETE_TRANSACTION -> R.string.p_delete
        Permission.APPROVE_AS_MANAGER -> R.string.p_approve_manager
        Permission.APPROVE_AS_OWNER -> R.string.p_approve_owner
        Permission.RECORD_PAYMENTS -> R.string.p_payments
        Permission.VIEW_REPORTS -> R.string.p_reports
        Permission.EXPORT_REPORTS -> R.string.p_export
        Permission.MANAGE_MASTERS -> R.string.p_masters
        Permission.MANAGE_BUDGETS -> R.string.p_budgets
        Permission.MANAGE_RECURRING -> R.string.p_recurring
        Permission.MANAGE_USERS -> R.string.p_users
        Permission.VIEW_AUDIT_LOG -> R.string.p_audit
        Permission.BACKUP_RESTORE -> R.string.p_backup
    }
)

// ---------------- Audit log ----------------

@HiltViewModel
class AuditViewModel @Inject constructor(dao: AuditDao, session: SessionManager, messenger: Messenger) : BaseViewModel(messenger) {
    // Read access is enforced here too, not only by the navigation guard.
    val logs: StateFlow<List<AuditLogEntity>> =
        (if (session.has(Permission.VIEW_AUDIT_LOG)) dao.observeLatest(1000) else kotlinx.coroutines.flow.flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

@Composable
fun AuditLogScreen(onBack: () -> Unit, vm: AuditViewModel = hiltViewModel()) {
    val logs by vm.logs.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val shown = logs.filter { query.isBlank() || listOf(it.userName, it.action, it.entityType, it.details).any { f -> f.contains(query, ignoreCase = true) } }
    Column(Modifier.fillMaxSize()) {
        AppTopBar(stringResource(R.string.audit_log), onBack = onBack)
        OutlinedTextField(query, { query = it }, placeholder = { Text(stringResource(R.string.search_hint)) }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg))
        LazyColumn(contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.lg)) {
            if (shown.isEmpty()) item { EmptyState(R.string.no_items, icon = Icons.Rounded.History) }
            items(shown, key = { it.id }) { a ->
                Column(Modifier.padding(vertical = 6.dp)) {
                    Text("${a.action} · ${a.entityType}${a.entityId?.let { " #$it" } ?: ""}", style = MaterialTheme.typography.bodyMedium)
                    Text("${a.userName} · ${DateRanges.formatDateTime(a.timestamp)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (a.details.isNotBlank()) Text(a.details, style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            }
        }
    }
}
