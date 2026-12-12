package com.smartexpense.pro.domain

import com.smartexpense.pro.core.DateRange
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.core.Granularity
import java.time.LocalDate

enum class Scope { BUSINESS, PERSONAL, ALL }

data class Summary(
    val income: Long,
    val expense: Long,
    val count: Int,
    val incomeCount: Int,
    val expenseCount: Int,
    val gstOutput: Long,
    val gstInput: Long,
    val payables: Long,
    val receivables: Long,
    val avgDailyExpense: Long,
    val largestExpense: TxRecord?,
) {
    val net: Long get() = income - expense
}

data class Bucket(val start: LocalDate, val label: String, val income: Long, val expense: Long, val count: Int) {
    val net: Long get() = income - expense
}

data class GroupTotal(
    val key: String,
    val label: String,
    val amount: Long,
    val count: Int,
    val share: Double,
    val paid: Long,
    val due: Long,
    val colorArgb: Long? = null,
)

data class CashFlowRow(val label: String, val inflow: Long, val outflow: Long, val closing: Long) {
    val net: Long get() = inflow - outflow
}

data class GstRow(val rateBp: Int, val outputTaxable: Long, val outputGst: Long, val inputTaxable: Long, val inputGst: Long)

data class GstSummary(val rows: List<GstRow>, val outputGst: Long, val inputGst: Long) {
    /** Positive = payable to government; negative = input tax credit carried forward. */
    val netPayable: Long get() = outputGst - inputGst
    /** Intra-state split: CGST and SGST are half each (paise rounding goes to CGST). */
    val cgst: Long get() = netPayable - netPayable / 2
    val sgst: Long get() = netPayable / 2
}

data class ProfitLoss(val revenue: List<GroupTotal>, val expenses: List<GroupTotal>, val totalRevenue: Long, val totalExpense: Long) {
    val netProfit: Long get() = totalRevenue - totalExpense
    val marginPct: Double? get() = if (totalRevenue == 0L) null else netProfit * 100.0 / totalRevenue
}

data class ComparisonRow(val metric: String, val current: Long, val previous: Long) {
    val change: Long get() = current - previous
    val pct: Double? get() = if (previous == 0L) null else change * 100.0 / kotlin.math.abs(previous)
}

data class MethodBalance(val id: Long, val name: String, val kind: PaymentKind, val opening: Long, val inflow: Long, val outflow: Long) {
    val balance: Long get() = opening + inflow - outflow
}

data class BudgetProgress(val categoryId: Long?, val label: String, val limit: Long, val spent: Long) {
    val ratio: Double get() = if (limit <= 0) 0.0 else spent.toDouble() / limit
    val remaining: Long get() = limit - spent
}

enum class Dimension { CATEGORY, SUBCATEGORY, PAYMENT_METHOD, PAYMENT_KIND, PARTY, PARTY_KIND, CREATOR, STATUS, DAY, WEEK, MONTH, GST_RATE }
enum class Metric { TOTAL, COUNT, AVERAGE, PAID, DUE, GST }

data class CustomSpec(
    val type: TxType? = TxType.EXPENSE,
    val dimension: Dimension = Dimension.CATEGORY,
    val metric: Metric = Metric.TOTAL,
    val categoryIds: Set<Long> = emptySet(),
    val paymentKinds: Set<PaymentKind> = emptySet(),
    val partyKinds: Set<PartyKind> = emptySet(),
    val includePending: Boolean = false,
    val minAmount: Long = 0,
    val scope: Scope = Scope.BUSINESS,
)

data class CustomRow(val key: String, val label: String, val value: Long, val count: Int)

/**
 * Every figure in the dashboard and reports is computed here from Room rows.
 * Only APPROVED entries count towards totals; pending/rejected entries are excluded.
 */
object ReportEngine {

    fun filter(records: List<TxRecord>, scope: Scope, includePending: Boolean = false): List<TxRecord> = records.filter { r ->
        val statusOk = r.status == ApprovalStatus.APPROVED ||
            (includePending && (r.status == ApprovalStatus.PENDING_MANAGER || r.status == ApprovalStatus.PENDING_OWNER))
        val scopeOk = when (scope) {
            Scope.BUSINESS -> !r.isPersonal
            Scope.PERSONAL -> r.isPersonal
            Scope.ALL -> true
        }
        statusOk && scopeOk
    }

