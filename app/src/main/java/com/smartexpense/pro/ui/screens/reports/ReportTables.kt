package com.smartexpense.pro.ui.screens.reports

import com.smartexpense.pro.R
import com.smartexpense.pro.core.DateRange
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.core.Gst
import com.smartexpense.pro.core.Granularity
import com.smartexpense.pro.data.db.PaymentMethodEntity
import com.smartexpense.pro.domain.ApprovalStatus
import com.smartexpense.pro.domain.CustomSpec
import com.smartexpense.pro.domain.GroupTotal
import com.smartexpense.pro.domain.Metric
import com.smartexpense.pro.domain.PartyKind
import com.smartexpense.pro.domain.PaymentKind
import com.smartexpense.pro.domain.PaymentRecord
import com.smartexpense.pro.domain.ReportEngine
import com.smartexpense.pro.domain.Scope
import com.smartexpense.pro.domain.TxRecord
import com.smartexpense.pro.domain.TxType
import com.smartexpense.pro.export.Cell
import com.smartexpense.pro.export.ReportChart
import com.smartexpense.pro.export.ReportHeadings
import com.smartexpense.pro.export.ReportTable
import java.util.Locale

enum class ReportType(val titleRes: Int) {
    DAILY(R.string.r_daily), WEEKLY(R.string.r_weekly), MONTHLY(R.string.r_monthly), YEARLY(R.string.r_yearly),
    TRANSACTIONS(R.string.r_custom_range), CATEGORY(R.string.r_category), SUBCATEGORY(R.string.r_subcategory),
    PAYMENT_MODE(R.string.r_payment_mode), CASH_FLOW(R.string.r_cash_flow), BANK(R.string.r_bank), UPI(R.string.r_upi),
    SUPPLIER(R.string.r_supplier), CUSTOMER(R.string.r_customer), EMPLOYEE(R.string.r_employee), GST(R.string.r_gst),
    PROFIT_LOSS(R.string.r_profit_loss), COMPARISON(R.string.r_comparison), BUILDER(R.string.r_builder),
}

class ReportInput(
    val type: ReportType,
    val range: DateRange,
    /** All visible records in range, any status. */
    val records: List<TxRecord>,
    /** Records for the previous equal-length period (comparison report). */
    val previousRecords: List<TxRecord>,
    /** All payments from the beginning up to range end (openings need history). */
    val payments: List<PaymentRecord>,
    val methods: List<PaymentMethodEntity>,
    val scope: Scope,
    val includePending: Boolean,
    val spec: CustomSpec,
    val businessName: String = "",
    val preparedBy: String = "",
    val generatedAt: Long = System.currentTimeMillis(),
)

/** Turns ReportEngine results into format-independent tables. [s] resolves localized strings. */
class ReportTables(private val s: (Int) -> String, private val sf: (Int, Array<out Any>) -> String) {

    private fun amt(v: Long) = Cell.Amount(v)
    private fun txt(v: String) = Cell.Text(v)

    /** Full report: base tables + details block, key points, key figures, chart and transaction details. */
    fun build(i: ReportInput): ReportTable {
        val base = buildBase(i)
        val counted = ReportEngine.filter(i.records, i.scope, i.includePending)
        val standard = summaryPairs(counted, i.range) + listOf(
            s(R.string.payables) to Cell.Amount(counted.filter { it.type == TxType.EXPENSE }.sumOf { it.due }).display(),
            s(R.string.receivables) to Cell.Amount(counted.filter { it.type == TxType.INCOME }.sumOf { it.due }).display(),
        )
        val details = detailsSection(i, counted)
        return base.copy(
            summary = (standard + base.summary).distinctBy { it.first },
            meta = meta(i),
            points = keyPoints(i, counted),
            chart = chartFor(i, counted),
            sections = base.sections + listOfNotNull(details),
            headings = ReportHeadings(s(R.string.key_points), s(R.string.summary), s(R.string.report_contents), s(R.string.page)),
        )
    }

