package com.smartexpense.pro

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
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
    // ignoreCase: the design shows some labels in capitals ("ADD EXPENSE")
    private fun exists(text: String) = rule.onAllNodesWithText(text, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(text: String, ms: Long = 20_000) = rule.waitUntil(ms) { exists(text) }
    private fun tap(text: String) {
        // Prefer the clickable node (button/tab) over a heading with the same words
        val clickable = rule.onAllNodes(hasText(text, ignoreCase = true) and hasClickAction())
        (if (clickable.fetchSemanticsNodes().isNotEmpty()) clickable.onFirst() else rule.onAllNodesWithText(text, ignoreCase = true).onFirst())
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.waitForIdle()
    }
    private fun tapScrolled(text: String) {
        rule.onAllNodesWithText(text, ignoreCase = true).onFirst().performScrollTo()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.waitForIdle()
    }
    private fun field(label: String, value: String) {
        rule.onAllNodes(hasText(label) and hasSetTextAction()).onFirst().performScrollTo().performTextInput(value)
    }
    private fun settle() { rule.waitForIdle(); Thread.sleep(400); rule.waitForIdle() }
    /** Scrolls the screen's list until [text] is composed (lazy lists only create visible rows). */
    private fun scrollTo(text: String) {
        val lists = rule.onAllNodes(androidx.compose.ui.test.hasScrollAction()).fetchSemanticsNodes()
        if (lists.isNotEmpty() && !exists(text)) {
            rule.onAllNodes(androidx.compose.ui.test.hasScrollAction()).onFirst()
                .performScrollToNode(androidx.compose.ui.test.hasText(text, ignoreCase = true))
            rule.waitForIdle()
        }
    }
    /** Names the failing step in the error so CI output says exactly what broke. */
    /** Saves what the app shows right now (works with FLAG_SECURE: draws the Compose tree itself). */
    private fun shot(name: String) {
        settle()
        val bmp = rule.onAllNodes(androidx.compose.ui.test.isRoot()).onFirst().captureToImage().asAndroidBitmap()
        val bytes = java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 55, it) }.toByteArray()
        val ctx = rule.activity.applicationContext
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, "shot_$name.jpg")
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
        }
        runCatching { ctx.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)?.let { u -> ctx.contentResolver.openOutputStream(u)?.use { it.write(bytes) } } }
    }

    /** Taps a navigation tab (bottom bar or side rail), not a screen title with the same text. */
    private fun tab(id: Int) {
        rule.onAllNodes(hasText(s(id), ignoreCase = true) and hasClickAction()).onFirst()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle()
    }

    private fun scrollToTop() {
        runCatching { rule.onAllNodes(androidx.compose.ui.test.hasScrollAction()).onFirst().performScrollToIndex(0) }
        settle()
    }

    private fun shell(cmd: String) {
        val pfd = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(cmd)
        android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
    }

    /** Changes the emulator screen like rotating, unfolding a foldable or using a tablet. */
    private fun screen(w: Int, h: Int, dpi: Int, landscape: Boolean = false) {
        shell("settings put system accelerometer_rotation 0")
        shell("settings put system user_rotation ${if (landscape) 1 else 0}")
        shell("wm size ${w}x$h"); shell("wm density $dpi")
        Thread.sleep(3000) // activity is recreated for the new size
        settle()
    }

    private fun step(name: String, block: () -> Unit) {
        try { block() } catch (t: Throwable) {
            if (t is AssertionError && t.message?.startsWith("SMOKE STEP FAILED") == true) throw t
            val screen = runCatching { rule.onAllNodes(androidx.compose.ui.test.isRoot()).onFirst().printToString(maxDepth = 30) }.getOrElse { "(screen unavailable: ${it.message})" }
            throw AssertionError("SMOKE STEP FAILED: $name -> ${t.javaClass.simpleName}: ${t.message}\n--- SCREEN ---\n$screen", t)
        }
    }

    @Test
    fun setupAddExpenseAndVisitEveryScreen() {
        step("first screen") { rule.waitUntil(30_000) { exists(s(R.string.create_account)) || exists(s(R.string.choose_profile)) } }
        // Emulator images count as rooted: acknowledge the security warning like a user would.
        step("root warning") {
            if (exists(s(R.string.i_understand))) {
                rule.onAllNodesWithText(s(R.string.i_understand)).onFirst().performClick()
                rule.waitForIdle()
            }
        }
        step("phone screen") { screen(1080, 2340, 440) } // emulator boots tablet-size; run the flow on a phone
        step("setup or login") {
            if (exists(s(R.string.create_account))) {
                field(s(R.string.business_name), "Smoke Test Traders")
                field(s(R.string.owner_name), "Asha Patel")
                field(s(R.string.username), "asha")
                field(s(R.string.pin_hint), "2580")
                field(s(R.string.confirm_pin), "2580")
                tapScrolled(s(R.string.create_account))
            } else {
                listOf("2", "5", "8", "0").forEach { tap(it) }
                rule.onAllNodesWithContentDescription(s(R.string.ok)).onFirst()
                    .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
                rule.waitForIdle()
            }
            waitFor(s(R.string.tab_transactions), 40_000)
            settle()
        }
        step("add expense") {
            tap(s(R.string.add_expense))
            waitFor(s(R.string.title_field))
            field(s(R.string.title_field), "Smoke rent")
            field(s(R.string.amount), "1180")
            tapScrolled("18%")
            rule.onAllNodesWithText(s(R.string.category)).onFirst().performScrollTo().performClick()
            settle()
            tap(s(R.string.seed_rent))
            tapScrolled(s(R.string.save))
            waitFor(s(R.string.tab_transactions))   // back on a tab screen = saved
            settle()
        }
        step("add income with partial payment") {
            tap(s(R.string.add_income))
            waitFor(s(R.string.title_field))
            field(s(R.string.title_field), "Smoke sale")
            field(s(R.string.amount), "5000")
            rule.onAllNodesWithText(s(R.string.category)).onFirst().performScrollTo().performClick()
            settle()
            tap(s(R.string.seed_sales))
            tapScrolled(s(R.string.pay_partial))
            field(s(R.string.amount_paid_now), "2000")
            tapScrolled(s(R.string.save))
            waitFor(s(R.string.tab_transactions))
            settle()
        }
        step("history shows both entries") {
            tap(s(R.string.tab_transactions))
            scrollTo("Smoke rent"); waitFor("Smoke rent")
            scrollTo("Smoke sale"); waitFor("Smoke sale")
        }
        step("transaction detail") {
            scrollTo("Smoke rent"); tap("Smoke rent")
            waitFor(s(R.string.payments))
            Espresso.pressBack(); settle()
        }
        step("reports") {
            tap(s(R.string.tab_reports)); settle()
            listOf(
                R.string.r_daily, R.string.r_weekly, R.string.r_monthly, R.string.r_yearly, R.string.r_custom_range,
                R.string.r_category, R.string.r_subcategory, R.string.r_payment_mode, R.string.r_cash_flow, R.string.r_bank,
                R.string.r_upi, R.string.r_supplier, R.string.r_customer, R.string.r_employee, R.string.r_gst,
                R.string.r_profit_loss, R.string.r_comparison, R.string.r_builder,
            ).forEach { id ->
                step("report ${s(id)}") {
                    // Open the report picker sheet, scroll to the report and choose it
                    tap(s(R.string.change))
                    waitFor(s(R.string.choose_report))
                    rule.onAllNodes(androidx.compose.ui.test.hasScrollAction()).onLast()
                        .performScrollToNode(androidx.compose.ui.test.hasText(s(id)))
                    rule.onAllNodes(androidx.compose.ui.test.hasText(s(id)) and androidx.compose.ui.test.hasClickAction()).onLast()
                        .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
                    settle()
                    rule.waitUntil(20_000) { !exists(s(R.string.choose_report)) }
                    rule.waitUntil(20_000) { exists(s(R.string.net_balance)) || exists(s(R.string.group_by)) || exists(s(R.string.no_data_period)) }
                }
            }
        }
        step("more menu screens") {
            tap(s(R.string.tab_more)); settle()
            listOf(
                R.string.pending_approvals, R.string.outstanding, R.string.categories, R.string.payment_methods,
                R.string.parties, R.string.budgets, R.string.recurring, R.string.users_roles, R.string.audit_log,
                R.string.trash, R.string.settings,
            ).forEach { label ->
                step("open ${s(label)}") {
                    scrollTo(s(label)); tap(s(label)); settle()
                    Espresso.pressBack(); settle()
                    waitFor(s(R.string.tab_more))
                }
            }
        }
        step("customize dashboard") {
            tap(s(R.string.tab_dashboard)); settle()
            rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(s(R.string.customize_dashboard))).onFirst().performClick()
            settle()
            Espresso.pressBack(); settle()
        }
        // Phone, phone landscape, unfolded foldable, tablet portrait and landscape: the app must keep
        // working (still signed in, no crash) and every main screen is captured for review.
        // name -> (width px, height px, dpi, landscape). dp = px * 160 / dpi
        data class Size(val w: Int, val h: Int, val dpi: Int, val land: Boolean)
        val sizes = listOf(
            "phone" to Size(1080, 2340, 440, false),       // 393 x 851 dp
            "phone_land" to Size(1080, 2340, 440, true),   // 851 x 393 dp
            "fold_open" to Size(1472, 1766, 336, false),   // 701 x 841 dp (unfolded foldable)
            "tablet" to Size(1600, 2560, 320, false),      // 800 x 1280 dp
            "tablet_land" to Size(1600, 2560, 320, true),  // 1280 x 800 dp
        )
        try {
            sizes.forEach { (name, z) ->
                step("layout $name") {
                    screen(z.w, z.h, z.dpi, z.land)
                    waitFor(s(R.string.tab_dashboard), 20_000) // still signed in after the size change
                    tab(R.string.tab_dashboard); shot("${name}_1_dashboard")
                    if (name == "phone") { scrollTo(s(R.string.payables)); shot("phone_1b_blocks"); scrollToTop() }
                    tab(R.string.tab_transactions); scrollTo("Smoke rent"); waitFor("Smoke rent"); scrollToTop(); shot("${name}_2_transactions")
                    tab(R.string.tab_reports); rule.waitUntil(20_000) { exists(s(R.string.net_balance)) || exists(s(R.string.group_by)) || exists(s(R.string.no_data_period)) }; shot("${name}_3_reports")
                    tab(R.string.tab_more); shot("${name}_4_more")
                    tab(R.string.tab_dashboard)
                    scrollTo(s(R.string.add_expense))
                    rule.onAllNodes(hasText(s(R.string.add_expense), ignoreCase = true) and hasClickAction()).onFirst()
                        .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
                    waitFor(s(R.string.title_field)); shot("${name}_5_add_expense")
                    Espresso.pressBack(); settle()
                    waitFor(s(R.string.tab_dashboard))
                }
            }
            step("dark mode") {
                screen(1080, 2340, 440)
                shell("cmd uimode night yes"); Thread.sleep(3000); settle() // app follows the phone's dark mode
                waitFor(s(R.string.tab_dashboard), 20_000)
                tab(R.string.tab_dashboard); shot("dark_1_dashboard")
                scrollTo(s(R.string.payables)); shot("dark_2_blocks"); scrollToTop()
                tab(R.string.tab_transactions); shot("dark_3_transactions")
                tab(R.string.tab_reports); shot("dark_4_reports")
                tab(R.string.tab_more); shot("dark_5_more")
                shell("cmd uimode night no"); Thread.sleep(3000); settle()
                waitFor(s(R.string.tab_dashboard), 20_000)
            }
            step("sign-in screen on every size") {
                tab(R.string.tab_more)
                scrollTo(s(R.string.logout)); tap(s(R.string.logout)); settle()
                waitFor(s(R.string.choose_profile), 20_000)
                sizes.forEach { (name, z) ->
                    screen(z.w, z.h, z.dpi, z.land)
                    waitFor(s(R.string.choose_profile), 20_000)
                    shot("${name}_0_login")
                }
            }
        } finally {
            shell("wm size reset"); shell("wm density reset"); shell("settings put system user_rotation 0"); shell("cmd uimode night no")
        }
    }
}
