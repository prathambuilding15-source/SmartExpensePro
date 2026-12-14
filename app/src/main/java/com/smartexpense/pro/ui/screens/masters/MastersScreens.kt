package com.smartexpense.pro.ui.screens.masters

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.smartexpense.pro.ui.theme.readableOn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smartexpense.pro.R
import com.smartexpense.pro.core.Money
import com.smartexpense.pro.data.db.BudgetEntity
import com.smartexpense.pro.data.db.CategoryEntity
import com.smartexpense.pro.data.db.PartyEntity
import com.smartexpense.pro.data.db.PaymentMethodEntity
import com.smartexpense.pro.data.repo.CATEGORY_COLORS
import com.smartexpense.pro.data.repo.MasterRepository
import com.smartexpense.pro.domain.PartyKind
import com.smartexpense.pro.domain.PaymentKind
import com.smartexpense.pro.domain.TxType
import com.smartexpense.pro.ui.BaseViewModel
import com.smartexpense.pro.ui.Messenger
import com.smartexpense.pro.ui.components.AppTopBar
import com.smartexpense.pro.ui.components.ColorDot
import com.smartexpense.pro.ui.components.ConfirmDialog
import com.smartexpense.pro.ui.components.EmptyState
import com.smartexpense.pro.ui.components.MoneyField
import com.smartexpense.pro.ui.components.SelectField
import com.smartexpense.pro.ui.components.partyKindLabel
import com.smartexpense.pro.ui.components.paymentKindLabel
import com.smartexpense.pro.ui.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MastersViewModel @Inject constructor(private val repo: MasterRepository, messenger: Messenger) : BaseViewModel(messenger) {
    val categories: StateFlow<List<CategoryEntity>> = repo.observeCategories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val methods: StateFlow<List<PaymentMethodEntity>> = repo.observePaymentMethods().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val parties: StateFlow<List<PartyEntity>> = repo.observeParties().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val budgets: StateFlow<List<BudgetEntity>> = repo.observeBudgets().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun done(onDone: () -> Unit) { messenger.info(R.string.msg_saved); onDone() }
    private fun deletedOrArchived(archived: Boolean) = messenger.info(if (archived) R.string.msg_archived else R.string.msg_deleted)

    fun saveCategory(c: CategoryEntity, onDone: () -> Unit) = launchSafe { repo.saveCategory(c); done(onDone) }
    fun deleteCategory(c: CategoryEntity) = launchSafe { deletedOrArchived(repo.deleteCategory(c)) }
    fun saveMethod(m: PaymentMethodEntity, onDone: () -> Unit) = launchSafe { repo.savePaymentMethod(m); done(onDone) }
    fun deleteMethod(m: PaymentMethodEntity) = launchSafe { deletedOrArchived(repo.deletePaymentMethod(m)) }
    fun saveParty(p: PartyEntity, onDone: () -> Unit) = launchSafe { repo.saveParty(p); done(onDone) }
    fun deleteParty(p: PartyEntity) = launchSafe { deletedOrArchived(repo.deleteParty(p)) }
    fun saveBudget(b: BudgetEntity, onDone: () -> Unit) = launchSafe { repo.saveBudget(b); done(onDone) }
    fun deleteBudget(b: BudgetEntity) = launchSafe { repo.deleteBudget(b); messenger.info(R.string.msg_deleted) }
}

@Composable
private fun MasterScaffold(title: String, onBack: () -> Unit, onAdd: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        topBar = { AppTopBar(title, onBack = onBack) },
        floatingActionButton = { FloatingActionButton(onClick = onAdd) { Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add)) } },
        content = content,
    )
}

// ---------------- Categories & subcategories ----------------

