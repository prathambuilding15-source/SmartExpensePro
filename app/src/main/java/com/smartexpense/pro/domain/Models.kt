package com.smartexpense.pro.domain

/** Room-independent transaction view used by the report engine (pure, unit-testable). */
data class TxRecord(
    val id: Long,
    val type: TxType,
    val title: String,
    val amount: Long,
    val taxableAmount: Long,
    val gstAmount: Long,
    val gstRateBp: Int,
    val date: Long,
    val categoryId: Long?,
    val categoryName: String?,
    val subcategoryName: String?,
    val paymentMethodId: Long?,
    val paymentMethodName: String?,
    val paymentKind: PaymentKind?,
    val partyId: Long?,
    val partyName: String?,
    val partyKind: PartyKind?,
    val paidAmount: Long,
    val status: ApprovalStatus,
    val isPersonal: Boolean,
    val createdBy: Long,
    val creatorName: String?,
) {
    val due: Long get() = (amount - paidAmount).coerceAtLeast(0)
}

data class PaymentRecord(
    val amount: Long,
    val date: Long,
    val txType: TxType,
    val methodId: Long?,
    val methodName: String?,
    val methodKind: PaymentKind?,
    val isPersonal: Boolean = false,
)

data class SplitInput(val personName: String, val partyId: Long?, val shareAmount: Long, val isSelf: Boolean)

/** Validation error codes; the UI maps them to localized strings. */
enum class FieldError {
    REQUIRED, TOO_LONG, AMOUNT_INVALID, AMOUNT_TOO_LARGE, DATE_IN_FUTURE, PAID_EXCEEDS_TOTAL,
    PAID_NEGATIVE, AMOUNT_BELOW_PAID, SPLIT_SUM_MISMATCH, SPLIT_SHARE_INVALID, SPLIT_NAME_REQUIRED,
    GST_INVALID, SUBCATEGORY_MISMATCH,
}

enum class TxField { TITLE, AMOUNT, CATEGORY, SUBCATEGORY, DATE, PAID, SPLITS, GST, REFERENCE, NOTE }

data class TransactionDraft(
    val id: Long = 0,
    val type: TxType = TxType.EXPENSE,
    val title: String = "",
    /** The entered amount. If gstInclusive it already contains GST, else GST is added on top. */
    val amount: Long = 0,
    val gstRateBp: Int = 0,
    val gstInclusive: Boolean = true,
    val date: Long = System.currentTimeMillis(),
    val categoryId: Long? = null,
    val subcategoryId: Long? = null,
    val paymentMethodId: Long? = null,
    val partyId: Long? = null,
    val reference: String = "",
    val note: String = "",
    val isPersonal: Boolean = false,
    /** For new entries: amount paid immediately (full, partial, or 0). */
    val paidNow: Long = 0,
    val splits: List<SplitInput> = emptyList(),
)

object TransactionValidator {
    const val MAX_AMOUNT = 100_000_000_000L // ₹1,000,000,000.00
    const val MAX_TITLE = 80
    const val MAX_NOTE = 500

    /**
     * @param subcategoryParentId parent of the chosen subcategory (to verify it belongs to the category)
     * @param alreadyPaid total of payments already recorded (edits only)
     */
    fun validate(
        d: TransactionDraft,
        todayEnd: Long,
        subcategoryParentId: Long? = null,
        alreadyPaid: Long = 0,
    ): Map<TxField, FieldError> {
        val e = linkedMapOf<TxField, FieldError>()
        when {
            d.title.isBlank() -> e[TxField.TITLE] = FieldError.REQUIRED
            d.title.length > MAX_TITLE -> e[TxField.TITLE] = FieldError.TOO_LONG
        }
        when {
            d.amount <= 0 -> e[TxField.AMOUNT] = FieldError.AMOUNT_INVALID
            d.amount > MAX_AMOUNT -> e[TxField.AMOUNT] = FieldError.AMOUNT_TOO_LARGE
        }
        if (d.categoryId == null) e[TxField.CATEGORY] = FieldError.REQUIRED
        if (d.subcategoryId != null && subcategoryParentId != d.categoryId) e[TxField.SUBCATEGORY] = FieldError.SUBCATEGORY_MISMATCH
        if (d.date > todayEnd) e[TxField.DATE] = FieldError.DATE_IN_FUTURE
        if (d.gstRateBp !in 0..10_000) e[TxField.GST] = FieldError.GST_INVALID
        if (d.note.length > MAX_NOTE) e[TxField.NOTE] = FieldError.TOO_LONG
        if (d.reference.length > 40) e[TxField.REFERENCE] = FieldError.TOO_LONG

        if (TxField.AMOUNT !in e && TxField.GST !in e) {
            val total = com.smartexpense.pro.core.Gst.compute(d.amount, d.gstRateBp, d.gstInclusive).total
            if (d.id == 0L) {
                if (d.paidNow < 0) e[TxField.PAID] = FieldError.PAID_NEGATIVE
                else if (d.paidNow > total) e[TxField.PAID] = FieldError.PAID_EXCEEDS_TOTAL
            } else if (total < alreadyPaid) {
                e[TxField.AMOUNT] = FieldError.AMOUNT_BELOW_PAID
            }
            if (d.splits.isNotEmpty()) {
                when {
                    d.splits.any { it.personName.isBlank() } -> e[TxField.SPLITS] = FieldError.SPLIT_NAME_REQUIRED
                    d.splits.any { it.shareAmount <= 0 } -> e[TxField.SPLITS] = FieldError.SPLIT_SHARE_INVALID
                    d.splits.sumOf { it.shareAmount } != total -> e[TxField.SPLITS] = FieldError.SPLIT_SUM_MISMATCH
                }
            }
        }
        return e
    }

    /** Splits [total] into [n] equal shares; any leftover paise go to the first shares. */
    fun equalShares(total: Long, n: Int): List<Long> {
        require(n > 0)
        val base = total / n
        val rem = (total % n).toInt()
        return List(n) { i -> base + if (i < rem) 1 else 0 }
    }
}