    fun summarize(records: List<TxRecord>, range: DateRange): Summary {
        val inc = records.filter { it.type == TxType.INCOME }
        val exp = records.filter { it.type == TxType.EXPENSE }
        val expenseTotal = exp.sumOf { it.amount }
        return Summary(
            income = inc.sumOf { it.amount },
            expense = expenseTotal,
            count = records.size,
            incomeCount = inc.size,
            expenseCount = exp.size,
            gstOutput = inc.sumOf { it.gstAmount },
            gstInput = exp.sumOf { it.gstAmount },
            payables = exp.sumOf { it.due },
            receivables = inc.sumOf { it.due },
            avgDailyExpense = if (range.days <= 0) 0 else expenseTotal / range.days,
            largestExpense = exp.maxByOrNull { it.amount },
        )
    }

    /** Buckets by day/week/month/year, including empty buckets so charts have a continuous axis. */
    fun byPeriod(records: List<TxRecord>, range: DateRange, g: Granularity, label: (LocalDate) -> String = { DateRanges.bucketLabel(it, g) }): List<Bucket> {
        val grouped = records.groupBy { DateRanges.bucketStart(DateRanges.toLocalDate(it.date), g) }
        val out = mutableListOf<Bucket>()
        var d = DateRanges.bucketStart(DateRanges.toLocalDate(range.start), g)
        val last = DateRanges.toLocalDate(range.end)
        var guard = 0
        while (!d.isAfter(last) && guard++ < 2000) {
            val rs = grouped[d].orEmpty()
            out += Bucket(
                d, label(d),
                rs.filter { it.type == TxType.INCOME }.sumOf { it.amount },
                rs.filter { it.type == TxType.EXPENSE }.sumOf { it.amount },
                rs.size,
            )
            d = DateRanges.nextBucket(d, g)
        }
        return out
    }

    private fun group(
        records: List<TxRecord>,
        keyOf: (TxRecord) -> String,
        labelOf: (TxRecord) -> String,
        colorOf: (TxRecord) -> Long? = { null },
    ): List<GroupTotal> {
        val total = records.sumOf { it.amount }
        return records.groupBy(keyOf).map { (k, rs) ->
            val amt = rs.sumOf { it.amount }
            GroupTotal(
                key = k, label = labelOf(rs.first()), amount = amt, count = rs.size,
                share = if (total == 0L) 0.0 else amt.toDouble() / total,
                paid = rs.sumOf { minOf(it.paidAmount, it.amount) }, due = rs.sumOf { it.due }, colorArgb = colorOf(rs.first()),
            )
        }.sortedWith(compareByDescending<GroupTotal> { it.amount }.thenBy { it.label })
    }

    const val UNCATEGORIZED = "—"

    fun byCategory(records: List<TxRecord>, type: TxType, colors: Map<Long, Long> = emptyMap()) =
        group(records.filter { it.type == type }, { (it.categoryId ?: -1L).toString() }, { it.categoryName ?: UNCATEGORIZED }, { r -> r.categoryId?.let { colors[it] } })

    fun bySubcategory(records: List<TxRecord>, type: TxType) =
        group(records.filter { it.type == type }, { (it.categoryName ?: "") + "/" + (it.subcategoryName ?: "") },
            { r -> (r.categoryName ?: UNCATEGORIZED) + (r.subcategoryName?.let { " › $it" } ?: "") })

    fun byPaymentMethod(records: List<TxRecord>, type: TxType?) =
        group(records.filter { type == null || it.type == type }, { (it.paymentMethodId ?: -1L).toString() }, { it.paymentMethodName ?: UNCATEGORIZED })

    fun byPaymentKind(records: List<TxRecord>, type: TxType?) =
        group(records.filter { type == null || it.type == type }, { it.paymentKind?.name ?: "NONE" }, { it.paymentKind?.name ?: UNCATEGORIZED })

    fun byParty(records: List<TxRecord>, kind: PartyKind) =
        group(records.filter { it.partyKind == kind }, { (it.partyId ?: -1L).toString() }, { it.partyName ?: UNCATEGORIZED })

