package com.smartexpense.pro.ui.screens.reports

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smartexpense.pro.R
import com.smartexpense.pro.core.DateRange
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.core.Money
import com.smartexpense.pro.core.PeriodPreset
import com.smartexpense.pro.data.db.CategoryEntity
import com.smartexpense.pro.data.prefs.SettingsStore
import com.smartexpense.pro.data.repo.AuditLogger
import com.smartexpense.pro.data.repo.MasterRepository
import com.smartexpense.pro.data.repo.ReportRepository
import com.smartexpense.pro.data.repo.SessionManager
import com.smartexpense.pro.domain.CustomSpec
import com.smartexpense.pro.domain.Dimension
import com.smartexpense.pro.domain.Metric
import com.smartexpense.pro.domain.PartyKind
import com.smartexpense.pro.domain.PaymentKind
import com.smartexpense.pro.domain.Permission
import com.smartexpense.pro.domain.Scope
import com.smartexpense.pro.domain.TxType
import com.smartexpense.pro.export.Cell
import com.smartexpense.pro.export.CsvExporter
import com.smartexpense.pro.export.PdfExporter
import com.smartexpense.pro.export.ReportTable
import com.smartexpense.pro.export.XlsxExporter
import com.smartexpense.pro.ui.BaseViewModel
import com.smartexpense.pro.ui.Messenger
import com.smartexpense.pro.ui.components.AppTopBar
import com.smartexpense.pro.ui.components.EmptyState
import com.smartexpense.pro.ui.components.LoadingBox
import com.smartexpense.pro.ui.components.MoneyField
import com.smartexpense.pro.ui.components.PeriodSelector
import com.smartexpense.pro.ui.components.SectionCard
import com.smartexpense.pro.ui.components.SelectField
import com.smartexpense.pro.ui.components.partyKindLabel
import com.smartexpense.pro.ui.components.paymentKindLabel
import com.smartexpense.pro.ui.screens.transactions.SwitchRow
import com.smartexpense.pro.ui.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

enum class ExportFormat(val mime: String, val ext: String) {
    PDF("application/pdf", "pdf"),
    XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx"),
    CSV("text/csv", "csv"),
}

data class ReportsState(
    val type: ReportType = ReportType.MONTHLY,
    val preset: PeriodPreset = PeriodPreset.FINANCIAL_YEAR,
    val range: DateRange = DateRanges.forPreset(PeriodPreset.FINANCIAL_YEAR),
    val scope: Scope = Scope.BUSINESS,
    val includePending: Boolean = false,
    val spec: CustomSpec = CustomSpec(),
    val table: ReportTable? = null,
    val loading: Boolean = false,
)