    private fun meta(i: ReportInput): List<Pair<String, String>> = listOfNotNull(
        i.businessName.takeIf { it.isNotBlank() }?.let { s(R.string.business_name) to it },
        s(R.string.report_period) to (DateRanges.formatDate(i.range.start) + " – " + DateRanges.formatDate(i.range.end) + " (" + i.range.days + " " + s(R.string.days) + ")"),
        s(R.string.scope) to (s(scopeRes(i.scope)) + if (i.includePending) " · " + s(R.string.incl_pending) else ""),
        i.preparedBy.takeIf { it.isNotBlank() }?.let { s(R.string.prepared_by) to it },
        s(R.string.generated) to DateRanges.formatDateTime(i.generatedAt),
    )

    private fun pctText(v: Double) = String.format(Locale.US, "%.1f", kotlin.math.abs(v))

    /** Plain-language findings, most important first. */
    private fun keyPoints(i: ReportInput, rs: List<TxRecord>): List<String> {
        val out = mutableListOf<String>()
        if (rs.isEmpty()) {
            out += s(R.string.pt_no_data)
        } else {
            val sm = ReportEngine.summarize(rs, i.range)
            out += if (sm.net >= 0) sf(R.string.pt_profit, arrayOf(Cell.Amount(sm.net).display())) else sf(R.string.pt_loss, arrayOf(Cell.Amount(-sm.net).display()))
            val prev = ReportEngine.summarize(ReportEngine.filter(i.previousRecords, i.scope, i.includePending), DateRanges.previous(i.range))
            ReportEngine.percentChange(sm.income, prev.income)?.let { out += sf(if (it >= 0) R.string.pt_income_up else R.string.pt_income_down, arrayOf(pctText(it))) }
            ReportEngine.percentChange(sm.expense, prev.expense)?.let { out += sf(if (it >= 0) R.string.pt_expense_up else R.string.pt_expense_down, arrayOf(pctText(it))) }
            ReportEngine.byCategory(rs, TxType.EXPENSE).firstOrNull()?.let {
                out += sf(R.string.pt_top_category, arrayOf(it.label, Cell.Amount(it.amount).display(), String.format(Locale.US, "%.0f%%", it.share * 100)))
            }
            ReportEngine.byCategory(rs, TxType.INCOME).firstOrNull()?.let { out += sf(R.string.pt_top_income, arrayOf(it.label, Cell.Amount(it.amount).display())) }
            val days = ReportEngine.byPeriod(rs, i.range, Granularity.DAY)
            days.maxByOrNull { it.expense }?.takeIf { it.expense > 0 }?.let { out += sf(R.string.pt_busiest_day, arrayOf(DateRanges.formatDate(DateRanges.startOfDay(it.start)), Cell.Amount(it.expense).display())) }
            if (sm.expense > 0) out += sf(R.string.pt_avg_daily, arrayOf(Cell.Amount(sm.avgDailyExpense).display()))
            sm.largestExpense?.let { out += sf(R.string.pt_largest, arrayOf(Cell.Amount(it.amount).display(), it.title)) }
            ReportEngine.byPaymentKind(rs, null).firstOrNull()?.let { out += sf(R.string.pt_payment_mode, arrayOf(kindName(it.key), Cell.Amount(it.amount).display())) }
            if (sm.payables > 0) out += sf(R.string.pt_payables, arrayOf(Cell.Amount(sm.payables).display(), rs.count { it.type == TxType.EXPENSE && it.due > 0 }))
            if (sm.receivables > 0) out += sf(R.string.pt_receivables, arrayOf(Cell.Amount(sm.receivables).display(), rs.count { it.type == TxType.INCOME && it.due > 0 }))
            if (sm.gstInput > 0 || sm.gstOutput > 0) out += sf(R.string.pt_gst, arrayOf(Cell.Amount(sm.gstOutput).display(), Cell.Amount(sm.gstInput).display(), Cell.Amount(sm.gstOutput - sm.gstInput).display()))
        }
        if (!i.includePending) {
            val pending = i.records.count { it.status == ApprovalStatus.PENDING_MANAGER || it.status == ApprovalStatus.PENDING_OWNER }
            if (pending > 0) out += sf(R.string.pt_pending, arrayOf(pending))
        }
        return out
    }

