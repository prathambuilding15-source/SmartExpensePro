package com.smartexpense.pro.ui.screens.recurring

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smartexpense.pro.R
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.core.Gst
import com.smartexpense.pro.core.Money
import com.smartexpense.pro.data.db.CategoryEntity
import com.smartexpense.pro.data.db.PartyEntity
import com.smartexpense.pro.data.db.PaymentMethodEntity
import com.smartexpense.pro.data.db.RecurringRuleEntity
import com.smartexpense.pro.data.repo.MasterRepository
import com.smartexpense.pro.data.repo.RecurringService
import com.smartexpense.pro.data.repo.SessionManager
import com.smartexpense.pro.domain.Frequency
import com.smartexpense.pro.domain.TxType
import com.smartexpense.pro.ui.BaseViewModel
import com.smartexpense.pro.ui.Messenger
import com.smartexpense.pro.ui.components.AmountText
import com.smartexpense.pro.ui.components.AppTopBar
import com.smartexpense.pro.ui.components.ConfirmDialog
import com.smartexpense.pro.ui.components.DateField
import com.smartexpense.pro.ui.components.EmptyState
import com.smartexpense.pro.ui.components.LoadingBox
import com.smartexpense.pro.ui.components.MoneyField
import com.smartexpense.pro.ui.components.SelectField
import com.smartexpense.pro.ui.components.frequencyLabel
import com.smartexpense.pro.ui.screens.transactions.SwitchRow
import com.smartexpense.pro.ui.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class RecurringViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val service: RecurringService,
    private val session: SessionManager,
    masters: MasterRepository,
    messenger: Messenger,
) : BaseViewModel(messenger) {
    val rules: StateFlow<List<RecurringRuleEntity>?> = service.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val categories: StateFlow<List<CategoryEntity>> = masters.observeCategories().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val methods: StateFlow<List<PaymentMethodEntity>> = masters.observePaymentMethods().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val parties: StateFlow<List<PartyEntity>> = masters.observeParties().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val editId = savedState.get<Long>("id") ?: 0L
    private val _rule = MutableStateFlow<RecurringRuleEntity?>(null)
    val rule: StateFlow<RecurringRuleEntity?> = _rule.asStateFlow()

    init {
        launchSafe {
            _rule.value = if (editId != 0L) service.byId(editId) else {
                val now = System.currentTimeMillis()
                RecurringRuleEntity(title = "", type = TxType.EXPENSE, amount = 0, frequency = Frequency.MONTHLY, startDate = now, nextDueDate = now, createdBy = session.current().id)
            }
        }
    }

    fun save(r: RecurringRuleEntity, onDone: () -> Unit) = launchSafe {
        service.save(r)
        val n = service.processDue()
        if (n > 0) messenger.info(R.string.msg_recurring_generated, n) else messenger.info(R.string.msg_saved)
        onDone()
    }

    fun delete(r: RecurringRuleEntity) = launchSafe { service.delete(r); messenger.info(R.string.msg_deleted) }
    fun toggleActive(r: RecurringRuleEntity) = launchSafe { service.save(r.copy(active = !r.active)) }
}

