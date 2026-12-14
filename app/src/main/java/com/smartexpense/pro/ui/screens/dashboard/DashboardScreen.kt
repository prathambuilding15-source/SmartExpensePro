@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.smartexpense.pro.ui.screens.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.smartexpense.pro.ui.theme.readableOn
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Apps
import com.smartexpense.pro.ui.components.TwoToneTitle
import com.smartexpense.pro.ui.components.OutlineCircle
import com.smartexpense.pro.ui.components.ArrowCircle
import com.smartexpense.pro.ui.components.BarcodeLines
import com.smartexpense.pro.ui.components.Hairline
import com.smartexpense.pro.ui.components.Caption
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartexpense.pro.R
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.core.Money
import com.smartexpense.pro.data.prefs.DashboardWidget
import com.smartexpense.pro.domain.TxType
import com.smartexpense.pro.ui.components.AmountText
import com.smartexpense.pro.ui.components.AppTopBar
import com.smartexpense.pro.ui.components.BarPoint
import com.smartexpense.pro.ui.components.DonutChart
import com.smartexpense.pro.ui.components.EmptyState
import com.smartexpense.pro.ui.components.GroupedBarChart
import com.smartexpense.pro.ui.components.IconBadge
import com.smartexpense.pro.ui.components.LabelValue
import com.smartexpense.pro.ui.components.LoadingBox
import com.smartexpense.pro.ui.components.PeriodSelector
import com.smartexpense.pro.ui.components.ProgressRow
import com.smartexpense.pro.ui.components.SectionCard
import com.smartexpense.pro.ui.components.Slice
import com.smartexpense.pro.ui.components.TxListItem
import com.smartexpense.pro.ui.components.categoryIcon
import com.smartexpense.pro.ui.components.frequencyLabel
import com.smartexpense.pro.ui.components.paymentKindIcon
import com.smartexpense.pro.ui.components.roleLabel
import com.smartexpense.pro.ui.navigation.Routes
import com.smartexpense.pro.ui.theme.AmountStyle
import com.smartexpense.pro.ui.theme.AppTheme
import com.smartexpense.pro.ui.theme.Spacing
import java.time.LocalTime
import java.util.Locale

@Composable
fun DashboardScreen(navigate: (String) -> Unit, vm: DashboardViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    if (s.loading) { LoadingBox(); return }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 720.dp) {
            // Tablets / unfolded foldables / landscape: two columns of cards (summary beside quick actions)
            CompositionLocalProvider(LocalWide provides true) {
            androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid(
                columns = androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Spacing.xl, end = Spacing.xl, top = Spacing.md, bottom = Spacing.xl),
                horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                verticalItemSpacing = Spacing.lg,
            ) {
                item(key = "header", span = androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan.FullLine) { Header(s, onCustomize = { navigate(Routes.CUSTOMIZE) }) }
                s.widgets.visible.forEach { w ->
                    item(key = w.name) { Widget(w, s, navigate, vm) }
                }
            }
            }
        } else {
            // Phone: colour blocks (to pay / to receive) run edge to edge; everything else has side margins
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = Spacing.md, bottom = Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.xl),
            ) {
                item { Box(Modifier.padding(horizontal = Spacing.screen)) { Header(s, onCustomize = { navigate(Routes.CUSTOMIZE) }) } }
                s.widgets.visible.forEach { w ->
                    item(key = w.name) {
                        Box(if (w == DashboardWidget.OUTSTANDING) Modifier else Modifier.padding(horizontal = Spacing.screen)) { Widget(w, s, navigate, vm) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(s: DashboardState, onCustomize: () -> Unit) {
    val hour = LocalTime.now().hour
    val greet = stringResource(
        when {
            hour < 12 -> R.string.good_morning
            hour < 17 -> R.string.good_afternoon
            else -> R.string.good_evening
        }
    )
    val name = s.user?.displayName.orEmpty()
    Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(color = AppTheme.finance.heroContainer, shape = CircleShape, modifier = Modifier.size(44.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Text(initials(name), color = AppTheme.finance.onHero, style = MaterialTheme.typography.titleSmall)
            }
        }
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Caption(listOfNotNull(s.businessName.takeIf { it.isNotBlank() }, s.user?.let { roleLabel(it.role) }).joinToString(" · "))
        }
        IconButton(onClick = onCustomize) { Icon(Icons.Rounded.Apps, contentDescription = stringResource(R.string.customize_dashboard)) }
    }
    Spacer(Modifier.height(Spacing.lg))
    TwoToneTitle(greet, name)
    }
}

/** True in the two-column (tablet) layout: colour blocks get rounded corners instead of running edge to edge. */
private val LocalWide = androidx.compose.runtime.staticCompositionLocalOf { false }

private fun initials(n: String): String =
    n.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }

