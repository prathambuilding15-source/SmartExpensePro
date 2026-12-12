package com.smartexpense.pro.ui.navigation

object Routes {
    const val SPLASH = "splash"
    const val SETUP = "setup"
    const val LOGIN = "login"
    const val DASHBOARD = "dashboard"
    const val TRANSACTIONS = "transactions"
    const val REPORTS = "reports"
    const val MORE = "more"
    const val TX_EDIT = "tx/edit?id={id}&type={type}"
    const val TX_DETAIL = "tx/{id}"
    const val CATEGORIES = "categories"
    const val METHODS = "methods"
    const val PARTIES = "parties"
    const val BUDGETS = "budgets"
    const val RECURRING = "recurring"
    const val RECURRING_EDIT = "recurring/edit?id={id}"
    const val APPROVALS = "approvals"
    const val USERS = "users"
    const val AUDIT = "audit"
    const val SETTINGS = "settings"
    const val TRASH = "trash"
    const val CUSTOMIZE = "customize"
    const val OUTSTANDING = "outstanding"

    fun txEdit(id: Long = 0, type: String = "EXPENSE") = "tx/edit?id=$id&type=$type"
    fun txDetail(id: Long) = "tx/$id"
    fun recurringEdit(id: Long = 0) = "recurring/edit?id=$id"

    val TABS = listOf(DASHBOARD, TRANSACTIONS, REPORTS, MORE)
    val PUBLIC = setOf(SPLASH, SETUP, LOGIN)
}