@Composable
fun CategoriesScreen(onBack: () -> Unit, vm: MastersViewModel = hiltViewModel()) {
    val all by vm.categories.collectAsStateWithLifecycle()
    var type by remember { mutableStateOf(TxType.EXPENSE) }
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var deleting by remember { mutableStateOf<CategoryEntity?>(null) }
    val parents = all.filter { it.parentId == null && it.type == type }

    MasterScaffold(stringResource(R.string.categories), onBack, onAdd = { editing = CategoryEntity(name = "", type = type, colorArgb = CATEGORY_COLORS[parents.size % CATEGORY_COLORS.size]) }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = 88.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = Spacing.sm)) {
                    FilterChip(selected = type == TxType.EXPENSE, onClick = { type = TxType.EXPENSE }, label = { Text(stringResource(R.string.expense)) })
                    FilterChip(selected = type == TxType.INCOME, onClick = { type = TxType.INCOME }, label = { Text(stringResource(R.string.income)) })
                }
            }
            if (parents.isEmpty()) item { EmptyState(R.string.no_items) }
            parents.forEach { p ->
                item(key = p.id) {
                    ListItem(
                        leadingContent = { com.smartexpense.pro.ui.components.IconBadge(com.smartexpense.pro.ui.components.categoryIcon(p.iconKey), tint = Color.White, container = Color(p.colorArgb.toInt()).readableOn(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.onSurfaceVariant), size = 36) },
                        headlineContent = { Text(p.name, style = MaterialTheme.typography.titleSmall) },
                        trailingContent = {
                            Row {
                                IconButton(onClick = { editing = CategoryEntity(name = "", parentId = p.id, type = p.type, colorArgb = p.colorArgb) }) {
                                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add_subcategory_to, p.name))
                                }
                                IconButton(onClick = { deleting = p }) { Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete)) }
                            }
                        },
                        modifier = Modifier.clickable { editing = p },
                    )
                }
                all.filter { it.parentId == p.id }.forEach { c ->
                    item(key = c.id) {
                        ListItem(
                            headlineContent = { Text("› " + c.name) },
                            trailingContent = { IconButton(onClick = { deleting = c }) { Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete)) } },
                            modifier = Modifier.padding(start = Spacing.xl).clickable { editing = c },
                        )
                    }
                }
                item(key = "div${p.id}") { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)) }
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }
    editing?.let { c -> CategoryDialog(c, onSave = { vm.saveCategory(it) { editing = null } }, onDismiss = { editing = null }) }
    deleting?.let { c ->
        ConfirmDialog(stringResource(R.string.delete), stringResource(R.string.delete_master_msg, c.name), stringResource(R.string.delete),
            onConfirm = { vm.deleteCategory(c) }, onDismiss = { deleting = null }, destructive = true)
    }
}

@Composable
private fun CategoryDialog(initial: CategoryEntity, onSave: (CategoryEntity) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var color by remember { mutableStateOf(initial.colorArgb) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial.parentId == null) R.string.category else R.string.subcategory)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (initial.parentId == null) {
                    Text(stringResource(R.string.color), style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CATEGORY_COLORS.forEachIndexed { i, c ->
                            val desc = stringResource(R.string.cd_color_n, i + 1)
                            Surface(
                                color = Color(c.toInt()), shape = CircleShape,
                                modifier = Modifier.size(48.dp).clickable { color = c }.semantics { contentDescription = desc; selected = color == c },
                            ) {
                                if (color == c) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.padding(8.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(initial.copy(name = name, colorArgb = color)) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// ---------------- Payment methods ----------------

@Composable
fun PaymentMethodsScreen(onBack: () -> Unit, vm: MastersViewModel = hiltViewModel()) {
    val list by vm.methods.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<PaymentMethodEntity?>(null) }
    var deleting by remember { mutableStateOf<PaymentMethodEntity?>(null) }
    MasterScaffold(stringResource(R.string.payment_methods), onBack, onAdd = { editing = PaymentMethodEntity(name = "", kind = PaymentKind.CASH) }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = 88.dp)) {
            if (list.isEmpty()) item { EmptyState(R.string.no_items) }
            items(list, key = { it.id }) { m ->
                ListItem(
                    headlineContent = { Text(m.name) },
                    supportingContent = {
                        Text(listOf(paymentKindLabel(m.kind), m.details, stringResource(R.string.opening_balance) + " " + Money.format(m.openingBalance)).filter { it.isNotBlank() }.joinToString(" · "))
                    },
                    trailingContent = { IconButton(onClick = { deleting = m }) { Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete)) } },
                    modifier = Modifier.clickable { editing = m },
                )
            }
        }
    }
    editing?.let { m -> MethodDialog(m, onSave = { vm.saveMethod(it) { editing = null } }, onDismiss = { editing = null }) }
    deleting?.let { m ->
        ConfirmDialog(stringResource(R.string.delete), stringResource(R.string.delete_master_msg, m.name), stringResource(R.string.delete),
            onConfirm = { vm.deleteMethod(m) }, onDismiss = { deleting = null }, destructive = true)
    }
}

@Composable
private fun MethodDialog(initial: PaymentMethodEntity, onSave: (PaymentMethodEntity) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var kind by remember { mutableStateOf(initial.kind) }
    var details by remember { mutableStateOf(initial.details) }
    var opening by remember { mutableStateOf(if (initial.openingBalance == 0L) "" else Money.toInput(initial.openingBalance)) }
    val kindNames = PaymentKind.entries.associateWith { paymentKindLabel(it) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.payment_method)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                SelectField(stringResource(R.string.type), PaymentKind.entries, kind, { kindNames[it] ?: it.name }, { if (it != null) kind = it })
                OutlinedTextField(
                    details, { details = it.take(60) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(if (kind == PaymentKind.UPI) R.string.upi_id else R.string.details_optional)) },
                )
                MoneyField(opening, { opening = it }, stringResource(R.string.opening_balance))
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                onSave(initial.copy(name = name, kind = kind, details = details, openingBalance = Money.parse(opening) ?: 0))
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// ---------------- Parties (suppliers, customers, employees) ----------------