    private fun chartFor(i: ReportInput, rs: List<TxRecord>): ReportChart? {
        fun bars(g: Granularity): ReportChart {
            val b = ReportEngine.byPeriod(rs, i.range, g)
            return ReportChart.Bars(b.map { it.label }, b.map { it.income }, b.map { it.expense }, s(R.string.income), s(R.string.expense))
        }
        fun shares(groups: List<com.smartexpense.pro.domain.GroupTotal>) = ReportChart.Shares(groups.take(8).map { it.label to it.amount }).takeIf { it.items.isNotEmpty() }
        return when (i.type) {
            ReportType.DAILY -> bars(Granularity.DAY)
            ReportType.WEEKLY -> bars(Granularity.WEEK)
            ReportType.MONTHLY -> bars(Granularity.MONTH)
            ReportType.YEARLY -> bars(Granularity.YEAR)
            ReportType.TRANSACTIONS, ReportType.COMPARISON -> bars(DateRanges.autoGranularity(i.range))
            ReportType.CATEGORY, ReportType.PROFIT_LOSS -> shares(ReportEngine.byCategory(rs, TxType.EXPENSE))
            ReportType.SUBCATEGORY -> shares(ReportEngine.bySubcategory(rs, TxType.EXPENSE))
            ReportType.PAYMENT_MODE -> shares(ReportEngine.byPaymentKind(rs, null).map { it.copy(label = kindName(it.key)) })
            ReportType.SUPPLIER -> shares(ReportEngine.byParty(rs, PartyKind.SUPPLIER))
            ReportType.CUSTOMER -> shares(ReportEngine.byParty(rs, PartyKind.CUSTOMER))
            ReportType.EMPLOYEE -> shares(ReportEngine.byParty(rs, PartyKind.EMPLOYEE))
            ReportType.CASH_FLOW, ReportType.BANK, ReportType.UPI -> {
                val kinds = when (i.type) {
                    ReportType.BANK -> setOf(PaymentKind.BANK, PaymentKind.CHEQUE, PaymentKind.CARD)
                    ReportType.UPI -> setOf(PaymentKind.UPI, PaymentKind.WALLET)
                    else -> null
                }
                val rows = ReportEngine.cashFlow(scopedPayments(i), i.range, DateRanges.autoGranularity(i.range), 0, kinds)
                ReportChart.Bars(rows.map { it.label }, rows.map { it.inflow }, rows.map { it.outflow }, s(R.string.inflow), s(R.string.outflow))
            }
            ReportType.GST -> {
                val g = ReportEngine.gstSummary(rs)
                ReportChart.Bars(g.rows.map { Gst.label(it.rateBp) }, g.rows.map { it.outputGst }, g.rows.map { it.inputGst }, s(R.string.output_gst), s(R.string.input_gst))
            }
            ReportType.BUILDER -> shares(ReportEngine.custom(i.records, i.spec.copy(scope = i.scope, includePending = i.includePending))
                .map { com.smartexpense.pro.domain.GroupTotal(it.key, it.label, it.value, it.count, 0.0, 0, 0) })
        }
    }

    private fun scopedPayments(i: ReportInput) = i.payments.filter {
        when (i.scope) { Scope.BUSINESS -> !it.isPersonal; Scope.PERSONAL -> it.isPersonal; Scope.ALL -> true }
    }

    private fun typeText(t: TxType) = s(if (t == TxType.EXPENSE) R.string.expense else R.string.income)