@HiltViewModel
class ReportsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repo: ReportRepository,
    private val session: SessionManager,
    private val audit: AuditLogger,
    private val settings: SettingsStore,
    masters: MasterRepository,
    messenger: Messenger,
) : BaseViewModel(messenger) {
    private val _state = MutableStateFlow(ReportsState())
    val state: StateFlow<ReportsState> = _state.asStateFlow()
    val categories: StateFlow<List<CategoryEntity>> = masters.observeCategories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val canExport: Boolean get() = session.has(Permission.EXPORT_REPORTS)

    private var tables: ReportTables? = null
    private var job: Job? = null

    /** The screen supplies a builder bound to the Activity context so the chosen app language is used. */
    fun bind(t: ReportTables) { tables = t; refresh() }

    fun selectType(t: ReportType) {
        val preset = when (t) {
            ReportType.DAILY -> PeriodPreset.THIS_MONTH
            ReportType.WEEKLY -> PeriodPreset.THIS_QUARTER
            ReportType.MONTHLY -> PeriodPreset.FINANCIAL_YEAR
            ReportType.YEARLY -> PeriodPreset.CUSTOM
            else -> _state.value.preset
        }
        val range = if (t == ReportType.YEARLY) {
            val today = LocalDate.now(DateRanges.zone)
            DateRanges.of(LocalDate.of(today.year - 4, 1, 1), today)
        } else DateRanges.forPreset(preset, custom = _state.value.range)
        _state.update { it.copy(type = t, preset = preset, range = range) }
        refresh()
    }

    fun selectPeriod(p: PeriodPreset, custom: DateRange?) { _state.update { it.copy(preset = p, range = DateRanges.forPreset(p, custom = custom)) }; refresh() }
    fun setScope(s: Scope) { _state.update { it.copy(scope = s) }; refresh() }
    fun setIncludePending(v: Boolean) { _state.update { it.copy(includePending = v) }; refresh() }
    fun updateSpec(f: (CustomSpec) -> CustomSpec) { _state.update { it.copy(spec = f(it.spec)) }; refresh() }

    private fun refresh() {
        val t = tables ?: return
        job?.cancel()
        _state.update { it.copy(loading = true) }
        job = launchSafe(onError = { _state.update { s -> s.copy(loading = false) } }) {
            val s = _state.value
            val records = repo.reportRecords(s.range)
            val previous = if (s.type == ReportType.COMPARISON) repo.reportRecords(DateRanges.previous(s.range)) else emptyList()
            val needsPayments = s.type in setOf(ReportType.CASH_FLOW, ReportType.BANK, ReportType.UPI)
            val payments = if (needsPayments) repo.payments(DateRange(0, s.range.end)) else emptyList()
            val methods = if (needsPayments) repo.paymentMethods() else emptyList()
            val table = withContext(Dispatchers.Default) {
                t.build(ReportInput(s.type, s.range, records, previous, payments, methods, s.scope, s.includePending, s.spec))
            }
            _state.update { it.copy(table = table, loading = false) }
        }
    }

    fun suggestedFileName(f: ExportFormat): String {
        val s = _state.value
        return "SmartExpense_${s.type.name.lowercase()}_${DateRanges.toLocalDate(s.range.start)}_${DateRanges.toLocalDate(s.range.end)}.${f.ext}"
    }

    fun export(uri: Uri, format: ExportFormat, generatedLine: String) = launchSafe {
        session.require(Permission.EXPORT_REPORTS)
        val table = _state.value.table ?: return@launchSafe
        val business = settings.businessName.first()
        withContext(Dispatchers.IO) {
            appContext.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                when (format) {
                    ExportFormat.PDF -> PdfExporter.write(table, business, generatedLine, out)
                    ExportFormat.XLSX -> XlsxExporter.write(table, out)
                    ExportFormat.CSV -> CsvExporter.write(table, out)
                }
            } ?: throw java.io.IOException("Cannot open destination")
        }
        audit.log("EXPORT", "report", null, "${_state.value.type} ${format.name}")
        messenger.info(R.string.msg_exported)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(vm: ReportsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val config = LocalConfiguration.current
    LaunchedEffect(config) {
        vm.bind(ReportTables({ context.getString(it) }, { id, args -> context.getString(id, *args) }))
    }
    val generated = stringResource(R.string.generated_on, DateRanges.formatDateTime(System.currentTimeMillis()))
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.PDF.mime)) { it?.let { u -> vm.export(u, ExportFormat.PDF, generated) } }
    val xlsx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.XLSX.mime)) { it?.let { u -> vm.export(u, ExportFormat.XLSX, generated) } }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.CSV.mime)) { it?.let { u -> vm.export(u, ExportFormat.CSV, generated) } }

    Scaffold(topBar = { AppTopBar(stringResource(R.string.tab_reports)) }) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item {
                Text(stringResource(R.string.report_type), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(Spacing.xs))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ReportType.entries.forEach { t ->
                        FilterChip(selected = s.type == t, onClick = { vm.selectType(t) }, label = { Text(stringResource(t.titleRes)) })
                    }
                }
            }
            item { PeriodSelector(s.preset, s.range, vm::selectPeriod) }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Scope.entries.forEach { sc ->
                        FilterChip(selected = s.scope == sc, onClick = { vm.setScope(sc) }, label = {
                            Text(stringResource(when (sc) { Scope.BUSINESS -> R.string.scope_business; Scope.PERSONAL -> R.string.scope_personal; Scope.ALL -> R.string.scope_all }))
                        })
                    }
                }
                SwitchRow(stringResource(R.string.incl_pending), s.includePending) { vm.setIncludePending(it) }
            }
            if (s.type == ReportType.BUILDER) item { BuilderPanel(s.spec, vm) }
            if (vm.canExport) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        ExportButton(stringResource(R.string.export_pdf), Icons.Rounded.PictureAsPdf, Modifier.weight(1f), s.table != null) { pdf.launch(vm.suggestedFileName(ExportFormat.PDF)) }
                        ExportButton(stringResource(R.string.export_excel), Icons.Rounded.TableChart, Modifier.weight(1f), s.table != null) { xlsx.launch(vm.suggestedFileName(ExportFormat.XLSX)) }
                        ExportButton(stringResource(R.string.export_csv), Icons.Rounded.Description, Modifier.weight(1f), s.table != null) { csv.launch(vm.suggestedFileName(ExportFormat.CSV)) }
                    }
                }
            }
            item {
                when {
                    s.loading && s.table == null -> LoadingBox(Modifier.height(200.dp))
                    s.table == null -> EmptyState(R.string.no_data_period)
                    else -> s.table?.allTables()?.forEach { t -> TableView(t); Spacer(Modifier.height(Spacing.md)) }
                }
            }
            item { Spacer(Modifier.height(Spacing.xl)) }
        }
    }
}

