package com.smartexpense.pro.ui.screens.dashboard

import androidx.lifecycle.viewModelScope
import com.smartexpense.pro.R
import com.smartexpense.pro.core.DateRange
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.core.PeriodPreset
import com.smartexpense.pro.data.db.BudgetEntity
import com.smartexpense.pro.data.db.CategoryEntity
import com.smartexpense.pro.data.db.RecurringRuleEntity
import com.smartexpense.pro.data.db.TxRow
import com.smartexpense.pro.data.db.UserEntity
import com.smartexpense.pro.data.prefs.DashboardWidget
import com.smartexpense.pro.data.prefs.SettingsStore
import com.smartexpense.pro.data.prefs.WidgetConfig
import com.smartexpense.pro.data.repo.MasterRepository
import com.smartexpense.pro.data.repo.RecurringService
import com.smartexpense.pro.data.repo.ReportRepository
import com.smartexpense.pro.data.repo.SessionManager
import com.smartexpense.pro.data.repo.TransactionService
import com.smartexpense.pro.data.repo.toRecord
import com.smartexpense.pro.domain.BudgetProgress
import com.smartexpense.pro.domain.Bucket
import com.smartexpense.pro.domain.GroupTotal
import com.smartexpense.pro.domain.MethodBalance
import com.smartexpense.pro.domain.PaymentKind
import com.smartexpense.pro.domain.Permission
import com.smartexpense.pro.domain.ReportEngine
import com.smartexpense.pro.domain.Scope
import com.smartexpense.pro.domain.Summary
import com.smartexpense.pro.domain.TxType
import com.smartexpense.pro.ui.BaseViewModel
import com.smartexpense.pro.ui.Messenger
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

data class DashboardState(
    val loading: Boolean = true,
    val user: UserEntity? = null,
    val businessName: String = "",
    val preset: PeriodPreset = PeriodPreset.THIS_MONTH,
    val range: DateRange = DateRanges.forPreset(PeriodPreset.THIS_MONTH),
    val summary: Summary? = null,
    val incomeChange: Double? = null,
    val expenseChange: Double? = null,
    val netChange: Double? = null,
    val balances: List<MethodBalance> = emptyList(),
    val cash: Long = 0,
    val bank: Long = 0,
    val upi: Long = 0,
    val payables: Long = 0,
    val receivables: Long = 0,
    val splitReceivable: Long = 0,
    val pendingApprovals: Int = 0,
    val trend: List<Bucket> = emptyList(),
    val categories: List<GroupTotal> = emptyList(),
    /** GroupTotal.key (category id) -> icon key */
    val categoryIcons: Map<String, String> = emptyMap(),
    val top: List<GroupTotal> = emptyList(),
    val recent: List<TxRow> = emptyList(),
    val budgets: List<BudgetProgress> = emptyList(),
    val upcoming: List<RecurringRuleEntity> = emptyList(),
    val widgets: WidgetConfig = WidgetConfig.DEFAULT,
    val canAdd: Boolean = false,
    val canApprove: Boolean = false,
    val canReports: Boolean = false,
)

private data class Inputs(
    val rows: List<TxRow>,
    val recent: List<TxRow>,
    val outstanding: List<TxRow>,
    val budgets: List<BudgetEntity>,
    val categories: List<CategoryEntity>,
)