private fun pct(p: Double?): String? = p?.let { String.format(Locale.US, "%.1f", kotlin.math.abs(it)) }

@Composable
private fun Widget(w: DashboardWidget, s: DashboardState, navigate: (String) -> Unit, vm: DashboardViewModel) {
    val sum = s.summary ?: return
    when (w) {
        DashboardWidget.SUMMARY -> HeroCard(s, vm)
        DashboardWidget.QUICK_ACTIONS -> QuickActions(s, navigate)
        DashboardWidget.PENDING -> if (s.canApprove && s.pendingApprovals > 0) {
            Card(
                onClick = { navigate(Routes.APPROVALS) },
                colors = CardDefaults.cardColors(containerColor = AppTheme.finance.pendingContainer),
                shape = MaterialTheme.shapes.large,
            ) {
                Row(Modifier.padding(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.HourglassTop, tint = AppTheme.finance.pending, container = Color.White.copy(alpha = 0.7f))
                    Spacer(Modifier.width(Spacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.pending_approvals), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.pending_count, s.pendingApprovals), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                }
            }
        }
        DashboardWidget.BALANCES -> Column {
            SectionTitle(stringResource(R.string.balances))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                s.balances.forEach { b ->
                    val desc = "${b.name} ${Money.format(b.balance)}"
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.width(156.dp).semantics(mergeDescendants = true) { contentDescription = desc },
                    ) {
                        Column(Modifier.padding(Spacing.lg)) {
                            IconBadge(paymentKindIcon(b.kind), tint = AppTheme.finance.onIconStep, container = AppTheme.finance.heroContainer, size = 36)
                            Spacer(Modifier.height(Spacing.md))
                            Caption(b.name)
                            AmountText(Money.format(b.balance), MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal),
                                color = if (b.balance < 0) AppTheme.finance.expense else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
        DashboardWidget.TREND_CHART -> SectionCard(stringResource(R.string.trend)) {
            if (s.trend.all { it.income == 0L && it.expense == 0L }) EmptyState(R.string.no_data_period)
            else GroupedBarChart(
                points = s.trend.map { BarPoint(it.label, it.income, it.expense) },
                aLabel = stringResource(R.string.income), bLabel = stringResource(R.string.expense),
                a11ySummary = stringResource(R.string.trend),
            )
        }
        DashboardWidget.TOP_CATEGORIES -> SectionCard(stringResource(R.string.top_categories)) {
            if (s.top.isEmpty()) EmptyState(R.string.no_data_period)
            s.top.forEachIndexed { i, g ->
                val color = (g.colorArgb?.let { Color(it.toInt()) } ?: AppTheme.finance.chart[i % AppTheme.finance.chart.size])
                    .readableOn(MaterialTheme.colorScheme.surfaceContainerLowest, MaterialTheme.colorScheme.onSurface)
                val share = String.format(Locale.US, "%.0f%%", g.share * 100)
                val desc = "${g.label} ${Money.format(g.amount)}, $share"
                Row(
                    Modifier.fillMaxWidth().padding(vertical = Spacing.sm).semantics(mergeDescendants = true) { contentDescription = desc },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconBadge(categoryIcon(s.categoryIcons[g.key]), tint = androidx.compose.ui.graphics.Color.White, container = color)
                    Spacer(Modifier.width(Spacing.md))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(g.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(Money.format(g.amount), style = MaterialTheme.typography.titleSmall.merge(AmountStyle))
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(6.dp)) {
                                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = CircleShape, modifier = Modifier.fillMaxSize()) {}
                                Surface(color = color, shape = CircleShape, modifier = Modifier.fillMaxWidth(g.share.toFloat().coerceIn(0.02f, 1f)).height(6.dp)) {}
                            }
                            Spacer(Modifier.width(Spacing.sm))
                            Text(share, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(36.dp), textAlign = TextAlign.End)
                        }
                    }
                }
            }
        }
        DashboardWidget.RECENT_TRANSACTIONS -> SectionCard(
            stringResource(R.string.recent_transactions),
            action = { TextButton(onClick = { navigate(Routes.TRANSACTIONS) }) { Text(stringResource(R.string.view_all)) } },
        ) {
            if (s.recent.isEmpty()) EmptyState(R.string.no_transactions_yet)
            s.recent.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 56.dp))
                TxListItem(r, onClick = { navigate(Routes.txDetail(r.tx.id)) })
            }
        }
        DashboardWidget.OUTSTANDING -> Column {
            val rec = s.receivables + s.splitReceivable
            val mx = maxOf(s.payables, rec, 1L).toFloat()
            val rounded = LocalWide.current
            MoneyBlock(stringResource(R.string.payables), s.payables, Icons.Rounded.ErrorOutline, AppTheme.finance.alertBlock, AppTheme.finance.onAlertBlock, s.payables / mx, { navigate(Routes.OUTSTANDING) }, rounded)
            if (rounded) Spacer(Modifier.height(Spacing.sm))
            MoneyBlock(stringResource(R.string.receivables), rec, Icons.Rounded.Savings, AppTheme.finance.heroContainer, AppTheme.finance.onHero, rec / mx, { navigate(Routes.OUTSTANDING) }, rounded)
        }
        DashboardWidget.BUDGETS -> SectionCard(
            stringResource(R.string.budgets_this_month),
            action = { TextButton(onClick = { navigate(Routes.BUDGETS) }) { Text(stringResource(R.string.manage)) } },
        ) {
            if (s.budgets.isEmpty()) EmptyState(R.string.no_budgets)
            s.budgets.forEach { b ->
                ProgressRow(
                    b.label.ifEmpty { stringResource(R.string.overall_budget) },
                    Money.compact(b.spent) + " / " + Money.compact(b.limit),
                    b.ratio.toFloat(), MaterialTheme.colorScheme.primary, over = b.spent > b.limit,
                )
            }
        }
        DashboardWidget.UPCOMING_RECURRING -> SectionCard(stringResource(R.string.upcoming_recurring)) {
            if (s.upcoming.isEmpty()) EmptyState(R.string.no_upcoming, icon = Icons.Rounded.Repeat)
            s.upcoming.forEach { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Repeat, tint = MaterialTheme.colorScheme.primary, container = MaterialTheme.colorScheme.primaryContainer, size = 36)
                    Spacer(Modifier.width(Spacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(r.title, style = MaterialTheme.typography.titleSmall)
                        Text(DateRanges.formatDate(r.nextDueDate) + " · " + frequencyLabel(r.frequency), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    AmountText(r.amount, r.type, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
        DashboardWidget.INSIGHTS -> SectionCard(stringResource(R.string.insights)) {
            LabelValue(stringResource(R.string.avg_daily_spend), Money.format(sum.avgDailyExpense))
            LabelValue(stringResource(R.string.largest_expense), sum.largestExpense?.let { it.title + " · " + Money.format(it.amount) } ?: "—")
            LabelValue(stringResource(R.string.gst_input), Money.format(sum.gstInput))
            LabelValue(stringResource(R.string.gst_output), Money.format(sum.gstOutput))
            LabelValue(stringResource(R.string.net_change), s.netChange?.let { String.format(Locale.US, "%+.1f%%", it) } ?: "—")
        }
        DashboardWidget.CATEGORY_CHART -> SectionCard(stringResource(R.string.spending_by_category)) {
            if (s.categories.isEmpty()) EmptyState(R.string.no_data_period)
            else {
                val palette = AppTheme.finance.chart
                DonutChart(
                    slices = s.categories.take(6).mapIndexed { i, g ->
                        Slice(g.label, g.amount, (g.colorArgb?.let { Color(it.toInt()) } ?: palette[i % palette.size]).readableOn(MaterialTheme.colorScheme.surfaceContainerLowest, palette[(i + 1) % palette.size]))
                    } + listOfNotNull(
                        s.categories.drop(6).takeIf { it.isNotEmpty() }?.let { rest ->
                            Slice(stringResource(R.string.others), rest.sumOf { it.amount }, MaterialTheme.colorScheme.outline)
                        }
                    ),
                    centerLabel = stringResource(R.string.expense),
                    centerValue = Money.compact(sum.expense),
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = Spacing.sm).semantics { heading() })
}

/**
 * Editorial hero on the sage page: caption, a big balance with dimmed paise, then income and
 * expense on thin rules with "barcode" line fields whose height shows their size.
 */
@Composable
private fun HeroCard(s: DashboardState, vm: DashboardViewModel) {
    val sum = s.summary ?: return
    val ink = MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caption(stringResource(R.string.net_balance), Modifier.weight(1f))
            PeriodSelector(s.preset, s.range, vm::selectPeriod)
        }
        Spacer(Modifier.height(Spacing.xs))
        val net = Money.format(sum.net)
        AmountText(
            net,
            style = if (net.length > 13) MaterialTheme.typography.displaySmall else MaterialTheme.typography.displayMedium,
            color = if (sum.net < 0) AppTheme.finance.expense else ink,
            modifier = Modifier.semantics { contentDescription = net },
        )
        val change = pct(s.netChange)
        Text(
            if (change == null) stringResource(R.string.no_previous_data)
            else (if ((s.netChange ?: 0.0) >= 0) "▲ " else "▼ ") + stringResource(R.string.vs_previous, change),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium,
        )
        Spacer(Modifier.height(Spacing.xl))
        val max = maxOf(sum.income, sum.expense, 1L).toFloat()
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(196.dp)) {
            val w = maxWidth
            // Income: full-width rule, tall line field on the right
            Column(Modifier.fillMaxWidth()) {
                FigureRow(stringResource(R.string.income), sum.income, s.incomeChange)
                Hairline()
            }
            BarcodeLines(
                sum.income / max,
                Modifier.align(Alignment.BottomEnd).width(w * 0.3f).height(150.dp),
                color = ink.copy(alpha = 0.5f),
            )
            // Expense: shorter rule, line field under it
            Column(Modifier.padding(top = 86.dp).width(w * 0.66f)) {
                FigureRow(stringResource(R.string.expense), sum.expense, s.expenseChange)
                Hairline()
            }
            BarcodeLines(
                sum.expense / max,
                Modifier.align(Alignment.BottomStart).padding(start = w * 0.28f).width(w * 0.36f).height(64.dp),
                color = ink.copy(alpha = 0.4f),
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Caption(stringResource(R.string.transactions_count, sum.count))
    }
}

@Composable
private fun FigureRow(label: String, amount: Long, change: Double?) {
    val text = Money.format(amount)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 6.dp).semantics(mergeDescendants = true) { contentDescription = "$label $text" },
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f)) {
            Caption(label)
            pct(change)?.let { Text((if ((change ?: 0.0) >= 0) "+" else "−") + it + "%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        AmountText(text, MaterialTheme.typography.headlineSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal))
    }
}

/** Full-width colour block (coral = to pay, olive = to receive) with a big figure and ↗. */
@Composable
private fun MoneyBlock(label: String, amount: Long, icon: ImageVector, container: Color, onColor: Color, fraction: Float, onOpen: () -> Unit, rounded: Boolean) {
    val text = Money.format(amount)
    Surface(
        color = container, shape = if (rounded) MaterialTheme.shapes.large else androidx.compose.ui.graphics.RectangleShape,
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).semantics(mergeDescendants = true) { contentDescription = "$label $text" },
    ) {
        Column(Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.xl)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = onColor, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Spacing.sm))
                Caption(label, Modifier.weight(1f), color = onColor)
                ArrowCircle(label, onOpen, tint = onColor, container = onColor.copy(alpha = 0.16f))
            }
            Spacer(Modifier.height(Spacing.xl))
            Row(verticalAlignment = Alignment.Bottom) {
                AmountText(text, MaterialTheme.typography.displaySmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Light), color = onColor, dimAlpha = 0.5f, modifier = Modifier.weight(1f))
                BarcodeLines(fraction.coerceAtLeast(0.25f), Modifier.width(88.dp).height(40.dp), color = onColor.copy(alpha = 0.7f), gap = 6.dp)
            }
        }
    }
}

