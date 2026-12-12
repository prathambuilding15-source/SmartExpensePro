package com.smartexpense.pro.ui.screens.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import com.smartexpense.pro.ui.components.LabelValue
import com.smartexpense.pro.ui.components.LoadingBox
import com.smartexpense.pro.ui.components.PeriodSelector
import com.smartexpense.pro.ui.components.ProgressRow
import com.smartexpense.pro.ui.components.SectionCard
import com.smartexpense.pro.ui.components.Slice
import com.smartexpense.pro.ui.components.TxListItem
import com.smartexpense.pro.ui.components.frequencyLabel
import com.smartexpense.pro.ui.components.roleLabel
import com.smartexpense.pro.ui.navigation.Routes
import com.smartexpense.pro.ui.theme.AppTheme
import com.smartexpense.pro.ui.theme.Spacing
import java.time.LocalTime

@Composable
fun DashboardScreen(navigate: (String) -> Unit, vm: DashboardViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        floatingActionButton = {
            if (s.canAdd) {
                ExtendedFloatingActionButton(
                    onClick = { navigate(Routes.txEdit()) },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.add_expense)) },
                )
            }
        },
    ) { pad ->
        if (s.loading) { LoadingBox(Modifier.padding(pad)); return@Scaffold }
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item { Header(s, onCustomize = { navigate(Routes.CUSTOMIZE) }) }
            item { PeriodSelector(s.preset, s.range, vm::selectPeriod) }
            s.widgets.visible.forEach { w ->
                item(key = w.name) { Widget(w, s, navigate) }
            }
            item { Spacer(Modifier.height(72.dp)) }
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
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                "$greet, ${s.user?.displayName.orEmpty()}",
                style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                listOfNotNull(s.businessName.takeIf { it.isNotBlank() }, s.user?.let { roleLabel(it.role) }, DateRanges.formatDate(System.currentTimeMillis())).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onCustomize) { Icon(Icons.Filled.Tune, contentDescription = stringResource(R.string.customize_dashboard)) }
    }
}

