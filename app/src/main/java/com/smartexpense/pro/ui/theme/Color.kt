package com.smartexpense.pro.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * "Sage" palette: soft sage paper, olive ink and blocks, coral and mustard accents.
 * Every text/background pair used is at least 4.5:1 contrast.
 */
object Palette {
    val Sage50 = Color(0xFFDDE0CF)
    val Sage100 = Color(0xFFD3D6C3)
    val Sage150 = Color(0xFFCDD0BC)
    val Sage200 = Color(0xFFC5C8B3) // app background
    val Sage300 = Color(0xFFB8BBA6)
    val Sage400 = Color(0xFFA3A692)
    val Olive400 = Color(0xFF7A8270)
    val Olive500 = Color(0xFF6B7363)
    val Olive600 = Color(0xFF5E6657)
    val Olive700 = Color(0xFF4F574A)
    val Olive800 = Color(0xFF3E4539)
    val Olive900 = Color(0xFF262B22)
    val Ink = Color(0xFF1C2017)
    val Muted = Color(0xFF484D40)
    val Paper = Color(0xFFEEF0E2)
    val Coral = Color(0xFFDE6E4B)       // decorative / large shapes
    val CoralDeep = Color(0xFFA8472A)   // block behind small light text
    val Mustard = Color(0xFFD9BD50)
    val Rust = Color(0xFF86301A)

    // dark theme
    val Night = Color(0xFF1D2119)
    val Night1 = Color(0xFF252A21)
    val Night2 = Color(0xFF2E3429)
    val Night3 = Color(0xFF343A2F)
    val Night4 = Color(0xFF3B4235)
    val Mist = Color(0xFFD9DCC8)
    val MistMuted = Color(0xFFA9AD98)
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
    income = Color(0xFF2C5A27),
    expense = Palette.Rust,
    pending = Color(0xFF5E4800),
    incomeContainer = Color(0xFFB4C29F),
    expenseContainer = Color(0xFFE2B6A3),
    pendingContainer = Color(0xFFE2CF86),
    barIncome = Palette.Olive800,
    barExpense = Palette.Coral,
    heroContainer = Palette.Olive800,
    onHero = Palette.Paper,
    alertBlock = Palette.CoralDeep,
    onAlertBlock = Color(0xFFF7F1E8),
    iconSteps = listOf(Palette.Olive800, Palette.Olive700, Palette.Olive600, Palette.Olive500, Palette.Olive400),
    onIconStep = Palette.Paper,
    chart = listOf(
        Palette.Olive800, Palette.Coral, Palette.Mustard, Palette.Olive500,
        Color(0xFF8E9180), Color(0xFFA3593F), Color(0xFF6E8B5E), Color(0xFFB38F2A),
    ),
)

val DarkFinance = FinanceColors(
    income = Color(0xFFA9CF94),
    expense = Color(0xFFF0A58A),
    pending = Color(0xFFE7CF6E),
    incomeContainer = Color(0xFF2E3A28),
    expenseContainer = Color(0xFF4A2A1E),
    pendingContainer = Color(0xFF45401F),
    barIncome = Palette.Sage200,
    barExpense = Color(0xFFE38463),
    heroContainer = Palette.Olive800,
    onHero = Palette.Paper,
    alertBlock = Color(0xFF9E4428),
    onAlertBlock = Color(0xFFF7F1E8),
    iconSteps = listOf(Palette.Olive700, Palette.Olive600, Palette.Olive500, Color(0xFF59614F), Palette.Olive800),
    onIconStep = Palette.Paper,
    chart = listOf(
        Palette.Sage200, Color(0xFFE38463), Color(0xFFE0C460), Palette.Olive400,
        Color(0xFFA9AD98), Color(0xFFD08A6E), Color(0xFF9CB88C), Color(0xFFD2B35A),
    ),
)
