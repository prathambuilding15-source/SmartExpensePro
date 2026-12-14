package com.smartexpense.pro.ui.screens.transactions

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.smartexpense.pro.ui.components.ShimmerRow
import androidx.compose.material.icons.rounded.ReceiptLong
import kotlinx.coroutines.flow.flowOn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.smartexpense.pro.ui.theme.AppTheme
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smartexpense.pro.R
import com.smartexpense.pro.core.DateRange
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.core.PeriodPreset
import com.smartexpense.pro.data.db.CategoryEntity
import com.smartexpense.pro.data.db.PartyEntity
import com.smartexpense.pro.data.db.PaymentMethodEntity
import com.smartexpense.pro.data.db.TxRow
import com.smartexpense.pro.data.repo.MasterRepository
import com.smartexpense.pro.data.repo.SessionManager
import com.smartexpense.pro.data.repo.TransactionService
import com.smartexpense.pro.domain.ApprovalStatus
import com.smartexpense.pro.domain.PaymentState
import com.smartexpense.pro.domain.Permission
import com.smartexpense.pro.domain.TxType
import com.smartexpense.pro.domain.paymentState
import com.smartexpense.pro.ui.BaseViewModel
import com.smartexpense.pro.ui.Messenger
import com.smartexpense.pro.ui.components.AmountText
import com.smartexpense.pro.ui.components.AppTopBar
import com.smartexpense.pro.ui.components.ConfirmDialog
import com.smartexpense.pro.ui.components.EmptyState
import com.smartexpense.pro.ui.components.PeriodSelector
import com.smartexpense.pro.ui.components.SelectField
import com.smartexpense.pro.ui.components.TxListItem
import com.smartexpense.pro.ui.components.paymentStateLabel
import com.smartexpense.pro.ui.components.statusLabel
import com.smartexpense.pro.ui.navigation.Routes
import com.smartexpense.pro.ui.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

enum class SortOrder { DATE_DESC, DATE_ASC, AMOUNT_DESC, AMOUNT_ASC }

data class TxFilter(
    val query: String = "",
    val type: TxType? = null,
    val categoryId: Long? = null,
    val methodId: Long? = null,
    val partyId: Long? = null,
    val status: ApprovalStatus? = null,
    val payState: PaymentState? = null,
    val personalOnly: Boolean = false,
    val sort: SortOrder = SortOrder.DATE_DESC,
) {
    val activeCount: Int get() = listOf(type, categoryId, methodId, partyId, status, payState).count { it != null } + if (personalOnly) 1 else 0

    fun apply(rows: List<TxRow>): List<TxRow> {
        val q = query.trim().lowercase()
        val filtered = rows.filter { r ->
            val t = r.tx
            (q.isEmpty() || t.title.lowercase().contains(q) || t.note.lowercase().contains(q) || t.reference.lowercase().contains(q) ||
                (r.partyName?.lowercase()?.contains(q) == true) || (r.categoryName?.lowercase()?.contains(q) == true) ||
                com.smartexpense.pro.core.Money.toInput(t.amount).contains(q)) &&
                (type == null || t.type == type) &&
                (categoryId == null || t.categoryId == categoryId || t.subcategoryId == categoryId) &&
                (methodId == null || t.paymentMethodId == methodId) &&
                (partyId == null || t.partyId == partyId) &&
                (status == null || t.status == status) &&
                (payState == null || paymentState(t.amount, r.paidAmount) == payState) &&
                (!personalOnly || t.isPersonal)
        }
        return when (sort) {
            SortOrder.DATE_DESC -> filtered.sortedWith(compareByDescending<TxRow> { it.tx.date }.thenByDescending { it.tx.id })
            SortOrder.DATE_ASC -> filtered.sortedWith(compareBy<TxRow> { it.tx.date }.thenBy { it.tx.id })
            SortOrder.AMOUNT_DESC -> filtered.sortedByDescending { it.tx.amount }
            SortOrder.AMOUNT_ASC -> filtered.sortedBy { it.tx.amount }
        }
    }
}

/** One day in the list, worked out in the background (not while drawing). */
data class DayGroup(val day: java.time.LocalDate, val rows: List<TxRow>, val net: Long)