@Composable
private fun Change(pct: Double?, goodWhenUp: Boolean) {
    if (pct == null) {
        Text(stringResource(R.string.no_previous_data), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val up = pct >= 0
    val good = up == goodWhenUp
    val color = if (good) AppTheme.finance.income else AppTheme.finance.expense
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(if (up) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward, contentDescription = null, tint = color, modifier = Modifier.heightIn(max = 14.dp))
        Text(stringResource(R.string.vs_previous, String.format(java.util.Locale.US, "%.1f", kotlin.math.abs(pct))), style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
private fun Widget(w: DashboardWidget, s: DashboardState, navigate: (String) -> Unit) {
    val sum = s.summary ?: return
    when (w) {
        DashboardWidget.SUMMARY -> {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary), shape = MaterialTheme.shapes.large) {
                Column(Modifier.fillMaxWidth().padding(Spacing.lg)) {
                    val onP = MaterialTheme.colorScheme.onPrimary
                    Text(stringResource(R.string.net_balance), color = onP.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
                    Text(Money.format(sum.net), color = onP, style = MaterialTheme.typography.displaySmall, maxLines = 1)
                    Spacer(Modifier.height(Spacing.md))
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.income), color = onP.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
                            Text(Money.format(sum.income), color = onP, style = MaterialTheme.typography.titleMedium)
                            ChangeOnPrimary(s.incomeChange, true)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.expense), color = onP.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
                            Text(Money.format(sum.expense), color = onP, style = MaterialTheme.typography.titleMedium)
                            ChangeOnPrimary(s.expenseChange, false)
                        }
                    }
                    Spacer(Modifier.height(Spacing.xs))
                    Text(stringResource(R.string.transactions_count, sum.count), color = onP.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        DashboardWidget.BALANCES -> SectionCard(stringResource(R.string.balances)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                MiniStat(stringResource(R.string.cash_in_hand), s.cash, Modifier.weight(1f))
                MiniStat(stringResource(R.string.kind_bank), s.bank, Modifier.weight(1f))
                MiniStat(stringResource(R.string.kind_upi), s.upi, Modifier.weight(1f))
            }
            if (s.balances.size > 3) {
                Spacer(Modifier.height(Spacing.sm))
                s.balances.forEach { LabelValue(it.name, Money.format(it.balance)) }
            }
        }
        DashboardWidget.PENDING -> if (s.canApprove || s.pendingApprovals > 0) {
            Card(
                onClick = { navigate(Routes.APPROVALS) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                shape = MaterialTheme.shapes.large,
            ) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.pending_approvals)) },
                    supportingContent = { Text(stringResource(R.string.pending_count, s.pendingApprovals)) },
                    leadingContent = { Icon(Icons.Filled.HourglassTop, contentDescription = null) },
                    colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                )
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
        DashboardWidget.CATEGORY_CHART -> SectionCard(stringResource(R.string.spending_by_category)) {
            if (s.categories.isEmpty()) EmptyState(R.string.no_data_period)
            else {
                val palette = AppTheme.finance.chart
                DonutChart(
                    slices = s.categories.take(7).mapIndexed { i, g ->
                        Slice(g.label, g.amount, g.colorArgb?.let { Color(it.toInt()) } ?: palette[i % palette.size])
                    } + listOfNotNull(
                        s.categories.drop(7).takeIf { it.isNotEmpty() }?.let { rest ->
                            Slice(stringResource(R.string.others), rest.sumOf { it.amount }, MaterialTheme.colorScheme.outline)
                        }
                    ),
                    centerLabel = stringResource(R.string.expense),
                    centerValue = Money.compact(sum.expense),
                )
            }
        }
        DashboardWidget.TOP_CATEGORIES -> SectionCard(stringResource(R.string.top_categories)) {
            if (s.top.isEmpty()) EmptyState(R.string.no_data_period)
            s.top.forEach { g ->
                ProgressRow(
                    g.label, Money.format(g.amount) + " · " + String.format(java.util.Locale.US, "%.0f%%", g.share * 100),
                    g.share.toFloat(), g.colorArgb?.let { Color(it.toInt()) } ?: MaterialTheme.colorScheme.primary,
                )
            }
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
        DashboardWidget.OUTSTANDING -> SectionCard(
            stringResource(R.string.outstanding),
            action = { TextButton(onClick = { navigate(Routes.OUTSTANDING) }) { Text(stringResource(R.string.view_all)) } },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                MiniStat(stringResource(R.string.payables), s.payables, Modifier.weight(1f), TxType.EXPENSE)
                MiniStat(stringResource(R.string.receivables), s.receivables + s.splitReceivable, Modifier.weight(1f), TxType.INCOME)
            }
        }
        DashboardWidget.UPCOMING_RECURRING -> SectionCard(stringResource(R.string.upcoming_recurring)) {
            if (s.upcoming.isEmpty()) EmptyState(R.string.no_upcoming, icon = Icons.Filled.Repeat)
            s.upcoming.forEach { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.title, style = MaterialTheme.typography.bodyMedium)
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
            LabelValue(stringResource(R.string.net_change), s.netChange?.let { String.format(java.util.Locale.US, "%+.1f%%", it) } ?: "—")
        }
        DashboardWidget.RECENT_TRANSACTIONS -> SectionCard(
            stringResource(R.string.recent_transactions),
            action = { TextButton(onClick = { navigate(Routes.TRANSACTIONS) }) { Text(stringResource(R.string.view_all)) } },
        ) {
            if (s.recent.isEmpty()) EmptyState(R.string.no_transactions_yet)
            s.recent.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                TxListItem(r, onClick = { navigate(Routes.txDetail(r.tx.id)) })
            }
        }
        DashboardWidget.QUICK_ACTIONS -> SectionCard(stringResource(R.string.quick_actions)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), modifier = Modifier.fillMaxWidth()) {
                if (s.canAdd) {
                    OutlinedButton(onClick = { navigate(Routes.txEdit(type = "INCOME")) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Savings, contentDescription = null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.add_income), maxLines = 1)
                    }
                }
                if (s.canReports) {
                    OutlinedButton(onClick = { navigate(Routes.REPORTS) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Assessment, contentDescription = null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.tab_reports), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChangeOnPrimary(pct: Double?, goodWhenUp: Boolean) {
    val onP = MaterialTheme.colorScheme.onPrimary
    val text = pct?.let {
        (if (it >= 0) "▲ " else "▼ ") + stringResource(R.string.vs_previous, String.format(java.util.Locale.US, "%.1f", kotlin.math.abs(it)))
    } ?: stringResource(R.string.no_previous_data)
    Text(text, color = onP.copy(alpha = 0.9f), style = MaterialTheme.typography.labelSmall)
}

@Composable
private fun MiniStat(label: String, value: Long, modifier: Modifier = Modifier, type: TxType? = null) {
    val desc = "$label ${Money.format(value)}"
    Column(
        modifier
            .semantics(mergeDescendants = true) { contentDescription = desc }
            .padding(vertical = Spacing.xs),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            Money.compact(value), style = MaterialTheme.typography.titleMedium,
            color = when (type) { TxType.INCOME -> AppTheme.finance.income; TxType.EXPENSE -> AppTheme.finance.expense; null -> MaterialTheme.colorScheme.onSurface },
        )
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
                                if (hidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = stringResource(if (hidden) R.string.cd_show_widget else R.string.cd_hide_widget, name),
                            )
                        }
                    },
                    trailingContent = {
                        Row {
                            IconButton(onClick = { vm.move(w, -1) }) { Icon(Icons.Filled.ArrowUpward, contentDescription = stringResource(R.string.cd_move_up, name)) }
                            IconButton(onClick = { vm.move(w, 1) }) { Icon(Icons.Filled.ArrowDownward, contentDescription = stringResource(R.string.cd_move_down, name)) }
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