    /** Every transaction (or payment, for cash reports) behind the report's figures. */
    private fun detailsSection(i: ReportInput, rs: List<TxRecord>): ReportTable? {
        val title = s(R.string.transactions_in_report)
        if (i.type == ReportType.TRANSACTIONS) return null
        if (i.type in setOf(ReportType.CASH_FLOW, ReportType.BANK, ReportType.UPI)) {
            val kinds = when (i.type) {
                ReportType.BANK -> setOf(PaymentKind.BANK, PaymentKind.CHEQUE, PaymentKind.CARD)
                ReportType.UPI -> setOf(PaymentKind.UPI, PaymentKind.WALLET)
                else -> null
            }
            val ps = scopedPayments(i).filter { it.date in i.range && (kinds == null || it.methodKind in kinds) }.sortedBy { it.date }
            return ReportTable(
                s(R.string.payments_in_report), "",
                listOf(s(R.string.date), s(R.string.type), s(R.string.payment_method), s(R.string.payment_mode), s(R.string.inflow), s(R.string.outflow)),
                ps.map {
                    listOf(
                        txt(DateRanges.formatDate(it.date)), txt(typeText(it.txType)), txt(it.methodName ?: ""), txt(it.methodKind?.let { k -> kindName(k.name) } ?: ""),
                        amt(if (it.txType == TxType.INCOME) it.amount else 0), amt(if (it.txType == TxType.EXPENSE) it.amount else 0),
                    )
                },
                totals = listOf(txt(s(R.string.total)), txt(""), txt(""), txt(""), amt(ps.filter { it.txType == TxType.INCOME }.sumOf { it.amount }), amt(ps.filter { it.txType == TxType.EXPENSE }.sumOf { it.amount })),
            )
        }
        val filtered = when (i.type) {
            ReportType.SUPPLIER -> rs.filter { it.partyKind == PartyKind.SUPPLIER }
            ReportType.CUSTOMER -> rs.filter { it.partyKind == PartyKind.CUSTOMER }
            ReportType.EMPLOYEE -> rs.filter { it.partyKind == PartyKind.EMPLOYEE }
            ReportType.GST -> rs.filter { it.gstRateBp > 0 }
            ReportType.SUBCATEGORY -> rs.filter { it.type == TxType.EXPENSE }
            else -> rs
        }.sortedBy { it.date }
        return ReportTable(
            title, "",
            listOf(s(R.string.date), s(R.string.title_field), s(R.string.category), s(R.string.type), s(R.string.payment_method), s(R.string.party), s(R.string.gst_rate), s(R.string.taxable_value), s(R.string.gst_amount), s(R.string.amount), s(R.string.paid), s(R.string.due)),
            filtered.map {
                listOf(
                    txt(DateRanges.formatDate(it.date)), txt(it.title), txt(listOfNotNull(it.categoryName, it.subcategoryName).joinToString(" › ")),
                    txt(typeText(it.type)), txt(it.paymentMethodName ?: ""), txt(it.partyName ?: ""),
                    txt(if (it.gstRateBp > 0) Gst.label(it.gstRateBp) else ""), amt(it.taxableAmount), amt(it.gstAmount), amt(it.amount),
                    amt(minOf(it.paidAmount, it.amount)), amt(it.due),
                )
            },
            totals = listOf(txt(s(R.string.total)), txt("${filtered.size}"), txt(""), txt(""), txt(""), txt(""), txt(""),
                amt(filtered.sumOf { it.taxableAmount }), amt(filtered.sumOf { it.gstAmount }), amt(filtered.sumOf { it.amount }),
                amt(filtered.sumOf { minOf(it.paidAmount, it.amount) }), amt(filtered.sumOf { it.due })),
        )
    }

    fun buildBase(i: ReportInput): ReportTable {
        val counted = ReportEngine.filter(i.records, i.scope, i.includePending)
        val subtitle = DateRanges.formatDate(i.range.start) + " – " + DateRanges.formatDate(i.range.end) +
            " · " + s(scopeRes(i.scope)) + if (i.includePending) " · " + s(R.string.incl_pending) else ""
        val title = s(i.type.titleRes)
        return when (i.type) {
            ReportType.DAILY -> period(title, subtitle, counted, i.range, Granularity.DAY)
            ReportType.WEEKLY -> period(title, subtitle, counted, i.range, Granularity.WEEK)
            ReportType.MONTHLY -> period(title, subtitle, counted, i.range, Granularity.MONTH)
            ReportType.YEARLY -> period(title, subtitle, counted, i.range, Granularity.YEAR)
            ReportType.TRANSACTIONS -> transactions(title, subtitle, i)
            ReportType.CATEGORY -> categories(title, subtitle, counted)
            ReportType.SUBCATEGORY -> subcategories(title, subtitle, counted)
            ReportType.PAYMENT_MODE -> paymentModes(title, subtitle, counted)
            ReportType.CASH_FLOW -> cashFlow(title, subtitle, i, null)
            ReportType.BANK -> cashFlow(title, subtitle, i, setOf(PaymentKind.BANK, PaymentKind.CHEQUE, PaymentKind.CARD))
            ReportType.UPI -> cashFlow(title, subtitle, i, setOf(PaymentKind.UPI, PaymentKind.WALLET))
            ReportType.SUPPLIER -> parties(title, subtitle, counted, PartyKind.SUPPLIER)
            ReportType.CUSTOMER -> parties(title, subtitle, counted, PartyKind.CUSTOMER)
            ReportType.EMPLOYEE -> parties(title, subtitle, counted, PartyKind.EMPLOYEE)
            ReportType.GST -> gst(title, subtitle, counted)
            ReportType.PROFIT_LOSS -> profitLoss(title, subtitle, counted)
            ReportType.COMPARISON -> comparison(title, subtitle, i)
            ReportType.BUILDER -> builder(title, subtitle, i)
        }
    }