    fun topCategories(records: List<TxRecord>, n: Int = 5, colors: Map<Long, Long> = emptyMap()) =
        byCategory(records, TxType.EXPENSE, colors).take(n)

    /** Cash flow uses actual payments (money in/out), not invoice amounts. */
    fun cashFlow(payments: List<PaymentRecord>, range: DateRange, g: Granularity, opening: Long = 0, kinds: Set<PaymentKind>? = null): List<CashFlowRow> {
        val ps = payments.filter { it.date in range && (kinds == null || it.methodKind in kinds) }
        val grouped = ps.groupBy { DateRanges.bucketStart(DateRanges.toLocalDate(it.date), g) }
        val out = mutableListOf<CashFlowRow>()
        var running = opening
        var d = DateRanges.bucketStart(DateRanges.toLocalDate(range.start), g)
        val last = DateRanges.toLocalDate(range.end)
        var guard = 0
        while (!d.isAfter(last) && guard++ < 2000) {
            val rs = grouped[d].orEmpty()
            val inflow = rs.filter { it.txType == TxType.INCOME }.sumOf { it.amount }
            val outflow = rs.filter { it.txType == TxType.EXPENSE }.sumOf { it.amount }
            running += inflow - outflow
            out += CashFlowRow(DateRanges.bucketLabel(d, g), inflow, outflow, running)
            d = DateRanges.nextBucket(d, g)
        }
        return out
    }

    /** Net movement of the given payment kinds strictly before [before] (used as opening for cash flow). */
    fun netBefore(payments: List<PaymentRecord>, before: Long, kinds: Set<PaymentKind>? = null): Long =
        payments.filter { it.date < before && (kinds == null || it.methodKind in kinds) }
            .sumOf { if (it.txType == TxType.INCOME) it.amount else -it.amount }

    fun methodBalances(methods: List<Triple<Long, String, Pair<PaymentKind, Long>>>, payments: List<PaymentRecord>): List<MethodBalance> =
        methods.map { (id, name, kindOpening) ->
            val ps = payments.filter { it.methodId == id }
            MethodBalance(
                id, name, kindOpening.first, kindOpening.second,
                ps.filter { it.txType == TxType.INCOME }.sumOf { it.amount },
                ps.filter { it.txType == TxType.EXPENSE }.sumOf { it.amount },
            )
        }

    fun kindBalance(balances: List<MethodBalance>, kind: PaymentKind): Long = balances.filter { it.kind == kind }.sumOf { it.balance }

    fun gstSummary(records: List<TxRecord>): GstSummary {
        val taxed = records.filter { it.gstRateBp > 0 }
        val rows = taxed.groupBy { it.gstRateBp }.toSortedMap().map { (rate, rs) ->
            val out = rs.filter { it.type == TxType.INCOME }
            val inp = rs.filter { it.type == TxType.EXPENSE }
            GstRow(rate, out.sumOf { it.taxableAmount }, out.sumOf { it.gstAmount }, inp.sumOf { it.taxableAmount }, inp.sumOf { it.gstAmount })
        }
        return GstSummary(rows, rows.sumOf { it.outputGst }, rows.sumOf { it.inputGst })
    }

    fun profitAndLoss(records: List<TxRecord>): ProfitLoss {
        val rev = byCategory(records, TxType.INCOME)
        val exp = byCategory(records, TxType.EXPENSE)
        return ProfitLoss(rev, exp, rev.sumOf { it.amount }, exp.sumOf { it.amount })
    }

    fun compare(current: Summary, previous: Summary, labels: ComparisonLabels): List<ComparisonRow> = listOf(
        ComparisonRow(labels.income, current.income, previous.income),
        ComparisonRow(labels.expense, current.expense, previous.expense),
        ComparisonRow(labels.net, current.net, previous.net),
        ComparisonRow(labels.gstInput, current.gstInput, previous.gstInput),
        ComparisonRow(labels.avgDaily, current.avgDailyExpense, previous.avgDailyExpense),
    )

    data class ComparisonLabels(val income: String, val expense: String, val net: String, val gstInput: String, val avgDaily: String)

