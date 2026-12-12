package com.smartexpense.pro

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Drives the real app like a user: first-run setup (or PIN login), add an expense, then open
 * every tab, every report type and every screen in More. Any crash or exception fails the test.
 */
@RunWith(AndroidJUnit4::class)
class AppSmokeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun s(id: Int) = rule.activity.getString(id)
    private fun exists(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(text: String, ms: Long = 20_000) = rule.waitUntil(ms) { exists(text) }
    private fun tap(text: String) { rule.onAllNodesWithText(text).onFirst().performClick(); rule.waitForIdle() }
    private fun field(label: String, value: String) {
        rule.onAllNodes(hasText(label) and hasSetTextAction()).onFirst().performScrollTo().performTextInput(value)
    }
    private fun settle() { rule.waitForIdle(); Thread.sleep(400); rule.waitForIdle() }

    @Test
    fun setupAddExpenseAndVisitEveryScreen() {
        rule.waitUntil(30_000) { exists(s(R.string.create_account)) || exists(s(R.string.choose_profile)) }
        if (exists(s(R.string.create_account))) {
            field(s(R.string.business_name), "Smoke Test Traders")
            field(s(R.string.owner_name), "Asha Patel")
            field(s(R.string.username), "asha")
            field(s(R.string.pin_hint), "2580")
            field(s(R.string.confirm_pin), "2580")
            rule.onAllNodesWithText(s(R.string.create_account)).onFirst().performScrollTo().performClick()
        } else {
            listOf("2", "5", "8", "0").forEach { tap(it) }
            tap(s(R.string.ok))
        }
        waitFor(s(R.string.tab_transactions), 40_000)
        settle()

        // Add an expense through the form
        tap(s(R.string.add_expense))
        waitFor(s(R.string.title_field))
        field(s(R.string.title_field), "Smoke rent")
        field(s(R.string.amount), "1180")
        tap("18%")
        rule.onAllNodesWithText(s(R.string.category)).onFirst().performScrollTo().performClick()
        settle()
        tap(s(R.string.seed_rent))
        rule.onAllNodesWithText(s(R.string.save)).onFirst().performScrollTo().performClick()
        settle()
        waitFor("Smoke rent")

        // Add an income with partial payment
        tap(s(R.string.add_income))
        waitFor(s(R.string.title_field))
        field(s(R.string.title_field), "Smoke sale")
        field(s(R.string.amount), "5000")
        rule.onAllNodesWithText(s(R.string.category)).onFirst().performScrollTo().performClick()
        settle()
        tap(s(R.string.seed_sales))
        rule.onAllNodesWithText(s(R.string.pay_partial)).onFirst().performScrollTo().performClick()
        field(s(R.string.amount_paid_now), "2000")
        rule.onAllNodesWithText(s(R.string.save)).onFirst().performScrollTo().performClick()
        settle()
        waitFor("Smoke sale")

        // Open the transaction detail
        tap("Smoke rent")
        waitFor(s(R.string.payments))
        Espresso.pressBack(); settle()

        // Tabs
        tap(s(R.string.tab_transactions)); waitFor("Smoke rent"); settle()
        tap(s(R.string.tab_reports)); settle()
        listOf(
            R.string.r_daily, R.string.r_weekly, R.string.r_monthly, R.string.r_yearly, R.string.r_custom_range,
            R.string.r_category, R.string.r_subcategory, R.string.r_payment_mode, R.string.r_cash_flow, R.string.r_bank,
            R.string.r_upi, R.string.r_supplier, R.string.r_customer, R.string.r_employee, R.string.r_gst,
            R.string.r_profit_loss, R.string.r_comparison, R.string.r_builder,
        ).forEach { tap(s(it)); settle() }

        tap(s(R.string.tab_more)); settle()
        listOf(
            R.string.pending_approvals, R.string.outstanding, R.string.categories, R.string.payment_methods,
            R.string.parties, R.string.budgets, R.string.recurring, R.string.users_roles, R.string.audit_log,
            R.string.trash, R.string.settings,
        ).forEach { label ->
            tap(s(label)); settle()
            Espresso.pressBack(); settle()
            waitFor(s(R.string.logout))
        }

        // Dashboard customisation screen
        tap(s(R.string.tab_dashboard)); settle()
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(s(R.string.customize_dashboard))).onFirst().performClick()
        settle()
        Espresso.pressBack(); settle()
    }
}
