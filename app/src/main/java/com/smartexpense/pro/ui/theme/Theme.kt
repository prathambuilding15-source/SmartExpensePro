package com.smartexpense.pro.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

private val LightScheme = lightColorScheme(
    primary = Palette.Emerald40, onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = Palette.Emerald90, onPrimaryContainer = Palette.Emerald10,
    secondary = Palette.Saffron40, onSecondary = androidx.compose.ui.graphics.Color.White,
    secondaryContainer = Palette.Saffron90, onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFF2C1600),
    tertiary = androidx.compose.ui.graphics.Color(0xFF2E5E8A), onTertiary = androidx.compose.ui.graphics.Color.White,
    background = Palette.Slate98, onBackground = Palette.Slate10,
    surface = Palette.Slate98, onSurface = Palette.Slate10,
    surfaceVariant = Palette.Slate90, onSurfaceVariant = Palette.Slate30,
    surfaceContainerLowest = androidx.compose.ui.graphics.Color.White,
    surfaceContainerLow = Palette.Slate95,
    surfaceContainer = androidx.compose.ui.graphics.Color(0xFFE8EEEB),
    surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFFE2E9E5),
    outline = Palette.Slate50, outlineVariant = Palette.Slate80,
    error = Palette.Red40, onError = androidx.compose.ui.graphics.Color.White, errorContainer = Palette.Red90,
)

private val DarkScheme = darkColorScheme(
    primary = Palette.Emerald80, onPrimary = Palette.Emerald20,
    primaryContainer = Palette.Emerald30, onPrimaryContainer = Palette.Emerald95,
    secondary = Palette.Saffron80, onSecondary = androidx.compose.ui.graphics.Color(0xFF4A2800),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFF693C00), onSecondaryContainer = Palette.Saffron90,
    tertiary = androidx.compose.ui.graphics.Color(0xFF9DCBFB),
    background = Palette.Slate10, onBackground = Palette.Slate90,
    surface = Palette.Slate10, onSurface = Palette.Slate90,
    surfaceVariant = Palette.Slate30, onSurfaceVariant = Palette.Slate80,
    surfaceContainerLowest = androidx.compose.ui.graphics.Color(0xFF0A0F0D),
    surfaceContainerLow = Palette.Slate20,
    surfaceContainer = androidx.compose.ui.graphics.Color(0xFF1F2925),
    surfaceContainerHigh = Palette.Slate30,
    outline = androidx.compose.ui.graphics.Color(0xFF89938F), outlineVariant = Palette.Slate30,
    error = Palette.Red80, errorContainer = androidx.compose.ui.graphics.Color(0xFF93000A),
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Spacing tokens on a 4dp grid. */
object Spacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val minTouch = 48.dp
}

val LocalFinanceColors = staticCompositionLocalOf { LightFinance }

@Composable
fun SmartExpenseTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalFinanceColors provides if (darkTheme) DarkFinance else LightFinance) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

object AppTheme {
    val finance: FinanceColors @Composable get() = LocalFinanceColors.current
}
