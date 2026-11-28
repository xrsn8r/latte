package app.latte

import android.app.Application
import android.content.Context
import app.latte.data.AppRepository
import app.latte.data.LayoutRepository
import app.latte.data.SettingsRepository
import app.latte.data.UsageTracker
import app.latte.data.WallpaperRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

open class LatteApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var settings: SettingsRepository
        private set
    lateinit var apps: AppRepository
        private set
    lateinit var layout: LayoutRepository
        private set
    lateinit var usage: UsageTracker
        private set
    lateinit var wallpaper: WallpaperRepository
        private set

    protected open fun createAppRepository(): AppRepository = AppRepository(this, scope)

    override fun onCreate() {
        super.onCreate()
        settings = SettingsRepository(this)
        apps = createAppRepository().also { it.start() }
        layout = LayoutRepository(this, scope)
        usage = UsageTracker(this)
        wallpaper = WallpaperRepository(this, scope, settings)

        // Keep the saved layout in step with installs/uninstalls.
        scope.launch {
            combine(apps.apps, settings.settings.map { it.newAppsToHome to it.hiddenApps }.distinctUntilChanged()) { list, _ -> list }
                .collect { layout.sync(it, settings.current) }
        }
        // Re-paginate when the grid size changes.
        scope.launch {
            var last = settings.current.grid
            settings.settings.map { it.grid }.distinctUntilChanged().collect { grid ->
                if (grid != last) {
                    layout.update { app.latte.data.LayoutOps.reflow(it, grid.capacity) }
                    last = grid
                }
            }
        }
    }
}

val Context.latte: LatteApp get() = applicationContext as LatteApp
