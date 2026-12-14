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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import com.smartexpense.pro.ui.components.IconBadge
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
import com.smartexpense.pro.ui.components.shimmer
import kotlinx.coroutines.async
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
            // Current and previous period are read in parallel
            val (records, previous) = kotlinx.coroutines.coroutineScope {
                val cur = async(Dispatchers.IO) { repo.reportRecords(s.range) }
                val prev = async(Dispatchers.IO) { repo.reportRecords(DateRanges.previous(s.range)) }
                cur.await() to prev.await()
            }
            val needsPayments = s.type in setOf(ReportType.CASH_FLOW, ReportType.BANK, ReportType.UPI)
            val payments = if (needsPayments) repo.payments(DateRange(0, s.range.end)) else emptyList()
            val methods = if (needsPayments) repo.paymentMethods() else emptyList()
            val business = settings.businessName.first()
            val preparedBy = session.user.value?.let { it.displayName } ?: ""
            val table = withContext(Dispatchers.Default) {
                t.build(ReportInput(s.type, s.range, records, previous, payments, methods, s.scope, s.includePending, s.spec, business, preparedBy))
            }
            _state.update { it.copy(table = table, loading = false) }
        }
    }

    fun suggestedFileName(f: ExportFormat): String {
        val s = _state.value
        return "SmartExpense_${s.type.name.lowercase()}_${DateRanges.toLocalDate(s.range.start)}_${DateRanges.toLocalDate(s.range.end)}.${f.ext}"
    }

    data class ShareEvent(val uri: Uri, val mime: String, val name: String)
    private val _shareEvents = kotlinx.coroutines.flow.MutableSharedFlow<ShareEvent>(extraBufferCapacity = 1)
    val shareEvents: kotlinx.coroutines.flow.SharedFlow<ShareEvent> = _shareEvents

    /** Writes the report as PDF into the app's private share folder and asks the screen to open the share sheet. */
    fun share(generatedLine: String, format: ExportFormat = ExportFormat.PDF) = launchSafe {
        session.require(Permission.EXPORT_REPORTS)
        val table = _state.value.table ?: return@launchSafe
        val business = settings.businessName.first()
        val name = suggestedFileName(format)
        val uri = withContext(Dispatchers.IO) {
            val dir = java.io.File(appContext.cacheDir, "shared").apply { mkdirs() }
            val f = java.io.File(dir, name)
            f.outputStream().use { out ->
                when (format) {
                    ExportFormat.PDF -> PdfExporter.write(table, business, generatedLine, out)
                    ExportFormat.XLSX -> XlsxExporter.write(table, out)
                    ExportFormat.CSV -> CsvExporter.write(table, out)
                }
            }
            check(f.length() > 0) { "Report file is empty" }
            androidx.core.content.FileProvider.getUriForFile(appContext, appContext.packageName + ".fileprovider", f)
        }
        audit.log("SHARE", "report", null, "${_state.value.type} ${format.name}")
        _shareEvents.tryEmit(ShareEvent(uri, format.mime, name))
    }

    fun shareFailed() = messenger.error(R.string.err_no_share_app)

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

enum class ReportGroup(val titleRes: Int, val types: List<ReportType>) {
    TIME(R.string.rg_time, listOf(ReportType.DAILY, ReportType.WEEKLY, ReportType.MONTHLY, ReportType.YEARLY, ReportType.TRANSACTIONS, ReportType.COMPARISON)),
    CATEGORIES(R.string.rg_categories, listOf(ReportType.CATEGORY, ReportType.SUBCATEGORY)),
    MONEY(R.string.rg_money, listOf(ReportType.CASH_FLOW, ReportType.BANK, ReportType.UPI, ReportType.PAYMENT_MODE)),
    PARTIES(R.string.rg_parties, listOf(ReportType.SUPPLIER, ReportType.CUSTOMER, ReportType.EMPLOYEE)),
    TAX(R.string.rg_tax, listOf(ReportType.PROFIT_LOSS, ReportType.GST)),
    TOOLS(R.string.rg_tools, listOf(ReportType.BUILDER)),
}