@Composable
private fun ExportButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
        Icon(icon, contentDescription = null); Spacer(Modifier.width(4.dp)); Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** On-screen rendering of a ReportTable: horizontally scrollable grid, totals in bold. */
@Composable
private fun TableView(t: ReportTable) {
    SectionCard(t.title) {
        if (t.subtitle.isNotEmpty()) Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        t.summary.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(k, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(v, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }
        if (t.columns.isEmpty()) return@SectionCard
        Spacer(Modifier.height(Spacing.sm))
        if (t.rows.isEmpty()) { EmptyState(R.string.no_data_period); return@SectionCard }
        val firstW = 150.dp
        val colW = 110.dp
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            Row(Modifier.padding(vertical = 4.dp)) {
                t.columns.forEachIndexed { i, c ->
                    Text(
                        c, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 2,
                        textAlign = if (i == 0) TextAlign.Start else TextAlign.End, modifier = Modifier.width(if (i == 0) firstW else colW).padding(horizontal = 4.dp),
                    )
                }
            }
            HorizontalDivider()
            val shown = t.rows.take(500)
            shown.forEach { r -> RowView(t.columns, r, false, firstW, colW) }
            if (t.rows.size > shown.size) Text(stringResource(R.string.rows_truncated, shown.size, t.rows.size), style = MaterialTheme.typography.bodySmall)
            t.totals?.let { HorizontalDivider(); RowView(t.columns, it, true, firstW, colW) }
        }
    }
}

