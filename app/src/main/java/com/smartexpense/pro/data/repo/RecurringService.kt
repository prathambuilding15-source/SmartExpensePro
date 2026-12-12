package com.smartexpense.pro.data.repo

import com.smartexpense.pro.R
import androidx.room.withTransaction
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.core.Gst
import com.smartexpense.pro.data.db.AppDatabase
import com.smartexpense.pro.data.db.PaymentEntity
import com.smartexpense.pro.data.db.RecurringRuleEntity
import com.smartexpense.pro.data.db.TransactionEntity
import com.smartexpense.pro.domain.ApprovalPolicy
import com.smartexpense.pro.domain.Permission
import com.smartexpense.pro.domain.RecurrenceMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@Singleton
class RecurringService @Inject constructor(
    private val db: AppDatabase,
    private val session: SessionManager,
    private val audit: AuditLogger,
    private val clock: Clock,
) {
    private val dao = db.recurringDao()

    fun observe(): Flow<List<RecurringRuleEntity>> = session.user.flatMapLatest { u ->
        if (u == null) flowOf(emptyList()) else dao.observeVisible(u.id)
    }

    suspend fun byId(id: Long) = withContext(Dispatchers.IO) { dao.byId(id) }

    suspend fun save(rule: RecurringRuleEntity): Long = withContext(Dispatchers.IO) {
        val u = session.require(Permission.MANAGE_RECURRING)
        if (rule.title.isBlank()) throw ValidationException("title", "Title is required", R.string.v_title_is_required)
        if (rule.amount <= 0) throw ValidationException("amount", "Amount must be greater than zero", R.string.v_amount_must_be_greater_than_zero)
        if (rule.interval !in 1..366) throw ValidationException("interval", "Invalid interval", R.string.v_invalid_interval)
        if (rule.endDate != null && rule.endDate < rule.startDate) throw ValidationException("end", "End date is before start date", R.string.v_end_date_is_before_start_date)
        val toSave = if (rule.id == 0L) rule.copy(createdBy = u.id, nextDueDate = rule.startDate) else rule
        val id = dao.upsert(toSave)
        val saved = if (rule.id == 0L) id else rule.id
        audit.log(if (rule.id == 0L) "CREATE" else "UPDATE", "recurring", saved, "${rule.title} ${rule.frequency}x${rule.interval}")
        saved
    }

    suspend fun delete(rule: RecurringRuleEntity) = withContext(Dispatchers.IO) {
        session.require(Permission.MANAGE_RECURRING)
        dao.delete(rule)
        audit.log("DELETE", "recurring", rule.id, rule.title)
    }

    /**
     * Generates every occurrence that is due up to today, for all active rules (runs at sign-in,
     * fully offline). Each generated entry follows the approval policy of the rule creator.
     * @return number of transactions generated
     */
    suspend fun processDue(): Int = withContext(Dispatchers.IO) {
        val today = LocalDate.now(DateRanges.zone)
        val until = DateRanges.endOfDay(today)
        var generated = 0
        for (rule in dao.due(until)) {
            val creator = db.userDao().byId(rule.createdBy) ?: continue
            val start = DateRanges.toLocalDate(rule.startDate)
            val first = DateRanges.toLocalDate(rule.nextDueDate)
            val end = rule.endDate?.let { DateRanges.toLocalDate(it) }
            val dates = RecurrenceMath.dueBetween(start, rule.frequency, rule.interval, first, today, end)
            val last = dates.lastOrNull() ?: first
            val next = RecurrenceMath.nextAfter(start, rule.frequency, rule.interval, if (dates.isEmpty()) first.minusDays(1) else last)
            val stillActive = end == null || !next.isAfter(end)
            db.withTransaction {
                for (d in dates) {
                    val gst = Gst.compute(rule.amount, rule.gstRateBp, true)
                    val status = ApprovalPolicy.initialStatus(creator.role, rule.isPersonal)
                    val millis = DateRanges.startOfDay(d) + 9 * 3_600_000L
                    val txId = db.transactionDao().insert(
                        TransactionEntity(
                            type = rule.type, title = rule.title, amount = gst.total, taxableAmount = gst.taxable,
                            gstAmount = gst.gst, gstRateBp = rule.gstRateBp, gstInclusive = true, date = millis,
                            categoryId = rule.categoryId, subcategoryId = rule.subcategoryId,
                            paymentMethodId = rule.paymentMethodId, partyId = rule.partyId, note = rule.note,
                            isPersonal = rule.isPersonal, createdBy = creator.id, status = status,
                            recurringRuleId = rule.id, createdAt = clock.now(), updatedAt = clock.now(),
                        )
                    )
                    if (rule.autoMarkPaid) {
                        db.paymentDao().insert(PaymentEntity(transactionId = txId, amount = gst.total, date = millis, paymentMethodId = rule.paymentMethodId, createdBy = creator.id))
                    }
                    generated++
                }
                dao.upsert(rule.copy(nextDueDate = DateRanges.startOfDay(next), active = stillActive))
            }
            if (dates.isNotEmpty()) audit.log("RECURRING_GENERATED", "recurring", rule.id, "${dates.size} entries for '${rule.title}'", actor = creator)
        }
        generated
    }
}