    private fun scopeRes(sc: Scope) = when (sc) {
        Scope.BUSINESS -> R.string.scope_business
        Scope.PERSONAL -> R.string.scope_personal
        Scope.ALL -> R.string.scope_all
    }

    private fun summaryPairs(rs: List<TxRecord>, range: DateRange): List<Pair<String, String>> {
        val sm = ReportEngine.summarize(rs, range)
        return listOf(
            s(R.string.income) to Cell.Amount(sm.income).display(),
            s(R.string.expense) to Cell.Amount(sm.expense).display(),
            s(R.string.net_balance) to Cell.Amount(sm.net).display(),
            s(R.string.transactions) to sm.count.toString(),
        )
    }

    fun period(title: String, subtitle: String, rs: List<TxRecord>, range: DateRange, g: Granularity): ReportTable {
        val buckets = ReportEngine.byPeriod(rs, range, g)
        return ReportTable(
            title, subtitle,
            listOf(s(R.string.period), s(R.string.income), s(R.string.expense), s(R.string.net), s(R.string.count)),
            buckets.map { listOf(txt(it.label), amt(it.income), amt(it.expense), amt(it.net), Cell.Count(it.count.toLong())) },
            totals = listOf(txt(s(R.string.total)), amt(buckets.sumOf { it.income }), amt(buckets.sumOf { it.expense }), amt(buckets.sumOf { it.net }), Cell.Count(buckets.sumOf { it.count }.toLong())),
            summary = summaryPairs(rs, range),
        )
    }

    private fun statusText(st: ApprovalStatus) = s(
        when (st) {
            ApprovalStatus.APPROVED -> R.string.status_approved
            ApprovalStatus.PENDING_MANAGER -> R.string.status_pending_manager
            ApprovalStatus.PENDING_OWNER -> R.string.status_pending_owner
            ApprovalStatus.REJECTED -> R.string.status_rejected
        }
    )

    private fun transactions(title: String, subtitle: String, i: ReportInput): ReportTable {
        val scoped = i.records.filter {
            when (i.scope) { Scope.BUSINESS -> !it.isPersonal; Scope.PERSONAL -> it.isPersonal; Scope.ALL -> true }
        }.sortedBy { it.date }
        val counted = ReportEngine.filter(scoped, Scope.ALL, i.includePending)
        return ReportTable(
            title, subtitle + " · " + s(R.string.totals_note),
            listOf(s(R.string.date), s(R.string.title_field), s(R.string.category), s(R.string.type), s(R.string.payment_method), s(R.string.party), s(R.string.amount), s(R.string.gst_amount), s(R.string.paid), s(R.string.due), s(R.string.approval_status)),
            scoped.map {
                listOf(
                    txt(DateRanges.formatDate(it.date)), txt(it.title), txt(listOfNotNull(it.categoryName, it.subcategoryName).joinToString(" › ")),
                    txt(s(if (it.type == TxType.EXPENSE) R.string.expense else R.string.income)), txt(it.paymentMethodName ?: ""), txt(it.partyName ?: ""),
                    amt(it.amount), amt(it.gstAmount), amt(minOf(it.paidAmount, it.amount)), amt(it.due), txt(statusText(it.status)),
                )
            },
            summary = summaryPairs(counted, i.range),
        )
    }