private data class Extras(val widgets: WidgetConfig, val pending: Int, val split: Long, val recurring: List<RecurringRuleEntity>, val business: String)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val tx: TransactionService,
    private val reports: ReportRepository,
    private val masters: MasterRepository,
    private val recurring: RecurringService,
    private val settings: SettingsStore,
    private val session: SessionManager,
    messenger: Messenger,
) : BaseViewModel(messenger) {

    private val period = MutableStateFlow(PeriodPreset.THIS_MONTH to DateRanges.forPreset(PeriodPreset.THIS_MONTH))

    private val inputs = period.flatMapLatest { (_, range) ->
        val monthRange = DateRanges.forPreset(PeriodPreset.THIS_MONTH)
        val loadRange = DateRange(minOf(range.start, monthRange.start), maxOf(range.end, monthRange.end))
        combine(
            tx.observeRows(loadRange.start, loadRange.end),
            tx.observeRecent(8),
            tx.observeOutstanding(),
            masters.observeBudgets(),
            masters.observeAllCategories(),
        ) { rows, recent, out, budgets, cats -> Inputs(rows, recent, out, budgets, cats) }
    }

    private val extras = combine(
        settings.widgetConfig, tx.observePendingCount(), tx.observeSplitReceivable(), recurring.observe(), settings.businessName,
    ) { w, p, s, r, b -> Extras(w, p, s, r, b) }

    val state: StateFlow<DashboardState> = combine(period, inputs, extras) { p, i, e -> Triple(p, i, e) }
        .mapLatest { (p, i, e) -> compute(p.first, p.second, i, e) }
        .catch { t -> messenger.error(t); emit(DashboardState(loading = false)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardState())

    fun selectPeriod(preset: PeriodPreset, custom: DateRange?) {
        period.value = preset to DateRanges.forPreset(preset, custom = custom)
    }

    private suspend fun compute(preset: PeriodPreset, range: DateRange, i: Inputs, e: Extras): DashboardState {
        val u = session.user.value ?: return DashboardState(loading = false)
        val all = i.rows.map { it.toRecord() }
        val current = ReportEngine.filter(all.filter { it.date in range }, Scope.BUSINESS)
        val prevRange = DateRanges.previous(range)
        val previousRecords = ReportEngine.filter(reports.records(prevRange), Scope.BUSINESS)
        val summary = ReportEngine.summarize(current, range)
        val prev = ReportEngine.summarize(previousRecords, prevRange)

        // Balances from actual payments since the beginning, business only
        val today = LocalDate.now(DateRanges.zone)
        val payments = reports.payments(DateRange(0, DateRanges.endOfDay(today))).filter { !it.isPersonal }
        val methods = reports.paymentMethods().filter { !it.archived }
        val balances = ReportEngine.methodBalances(methods.map { Triple(it.id, it.name, it.kind to it.openingBalance) }, payments)

        val colors = i.categories.associate { it.id to it.colorArgb }
        val byCat = ReportEngine.byCategory(current, TxType.EXPENSE, colors)

        val monthRange = DateRanges.forPreset(PeriodPreset.THIS_MONTH)
        val monthRecords = ReportEngine.filter(all.filter { it.date in monthRange }, Scope.BUSINESS)
        val names = i.categories.associate { it.id to it.name }
        val budgets = ReportEngine.budgetProgress(monthRecords, i.budgets.map { it.categoryId to it.monthlyLimit }, names, "")

        val outstanding = ReportEngine.filter(i.outstanding.map { it.toRecord() }, Scope.BUSINESS)
        val weekAhead = DateRanges.endOfDay(today.plusDays(7))
        val upcoming = e.recurring.filter { it.active && it.nextDueDate <= weekAhead }.sortedBy { it.nextDueDate }.take(5)

        return DashboardState(
            loading = false,
            user = u,
            businessName = e.business,
            preset = preset,
            range = range,
            summary = summary,
            incomeChange = ReportEngine.percentChange(summary.income, prev.income),
            expenseChange = ReportEngine.percentChange(summary.expense, prev.expense),
            netChange = ReportEngine.percentChange(summary.net, prev.net),
            balances = balances,
            cash = ReportEngine.kindBalance(balances, PaymentKind.CASH),
            bank = ReportEngine.kindBalance(balances, PaymentKind.BANK),
            upi = ReportEngine.kindBalance(balances, PaymentKind.UPI),
            payables = outstanding.filter { it.type == TxType.EXPENSE }.sumOf { it.due },
            receivables = outstanding.filter { it.type == TxType.INCOME }.sumOf { it.due },
            splitReceivable = e.split,
            pendingApprovals = e.pending,
            trend = ReportEngine.byPeriod(current, range, DateRanges.autoGranularity(range)),
            categories = byCat,
            categoryIcons = i.categories.associate { it.id.toString() to it.iconKey },
            top = byCat.take(5),
            recent = i.recent,
            budgets = budgets,
            upcoming = upcoming,
            widgets = e.widgets,
            canAdd = session.has(Permission.CREATE_TRANSACTION),
            canApprove = session.has(Permission.APPROVE_AS_MANAGER) || session.has(Permission.APPROVE_AS_OWNER),
            canReports = session.has(Permission.VIEW_REPORTS),
        )
    }

    // ---- Widget customisation ----
    val widgetConfig: StateFlow<WidgetConfig> = settings.widgetConfig.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), WidgetConfig.DEFAULT)

    fun move(w: DashboardWidget, delta: Int) = launchSafe {
        val c = widgetConfig.value
        val idx = c.order.indexOf(w)
        val target = idx + delta
        if (idx < 0 || target !in c.order.indices) return@launchSafe
        val list = c.order.toMutableList()
        list.removeAt(idx); list.add(target, w)
        settings.setWidgetConfig(c.copy(order = list))
    }

    fun toggle(w: DashboardWidget) = launchSafe {
        val c = widgetConfig.value
        settings.setWidgetConfig(c.copy(hidden = if (w in c.hidden) c.hidden - w else c.hidden + w))
    }

    fun reset() = launchSafe { settings.setWidgetConfig(WidgetConfig.DEFAULT); messenger.info(R.string.msg_saved) }
}
