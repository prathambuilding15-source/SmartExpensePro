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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightScheme = lightColorScheme(
    primary = Palette.Charcoal, onPrimary = Palette.Paper,
    primaryContainer = Palette.Panel2, onPrimaryContainer = Palette.Ink,
    secondary = Palette.CoralDeep, onSecondary = Color(0xFFFFF6F0),
    secondaryContainer = Palette.Panel, onSecondaryContainer = Palette.Ink,
    tertiary = Palette.Coral, onTertiary = Palette.Ink,
    background = Palette.White, onBackground = Palette.Ink,
    surface = Palette.White, onSurface = Palette.Ink,
    surfaceVariant = Palette.Panel2, onSurfaceVariant = Palette.Muted,
    surfaceContainerLowest = Palette.Panel,
    surfaceContainerLow = Palette.Panel,
    surfaceContainer = Palette.Panel,
    surfaceContainerHigh = Palette.Panel2,
    surfaceContainerHighest = Palette.Line,
    outline = Color(0xFF8A8E89), outlineVariant = Palette.Line,
    error = Palette.Rust, onError = Palette.White, errorContainer = Color(0xFFFBE6DF), onErrorContainer = Color(0xFF4A160A),
    inverseSurface = Palette.Charcoal, inverseOnSurface = Palette.Paper, inversePrimary = Palette.Mist,
    scrim = Color(0xFF000000),
)

private val DarkScheme = darkColorScheme(
    primary = Palette.Mist, onPrimary = Palette.Night,
    primaryContainer = Palette.Night4, onPrimaryContainer = Palette.Mist,
    secondary = Color(0xFFF08563), onSecondary = Color(0xFF2A120A),
    secondaryContainer = Palette.Night3, onSecondaryContainer = Palette.Mist,
    tertiary = Color(0xFFF08563), onTertiary = Palette.Night,
    background = Palette.Night, onBackground = Palette.Mist,
    surface = Palette.Night, onSurface = Palette.Mist,
    surfaceVariant = Palette.Night3, onSurfaceVariant = Palette.MistMuted,
    surfaceContainerLowest = Palette.Night2,
    surfaceContainerLow = Palette.Night2,
    surfaceContainer = Palette.Night2,
    surfaceContainerHigh = Palette.Night3,
    surfaceContainerHighest = Palette.Night4,
    outline = Color(0xFF7D817C), outlineVariant = Palette.Night4,
    error = Color(0xFFFF9F80), onError = Color(0xFF3A1206), errorContainer = Color(0xFF5A2414), onErrorContainer = Color(0xFFF7D9CC),
    inverseSurface = Palette.Mist, inverseOnSurface = Palette.Night,
)

/** Crisp, editorial corners: small radii on blocks and fields, round only for circles. */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(24.dp),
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
    val screen = 20.dp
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
