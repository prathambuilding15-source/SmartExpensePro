package com.smartexpense.pro.ui.theme

import androidx.compose.ui.graphics.Color

// Brand reference palette — deep emerald (trust, money) + saffron accent (Indian business warmth)
object Palette {
    val Emerald10 = Color(0xFF002019)
    val Emerald20 = Color(0xFF00382D)
    val Emerald30 = Color(0xFF005142)
    val Emerald40 = Color(0xFF0B5D4B)
    val Emerald80 = Color(0xFF7FD8BE)
    val Emerald90 = Color(0xFF9CF5D9)
    val Emerald95 = Color(0xFFCFFFEE)
    val Saffron40 = Color(0xFF8A5100)
    val Saffron80 = Color(0xFFFFB86B)
    val Saffron90 = Color(0xFFFFDCBE)
    val Slate10 = Color(0xFF0F1513)
    val Slate20 = Color(0xFF1B2421)
    val Slate30 = Color(0xFF2A3430)
    val Slate50 = Color(0xFF5B6662)
    val Slate80 = Color(0xFFBFC9C4)
    val Slate90 = Color(0xFFDBE5E0)
    val Slate95 = Color(0xFFEDF2EF)
    val Slate98 = Color(0xFFF6F8F7)
    val Red40 = Color(0xFFBA1A1A)
    val Red80 = Color(0xFFFFB4AB)
    val Red90 = Color(0xFFFFDAD6)
}

/** Semantic money colours that are not part of the M3 scheme. Contrast >= 4.5:1 on their surfaces. */
data class FinanceColors(
    val income: Color,
    val expense: Color,
    val pending: Color,
    val chart: List<Color>,
)

val LightFinance = FinanceColors(
    income = Color(0xFF13734F),
    expense = Color(0xFFB3261E),
    pending = Color(0xFF8A5100),
    chart = listOf(
        Color(0xFF0B5D4B), Color(0xFF2E7DD7), Color(0xFFE07A1F), Color(0xFF8E44AD), Color(0xFFD64545),
        Color(0xFF16A085), Color(0xFFB7950B), Color(0xFF5D6D7E),
    ),
)

val DarkFinance = FinanceColors(
    income = Color(0xFF6EE0A9),
    expense = Color(0xFFFF8A80),
    pending = Color(0xFFFFB86B),
    chart = listOf(
        Color(0xFF7FD8BE), Color(0xFF8AB8F0), Color(0xFFF5A96A), Color(0xFFC39BD3), Color(0xFFF19A9A),
        Color(0xFF6FD3BE), Color(0xFFE3C565), Color(0xFFAAB7C4),
    ),
)