@Composable
fun PartiesScreen(onBack: () -> Unit, vm: MastersViewModel = hiltViewModel()) {
    val list by vm.parties.collectAsStateWithLifecycle()
    var kind by remember { mutableStateOf(PartyKind.SUPPLIER) }
    var editing by remember { mutableStateOf<PartyEntity?>(null) }
    var deleting by remember { mutableStateOf<PartyEntity?>(null) }
    val shown = list.filter { it.kind == kind }
    MasterScaffold(stringResource(R.string.parties), onBack, onAdd = { editing = PartyEntity(name = "", kind = kind) }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = 88.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = Spacing.sm)) {
                    PartyKind.entries.forEach { k -> FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(partyKindLabel(k)) }) }
                }
            }
            if (shown.isEmpty()) item { EmptyState(R.string.no_items) }
            items(shown, key = { it.id }) { p ->
                ListItem(
                    headlineContent = { Text(p.name) },
                    supportingContent = { Text(listOf(p.phone, p.gstin).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { partyKindLabel(p.kind) }) },
                    trailingContent = { IconButton(onClick = { deleting = p }) { Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete)) } },
                    modifier = Modifier.clickable { editing = p },
                )
            }
        }
    }
    editing?.let { p -> PartyDialog(p, onSave = { vm.saveParty(it) { editing = null } }, onDismiss = { editing = null }) }
    deleting?.let { p ->
        ConfirmDialog(stringResource(R.string.delete), stringResource(R.string.delete_master_msg, p.name), stringResource(R.string.delete),
            onConfirm = { vm.deleteParty(p) }, onDismiss = { deleting = null }, destructive = true)
    }
}

@Composable
private fun PartyDialog(initial: PartyEntity, onSave: (PartyEntity) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var kind by remember { mutableStateOf(initial.kind) }
    var phone by remember { mutableStateOf(initial.phone) }
    var gstin by remember { mutableStateOf(initial.gstin) }
    var notes by remember { mutableStateOf(initial.notes) }
    val gstinOk = gstin.isBlank() || MasterRepository.GSTIN_REGEX.matches(gstin.trim().uppercase())
    val kindNames = PartyKind.entries.associateWith { partyKindLabel(it) }
    val gstinError = if (gstinOk) null else stringResource(R.string.invalid_gstin)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.party)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(name, { name = it.take(60) }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                SelectField(stringResource(R.string.type), PartyKind.entries, kind, { kindNames[it] ?: it.name }, { if (it != null) kind = it })
                OutlinedTextField(phone, { phone = it.take(15) }, label = { Text(stringResource(R.string.phone)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone))
                OutlinedTextField(
                    gstin, { gstin = it.uppercase().take(15) }, label = { Text(stringResource(R.string.gstin)) }, singleLine = true,
                    isError = !gstinOk, supportingText = gstinError?.let { msg -> { Text(msg) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(notes, { notes = it.take(200) }, label = { Text(stringResource(R.string.note)) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && gstinOk, onClick = { onSave(initial.copy(name = name, kind = kind, phone = phone, gstin = gstin, notes = notes)) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// ---------------- Budgets ----------------

@Composable
fun BudgetsScreen(onBack: () -> Unit, vm: MastersViewModel = hiltViewModel()) {
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<BudgetEntity?>(null) }
    val names = cats.associate { it.id to it.name }
    MasterScaffold(stringResource(R.string.budgets), onBack, onAdd = { editing = BudgetEntity(monthlyLimit = 0) }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = 88.dp)) {
            item { Text(stringResource(R.string.budgets_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = Spacing.sm)) }
            if (budgets.isEmpty()) item { EmptyState(R.string.no_budgets) }
            items(budgets, key = { it.id }) { b ->
                ListItem(
                    headlineContent = { Text(b.categoryId?.let { names[it] } ?: stringResource(R.string.overall_budget)) },
                    supportingContent = { Text(stringResource(R.string.per_month, Money.format(b.monthlyLimit))) },
                    trailingContent = { IconButton(onClick = { vm.deleteBudget(b) }) { Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete)) } },
                    modifier = Modifier.clickable { editing = b },
                )
            }
        }
    }
    editing?.let { b ->
        var catId by remember(b) { mutableStateOf(b.categoryId) }
        var limit by remember(b) { mutableStateOf(if (b.monthlyLimit == 0L) "" else Money.toInput(b.monthlyLimit)) }
        val expenseCats = cats.filter { it.parentId == null && it.type == TxType.EXPENSE }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(stringResource(R.string.budget)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    SelectField(stringResource(R.string.category), expenseCats, expenseCats.firstOrNull { it.id == catId }, { it.name }, { catId = it?.id },
                        allowNone = true, noneLabel = stringResource(R.string.overall_budget))
                    MoneyField(limit, { limit = it }, stringResource(R.string.monthly_limit))
                }
            },
            confirmButton = {
                TextButton(enabled = (Money.parse(limit) ?: 0) > 0, onClick = {
                    vm.saveBudget(b.copy(categoryId = catId, monthlyLimit = Money.parse(limit) ?: 0)) { editing = null }
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
