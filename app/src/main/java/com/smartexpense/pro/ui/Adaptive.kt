package com.smartexpense.pro.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Screen-size classes (Material guidance): phones are COMPACT; phones in landscape, small tablets and
 * unfolded foldables are MEDIUM; big tablets and landscape tablets are EXPANDED. Recomputed whenever
 * the window changes (rotation, fold/unfold, split-screen), so the layout follows the device live.
 */
enum class WidthClass { COMPACT, MEDIUM, EXPANDED }

data class WindowInfo(val widthDp: Int, val heightDp: Int) {
    val width: WidthClass = when {
        widthDp >= 840 -> WidthClass.EXPANDED
        widthDp >= 600 -> WidthClass.MEDIUM
        else -> WidthClass.COMPACT
    }
    val isCompact: Boolean get() = width == WidthClass.COMPACT
    val isLandscape: Boolean get() = widthDp > heightDp
    /** Short screens (phone in landscape): keep headers small so content fits. */
    val isShort: Boolean get() = heightDp < 480
    /** Two side-by-side panes fit (tablet, unfolded foldable in landscape, phone landscape). */
    val twoPane: Boolean get() = width == WidthClass.EXPANDED || (width == WidthClass.MEDIUM && isLandscape)
}

val LocalWindowInfo = staticCompositionLocalOf { WindowInfo(400, 800) }

@Composable
fun currentWindowInfo(): WindowInfo {
    val c = LocalConfiguration.current
    return WindowInfo(c.screenWidthDp, c.screenHeightDp)
}

/** Centres content and stops it stretching across wide screens (keeps lines and forms readable). */
fun Modifier.readableWidth(max: Dp = 640.dp): Modifier =
    fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = max)