data class TxListState(
    val rows: List<TxRow> = emptyList(),
    val days: List<DayGroup> = emptyList(),
    val totalIncome: Long = 0,
    val totalExpense: Long = 0,
    val loading: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TransactionListViewModel @Inject constructor(
    private val tx: TransactionService,
    masters: MasterRepository,
    private val session: SessionManager,
    messenger: Messenger,
) : BaseViewModel(messenger) {
    val period = MutableStateFlow(PeriodPreset.THIS_MONTH to DateRanges.forPreset(PeriodPreset.THIS_MONTH))
    val filter = MutableStateFlow(TxFilter())

    val categories: StateFlow<List<CategoryEntity>> = masters.observeCategories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val methods: StateFlow<List<PaymentMethodEntity>> = masters.observePaymentMethods().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val parties: StateFlow<List<PartyEntity>> = masters.observeParties().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val state: StateFlow<TxListState> = combine(
        period.flatMapLatest { (_, r) -> tx.observeRows(r.start, r.end) }, filter,
    ) { rows, f ->
        val list = f.apply(rows)
        val counted = list.filter { it.tx.status == ApprovalStatus.APPROVED }
        TxListState(
            rows = list,
            days = list.groupBy { DateRanges.toLocalDate(it.tx.date) }.map { (d, rs) ->
                DayGroup(d, rs, rs.filter { it.tx.status == ApprovalStatus.APPROVED }.sumOf { if (it.tx.type == TxType.INCOME) it.tx.amount else -it.tx.amount })
            },
            totalIncome = counted.filter { it.tx.type == TxType.INCOME }.sumOf { it.tx.amount },
            totalExpense = counted.filter { it.tx.type == TxType.EXPENSE }.sumOf { it.tx.amount },
            loading = false,
        )
    }.flowOn(kotlinx.coroutines.Dispatchers.Default) // filtering, sorting, totals and grouping off the UI thread
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TxListState())

    val canAdd: Boolean get() = session.has(Permission.CREATE_TRANSACTION)

    fun selectPeriod(p: PeriodPreset, custom: DateRange?) { period.value = p to DateRanges.forPreset(p, custom = custom) }
    fun update(f: (TxFilter) -> TxFilter) { filter.value = f(filter.value) }
}

@Composable
fun TransactionListScreen(navigate: (String) -> Unit, vm: TransactionListViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val f by vm.filter.collectAsStateWithLifecycle()
    val p by vm.period.collectAsStateWithLifecycle()
    var showFilters by remember { mutableStateOf(false) }
    var showSort by remember { mutableStateOf(false) }
    // Show long lists in pages: first 60 entries, 60 more each time the user nears the end
    var limit by rememberSaveable(s.rows.size, p, f) { mutableStateOf(PAGE) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val nearEnd by remember { derivedStateOf { val info = listState.layoutInfo; (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 4 } }
    LaunchedEffect(nearEnd, s.rows.size) { if (nearEnd && limit < s.rows.size) limit += PAGE }

    Scaffold(
        topBar = {
            AppTopBar(stringResource(R.string.tab_transactions), eyebrow = stringResource(R.string.title_light_transactions), actions = {
                IconButton(onClick = { showSort = true }) { Icon(Icons.Rounded.Sort, contentDescription = stringResource(R.string.sort)) }
                DropdownMenu(expanded = showSort, onDismissRequest = { showSort = false }) {
                    SortOrder.entries.forEach { o ->
                        DropdownMenuItem(
                            text = { Text(stringResource(sortLabel(o)) + if (o == f.sort) "  ✓" else "") },
                            onClick = { vm.update { it.copy(sort = o) }; showSort = false },
                        )
                    }
                }
                IconButton(onClick = { showFilters = !showFilters }) {
                    Icon(Icons.Rounded.FilterList, contentDescription = stringResource(R.string.filters_count, f.activeCount))
                }
            })
        },
        floatingActionButton = {
            if (vm.canAdd) FloatingActionButton(onClick = { navigate(Routes.txEdit()) }) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add_expense))
            }
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), state = listState, contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            item {
                OutlinedTextField(
                    value = f.query, onValueChange = { q -> vm.update { it.copy(query = q) } },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (f.query.isNotEmpty()) IconButton(onClick = { vm.update { it.copy(query = "") } }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.clear))
                        }
                    },
                    placeholder = { Text(stringResource(R.string.search_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Spacing.sm))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PeriodSelector(p.first, p.second, vm::selectPeriod)
                    FilterChip(selected = f.type == null, onClick = { vm.update { it.copy(type = null) } }, label = { Text(stringResource(R.string.all)) })
                    FilterChip(selected = f.type == TxType.EXPENSE, onClick = { vm.update { it.copy(type = TxType.EXPENSE) } }, label = { Text(stringResource(R.string.expense)) })
                    FilterChip(selected = f.type == TxType.INCOME, onClick = { vm.update { it.copy(type = TxType.INCOME) } }, label = { Text(stringResource(R.string.income)) })
                    FilterChip(selected = f.personalOnly, onClick = { vm.update { it.copy(personalOnly = !it.personalOnly) } }, label = { Text(stringResource(R.string.personal)) })
                }
                if (showFilters) FilterPanel(vm, f)
                Row(Modifier.fillMaxWidth().padding(vertical = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    TotalTile(stringResource(R.string.income), s.totalIncome, AppTheme.finance.income, AppTheme.finance.incomeContainer, Modifier.weight(1f))
                    TotalTile(stringResource(R.string.expense), s.totalExpense, AppTheme.finance.expense, AppTheme.finance.expenseContainer, Modifier.weight(1f))
                }
                Text(stringResource(R.string.results_count, s.rows.size), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (s.loading) items(6) { ShimmerRow() }
            if (!s.loading && s.rows.isEmpty()) item {
                if (f.activeCount > 0 || f.query.isNotEmpty() || f.type != null || f.personalOnly) EmptyState(R.string.no_matching_transactions, icon = Icons.Rounded.Search)
                else EmptyState(R.string.no_entries_yet, icon = Icons.Rounded.ReceiptLong, actionLabel = if (vm.canAdd) R.string.add_first_entry else null, onAction = { navigate(Routes.txEdit()) })
            }
            var shown = 0
            for (g in s.days) {
                if (shown >= limit) break
                val dayRows = if (shown + g.rows.size > limit) g.rows.take(limit - shown) else g.rows
                shown += dayRows.size
                item(key = "h${g.day}", contentType = "header") { DayHeader(g.day, g.net) }
                item(key = "g${g.day}", contentType = "day") {
                    androidx.compose.material3.Card(
                        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.animateItem(),
                    ) {
                        Column {
                            dayRows.forEachIndexed { i, r ->
                                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 52.dp))
                                androidx.compose.runtime.key(r.tx.id) {
                                    TxListItem(r, onClick = { navigate(Routes.txDetail(r.tx.id)) }, showDate = false)
                                }
                            }
                        }
                    }
                }
            }
            if (shown < s.rows.size) item(key = "more") { ShimmerRow() }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }
}

