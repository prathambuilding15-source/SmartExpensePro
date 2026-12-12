package com.smartexpense.pro.ui.theme

import androidx.compose.ui.graphics.Color

/** Modern-banking palette: deep navy, confident blue, cool greys. */
object Palette {
    val Navy950 = Color(0xFF061430)
    val Navy900 = Color(0xFF0A1F44)
    val Navy800 = Color(0xFF13305F)
    val Blue700 = Color(0xFF1D4ED8)
    val Blue600 = Color(0xFF2563EB)
    val Blue300 = Color(0xFF8AB4FF)
    val Blue100 = Color(0xFFDBE7FF)
    val Blue50 = Color(0xFFEEF4FF)
    val Slate950 = Color(0xFF0B1220)
    val Slate900 = Color(0xFF0F172A)
    val Slate850 = Color(0xFF111A2E)
    val Slate800 = Color(0xFF1B2538)
    val Slate700 = Color(0xFF334155)
    val Slate600 = Color(0xFF475569)
    val Slate500 = Color(0xFF64748B)
    val Slate400 = Color(0xFF7C8AA0)
    val Slate300 = Color(0xFFCBD5E1)
    val Slate200 = Color(0xFFE2E8F0)
    val Slate100 = Color(0xFFEEF2F7)
    val Slate50 = Color(0xFFF4F6FA)
    val Red700 = Color(0xFFB42318)
    val Red300 = Color(0xFFFDA29B)
    val Red50 = Color(0xFFFEF3F2)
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
    val chart: List<Color>,
)

val LightFinance = FinanceColors(
    income = Color(0xFF067647),
    expense = Color(0xFFB42318),
    pending = Color(0xFFB54708),
    incomeContainer = Color(0xFFECFDF3),
    expenseContainer = Color(0xFFFEF3F2),
    pendingContainer = Color(0xFFFFF6ED),
    barIncome = Color(0xFF1D4ED8),
    barExpense = Color(0xFFF97066),
    heroContainer = Palette.Navy900,
    onHero = Color.White,
    chart = listOf(
        Color(0xFF1D4ED8), Color(0xFF0EA5E9), Color(0xFF6366F1), Color(0xFFF59E0B),
        Color(0xFF10B981), Color(0xFFEC4899), Color(0xFF64748B), Color(0xFF8B5CF6),
    ),
)

val DarkFinance = FinanceColors(
    income = Color(0xFF6CE9A6),
    expense = Color(0xFFFDA29B),
    pending = Color(0xFFFEC84B),
    incomeContainer = Color(0xFF0C2A1E),
    expenseContainer = Color(0xFF3A1512),
    pendingContainer = Color(0xFF3A2410),
    barIncome = Color(0xFF8AB4FF),
    barExpense = Color(0xFFFDA29B),
    heroContainer = Palette.Navy800,
    onHero = Color.White,
    chart = listOf(
        Color(0xFF8AB4FF), Color(0xFF7DD3FC), Color(0xFFA5B4FC), Color(0xFFFCD34D),
        Color(0xFF6EE7B7), Color(0xFFF9A8D4), Color(0xFFCBD5E1), Color(0xFFC4B5FD),
    ),
)