    private fun groupTable(title: String, subtitle: String, first: String, groups: List<GroupTotal>): ReportTable = ReportTable(
        title, subtitle,
        listOf(first, s(R.string.amount), s(R.string.count), s(R.string.share), s(R.string.paid), s(R.string.due)),
        groups.map { listOf(txt(it.label), amt(it.amount), Cell.Count(it.count.toLong()), Cell.Percent(it.share * 100), amt(it.paid), amt(it.due)) },
        totals = listOf(txt(s(R.string.total)), amt(groups.sumOf { it.amount }), Cell.Count(groups.sumOf { it.count }.toLong()), Cell.Percent(if (groups.isEmpty()) null else 100.0), amt(groups.sumOf { it.paid }), amt(groups.sumOf { it.due })),
    )

    private fun categories(title: String, subtitle: String, rs: List<TxRecord>): ReportTable {
        val exp = groupTable(s(R.string.expense), "", s(R.string.category), ReportEngine.byCategory(rs, TxType.EXPENSE))
        val inc = groupTable(s(R.string.income), "", s(R.string.category), ReportEngine.byCategory(rs, TxType.INCOME))
        return exp.copy(title = title + " — " + s(R.string.expense), subtitle = subtitle, sections = listOf(inc.copy(title = title + " — " + s(R.string.income))))
    }

    private fun subcategories(title: String, subtitle: String, rs: List<TxRecord>): ReportTable =
        groupTable(title, subtitle, s(R.string.subcategory), ReportEngine.bySubcategory(rs, TxType.EXPENSE))

    private fun kindName(k: String): String = when (k) {
        PaymentKind.CASH.name -> s(R.string.kind_cash)
        PaymentKind.BANK.name -> s(R.string.kind_bank)
        PaymentKind.UPI.name -> s(R.string.kind_upi)
        PaymentKind.CARD.name -> s(R.string.kind_card)
        PaymentKind.WALLET.name -> s(R.string.kind_wallet)
        PaymentKind.CHEQUE.name -> s(R.string.kind_cheque)
        else -> s(R.string.not_specified)
    }

    private fun paymentModes(title: String, subtitle: String, rs: List<TxRecord>): ReportTable {
        val keys = (rs.map { it.paymentKind?.name ?: "NONE" }).distinct()
        val rows = keys.map { k ->
            val g = rs.filter { (it.paymentKind?.name ?: "NONE") == k }
            Triple(k, g.filter { it.type == TxType.EXPENSE }.sumOf { it.amount }, g.filter { it.type == TxType.INCOME }.sumOf { it.amount }) to g.size
        }.sortedByDescending { it.first.second + it.first.third }
        val byMethod = ReportEngine.byPaymentMethod(rs, TxType.EXPENSE)
        return ReportTable(
            title, subtitle,
            listOf(s(R.string.payment_mode), s(R.string.expense), s(R.string.income), s(R.string.count)),
            rows.map { (t, n) -> listOf(txt(kindName(t.first)), amt(t.second), amt(t.third), Cell.Count(n.toLong())) },
            totals = listOf(txt(s(R.string.total)), amt(rows.sumOf { it.first.second }), amt(rows.sumOf { it.first.third }), Cell.Count(rows.sumOf { it.second }.toLong())),
            sections = listOf(groupTable(s(R.string.expense_by_method), "", s(R.string.payment_method), byMethod)),
        )
    }

