package app.latte.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import androidx.lifecycle.ViewModelProvider
import app.latte.LauncherViewModel
import app.latte.MainActivity
import app.latte.MenuRequest
import app.latte.MenuTarget
import app.latte.data.FolderItem
import app.latte.data.WallpaperChoice
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.time.Duration

/**
 * Renders key screens to docs/screenshots. Run via scripts/screenshots.sh, which gives each test
 * its own JVM (Robolectric's hardware renderer leaks state between tests in one process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = FakeLatteApp::class, qualifiers = "w393dp-h852dp-xxhdpi")
class ScreenshotTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var activity: MainActivity

    private val outDir = File(System.getProperty("latte.screenshotDir") ?: "build/screenshots").apply { mkdirs() }

    private fun vm() = ViewModelProvider(activity)[LauncherViewModel::class.java]

    @After
    fun tearDown() {
        if (::scenario.isInitialized) scenario.close()
    }

    /** Configures the app, then launches the launcher so the first composition sees it. */
    private fun setUp(preset: String = "latte", dark: Boolean = false) {
        val latte = ApplicationProvider.getApplicationContext<FakeLatteApp>()
        latte.settings.update {
            it.copy(
                wallpaper = WallpaperChoice.Preset(preset),
                applyWallpaperToSystem = false,
                appearance = if (dark) app.latte.data.Appearance.Dark else app.latte.data.Appearance.Light,
            )
        }
        latte.wallpaper.reload()
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            val img = latte.wallpaper.image.value
            if (latte.apps.apps.value.isNotEmpty() && latte.layout.layout.value.pages.first().isNotEmpty() &&
                img is app.latte.data.WallpaperImage.Preset && img.preset.id == preset
            ) break
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            Thread.sleep(50)
        }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity = it }
        settle()
    }

    private fun settle() {
        repeat(4) {
            compose.mainClock.advanceTimeBy(500)
            compose.waitForIdle()
            Thread.sleep(120)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        }
        activity.window.decorView.invalidate()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
    }

    private fun shoot(name: String, window: android.view.Window = activity.window) {
        settle()
        val view = window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        var result = -1
        compose.runOnUiThread {
            PixelCopy.request(window, bmp, { result = it }, Handler(Looper.getMainLooper()))
        }
        repeat(20) {
            if (result != -1) return@repeat
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
        }
        if (result != PixelCopy.SUCCESS) {
            compose.runOnUiThread { view.draw(Canvas(bmp)) }
        }
        // Half resolution keeps the repository light; still sharp on a README.
        val out = Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        File(outDir, "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun home() {
        setUp()
        shoot("home")
    }

    @Test
    fun homeDark() {
        setUp(preset = "ocean", dark = true)
        shoot("home_dark")
    }

    @Test
    fun folder() {
        setUp()
        val vm = vm()
        val folder = vm.layout.value.pages.flatten().filterIsInstance<FolderItem>().firstOrNull()
            ?: error("default layout should contain a Utilities folder")
        compose.runOnUiThread { vm.openFolder(folder, Rect(800f, 1400f, 980f, 1580f)) }
        shoot("folder")
    }

    @Test
    fun editMode() {
        setUp()
        compose.runOnUiThread { vm().enterEditMode() }
        compose.mainClock.advanceTimeBy(130)
        shoot("edit_mode")
    }

    @Test
    fun contextMenu() {
        setUp()
        val vm = vm()
        val item = vm.layout.value.pages.first().first()
        compose.runOnUiThread { vm.menu = MenuRequest(MenuTarget.Home(item), vm.drag.itemRects[item.id] ?: Rect(60f, 200f, 240f, 380f)) }
        shoot("context_menu")
    }

    @Test
    fun appLibrary() {
        setUp(preset = "dusk")
        compose.runOnUiThread { vm().requestPage(1) }
        shoot("app_library")
    }

    @Test
    fun appLibrarySearch() {
        setUp(preset = "dusk")
        compose.runOnUiThread { vm().requestPage(1) }
        settle()
        compose.runOnUiThread { vm().librarySearch = true }
        shoot("app_library_search")
    }

    @Test
    fun spotlight() {
        setUp()
        compose.runOnUiThread { vm().spotlight = true }
        shoot("spotlight")
    }

    @Test
    fun settings() {
        setUp()
        val s = ActivityScenario.launch(app.latte.ui.settings.SettingsActivity::class.java)
        var w: android.view.Window? = null
        s.onActivity { w = it.window }
        shoot("settings", w!!)
        s.close()
    }

    @Test
    fun alert() {
        setUp()
        val vm = vm()
        compose.runOnUiThread { vm.confirmRemove(vm.layout.value.pages.first().first()) }
        shoot("alert")
    }
}
