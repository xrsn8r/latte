package app.latte

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.snapshotFlow
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.latte.data.WallpaperImage
import app.latte.ui.LatteRoot
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val vm: LauncherViewModel by viewModels()
    private var resumed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false

        setContent { LatteRoot(vm, ::expandNotifications) }

        // Light status bar icons unless the wallpaper is very light.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.wallpaper.collect { img ->
                    val light = img is WallpaperImage.Bitmap && img.isLight
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = light
                        isAppearanceLightNavigationBars = light
                    }
                }
            }
        }

        // When Android won't let us read the wallpaper, ask the window to blur it for overlays.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    combine(
                        snapshotFlow { (vm.windowBlur * 10).roundToInt() },
                        vm.wallpaper,
                        vm.settings,
                    ) { step, img, s ->
                        if ((img == null || img is WallpaperImage.Unreadable) && !s.reduceTransparency) step else 0
                    }.distinctUntilChanged().collect { step -> applyWindowBlur(step / 10f) }
                }
            }
        }
    }

    private fun applyWindowBlur(fraction: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        runCatching {
            if (!windowManager.isCrossWindowBlurEnabled) return
            window.setBackgroundBlurRadius((fraction * 90 * resources.displayMetrics.density / 2.75f).roundToInt())
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            vm.onHomePressed(wasVisible = resumed)
        }
    }

    override fun onResume() {
        super.onResume()
        resumed = true
    }

    override fun onPause() {
        super.onPause()
        resumed = false
    }

    override fun onStop() {
        super.onStop()
        vm.onHidden()
    }

    /** Pulls down the notification shade (the iOS "swipe down from the top-left" equivalent). */
    @SuppressLint("WrongConstant")
    private fun expandNotifications() {
        runCatching {
            val service = getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(service)
        }.onFailure { vm.spotlight = true }
    }
}
