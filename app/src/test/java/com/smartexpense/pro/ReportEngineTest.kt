package com.smartexpense.pro

import com.smartexpense.pro.TestData.at
import com.smartexpense.pro.TestData.pay
import com.smartexpense.pro.TestData.tx
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.core.Granularity
import com.smartexpense.pro.domain.ApprovalStatus
import com.smartexpense.pro.domain.CustomSpec
import com.smartexpense.pro.domain.Dimension
import com.smartexpense.pro.domain.Metric
import com.smartexpense.pro.domain.PartyKind
import com.smartexpense.pro.domain.PaymentKind
import com.smartexpense.pro.domain.ReportEngine
import com.smartexpense.pro.domain.Scope
import com.smartexpense.pro.domain.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ReportEngineTest {
    init { TestData }
    private val dec = DateRanges.of(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10))

    private val sample = listOf(
        tx(TxType.INCOME, 500_000, at(2026, 12, 1), categoryId = 10, categoryName = "Sales", gstRateBp = 1800, gstAmount = 76_271, kind = PaymentKind.UPI, methodId = 3, partyId = 7, partyName = "Ravi", partyKind = PartyKind.CUSTOMER),
        tx(TxType.EXPENSE, 200_000, at(2026, 12, 2), categoryId = 1, categoryName = "Rent"),
        tx(TxType.EXPENSE, 118_000, at(2026, 12, 2), categoryId = 2, categoryName = "Purchases", gstRateBp = 1800, gstAmount = 18_000, paid = 50_000, kind = PaymentKind.BANK, methodId = 2, partyId = 5, partyName = "Shah Traders", partyKind = PartyKind.SUPPLIER),
        tx(TxType.EXPENSE, 30_000, at(2026, 12, 5), categoryId = 2, categoryName = "Purchases", subcategoryName = "Stock"),
        tx(TxType.EXPENSE, 99_000, at(2026, 12, 6), status = ApprovalStatus.PENDING_MANAGER),     // excluded by default
        tx(TxType.EXPENSE, 45_000, at(2026, 12, 7), status = ApprovalStatus.REJECTED),            // always excluded
        tx(TxType.EXPENSE, 12_000, at(2026, 12, 8), personal = true, categoryName = "Food"),      // personal
        tx(TxType.INCOME, 20_000, at(2026, 12, 9), categoryId = 10, categoryName = "Sales", paid = 0, kind = PaymentKind.CASH),
    )

    @Test fun filterExcludesPendingRejectedAndPersonalForBusiness() {
        val b = ReportEngine.filter(sample, Scope.BUSINESS)
        assertEquals(5, b.size)
        assertEquals(6, ReportEngine.filter(sample, Scope.BUSINESS, includePending = true).size)
        assertEquals(1, ReportEngine.filter(sample, Scope.PERSONAL).size)
        assertEquals(6, ReportEngine.filter(sample, Scope.ALL).size)
    }

    @Test fun summaryTotals() {
        val s = ReportEngine.summarize(ReportEngine.filter(sample, Scope.BUSINESS), dec)
        assertEquals(520_000L, s.income)
        assertEquals(348_000L, s.expense)           // 2000 + 1180 + 300
        assertEquals(172_000L, s.net)
        assertEquals(68_000L, s.payables)           // 1180 - 500 paid
        assertEquals(20_000L, s.receivables)        // unpaid income
        assertEquals(76_271L, s.gstOutput)
        assertEquals(18_000L, s.gstInput)
        assertEquals(34_800L, s.avgDailyExpense)    // 3480 / 10 days
        assertEquals(200_000L, s.largestExpense!!.amount)
        assertEquals(5, s.count)
    }

    @Test fun dailyBucketsAreContinuousAndSumToTotal() {
        val rs = ReportEngine.filter(sample, Scope.BUSINESS)
        val b = ReportEngine.byPeriod(rs, dec, Granularity.DAY) { it.toString() }
        assertEquals(10, b.size)
        assertEquals(LocalDate.of(2026, 12, 1), b.first().start)
        assertEquals(318_000L, b[1].expense)        // 2 Dec: 2000 + 1180
        assertEquals(0L, b[2].expense + b[2].income) // empty day still present
        assertEquals(348_000L, b.sumOf { it.expense })
        assertEquals(520_000L, b.sumOf { it.income })
    }

    @Test fun weeklyAndMonthlyBuckets() {
        val rs = ReportEngine.filter(sample, Scope.BUSINESS)
        val w = ReportEngine.byPeriod(rs, dec, Granularity.WEEK) { it.toString() }
        assertEquals(LocalDate.of(2026, 11, 30), w.first().start)   // Monday of week containing 1 Dec
        assertEquals(348_000L, w.sumOf { it.expense })
        val m = ReportEngine.byPeriod(rs, dec, Granularity.MONTH) { it.toString() }
        assertEquals(1, m.size); assertEquals(172_000L, m[0].net)
    }

    @Test fun categoryGroupingSharesAndDue() {
        val g = ReportEngine.byCategory(ReportEngine.filter(sample, Scope.BUSINESS), TxType.EXPENSE)
        assertEquals(listOf("Rent", "Purchases"), g.map { it.label })
        assertEquals(200_000L, g[0].amount)
        assertEquals(148_000L, g[1].amount)
        assertEquals(2, g[1].count)
        assertEquals(68_000L, g[1].due)
        assertEquals(1.0, g.sumOf { it.share }, 1e-9)
    }

    @Test fun partyAndPaymentKindReports() {
        val rs = ReportEngine.filter(sample, Scope.BUSINESS)
        val sup = ReportEngine.byParty(rs, PartyKind.SUPPLIER)
        assertEquals(1, sup.size); assertEquals(118_000L, sup[0].amount); assertEquals(50_000L, sup[0].paid)
        val cust = ReportEngine.byParty(rs, PartyKind.CUSTOMER)
        assertEquals(500_000L, cust.single().amount)
        val kinds = ReportEngine.byPaymentKind(rs, TxType.EXPENSE).associate { it.key to it.amount }
        assertEquals(230_000L, kinds["CASH"]); assertEquals(118_000L, kinds["BANK"])
    }

    @Test fun cashFlowRunsBalanceFromOpening() {
        val pays = listOf(
            pay(TxType.INCOME, 100_000, at(2026, 11, 20)),           // before range -> opening
            pay(TxType.EXPENSE, 30_000, at(2026, 11, 25)),
            pay(TxType.INCOME, 50_000, at(2026, 12, 1)),
            pay(TxType.EXPENSE, 20_000, at(2026, 12, 3)),
            pay(TxType.EXPENSE, 10_000, at(2026, 12, 3), kind = PaymentKind.BANK, methodId = 2),
        )
        val opening = 5_000 + ReportEngine.netBefore(pays, dec.start, setOf(PaymentKind.CASH))
        assertEquals(75_000L, opening)
        val rows = ReportEngine.cashFlow(pays, dec, Granularity.DAY, opening, setOf(PaymentKind.CASH))
        assertEquals(10, rows.size)
        assertEquals(125_000L, rows[0].closing)
        assertEquals(105_000L, rows[2].closing)
        assertEquals(105_000L, rows.last().closing)
        assertEquals(30_000L, rows.sumOf { it.net })
        // all kinds
        val all = ReportEngine.cashFlow(pays, dec, Granularity.MONTH, 0, null)
        assertEquals(20_000L, all.single().net)
    }

    @Test fun methodBalances() {
        val pays = listOf(pay(TxType.INCOME, 70_000, at(2026, 12, 1), PaymentKind.UPI, 3), pay(TxType.EXPENSE, 20_000, at(2026, 12, 2), PaymentKind.UPI, 3))
        val b = ReportEngine.methodBalances(listOf(Triple(3L, "GPay", PaymentKind.UPI to 10_000L), Triple(1L, "Cash", PaymentKind.CASH to 0L)), pays)
        assertEquals(60_000L, b.first { it.id == 3L }.balance)
        assertEquals(60_000L, ReportEngine.kindBalance(b, PaymentKind.UPI))
        assertEquals(0L, ReportEngine.kindBalance(b, PaymentKind.CASH))
    }

    @Test fun gstSummaryNetAndSplit() {
        val rs = listOf(
            tx(TxType.INCOME, 118_000, at(2026, 12, 1), gstRateBp = 1800, gstAmount = 18_000),
            tx(TxType.EXPENSE, 105_000, at(2026, 12, 2), gstRateBp = 500, gstAmount = 5_000),
            tx(TxType.EXPENSE, 59_000, at(2026, 12, 3), gstRateBp = 1800, gstAmount = 9_000),
            tx(TxType.EXPENSE, 10_000, at(2026, 12, 3)),
        )
        val g = ReportEngine.gstSummary(rs)
        assertEquals(listOf(500, 1800), g.rows.map { it.rateBp })
        assertEquals(18_000L, g.outputGst); assertEquals(14_000L, g.inputGst)
        assertEquals(4_000L, g.netPayable)
        assertEquals(2_000L, g.cgst); assertEquals(2_000L, g.sgst)
        assertEquals(100_000L, g.rows[1].outputTaxable); assertEquals(50_000L, g.rows[1].inputTaxable)
        val odd = ReportEngine.gstSummary(listOf(tx(TxType.INCOME, 1_001, at(2026, 12, 1), gstRateBp = 1800, gstAmount = 1)))
        assertEquals(odd.netPayable, odd.cgst + odd.sgst)
    }

    @Test fun profitAndLoss() {
        val pl = ReportEngine.profitAndLoss(ReportEngine.filter(sample, Scope.BUSINESS))
        assertEquals(520_000L, pl.totalRevenue); assertEquals(348_000L, pl.totalExpense); assertEquals(172_000L, pl.netProfit)
        assertEquals(33.0769, pl.marginPct!!, 1e-3)
        assertNull(ReportEngine.profitAndLoss(emptyList()).marginPct)
    }

    @Test fun comparisonAndPercentChange() {
        assertEquals(50.0, ReportEngine.percentChange(150, 100)!!, 1e-9)
        assertEquals(-25.0, ReportEngine.percentChange(75, 100)!!, 1e-9)
        assertNull(ReportEngine.percentChange(10, 0))
        assertEquals(200.0, ReportEngine.percentChange(100, -100)!!, 1e-9) // loss to profit
        val cur = ReportEngine.summarize(ReportEngine.filter(sample, Scope.BUSINESS), dec)
        val prev = ReportEngine.summarize(listOf(tx(TxType.EXPENSE, 174_000, at(2026, 11, 25))), DateRanges.previous(dec))
        val rows = ReportEngine.compare(cur, prev, ReportEngine.ComparisonLabels("i", "e", "n", "g", "a"))
        val e = rows.first { it.metric == "e" }
        assertEquals(174_000L, e.change); assertEquals(100.0, e.pct!!, 1e-9)
    }

    @Test fun budgetProgress() {
        val rs = ReportEngine.filter(sample, Scope.BUSINESS)
        val b = ReportEngine.budgetProgress(rs, listOf(null to 300_000L, 2L to 100_000L), mapOf(2L to "Purchases"), "Overall")
        assertEquals(348_000L, b[0].spent); assertEquals(-48_000L, b[0].remaining)
        assertEquals(148_000L, b[1].spent); assertEquals(1.48, b[1].ratio, 1e-9); assertEquals("Purchases", b[1].label)
    }

    @Test fun customBuilderMetricsAndFilters() {
        val byCatTotal = ReportEngine.custom(sample, CustomSpec(type = TxType.EXPENSE, dimension = Dimension.CATEGORY, metric = Metric.TOTAL))
        assertEquals(348_000L, byCatTotal.sumOf { it.value })
        val count = ReportEngine.custom(sample, CustomSpec(type = null, dimension = Dimension.PAYMENT_KIND, metric = Metric.COUNT))
        assertEquals(5L, count.sumOf { it.value })
        val due = ReportEngine.custom(sample, CustomSpec(type = TxType.EXPENSE, dimension = Dimension.PARTY, metric = Metric.DUE))
        assertEquals(68_000L, due.sumOf { it.value })
        val avg = ReportEngine.custom(sample, CustomSpec(type = TxType.EXPENSE, dimension = Dimension.CATEGORY, metric = Metric.AVERAGE)).first { it.label == "Purchases" }
        assertEquals(74_000L, avg.value)
        val withPending = ReportEngine.custom(sample, CustomSpec(type = TxType.EXPENSE, metric = Metric.TOTAL, includePending = true))
        assertEquals(447_000L, withPending.sumOf { it.value })
        val bankOnly = ReportEngine.custom(sample, CustomSpec(type = TxType.EXPENSE, paymentKinds = setOf(PaymentKind.BANK)))
        assertEquals(118_000L, bankOnly.single().value)
        val minAmt = ReportEngine.custom(sample, CustomSpec(type = TxType.EXPENSE, minAmount = 100_000))
        assertEquals(318_000L, minAmt.sumOf { it.value })
        val gst = ReportEngine.custom(sample, CustomSpec(type = null, dimension = Dimension.GST_RATE, metric = Metric.GST))
        assertEquals(listOf("00000", "01800"), gst.map { it.key })
        val days = ReportEngine.custom(sample, CustomSpec(type = TxType.EXPENSE, dimension = Dimension.DAY))
        assertEquals(days.map { it.key }.sorted(), days.map { it.key })   // chronological
    }
}