    fun budgetProgress(monthRecords: List<TxRecord>, budgets: List<Pair<Long?, Long>>, categoryNames: Map<Long, String>, overallLabel: String): List<BudgetProgress> {
        val expenses = monthRecords.filter { it.type == TxType.EXPENSE }
        return budgets.map { (catId, limit) ->
            val spent = if (catId == null) expenses.sumOf { it.amount } else expenses.filter { it.categoryId == catId }.sumOf { it.amount }
            BudgetProgress(catId, catId?.let { categoryNames[it] } ?: overallLabel, limit, spent)
        }
    }

    fun percentChange(current: Long, previous: Long): Double? =
        if (previous == 0L) null else (current - previous) * 100.0 / kotlin.math.abs(previous)

    fun custom(records: List<TxRecord>, spec: CustomSpec): List<CustomRow> {
        val rs = filter(records, spec.scope, spec.includePending).filter { r ->
            (spec.type == null || r.type == spec.type) &&
                (spec.categoryIds.isEmpty() || r.categoryId in spec.categoryIds) &&
                (spec.paymentKinds.isEmpty() || r.paymentKind in spec.paymentKinds) &&
                (spec.partyKinds.isEmpty() || r.partyKind in spec.partyKinds) &&
                r.amount >= spec.minAmount
        }
        fun key(r: TxRecord): Pair<String, String> = when (spec.dimension) {
            Dimension.CATEGORY -> (r.categoryId ?: -1).toString() to (r.categoryName ?: UNCATEGORIZED)
            Dimension.SUBCATEGORY -> ((r.categoryName ?: "") + "/" + (r.subcategoryName ?: "")) to ((r.categoryName ?: UNCATEGORIZED) + (r.subcategoryName?.let { " › $it" } ?: ""))
            Dimension.PAYMENT_METHOD -> (r.paymentMethodId ?: -1).toString() to (r.paymentMethodName ?: UNCATEGORIZED)
            Dimension.PAYMENT_KIND -> (r.paymentKind?.name ?: "NONE") to (r.paymentKind?.name ?: UNCATEGORIZED)
            Dimension.PARTY -> (r.partyId ?: -1).toString() to (r.partyName ?: UNCATEGORIZED)
            Dimension.PARTY_KIND -> (r.partyKind?.name ?: "NONE") to (r.partyKind?.name ?: UNCATEGORIZED)
            Dimension.CREATOR -> r.createdBy.toString() to (r.creatorName ?: UNCATEGORIZED)
            Dimension.STATUS -> r.status.name to r.status.name
            Dimension.DAY -> DateRanges.toLocalDate(r.date).toString().let { it to DateRanges.bucketLabel(DateRanges.toLocalDate(r.date), Granularity.DAY) }
            Dimension.WEEK -> DateRanges.bucketStart(DateRanges.toLocalDate(r.date), Granularity.WEEK).let { it.toString() to DateRanges.bucketLabel(it, Granularity.WEEK) }
            Dimension.MONTH -> DateRanges.bucketStart(DateRanges.toLocalDate(r.date), Granularity.MONTH).let { it.toString() to DateRanges.bucketLabel(it, Granularity.MONTH) }
            Dimension.GST_RATE -> r.gstRateBp.toString().padStart(5, '0') to com.smartexpense.pro.core.Gst.label(r.gstRateBp)
        }
        val chronological = spec.dimension in setOf(Dimension.DAY, Dimension.WEEK, Dimension.MONTH, Dimension.GST_RATE)
        val rows = rs.groupBy { key(it) }.map { (k, g) ->
            val v = when (spec.metric) {
                Metric.TOTAL -> g.sumOf { it.amount }
                Metric.COUNT -> g.size.toLong()
                Metric.AVERAGE -> g.sumOf { it.amount } / g.size
                Metric.PAID -> g.sumOf { minOf(it.paidAmount, it.amount) }
                Metric.DUE -> g.sumOf { it.due }
                Metric.GST -> g.sumOf { it.gstAmount }
            }
            CustomRow(k.first, k.second, v, g.size)
        }
        return if (chronological) rows.sortedBy { it.key } else rows.sortedByDescending { it.value }
    }
}