    private fun cashFlow(title: String, subtitle: String, i: ReportInput, kinds: Set<PaymentKind>?): ReportTable {
        val pays = i.payments.filter {
            when (i.scope) { Scope.BUSINESS -> !it.isPersonal; Scope.PERSONAL -> it.isPersonal; Scope.ALL -> true }
        }
        val relevantMethods = i.methods.filter { kinds == null || it.kind in kinds }
        val openingBalances = if (i.scope == Scope.PERSONAL) 0L else relevantMethods.sumOf { it.openingBalance }
        val opening = openingBalances + ReportEngine.netBefore(pays, i.range.start, kinds)
        val g = DateRanges.autoGranularity(i.range)
        val rows = ReportEngine.cashFlow(pays, i.range, g, opening, kinds)
        val closing = rows.lastOrNull()?.closing ?: opening
        val sections = mutableListOf<ReportTable>()
        if (kinds != null) {
            val balances = ReportEngine.methodBalances(
                relevantMethods.map { Triple(it.id, it.name, it.kind to it.openingBalance) },
                pays.filter { it.date <= i.range.end },
            )
            sections += ReportTable(
                s(R.string.account_balances), DateRanges.formatDate(i.range.end),
                listOf(s(R.string.account), s(R.string.opening_balance), s(R.string.inflow), s(R.string.outflow), s(R.string.balance)),
                balances.map { listOf(txt(it.name + (relevantMethods.firstOrNull { m -> m.id == it.id }?.details?.takeIf { d -> d.isNotBlank() }?.let { d -> " ($d)" } ?: "")), amt(it.opening), amt(it.inflow), amt(it.outflow), amt(it.balance)) },
                totals = listOf(txt(s(R.string.total)), amt(balances.sumOf { it.opening }), amt(balances.sumOf { it.inflow }), amt(balances.sumOf { it.outflow }), amt(balances.sumOf { it.balance })),
            )
        }
        return ReportTable(
            title, subtitle + " · " + s(R.string.cash_basis_note),
            listOf(s(R.string.period), s(R.string.inflow), s(R.string.outflow), s(R.string.net), s(R.string.closing_balance)),
            rows.map { listOf(txt(it.label), amt(it.inflow), amt(it.outflow), amt(it.net), amt(it.closing)) },
            totals = listOf(txt(s(R.string.total)), amt(rows.sumOf { it.inflow }), amt(rows.sumOf { it.outflow }), amt(rows.sumOf { it.net }), amt(closing)),
            summary = listOf(
                s(R.string.opening_balance) to Cell.Amount(opening).display(),
                s(R.string.closing_balance) to Cell.Amount(closing).display(),
            ),
            sections = sections,
        )
    }

    private fun parties(title: String, subtitle: String, rs: List<TxRecord>, kind: PartyKind): ReportTable =
        groupTable(title, subtitle, s(R.string.party), ReportEngine.byParty(rs, kind))

    private fun gst(title: String, subtitle: String, rs: List<TxRecord>): ReportTable {
        val g = ReportEngine.gstSummary(rs)
        return ReportTable(
            title, subtitle + " · " + s(R.string.gst_note),
            listOf(s(R.string.gst_rate), s(R.string.output_taxable), s(R.string.output_gst), s(R.string.input_taxable), s(R.string.input_gst), s(R.string.net)),
            g.rows.map { listOf(txt(Gst.label(it.rateBp)), amt(it.outputTaxable), amt(it.outputGst), amt(it.inputTaxable), amt(it.inputGst), amt(it.outputGst - it.inputGst)) },
            totals = listOf(txt(s(R.string.total)), amt(g.rows.sumOf { it.outputTaxable }), amt(g.outputGst), amt(g.rows.sumOf { it.inputTaxable }), amt(g.inputGst), amt(g.netPayable)),
            summary = listOf(
                s(R.string.gst_output) to Cell.Amount(g.outputGst).display(),
                s(R.string.gst_input) to Cell.Amount(g.inputGst).display(),
                s(if (g.netPayable >= 0) R.string.gst_net_payable else R.string.gst_credit_carry) to Cell.Amount(kotlin.math.abs(g.netPayable)).display(),
                "CGST" to Cell.Amount(g.cgst).display(),
                "SGST" to Cell.Amount(g.sgst).display(),
            ),
        )
    }

    private fun profitLoss(title: String, subtitle: String, rs: List<TxRecord>): ReportTable {
        val pl = ReportEngine.profitAndLoss(rs)
        val rows = mutableListOf<List<Cell>>()
        rows += listOf(txt(s(R.string.revenue).uppercase()), txt(""), txt(""))
        pl.revenue.forEach { rows += listOf(txt("   " + it.label), amt(it.amount), Cell.Percent(it.share * 100)) }
        rows += listOf(txt(s(R.string.total_revenue)), amt(pl.totalRevenue), Cell.Percent(if (pl.totalRevenue > 0) 100.0 else null))
        rows += listOf(txt(s(R.string.expenses).uppercase()), txt(""), txt(""))
        pl.expenses.forEach { rows += listOf(txt("   " + it.label), amt(it.amount), Cell.Percent(it.share * 100)) }
        rows += listOf(txt(s(R.string.total_expenses)), amt(pl.totalExpense), Cell.Percent(if (pl.totalExpense > 0) 100.0 else null))
        return ReportTable(
            title, subtitle,
            listOf(s(R.string.particulars), s(R.string.amount), s(R.string.share)),
            rows,
            totals = listOf(txt(s(if (pl.netProfit >= 0) R.string.net_profit else R.string.net_loss)), amt(pl.netProfit), Cell.Percent(pl.marginPct)),
            summary = listOf(
                s(R.string.total_revenue) to Cell.Amount(pl.totalRevenue).display(),
                s(R.string.total_expenses) to Cell.Amount(pl.totalExpense).display(),
                s(R.string.net_profit) to Cell.Amount(pl.netProfit).display(),
                s(R.string.profit_margin) to Cell.Percent(pl.marginPct).display(),
            ),
        )
    }

