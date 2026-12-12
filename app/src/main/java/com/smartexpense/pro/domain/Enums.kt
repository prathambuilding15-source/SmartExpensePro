package com.smartexpense.pro.domain

import kotlinx.serialization.Serializable

@Serializable
enum class TxType { EXPENSE, INCOME }

@Serializable
enum class PaymentKind { CASH, BANK, UPI, CARD, WALLET, CHEQUE }

@Serializable
enum class PartyKind { SUPPLIER, CUSTOMER, EMPLOYEE }

@Serializable
enum class ApprovalStatus { PENDING_MANAGER, PENDING_OWNER, APPROVED, REJECTED }

@Serializable
enum class Frequency { DAILY, WEEKLY, MONTHLY, YEARLY }

@Serializable
enum class Role { OWNER, ADMIN, MANAGER, ACCOUNTANT, EMPLOYEE }

enum class PaymentState { UNPAID, PARTIAL, PAID }

fun paymentState(amount: Long, paid: Long): PaymentState = when {
    paid <= 0L -> PaymentState.UNPAID
    paid < amount -> PaymentState.PARTIAL
    else -> PaymentState.PAID
}
