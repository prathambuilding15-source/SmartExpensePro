package com.smartexpense.pro

import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.domain.ApprovalStatus
import com.smartexpense.pro.domain.PartyKind
import com.smartexpense.pro.domain.PaymentKind
import com.smartexpense.pro.domain.PaymentRecord
import com.smartexpense.pro.domain.TxRecord
import com.smartexpense.pro.domain.TxType
import java.time.LocalDate
import java.time.ZoneId

object TestData {
    init { DateRanges.zone = ZoneId.of("Asia/Kolkata") }

    fun at(y: Int, m: Int, d: Int): Long = DateRanges.startOfDay(LocalDate.of(y, m, d)) + 10 * 3_600_000L

    private var nextId = 1L

    fun tx(
        type: TxType = TxType.EXPENSE,
        amount: Long,
        date: Long,
        categoryId: Long? = 1,
        categoryName: String? = "Rent",
        gstRateBp: Int = 0,
        gstAmount: Long = 0,
        paid: Long = amount,
        status: ApprovalStatus = ApprovalStatus.APPROVED,
        personal: Boolean = false,
        kind: PaymentKind? = PaymentKind.CASH,
        methodId: Long? = 1,
        partyId: Long? = null,
        partyName: String? = null,
        partyKind: PartyKind? = null,
        createdBy: Long = 1,
        subcategoryName: String? = null,
    ) = TxRecord(
        id = nextId++, type = type, title = "t", amount = amount, taxableAmount = amount - gstAmount, gstAmount = gstAmount,
        gstRateBp = gstRateBp, date = date, categoryId = categoryId, categoryName = categoryName, subcategoryName = subcategoryName,
        paymentMethodId = methodId, paymentMethodName = kind?.name, paymentKind = kind, partyId = partyId, partyName = partyName,
        partyKind = partyKind, paidAmount = paid, status = status, isPersonal = personal, createdBy = createdBy, creatorName = "U$createdBy",
    )

    fun pay(type: TxType, amount: Long, date: Long, kind: PaymentKind = PaymentKind.CASH, methodId: Long = 1, personal: Boolean = false) =
        PaymentRecord(amount, date, type, methodId, kind.name, kind, personal)
}
