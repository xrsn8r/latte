package app.latte.ui

import android.app.Activity
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.latte.LauncherViewModel
import app.latte.data.Appearance
import app.latte.data.WallpaperImage
import app.latte.data.drawPreset
import app.latte.ui.components.dragTracker
import app.latte.ui.home.HomeScreen
import app.latte.ui.overlay.AlertOverlay
import app.latte.ui.overlay.ContextMenuOverlay
import app.latte.ui.overlay.DragLayer
import app.latte.ui.overlay.FolderOverlay
import app.latte.ui.search.SpotlightOverlay
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LatteRoot(vm: LauncherViewModel, expandNotifications: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val wallpaper by vm.wallpaper.collectAsStateWithLifecycle()
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.appearance) {
        Appearance.Automatic -> systemDark
        Appearance.Light -> false
        Appearance.Dark -> true
    }
    val blurMode = when {
        settings.reduceTransparency || Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> BlurMode.Off
        wallpaper == null || wallpaper is WallpaperImage.Unreadable -> BlurMode.WindowOnly
        else -> BlurMode.Full
    }
    val haze = rememberHazeState(blurEnabled = blurMode != BlurMode.Off)

    BackHandler(enabled = true) { vm.dismissTopmost() }

    // Like iOS, jiggle mode takes over the status bar row for its Customize / Done buttons.
    val view = LocalView.current
    LaunchedEffect(vm.editMode) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (vm.editMode) hide(WindowInsetsCompat.Type.statusBars()) else show(WindowInsetsCompat.Type.statusBars())
        }
    }

    CompositionLocalProvider(
        LocalVm provides vm,
        LocalLook provides LatteLook(dark, blurMode),
        LocalHaze provides haze,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().dragTracker(vm.drag)) {
            val density = LocalDensity.current
            // Ignoring visibility so the grid doesn't jump when edit mode hides the status bar.
            val statusTop = with(density) { WindowInsets.statusBarsIgnoringVisibility.getTop(this).toDp() }.coerceAtLeast(28.dp)
            val navBottom = with(density) { WindowInsets.navigationBarsIgnoringVisibility.getBottom(this).toDp() }
            val metrics = remember(maxWidth, maxHeight, statusTop, navBottom, settings.grid, settings.showLabels, settings.largeIcons) {
                HomeMetrics.compute(maxWidth, maxHeight, statusTop, navBottom, settings)
            }
            SideEffect {
                vm.drag.metrics = metrics
                vm.drag.density = density.density
                vm.drag.screenWidth = with(density) { maxWidth.toPx() }
            }
            CompositionLocalProvider(LocalMetrics provides metrics) {
                WallpaperLayer(wallpaper, Modifier.fillMaxSize().hazeSource(haze, zIndex = 0f))
                HomeScreen(expandNotifications)
                FolderOverlay()
                ContextMenuOverlay()
                SpotlightOverlay()
                AlertOverlay()
                DragLayer()
            }
        }
    }
}

@Composable
private fun WallpaperLayer(image: WallpaperImage?, modifier: Modifier) {
    when (image) {
        is WallpaperImage.Bitmap -> Image(image.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
        is WallpaperImage.Preset -> Canvas(modifier) { drawPreset(image.preset) }
        // The system wallpaper shows through the transparent window.
        WallpaperImage.Unreadable, null -> Box(modifier)
    }
}