@Composable
private fun DayHeader(day: java.time.LocalDate, net: Long) {
    val today = java.time.LocalDate.now(DateRanges.zone)
    val label = when (day) {
        today -> stringResource(R.string.period_today)
        today.minusDays(1) -> stringResource(R.string.period_yesterday)
        else -> DateRanges.formatDate(DateRanges.startOfDay(day))
    }
    Row(Modifier.fillMaxWidth().padding(top = Spacing.md, start = Spacing.xs, end = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).semantics { heading() })
        Text(
            (if (net >= 0) "+" else "−") + com.smartexpense.pro.core.Money.format(kotlin.math.abs(net)),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TotalTile(label: String, value: Long, color: androidx.compose.ui.graphics.Color, container: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    androidx.compose.material3.Surface(color = container, shape = MaterialTheme.shapes.medium, modifier = modifier) {
        Column(Modifier.padding(Spacing.md)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(com.smartexpense.pro.core.Money.format(value), style = MaterialTheme.typography.titleMedium.merge(com.smartexpense.pro.ui.theme.AmountStyle), color = color, maxLines = 1)
        }
    }
}

private const val PAGE = 60

private fun sortLabel(o: SortOrder) = when (o) {
    SortOrder.DATE_DESC -> R.string.sort_newest
    SortOrder.DATE_ASC -> R.string.sort_oldest
    SortOrder.AMOUNT_DESC -> R.string.sort_highest
    SortOrder.AMOUNT_ASC -> R.string.sort_lowest
}

@Composable
private fun FilterPanel(vm: TransactionListViewModel, f: TxFilter) {
    val cats by vm.categories.collectAsStateWithLifecycle()
    val methods by vm.methods.collectAsStateWithLifecycle()
    val parties by vm.parties.collectAsStateWithLifecycle()
    // SelectField's optionLabel is not composable, so resolve localized labels up front.
    val statusNames = ApprovalStatus.entries.associateWith { statusLabel(it) }
    val payNames = PaymentState.entries.associateWith { paymentStateLabel(it) }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SelectField(stringResource(R.string.category), cats, cats.firstOrNull { it.id == f.categoryId }, { c -> (if (c.parentId != null) "  › " else "") + c.name },
            { c -> vm.update { it.copy(categoryId = c?.id) } }, allowNone = true, noneLabel = stringResource(R.string.all))
        SelectField(stringResource(R.string.payment_method), methods, methods.firstOrNull { it.id == f.methodId }, { it.name },
            { m -> vm.update { it.copy(methodId = m?.id) } }, allowNone = true, noneLabel = stringResource(R.string.all))
        SelectField(stringResource(R.string.party), parties, parties.firstOrNull { it.id == f.partyId }, { it.name },
            { pt -> vm.update { it.copy(partyId = pt?.id) } }, allowNone = true, noneLabel = stringResource(R.string.all))
        SelectField(stringResource(R.string.approval_status), ApprovalStatus.entries, f.status, { statusNames[it] ?: it.name },
            { st -> vm.update { it.copy(status = st) } }, allowNone = true, noneLabel = stringResource(R.string.all))
        SelectField(stringResource(R.string.payment_status), PaymentState.entries, f.payState, { payNames[it] ?: it.name },
            { ps -> vm.update { it.copy(payState = ps) } }, allowNone = true, noneLabel = stringResource(R.string.all))
    }
}

// ---------------- Outstanding (payables / receivables) ----------------

@HiltViewModel
class OutstandingViewModel @Inject constructor(tx: TransactionService, messenger: Messenger) : BaseViewModel(messenger) {
    val rows: StateFlow<List<TxRow>?> = tx.observeOutstanding().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

@Composable
fun OutstandingScreen(onBack: () -> Unit, navigate: (String) -> Unit, vm: OutstandingViewModel = hiltViewModel()) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(TxType.EXPENSE) }
    val list = rows.orEmpty().filter { it.tx.type == tab && !it.tx.isPersonal }
    Column(Modifier.fillMaxSize()) {
        AppTopBar(stringResource(R.string.outstanding), onBack = onBack)
        Row(Modifier.padding(horizontal = Spacing.lg), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = tab == TxType.EXPENSE, onClick = { tab = TxType.EXPENSE }, label = { Text(stringResource(R.string.payables)) })
            FilterChip(selected = tab == TxType.INCOME, onClick = { tab = TxType.INCOME }, label = { Text(stringResource(R.string.receivables)) })
        }
        Row(Modifier.padding(Spacing.lg)) {
            Text(stringResource(R.string.total_due), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            AmountText(list.sumOf { it.tx.amount - it.paidAmount }, tab)
        }
        LazyColumn(contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = 88.dp)) {
            if (list.isEmpty()) item { EmptyState(R.string.nothing_outstanding) }
            items(list, key = { it.tx.id }) { r -> TxListItem(r, onClick = { navigate(Routes.txDetail(r.tx.id)) }) }
        }
    }
}