    private fun comparison(title: String, subtitle: String, i: ReportInput): ReportTable {
        val prevRange = DateRanges.previous(i.range)
        val cur = ReportEngine.summarize(ReportEngine.filter(i.records, i.scope, i.includePending), i.range)
        val prev = ReportEngine.summarize(ReportEngine.filter(i.previousRecords, i.scope, i.includePending), prevRange)
        val labels = ReportEngine.ComparisonLabels(s(R.string.income), s(R.string.expense), s(R.string.net), s(R.string.gst_input), s(R.string.avg_daily_spend))
        val rows = ReportEngine.compare(cur, prev, labels)
        val curCats = ReportEngine.byCategory(ReportEngine.filter(i.records, i.scope, i.includePending), TxType.EXPENSE).associateBy { it.label }
        val prevCats = ReportEngine.byCategory(ReportEngine.filter(i.previousRecords, i.scope, i.includePending), TxType.EXPENSE).associateBy { it.label }
        val catNames = (curCats.keys + prevCats.keys).sorted()
        return ReportTable(
            title, subtitle + " · " + sf(R.string.vs_range, arrayOf(DateRanges.formatDate(prevRange.start) + " – " + DateRanges.formatDate(prevRange.end))),
            listOf(s(R.string.metric), s(R.string.current), s(R.string.previous), s(R.string.change), s(R.string.change_pct)),
            rows.map { listOf(txt(it.metric), amt(it.current), amt(it.previous), amt(it.change), Cell.Percent(it.pct)) },
            sections = listOf(
                ReportTable(
                    s(R.string.category_comparison), "",
                    listOf(s(R.string.category), s(R.string.current), s(R.string.previous), s(R.string.change), s(R.string.change_pct)),
                    catNames.map { n ->
                        val c = curCats[n]?.amount ?: 0
                        val p = prevCats[n]?.amount ?: 0
                        listOf(txt(n), amt(c), amt(p), amt(c - p), Cell.Percent(ReportEngine.percentChange(c, p)))
                    },
                )
            ),
        )
    }

    private fun builder(title: String, subtitle: String, i: ReportInput): ReportTable {
        val spec = i.spec.copy(scope = i.scope, includePending = i.includePending)
        val rows = ReportEngine.custom(i.records, spec)
        val money = spec.metric != Metric.COUNT
        val total = when (spec.metric) {
            Metric.AVERAGE -> rows.sumOf { it.value * it.count } / rows.sumOf { it.count }.coerceAtLeast(1)
            else -> rows.sumOf { it.value }
        }
        return ReportTable(
            title, subtitle,
            listOf(s(R.string.group), s(metricRes(spec.metric)), s(R.string.count)),
            rows.map { listOf(txt(it.label), if (money) amt(it.value) else Cell.Count(it.value), Cell.Count(it.count.toLong())) },
            totals = listOf(txt(s(R.string.total)), if (money) amt(total) else Cell.Count(total), Cell.Count(rows.sumOf { it.count }.toLong())),
        )
    }

    companion object {
        fun metricRes(m: Metric) = when (m) {
            Metric.TOTAL -> R.string.m_total
            Metric.COUNT -> R.string.count
            Metric.AVERAGE -> R.string.m_average
            Metric.PAID -> R.string.paid
            Metric.DUE -> R.string.due
            Metric.GST -> R.string.gst_amount
        }
    }
}
