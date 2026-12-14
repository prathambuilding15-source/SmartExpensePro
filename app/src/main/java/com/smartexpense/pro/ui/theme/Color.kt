package com.smartexpense.pro.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Clean neutral palette: pure white (light) and near-black (dark) pages, charcoal ink and blocks,
 * one coral accent. No tinted/yellow backgrounds. Every text/background pair is at least 4.5:1.
 */
object Palette {
    // light
    val White = Color(0xFFFFFFFF)
    val Panel = Color(0xFFF4F4F2)      // cards / grouped panels
    val Panel2 = Color(0xFFECECE9)     // pressed / chips
    val Line = Color(0xFFE2E2DE)       // hairlines
    val Line2 = Color(0xFFC9CAC5)
    val Ink = Color(0xFF141614)
    val Muted = Color(0xFF5F635E)
    val Charcoal = Color(0xFF23272A)   // dark blocks, buttons
    val Graphite = Color(0xFF3A3F41)
    val Steel = Color(0xFF50565A)
    val Slate = Color(0xFF61686C)
    val Stone = Color(0xFF6D736C)
    val Paper = Color(0xFFF5F5F2)      // text on dark blocks
    val Coral = Color(0xFFE2704C)      // decorative / large shapes
    val CoralDeep = Color(0xFFB4492A)  // block behind small light text
    val Rust = Color(0xFFA3391C)

    // dark
    val Night = Color(0xFF0F100F)
    val Night1 = Color(0xFF161816)
    val Night2 = Color(0xFF1C1E1C)
    val Night3 = Color(0xFF242624)
    val Night4 = Color(0xFF2E312E)
    val Mist = Color(0xFFEDEEEA)
    val MistMuted = Color(0xFFA7ABA5)
}

/** Semantic money colours. Text uses income/expense; charts use the bar colours. */
data class FinanceColors(
    val income: Color,
    val expense: Color,
    val pending: Color,
    val incomeContainer: Color,
    val expenseContainer: Color,
    val pendingContainer: Color,
    val barIncome: Color,
    val barExpense: Color,
    val heroContainer: Color,
    val onHero: Color,
    /** Coral alert block (payables, overruns) and the text on it. */
    val alertBlock: Color,
    val onAlertBlock: Color,
    /** Tonal steps for the icon column in lists (darkest first). */
    val iconSteps: List<Color>,
    val onIconStep: Color,
    val chart: List<Color>,
)

val LightFinance = FinanceColors(
    income = Color(0xFF2E6B3A),
    expense = Palette.Rust,
    pending = Color(0xFF8A5200),
    incomeContainer = Color(0xFFE3F0E5),
    expenseContainer = Color(0xFFFBE6DF),
    pendingContainer = Color(0xFFF7EDE2),
    barIncome = Palette.Charcoal,
    barExpense = Palette.Coral,
    heroContainer = Palette.Charcoal,
    onHero = Palette.Paper,
    alertBlock = Palette.CoralDeep,
    onAlertBlock = Color(0xFFFFF6F0),
    iconSteps = listOf(Palette.Charcoal, Palette.Graphite, Palette.Steel, Palette.Slate, Palette.Stone),
    onIconStep = Color(0xFFFFFFFF),
    chart = listOf(
        Color(0xFF2F78C4), Color(0xFFC2416E), Color(0xFF168A66), Color(0xFF6B62D0),
        Color(0xFFC9542B), Color(0xFF4F8A1E), Color(0xFFA8439A), Color(0xFF1A86A0),
    ),
)

val DarkFinance = FinanceColors(
    income = Color(0xFF8FD19E),
    expense = Color(0xFFFF9F80),
    pending = Color(0xFFF0B860),
    incomeContainer = Color(0xFF1B2E20),
    expenseContainer = Color(0xFF3A1F17),
    pendingContainer = Color(0xFF33291A),
    barIncome = Palette.Mist,
    barExpense = Color(0xFFF08563),
    heroContainer = Color(0xFF2A2E2B),
    onHero = Palette.Mist,
    alertBlock = Color(0xFFA6452A),
    onAlertBlock = Color(0xFFFFF6F0),
    iconSteps = listOf(Color(0xFF2A2E2B), Color(0xFF333734), Color(0xFF3C413D), Color(0xFF454A46), Color(0xFF4E534F)),
    onIconStep = Palette.Mist,
    chart = listOf(
        Color(0xFF2F78C4), Color(0xFFC2416E), Color(0xFF168A66), Color(0xFF6B62D0),
        Color(0xFFC9542B), Color(0xFF4F8A1E), Color(0xFFA8439A), Color(0xFF1A86A0),
    ),
)

/**
 * A user/category colour made safe to show on [background]: if the two are too alike (e.g. a
 * charcoal category in dark mode) the readable text colour is used instead.
 */
fun Color.readableOn(background: Color, fallback: Color): Color {
    val a = this.luminance()
    val b = background.luminance()
    val ratio = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
    return if (ratio < 3f) fallback else this
}