@Composable
private fun RowView(columns: List<String>, r: List<Cell>, bold: Boolean, firstW: androidx.compose.ui.unit.Dp, colW: androidx.compose.ui.unit.Dp) {
    val desc = columns.indices.joinToString(", ") { i -> columns[i] + " " + (r.getOrNull(i)?.display() ?: "") }
    Row(Modifier.padding(vertical = 4.dp).semantics(mergeDescendants = true) { contentDescription = desc }, verticalAlignment = Alignment.CenterVertically) {
        r.forEachIndexed { i, c ->
            Text(
                c.display(), style = MaterialTheme.typography.bodySmall, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = if (c.isNumeric) TextAlign.End else TextAlign.Start,
                modifier = Modifier.width(if (i == 0) firstW else colW).padding(horizontal = 4.dp),
            )
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun BuilderPanel(spec: CustomSpec, vm: ReportsViewModel) {
    val cats by vm.categories.collectAsStateWithLifecycle()
    val dimNames = Dimension.entries.associateWith { stringResource(dimensionRes(it)) }
    val metricNames = Metric.entries.associateWith { stringResource(ReportTables.metricRes(it)) }
    val kindNames = PaymentKind.entries.associateWith { paymentKindLabel(it) }
    val partyNames = PartyKind.entries.associateWith { partyKindLabel(it) }
    SectionCard(stringResource(R.string.r_builder)) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = spec.type == TxType.EXPENSE, onClick = { vm.updateSpec { it.copy(type = TxType.EXPENSE) } }, label = { Text(stringResource(R.string.expense)) })
                FilterChip(selected = spec.type == TxType.INCOME, onClick = { vm.updateSpec { it.copy(type = TxType.INCOME) } }, label = { Text(stringResource(R.string.income)) })
                FilterChip(selected = spec.type == null, onClick = { vm.updateSpec { it.copy(type = null) } }, label = { Text(stringResource(R.string.all)) })
            }
            SelectField(stringResource(R.string.group_by), Dimension.entries, spec.dimension, { dimNames[it] ?: it.name }, { d -> if (d != null) vm.updateSpec { it.copy(dimension = d) } })
            SelectField(stringResource(R.string.metric), Metric.entries, spec.metric, { metricNames[it] ?: it.name }, { m -> if (m != null) vm.updateSpec { it.copy(metric = m) } })
            Text(stringResource(R.string.filter_categories), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                cats.filter { it.parentId == null && (spec.type == null || it.type == spec.type) }.forEach { c ->
                    FilterChip(selected = c.id in spec.categoryIds, onClick = {
                        vm.updateSpec { it.copy(categoryIds = if (c.id in it.categoryIds) it.categoryIds - c.id else it.categoryIds + c.id) }
                    }, label = { Text(c.name) })
                }
            }
            Text(stringResource(R.string.filter_payment_modes), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PaymentKind.entries.forEach { k ->
                    FilterChip(selected = k in spec.paymentKinds, onClick = {
                        vm.updateSpec { it.copy(paymentKinds = if (k in it.paymentKinds) it.paymentKinds - k else it.paymentKinds + k) }
                    }, label = { Text(kindNames[k] ?: k.name) })
                }
            }
            Text(stringResource(R.string.filter_party_types), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PartyKind.entries.forEach { k ->
                    FilterChip(selected = k in spec.partyKinds, onClick = {
                        vm.updateSpec { it.copy(partyKinds = if (k in it.partyKinds) it.partyKinds - k else it.partyKinds + k) }
                    }, label = { Text(partyNames[k] ?: k.name) })
                }
            }
            MoneyField(
                if (spec.minAmount == 0L) "" else Money.toInput(spec.minAmount),
                { v -> vm.updateSpec { it.copy(minAmount = Money.parse(v) ?: 0) } },
                stringResource(R.string.min_amount),
            )
        }
    }
}

private fun dimensionRes(d: Dimension) = when (d) {
    Dimension.CATEGORY -> R.string.category
    Dimension.SUBCATEGORY -> R.string.subcategory
    Dimension.PAYMENT_METHOD -> R.string.payment_method
    Dimension.PAYMENT_KIND -> R.string.payment_mode
    Dimension.PARTY -> R.string.party
    Dimension.PARTY_KIND -> R.string.party_type
    Dimension.CREATOR -> R.string.created_by
    Dimension.STATUS -> R.string.approval_status
    Dimension.DAY -> R.string.d_day
    Dimension.WEEK -> R.string.d_week
    Dimension.MONTH -> R.string.d_month
    Dimension.GST_RATE -> R.string.gst_rate
}
