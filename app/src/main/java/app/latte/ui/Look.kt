package app.latte.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import app.latte.LauncherViewModel
import app.latte.data.LatteSettings
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** How backgrounds get blurred. */
enum class BlurMode {
    /** We own a wallpaper bitmap: real backdrop blur everywhere. */
    Full,

    /** The system wallpaper is unreadable: blur our own layers, the window blurs the wallpaper. */
    WindowOnly,

    /** Reduce Transparency, or a device older than Android 12. */
    Off,
}

@Immutable
data class LatteLook(val dark: Boolean, val blur: BlurMode)

val LocalLook = staticCompositionLocalOf { LatteLook(dark = false, blur = BlurMode.Off) }
val LocalHaze = staticCompositionLocalOf<HazeState> { error("No HazeState") }
val LocalVm = staticCompositionLocalOf<LauncherViewModel> { error("No LauncherViewModel") }
val LocalMetrics = staticCompositionLocalOf<HomeMetrics> { error("No HomeMetrics") }

object IosColors {
    val Blue = Color(0xFF007AFF)
    val BlueDark = Color(0xFF0A84FF)
    val Red = Color(0xFFFF3B30)
    val RedDark = Color(0xFFFF453A)
    val Green = Color(0xFF34C759)
    val Gray = Color(0xFF8E8E93)
    val BadgeRed = Color(0xFFFF3B30)

    fun blue(dark: Boolean) = if (dark) BlueDark else Blue
    fun red(dark: Boolean) = if (dark) RedDark else Red
    fun label(dark: Boolean) = if (dark) Color.White else Color.Black
    fun secondaryLabel(dark: Boolean) = if (dark) Color(0x99EBEBF5) else Color(0x993C3C43)
    fun separator(dark: Boolean) = if (dark) Color(0x5C545458) else Color(0x4A3C3C43)
}

/**
 * The classic (pre "Liquid Glass") iOS materials: a heavy gaussian blur with a light or dark tint.
 * Each has a solid-ish fallback used when blur is unavailable.
 */
object Materials {
    data class Material(val style: HazeStyle, val fallback: Color)

    private fun mat(blur: Dp, tint: Color, fallback: Color) =
        Material(HazeStyle(backgroundColor = Color.Black, tint = HazeTint(tint), blurRadius = blur, noiseFactor = 0f), fallback)

    fun dock(dark: Boolean) =
        if (dark) mat(30.dp, Color(0x4D1C1C1E), Color(0xB31C1C1E)) else mat(30.dp, Color(0x52FFFFFF), Color(0x99F2F2F7))

    fun folderIcon(dark: Boolean) =
        if (dark) mat(18.dp, Color(0x40FFFFFF), Color(0x66505055)) else mat(18.dp, Color(0x59FFFFFF), Color(0x80E5E5EA))

    fun overlay(dark: Boolean) =
        if (dark) mat(38.dp, Color(0x66000000), Color(0xD9000000)) else mat(38.dp, Color(0x38000000), Color(0xB3303035))

    fun library(dark: Boolean) =
        if (dark) mat(50.dp, Color(0x8C000000), Color(0xE6101012)) else mat(50.dp, Color(0x5CFFFFFF), Color(0xE6E9E9EE))

    fun pill(dark: Boolean) =
        if (dark) mat(24.dp, Color(0x59505055), Color(0xCC3A3A3C)) else mat(24.dp, Color(0x80F2F2F7), Color(0xE6E5E5EA))

    fun alert(dark: Boolean) =
        if (dark) mat(30.dp, Color(0xCC2C2C2E), Color(0xF22C2C2E)) else mat(30.dp, Color(0xCCF2F2F2), Color(0xF7F2F2F2))

    fun menu(dark: Boolean) =
        if (dark) mat(30.dp, Color(0xC72C2C2E), Color(0xF22C2C2E)) else mat(30.dp, Color(0xCCF7F7F7), Color(0xF7F7F7F7))

    /** Flat translucent fills used on top of an already blurred backdrop (folder panels, library tiles). */
    fun panelFill(dark: Boolean) = if (dark) Color(0x2EFFFFFF) else Color(0x47FFFFFF)
}

/**
 * Frosted backdrop. [wallpaperOnly] restricts the blur to the wallpaper layer (used by the dock
 * and folder icons, which sit on top of the wallpaper rather than over other UI).
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun Modifier.frosted(material: Materials.Material, shape: Shape? = null, wallpaperOnly: Boolean = false): Modifier {
    val look = LocalLook.current
    val haze = LocalHaze.current
    val clipped = if (shape != null) this.clip(shape) else this
    return when {
        look.blur == BlurMode.Off -> clipped.background(material.fallback)
        wallpaperOnly && look.blur == BlurMode.WindowOnly -> clipped.background(material.fallback)
        else -> clipped.hazeEffect(haze, material.style) {
            if (wallpaperOnly) canDrawArea = { it.zIndex == 0f }
        }
    }
}

/** Geometry of the home screen, derived from the screen size and grid settings. */
@Immutable
data class HomeMetrics(
    val width: Dp,
    val height: Dp,
    val columns: Int,
    val rows: Int,
    val iconSize: Dp,
    val showLabels: Boolean,
    val gridPadH: Dp,
    val gridTop: Dp,
    val cellWidth: Dp,
    val cellHeight: Dp,
    val dockHeight: Dp,
    val dockBottom: Dp,
    val dockSide: Dp,
    val indicatorHeight: Dp,
    val statusTop: Dp,
    val navBottom: Dp,
) {
    val capacity get() = columns * rows
    val gridHeight get() = cellHeight * rows

    companion object {
        fun compute(width: Dp, height: Dp, statusTop: Dp, navBottom: Dp, settings: LatteSettings): HomeMetrics {
            val cols = settings.grid.columns
            val rows = settings.grid.rows
            val gridPadH = if (cols >= 5) 8.dp else 14.dp
            val cellW = (width - gridPadH * 2) / cols
            var icon = min(cellW * 0.70f, 62.dp)
            if (settings.largeIcons) icon = min(cellW * 0.80f, 72.dp)
            val dockSide = 10.dp
            val dockBottom = navBottom + 8.dp
            val dockHeight = icon + 32.dp
            val indicatorHeight = 38.dp
            val gridTop = statusTop + 18.dp
            val gridBottom = height - dockBottom - dockHeight - indicatorHeight
            val cellH = (gridBottom - gridTop) / rows
            icon = min(icon, cellH * 0.66f)
            return HomeMetrics(
                width = width, height = height, columns = cols, rows = rows, iconSize = icon,
                showLabels = settings.showLabels && !settings.largeIcons, gridPadH = gridPadH, gridTop = gridTop,
                cellWidth = cellW, cellHeight = cellH, dockHeight = dockHeight, dockBottom = dockBottom,
                dockSide = dockSide, indicatorHeight = indicatorHeight, statusTop = statusTop, navBottom = navBottom,
            )
        }
    }
}

/**
 * Keeps showing the last non-null [value] while animating out, returning it with a 0..1 progress.
 */
@Composable
fun <T : Any> rememberLingering(value: T?, springIn: Boolean = true): Pair<T?, Float> {
    var last by remember { mutableStateOf(value) }
    val progress = remember { Animatable(0f) }
    SideEffect { if (value != null) last = value }
    LaunchedEffect(value) {
        if (value != null) {
            progress.animateTo(1f, if (springIn) spring(dampingRatio = 0.86f, stiffness = 420f) else tween(220))
        } else {
            progress.animateTo(0f, tween(200))
            last = null
        }
    }
    return (value ?: last) to progress.value
}