// ---------------- Trash (soft-deleted, restorable) ----------------

@HiltViewModel
class TrashViewModel @Inject constructor(private val tx: TransactionService, messenger: Messenger) : BaseViewModel(messenger) {
    val rows: StateFlow<List<TxRow>?> = tx.observeDeleted().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    fun restore(id: Long) = launchSafe { tx.restore(id); messenger.info(R.string.msg_restored) }
    fun purge(id: Long) = launchSafe { tx.purge(id); messenger.info(R.string.msg_deleted_forever) }
}

@Composable
fun TrashScreen(onBack: () -> Unit, vm: TrashViewModel = hiltViewModel()) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    var confirmPurge by remember { mutableStateOf<Long?>(null) }
    Column(Modifier.fillMaxSize()) {
        AppTopBar(stringResource(R.string.trash), onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = 88.dp)) {
            if (rows?.isEmpty() == true) item { EmptyState(R.string.trash_empty) }
            items(rows.orEmpty(), key = { it.tx.id }) { r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TxListItem(r, onClick = {}, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.restore(r.tx.id) }) { Icon(Icons.Rounded.Restore, contentDescription = stringResource(R.string.restore)) }
                    IconButton(onClick = { confirmPurge = r.tx.id }) { Icon(Icons.Rounded.DeleteForever, contentDescription = stringResource(R.string.delete_forever)) }
                }
            }
        }
    }
    confirmPurge?.let { id ->
        ConfirmDialog(
            stringResource(R.string.delete_forever), stringResource(R.string.delete_forever_msg), stringResource(R.string.delete),
            onConfirm = { vm.purge(id) }, onDismiss = { confirmPurge = null }, destructive = true,
        )
    }
}