private data class QuickAction(val label: Int, val icon: ImageVector, val route: String)

@Composable
private fun QuickActions(s: DashboardState, navigate: (String) -> Unit) {
    val actions = buildList {
        if (s.canAdd) {
            add(QuickAction(R.string.add_expense, Icons.Rounded.Add, Routes.txEdit())) // thin "+" in a circle
            add(QuickAction(R.string.add_income, Icons.Rounded.Savings, Routes.txEdit(type = "INCOME")))
        }
        if (s.canReports) add(QuickAction(R.string.tab_reports, Icons.Rounded.BarChart, Routes.REPORTS))
        if (s.canApprove) add(QuickAction(R.string.pending_approvals, Icons.Rounded.HourglassTop, Routes.APPROVALS))
        else add(QuickAction(R.string.outstanding, Icons.Rounded.ReceiptLong, Routes.OUTSTANDING))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        actions.forEach { a ->
            val label = stringResource(a.label)
            Column(
                Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { navigate(a.route) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                OutlineCircle(56.dp) { Icon(a.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp)) }
                Spacer(Modifier.height(Spacing.sm))
                Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: Long, color: Color, container: Color, modifier: Modifier) {
    val desc = "$label ${Money.format(value)}"
    Surface(color = container, shape = MaterialTheme.shapes.medium, modifier = modifier.semantics(mergeDescendants = true) { contentDescription = desc }) {
        Column(Modifier.padding(Spacing.md)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(Money.format(value), style = MaterialTheme.typography.titleMedium.merge(AmountStyle), color = color, maxLines = 1)
        }
    }
}

// ---------------- Customize widgets ----------------

@Composable
fun CustomizeWidgetsScreen(onBack: () -> Unit, vm: DashboardViewModel = hiltViewModel()) {
    val c by vm.widgetConfig.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        AppTopBar(stringResource(R.string.customize_dashboard), onBack = onBack, actions = {
            TextButton(onClick = vm::reset) { Text(stringResource(R.string.reset)) }
        })
        Text(
            stringResource(R.string.customize_hint), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Spacing.lg),
        )
        LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.lg)) {
            items(c.order, key = { it.name }) { w ->
                val hidden = w in c.hidden
                val name = widgetLabel(w)
                ListItem(
                    headlineContent = { Text(name, color = if (hidden) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface) },
                    leadingContent = {
                        IconButton(onClick = { vm.toggle(w) }) {
                            Icon(
                                if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = stringResource(if (hidden) R.string.cd_show_widget else R.string.cd_hide_widget, name),
                            )
                        }
                    },
                    trailingContent = {
                        Row {
                            IconButton(onClick = { vm.move(w, -1) }) { Icon(Icons.Rounded.ArrowUpward, contentDescription = stringResource(R.string.cd_move_up, name)) }
                            IconButton(onClick = { vm.move(w, 1) }) { Icon(Icons.Rounded.ArrowDownward, contentDescription = stringResource(R.string.cd_move_down, name)) }
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun widgetLabel(w: DashboardWidget): String = stringResource(
    when (w) {
        DashboardWidget.SUMMARY -> R.string.w_summary
        DashboardWidget.BALANCES -> R.string.balances
        DashboardWidget.PENDING -> R.string.pending_approvals
        DashboardWidget.TREND_CHART -> R.string.trend
        DashboardWidget.CATEGORY_CHART -> R.string.spending_by_category
        DashboardWidget.TOP_CATEGORIES -> R.string.top_categories
        DashboardWidget.BUDGETS -> R.string.budgets_this_month
        DashboardWidget.OUTSTANDING -> R.string.outstanding
        DashboardWidget.UPCOMING_RECURRING -> R.string.upcoming_recurring
        DashboardWidget.INSIGHTS -> R.string.insights
        DashboardWidget.RECENT_TRANSACTIONS -> R.string.recent_transactions
        DashboardWidget.QUICK_ACTIONS -> R.string.quick_actions
    }
)