@Composable
fun RecurringListScreen(onBack: () -> Unit, navigate: (String) -> Unit, vm: RecurringViewModel = hiltViewModel()) {
    val rules by vm.rules.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<RecurringRuleEntity?>(null) }
    Scaffold(
        topBar = { AppTopBar(stringResource(R.string.recurring), onBack = onBack) },
        floatingActionButton = {
            FloatingActionButton(onClick = { navigate(com.smartexpense.pro.ui.navigation.Routes.recurringEdit()) }) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add))
            }
        },
    ) { pad ->
        val list = rules ?: run { LoadingBox(Modifier.padding(pad)); return@Scaffold }
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = 88.dp)) {
            item { Text(stringResource(R.string.recurring_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = Spacing.sm)) }
            if (list.isEmpty()) item { EmptyState(R.string.no_recurring, icon = Icons.Rounded.Repeat) }
            items(list, key = { it.id }) { r ->
                ListItem(
                    headlineContent = { Text(r.title) },
                    supportingContent = {
                        Text(
                            stringResource(R.string.every_n, r.interval, frequencyLabel(r.frequency)) + " · " +
                                if (r.active) stringResource(R.string.next_due, DateRanges.formatDate(r.nextDueDate)) else stringResource(R.string.paused)
                        )
                    },
                    leadingContent = { Switch(checked = r.active, onCheckedChange = { vm.toggleActive(r) }) },
                    trailingContent = {
                        Row {
                            AmountText(r.amount, r.type, style = MaterialTheme.typography.titleSmall)
                            IconButton(onClick = { deleting = r }) { Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete)) }
                        }
                    },
                    modifier = Modifier.clickable { navigate(com.smartexpense.pro.ui.navigation.Routes.recurringEdit(r.id)) },
                )
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }
    deleting?.let { r ->
        ConfirmDialog(stringResource(R.string.delete), stringResource(R.string.delete_master_msg, r.title), stringResource(R.string.delete),
            onConfirm = { vm.delete(r) }, onDismiss = { deleting = null }, destructive = true)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun RecurringEditScreen(onBack: () -> Unit, vm: RecurringViewModel = hiltViewModel()) {
    val initial by vm.rule.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val methods by vm.methods.collectAsStateWithLifecycle()
    val parties by vm.parties.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        AppTopBar(stringResource(R.string.recurring), onBack = onBack)
        val base = initial ?: run { LoadingBox(); return@Column }
        var r by remember(base.id) { mutableStateOf(base) }
        var amount by remember(base.id) { mutableStateOf(if (base.amount == 0L) "" else Money.toInput(base.amount)) }
        var interval by remember(base.id) { mutableStateOf(base.interval.toString()) }
        var hasEnd by remember(base.id) { mutableStateOf(base.endDate != null) }
        val freqNames = Frequency.entries.associateWith { frequencyLabel(it) }
        val top = cats.filter { it.parentId == null && it.type == r.type }
        val subs = cats.filter { it.parentId != null && it.parentId == r.categoryId }
        val parsedAmount = Money.parse(amount) ?: 0
        val parsedInterval = interval.toIntOrNull() ?: 0

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(TxType.EXPENSE, TxType.INCOME).forEachIndexed { i, t ->
                    SegmentedButton(selected = r.type == t, onClick = { r = r.copy(type = t, categoryId = null, subcategoryId = null) }, shape = SegmentedButtonDefaults.itemShape(i, 2)) {
                        Text(stringResource(if (t == TxType.EXPENSE) R.string.expense else R.string.income))
                    }
                }
            }
            OutlinedTextField(r.title, { r = r.copy(title = it.take(80)) }, label = { Text(stringResource(R.string.title_field)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            MoneyField(amount, { amount = it }, stringResource(R.string.amount_incl_gst))
            SelectField(stringResource(R.string.gst_rate), Gst.STANDARD_RATES_BP, r.gstRateBp, { Gst.label(it) }, { r = r.copy(gstRateBp = it ?: 0) })
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(
                    interval, { v -> if (v.length <= 3 && v.all(Char::isDigit)) interval = v }, label = { Text(stringResource(R.string.every)) },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(0.4f),
                )
                SelectField(stringResource(R.string.frequency), Frequency.entries, r.frequency, { freqNames[it] ?: it.name }, { if (it != null) r = r.copy(frequency = it) }, modifier = Modifier.weight(0.6f))
            }
            DateField(stringResource(R.string.start_date), r.startDate, { r = r.copy(startDate = it) }, allowFuture = true)
            SwitchRow(stringResource(R.string.has_end_date), hasEnd) { hasEnd = it }
            if (hasEnd) DateField(stringResource(R.string.end_date), r.endDate ?: r.startDate, { r = r.copy(endDate = it) }, allowFuture = true)
            SelectField(stringResource(R.string.category), top, top.firstOrNull { it.id == r.categoryId }, { it.name }, { r = r.copy(categoryId = it?.id, subcategoryId = null) })
            if (subs.isNotEmpty()) SelectField(stringResource(R.string.subcategory), subs, subs.firstOrNull { it.id == r.subcategoryId }, { it.name }, { r = r.copy(subcategoryId = it?.id) }, allowNone = true)
            SelectField(stringResource(R.string.payment_method), methods, methods.firstOrNull { it.id == r.paymentMethodId }, { it.name }, { r = r.copy(paymentMethodId = it?.id) }, allowNone = true)
            SelectField(stringResource(R.string.party), parties, parties.firstOrNull { it.id == r.partyId }, { it.name }, { r = r.copy(partyId = it?.id) }, allowNone = true)
            SwitchRow(stringResource(R.string.auto_mark_paid), r.autoMarkPaid) { r = r.copy(autoMarkPaid = it) }
            SwitchRow(stringResource(R.string.personal_private), r.isPersonal, icon = true, enabled = r.id == 0L) { r = r.copy(isPersonal = it) }
            OutlinedTextField(r.note, { r = r.copy(note = it.take(500)) }, label = { Text(stringResource(R.string.note)) }, modifier = Modifier.fillMaxWidth())
            Button(
                enabled = r.title.isNotBlank() && parsedAmount > 0 && parsedInterval in 1..366 && r.categoryId != null,
                onClick = {
                    val toSave = r.copy(
                        amount = parsedAmount, interval = parsedInterval, endDate = if (hasEnd) (r.endDate ?: r.startDate) else null,
                        nextDueDate = if (r.id == 0L || r.startDate != base.startDate) r.startDate else r.nextDueDate,
                    )
                    vm.save(toSave, onBack)
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(stringResource(R.string.save)) }
            Spacer(Modifier.height(Spacing.xl))
        }
    }
}
