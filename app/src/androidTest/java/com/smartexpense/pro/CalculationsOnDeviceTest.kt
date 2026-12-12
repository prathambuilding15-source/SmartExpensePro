package com.smartexpense.pro

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.core.PeriodPreset
import com.smartexpense.pro.domain.ReportEngine
import com.smartexpense.pro.domain.Role
import com.smartexpense.pro.domain.Scope
import com.smartexpense.pro.domain.TransactionDraft
import com.smartexpense.pro.domain.TxType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** End-to-end: data written through services, read back from Room, totals agree between SQL and ReportEngine. */
@RunWith(AndroidJUnit4::class)
class CalculationsOnDeviceTest {
    private val env = TestEnv()
    @After fun tearDown() = env.close()

    @Test fun sqlAggregatesMatchReportEngine() = runBlocking {
        env.loginAs(Role.OWNER)
        val cats = env.db.categoryDao().all()
        val rent = cats.first { it.parentId == null && it.type == TxType.EXPENSE }.id
        val sales = cats.first { it.type == TxType.INCOME }.id
        val now = System.currentTimeMillis()
        env.tx.save(TransactionDraft(type = TxType.EXPENSE, title = "Rent", amount = 1_500_000, categoryId = rent, date = now, paidNow = 1_500_000))
        env.tx.save(TransactionDraft(type = TxType.EXPENSE, title = "Stock", amount = 118_000, gstRateBp = 1800, categoryId = rent, date = now, paidNow = 50_000))
        env.tx.save(TransactionDraft(type = TxType.INCOME, title = "Sale", amount = 100_000, gstRateBp = 500, gstInclusive = false, categoryId = sales, date = now, paidNow = 0))
        env.tx.save(TransactionDraft(type = TxType.EXPENSE, title = "Lunch", amount = 20_000, categoryId = rent, date = now, isPersonal = true, paidNow = 20_000))

        val range = DateRanges.forPreset(PeriodPreset.THIS_MONTH)
        val records = env.reports.records(range)
        val business = ReportEngine.filter(records, Scope.BUSINESS)
        val summary = ReportEngine.summarize(business, range)
        assertEquals(1_618_000L, summary.expense)
        assertEquals(105_000L, summary.income)             // 5% added on top
        assertEquals(68_000L, summary.payables)
        assertEquals(105_000L, summary.receivables)
        assertEquals(18_000L, summary.gstInput)
        assertEquals(5_000L, summary.gstOutput)
        assertEquals(summary.expense, env.reports.sqlTotal(TxType.EXPENSE, range))
        assertEquals(summary.income, env.reports.sqlTotal(TxType.INCOME, range))
        assertEquals(summary.expense, env.reports.sqlByCategory(TxType.EXPENSE, range).sumOf { it.total })
        // Personal entry exists only in the personal scope
        assertEquals(20_000L, ReportEngine.summarize(ReportEngine.filter(records, Scope.PERSONAL), range).expense)
    }

    @Test fun partialPaymentsUpdateDue() = runBlocking {
        env.loginAs(Role.OWNER)
        val cat = env.db.categoryDao().all().first { it.type == TxType.EXPENSE }.id
        val id = env.tx.save(TransactionDraft(title = "Supplier bill", amount = 100_000, categoryId = cat, date = System.currentTimeMillis(), paidNow = 30_000))
        env.tx.recordPayment(id, 50_000, System.currentTimeMillis(), null, "2nd")
        val row = env.tx.observeRow(id).first()!!
        assertEquals(80_000L, row.paidAmount)
        assertEquals(1, env.tx.observeOutstanding().first().size)
        env.tx.recordPayment(id, 20_000, System.currentTimeMillis(), null, "final")
        assertEquals(0, env.tx.observeOutstanding().first().size)
    }

    @Test fun recurringGeneratesMissedOccurrencesOffline() = runBlocking {
        env.loginAs(Role.OWNER)
        val cat = env.db.categoryDao().all().first { it.type == TxType.EXPENSE }.id
        val start = DateRanges.startOfDay(java.time.LocalDate.now(DateRanges.zone).minusDays(2))
        env.recurring.save(com.smartexpense.pro.data.db.RecurringRuleEntity(title = "Milk", type = TxType.EXPENSE, amount = 6_000, categoryId = cat,
            frequency = com.smartexpense.pro.domain.Frequency.DAILY, startDate = start, nextDueDate = start, createdBy = 0))
        assertEquals(3, env.recurring.processDue())   // 2 days ago, yesterday, today
        assertEquals(0, env.recurring.processDue())   // idempotent
    }
}