fun reportIcon(t: ReportType): ImageVector = when (t) {
    ReportType.DAILY, ReportType.WEEKLY, ReportType.MONTHLY, ReportType.YEARLY -> Icons.Rounded.CalendarMonth
    ReportType.TRANSACTIONS -> Icons.Rounded.ReceiptLong
    ReportType.COMPARISON -> Icons.Rounded.CompareArrows
    ReportType.CATEGORY, ReportType.SUBCATEGORY -> Icons.Rounded.PieChart
    ReportType.CASH_FLOW -> Icons.Rounded.SwapVert
    ReportType.BANK -> Icons.Rounded.AccountBalance
    ReportType.UPI -> Icons.Rounded.QrCode2
    ReportType.PAYMENT_MODE -> Icons.Rounded.Payments
    ReportType.SUPPLIER -> Icons.Rounded.LocalShipping
    ReportType.CUSTOMER -> Icons.Rounded.Storefront
    ReportType.EMPLOYEE -> Icons.Rounded.Badge
    ReportType.PROFIT_LOSS -> Icons.Rounded.TrendingUp
    ReportType.GST -> Icons.Rounded.Receipt
    ReportType.BUILDER -> Icons.Rounded.Tune
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(vm: ReportsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val config = LocalConfiguration.current
    LaunchedEffect(config) {
        vm.bind(ReportTables({ context.getString(it) }, { id, args -> context.getString(id, *args) }))
    }
    LaunchedEffect(Unit) {
        vm.shareEvents.collect { e ->
            if (!com.smartexpense.pro.ui.ShareFile.send(context, e.uri, e.mime, e.name)) vm.shareFailed()
        }
    }
    val generated = stringResource(R.string.generated_on, DateRanges.formatDateTime(System.currentTimeMillis()))
    var shareMenu by remember { mutableStateOf(false) }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.PDF.mime)) { it?.let { u -> vm.export(u, ExportFormat.PDF, generated) } }
    val xlsx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.XLSX.mime)) { it?.let { u -> vm.export(u, ExportFormat.XLSX, generated) } }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.CSV.mime)) { it?.let { u -> vm.export(u, ExportFormat.CSV, generated) } }
    var picker by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { AppTopBar(stringResource(R.string.tab_reports), eyebrow = stringResource(R.string.title_light_reports)) },
        bottomBar = {
            if (vm.canExport) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shadowElevation = 6.dp) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        ExportButton(stringResource(R.string.export_pdf), Icons.Rounded.PictureAsPdf, Modifier.weight(1f), s.table != null) { com.smartexpense.pro.ui.ExternalAppGuard.begin(); pdf.launch(vm.suggestedFileName(ExportFormat.PDF)) }
                        ExportButton(stringResource(R.string.export_excel), Icons.Rounded.TableChart, Modifier.weight(1f), s.table != null) { com.smartexpense.pro.ui.ExternalAppGuard.begin(); xlsx.launch(vm.suggestedFileName(ExportFormat.XLSX)) }
                        ExportButton(stringResource(R.string.export_csv), Icons.Rounded.Description, Modifier.weight(1f), s.table != null) { com.smartexpense.pro.ui.ExternalAppGuard.begin(); csv.launch(vm.suggestedFileName(ExportFormat.CSV)) }
                        androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { shareMenu = true }, enabled = s.table != null, modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        ) { Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.share_report), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            androidx.compose.material3.DropdownMenu(expanded = shareMenu, onDismissRequest = { shareMenu = false }) {
                                listOf(
                                    Triple(ExportFormat.PDF, R.string.share_as_pdf, Icons.Rounded.PictureAsPdf),
                                    Triple(ExportFormat.XLSX, R.string.share_as_excel, Icons.Rounded.TableChart),
                                    Triple(ExportFormat.CSV, R.string.share_as_csv, Icons.Rounded.Description),
                                ).forEach { (fmt, label, icon) ->
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = { Text(stringResource(label)) },
                                        leadingIcon = { Icon(icon, contentDescription = null) },
                                        onClick = { shareMenu = false; vm.share(generated, fmt) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item { ReportPickerCard(s.type) { picker = true } }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PeriodSelector(s.preset, s.range, vm::selectPeriod)
                    ScopePill(s.scope, vm::setScope)
                    FilterChip(selected = s.includePending, onClick = { vm.setIncludePending(!s.includePending) }, label = { Text(stringResource(R.string.incl_pending)) })
                }
            }
            if (s.type == ReportType.BUILDER) item { BuilderPanel(s.spec, vm) }
            if (s.loading && s.table != null) item { androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (s.loading && s.table == null) item {
                // Placeholder figures while the first report is worked out
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    repeat(2) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            repeat(2) { Box(Modifier.weight(1f).height(72.dp).then(Modifier.shimmer(MaterialTheme.shapes.medium))) }
                        }
                    }
                    repeat(3) { com.smartexpense.pro.ui.components.ShimmerRow() }
                }
            }
            val t = s.table
            if (t == null) {
                if (!s.loading) item { EmptyState(R.string.no_data_period) }
            } else {
                item { KpiGrid(t.summary) }
                if (t.points.isNotEmpty()) item { KeyPointsCard(t.headings.keyPoints, t.points) }
                t.chart?.let { c -> item { ChartCard(c) } }
                t.allTables().filter { it.columns.isNotEmpty() }.forEachIndexed { idx, tb -> item(key = "tb$idx-${tb.title}") { TableView(tb, isMain = idx == 0) } }
                item { Text(generated, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            item { Spacer(Modifier.height(Spacing.lg)) }
        }
    }
    if (picker) ReportPickerSheet(s.type, onPick = { vm.selectType(it); picker = false }, onDismiss = { picker = false })
}

