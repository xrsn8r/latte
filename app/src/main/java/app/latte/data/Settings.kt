package app.latte.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Appearance { Automatic, Light, Dark }
enum class SwipeDownAction { Spotlight, Notifications }

enum class GridSize(val columns: Int, val rows: Int) {
    G4x6(4, 6), G4x5(4, 5), G5x6(5, 6), G5x5(5, 5);

    val label get() = "$columns × $rows"
    val capacity get() = columns * rows
}

/** Wallpaper choice: the system wallpaper, a photo copied into Latte, or a built-in preset. */
sealed interface WallpaperChoice {
    data object System : WallpaperChoice
    data object Photo : WallpaperChoice
    data class Preset(val id: String) : WallpaperChoice

    fun encode(): String = when (this) {
        System -> "system"
        Photo -> "photo"
        is Preset -> "preset:$id"
    }

    companion object {
        fun decode(s: String?): WallpaperChoice = when {
            s == "photo" -> Photo
            s != null && s.startsWith("preset:") -> Preset(s.removePrefix("preset:"))
            else -> System
        }
    }
}

data class LatteSettings(
    val grid: GridSize = GridSize.G4x6,
    val showLabels: Boolean = true,
    val largeIcons: Boolean = false,
    val searchPill: Boolean = true,
    val newAppsToHome: Boolean = true,
    val badges: Boolean = true,
    val swipeDown: SwipeDownAction = SwipeDownAction.Spotlight,
    val appearance: Appearance = Appearance.Automatic,
    val reduceTransparency: Boolean = false,
    val wallpaper: WallpaperChoice = WallpaperChoice.System,
    val applyWallpaperToSystem: Boolean = true,
    val hiddenApps: Set<String> = emptySet(),
)

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("latte_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<LatteSettings> = _settings.asStateFlow()
    val current: LatteSettings get() = _settings.value

    private fun read() = LatteSettings(
        grid = runCatching { GridSize.valueOf(prefs.getString("grid", null)!!) }.getOrDefault(GridSize.G4x6),
        showLabels = prefs.getBoolean("showLabels", true),
        largeIcons = prefs.getBoolean("largeIcons", false),
        searchPill = prefs.getBoolean("searchPill", true),
        newAppsToHome = prefs.getBoolean("newAppsToHome", true),
        badges = prefs.getBoolean("badges", true),
        swipeDown = runCatching { SwipeDownAction.valueOf(prefs.getString("swipeDown", null)!!) }.getOrDefault(SwipeDownAction.Spotlight),
        appearance = runCatching { Appearance.valueOf(prefs.getString("appearance", null)!!) }.getOrDefault(Appearance.Automatic),
        reduceTransparency = prefs.getBoolean("reduceTransparency", false),
        wallpaper = WallpaperChoice.decode(prefs.getString("wallpaper", null)),
        applyWallpaperToSystem = prefs.getBoolean("applyWallpaperToSystem", true),
        hiddenApps = prefs.getStringSet("hiddenApps", emptySet())!!.toSet(),
    )

    fun update(transform: (LatteSettings) -> LatteSettings) {
        val s = transform(_settings.value)
        _settings.value = s
        prefs.edit {
            putString("grid", s.grid.name)
            putBoolean("showLabels", s.showLabels)
            putBoolean("largeIcons", s.largeIcons)
            putBoolean("searchPill", s.searchPill)
            putBoolean("newAppsToHome", s.newAppsToHome)
            putBoolean("badges", s.badges)
            putString("swipeDown", s.swipeDown.name)
            putString("appearance", s.appearance.name)
            putBoolean("reduceTransparency", s.reduceTransparency)
            putString("wallpaper", s.wallpaper.encode())
            putBoolean("applyWallpaperToSystem", s.applyWallpaperToSystem)
            putStringSet("hiddenApps", s.hiddenApps)
        }
    }
}
