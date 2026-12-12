package com.smartexpense.pro.data.db

import androidx.room.Embedded

/** Transaction joined with its lookups and paid total. */
data class TxRow(
    @Embedded val tx: TransactionEntity,
    val categoryName: String?,
    val categoryColor: Long?,
    val categoryIcon: String?,
    val subcategoryName: String?,
    val paymentMethodName: String?,
    val paymentKind: String?,
    val partyName: String?,
    val partyKind: String?,
    val creatorName: String?,
    val paidAmount: Long,
    val attachmentCount: Int,
)

data class PaymentRow(
    @Embedded val payment: PaymentEntity,
    val txType: String,
    val isPersonal: Boolean,
    val methodName: String?,
    val methodKind: String?,
)

data class CategorySum(
    val categoryId: Long?,
    val name: String?,
    val total: Long,
)