@Composable
private fun ReportPickerCard(type: ReportType, onClick: () -> Unit) {
    val group = ReportGroup.entries.first { type in it.types }
    androidx.compose.material3.Card(
        onClick = onClick,
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = com.smartexpense.pro.ui.theme.AppTheme.finance.heroContainer),
        shape = MaterialTheme.shapes.large,
    ) {
        Row(Modifier.fillMaxWidth().padding(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(reportIcon(type), tint = androidx.compose.ui.graphics.Color.White, container = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f), size = 44)
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(stringResource(group.titleRes), style = MaterialTheme.typography.labelMedium, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.75f))
                Text(stringResource(type.titleRes), style = MaterialTheme.typography.titleLarge, color = androidx.compose.ui.graphics.Color.White)
            }
            Text(stringResource(R.string.change), style = MaterialTheme.typography.labelLarge, color = androidx.compose.ui.graphics.Color.White)
            Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White)
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ReportPickerSheet(current: ReportType, onPick: (ReportType) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        LazyColumn(contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = Spacing.xl)) {
            item { Text(stringResource(R.string.choose_report), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = Spacing.sm)) }
            ReportGroup.entries.forEach { g ->
                item(key = g.name) {
                    Text(stringResource(g.titleRes), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = Spacing.md, bottom = Spacing.xs).semantics { heading() })
                }
                items(g.types, key = { it.name }) { t ->
                    val sel = t == current
                    Row(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                            .background(if (sel) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable { onPick(t) }.heightIn(min = Spacing.minTouch).padding(horizontal = Spacing.sm, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBadge(reportIcon(t), tint = MaterialTheme.colorScheme.primary, container = MaterialTheme.colorScheme.primaryContainer, size = 36)
                        Spacer(Modifier.width(Spacing.md))
                        Text(stringResource(t.titleRes), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        if (sel) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScopePill(scope: Scope, onPick: (Scope) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val names = mapOf(Scope.BUSINESS to stringResource(R.string.scope_business), Scope.PERSONAL to stringResource(R.string.scope_personal), Scope.ALL to stringResource(R.string.scope_all))
    Box {
        androidx.compose.material3.AssistChip(
            onClick = { open = true },
            label = { Text(names.getValue(scope)) },
            trailingIcon = { Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Scope.entries.forEach { sc ->
                androidx.compose.material3.DropdownMenuItem(text = { Text(names.getValue(sc)) }, onClick = { onPick(sc); open = false },
                    trailingIcon = { if (sc == scope) Icon(Icons.Rounded.Check, contentDescription = null) })
            }
        }
    }
}

@Composable
private fun KpiGrid(items: List<Pair<String, String>>) {
    androidx.compose.foundation.layout.BoxWithConstraints {
    val cols = if (maxWidth >= 640.dp) 4 else 2 // tablets and unfolded foldables: one row of 4
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        items.chunked(cols).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                pair.forEach { (k, v) ->
                    val desc = "$k $v"
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = MaterialTheme.shapes.medium,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = desc },
                    ) {
                        Column(Modifier.padding(Spacing.md)) {
                            Text(k, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(4.dp))
                            Text(v, style = MaterialTheme.typography.titleMedium.merge(com.smartexpense.pro.ui.theme.AmountStyle), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                repeat(cols - pair.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    }
}

@Composable
private fun KeyPointsCard(title: String, points: List<String>) {
    SectionCard(title) {
        points.forEachIndexed { i, p ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = androidx.compose.foundation.shape.CircleShape, modifier = Modifier.size(22.dp)) {
                    Box(contentAlignment = Alignment.Center) { Text("${i + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer) }
                }
                Spacer(Modifier.width(Spacing.sm))
                Text(p, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ChartCard(c: com.smartexpense.pro.export.ReportChart) {
    SectionCard(stringResource(R.string.chart)) {
        when (c) {
            is com.smartexpense.pro.export.ReportChart.Bars ->
                if (c.a.all { it == 0L } && c.b.all { it == 0L }) EmptyState(R.string.no_data_period)
                else com.smartexpense.pro.ui.components.GroupedBarChart(
                    points = c.labels.indices.map { com.smartexpense.pro.ui.components.BarPoint(c.labels[it], c.a[it], c.b[it]) },
                    aLabel = c.aLabel, bLabel = c.bLabel, a11ySummary = stringResource(R.string.chart),
                )
            is com.smartexpense.pro.export.ReportChart.Shares -> {
                val total = c.items.sumOf { it.second }.coerceAtLeast(1L)
                val palette = com.smartexpense.pro.ui.theme.AppTheme.finance.chart
                c.items.forEachIndexed { i, (label, value) ->
                    com.smartexpense.pro.ui.components.ProgressRow(
                        label, Money.format(value) + " · " + String.format(java.util.Locale.US, "%.0f%%", value * 100.0 / total),
                        (value.toFloat() / total), palette[i % palette.size],
                    )
                }
            }
        }
    }
}

@Composable
private fun ExportButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** On-screen table: horizontally scrollable, zebra rows, bold totals, first 25 rows with "show all". */
@Composable
private fun TableView(t: ReportTable, isMain: Boolean) {
    var expanded by remember(t.title, t.rows.size) { mutableStateOf(false) }
    SectionCard(t.title) {
        if (!isMain && t.subtitle.isNotEmpty()) Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!isMain) t.summary.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(k, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(v, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }
        if (t.rows.isEmpty()) { EmptyState(R.string.no_data_period); return@SectionCard }
        val firstW = 150.dp
        val colW = 112.dp
        val limit = 25
        val shown = if (expanded) t.rows.take(1000) else t.rows.take(limit)
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            Row(Modifier.background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.small).padding(vertical = 8.dp)) {
                t.columns.forEachIndexed { i, c ->
                    val numeric = t.rows.firstOrNull()?.getOrNull(i)?.isNumeric == true
                    Text(
                        c, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = if (numeric && i > 0) TextAlign.End else TextAlign.Start, modifier = Modifier.width(if (i == 0) firstW else colW).padding(horizontal = 6.dp),
                    )
                }
            }
            shown.forEachIndexed { idx, r -> RowView(t.columns, r, false, firstW, colW, zebra = idx % 2 == 1) }
            t.totals?.let { RowView(t.columns, it, true, firstW, colW, zebra = false) }
        }
        if (t.rows.size > limit) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) stringResource(R.string.show_less) else stringResource(R.string.show_all_rows, t.rows.size))
            }
        }
    }
}

@Composable
private fun RowView(columns: List<String>, r: List<Cell>, bold: Boolean, firstW: androidx.compose.ui.unit.Dp, colW: androidx.compose.ui.unit.Dp, zebra: Boolean) {
    val desc = columns.indices.joinToString(", ") { i -> columns[i] + " " + (r.getOrNull(i)?.display() ?: "") }
    val bg = when {
        bold -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        zebra -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        else -> androidx.compose.ui.graphics.Color.Transparent
    }
    Row(Modifier.background(bg).padding(vertical = 7.dp).semantics(mergeDescendants = true) { contentDescription = desc }, verticalAlignment = Alignment.CenterVertically) {
        r.forEachIndexed { i, c ->
            Text(
                c.display(), style = MaterialTheme.typography.bodySmall.merge(if (c.isNumeric) com.smartexpense.pro.ui.theme.AmountStyle else androidx.compose.ui.text.TextStyle()),
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = if (c.isNumeric) TextAlign.End else TextAlign.Start,
                modifier = Modifier.width(if (i == 0) firstW else colW).padding(horizontal = 6.dp),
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
