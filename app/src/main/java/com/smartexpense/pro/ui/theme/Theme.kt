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
    primary = Palette.Blue700, onPrimary = Color.White,
    primaryContainer = Palette.Blue100, onPrimaryContainer = Palette.Navy900,
    secondary = Palette.Navy900, onSecondary = Color.White,
    secondaryContainer = Palette.Slate100, onSecondaryContainer = Palette.Slate900,
    tertiary = Color(0xFF0E7490), onTertiary = Color.White,
    background = Palette.Slate50, onBackground = Palette.Slate900,
    surface = Palette.Slate50, onSurface = Palette.Slate900,
    surfaceVariant = Palette.Slate100, onSurfaceVariant = Palette.Slate600,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Palette.Slate100,
    surfaceContainerHigh = Palette.Slate100,
    surfaceContainerHighest = Palette.Slate200,
    outline = Palette.Slate400, outlineVariant = Palette.Slate200,
    error = Palette.Red700, onError = Color.White, errorContainer = Palette.Red50, onErrorContainer = Color(0xFF7A271A),
    inverseSurface = Palette.Slate900, inverseOnSurface = Color.White,
)

private val DarkScheme = darkColorScheme(
    primary = Palette.Blue300, onPrimary = Palette.Navy950,
    primaryContainer = Palette.Navy800, onPrimaryContainer = Palette.Blue100,
    secondary = Palette.Slate300, onSecondary = Palette.Slate900,
    secondaryContainer = Palette.Slate800, onSecondaryContainer = Palette.Slate200,
    tertiary = Color(0xFF67E8F9),
    background = Palette.Slate950, onBackground = Palette.Slate200,
    surface = Palette.Slate950, onSurface = Palette.Slate200,
    surfaceVariant = Palette.Slate800, onSurfaceVariant = Palette.Slate300,
    surfaceContainerLowest = Palette.Slate850,
    surfaceContainerLow = Palette.Slate850,
    surfaceContainer = Palette.Slate800,
    surfaceContainerHigh = Palette.Slate800,
    surfaceContainerHighest = Palette.Slate700,
    outline = Palette.Slate500, outlineVariant = Palette.Slate800,
    error = Palette.Red300, errorContainer = Color(0xFF55160C),
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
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
