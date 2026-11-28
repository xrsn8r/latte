package app.latte

import android.app.ActivityOptions
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.latte.data.AppEntry
import app.latte.data.AppItem
import app.latte.data.Badges
import app.latte.data.DefaultLayout
import app.latte.data.FolderItem
import app.latte.data.HomeItem
import app.latte.data.HomeLayout
import app.latte.data.LayoutOps
import app.latte.data.SwipeDownAction
import app.latte.ui.home.DragController
import app.latte.ui.settings.SettingsActivity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** An open folder. [id] is null for read-only App Library category folders. */
data class OpenFolder(val id: String?, val title: String, val anchor: Rect, val libraryApps: List<String>? = null)

sealed interface MenuTarget {
    data class Home(val item: HomeItem) : MenuTarget
    data class InFolder(val folderId: String, val appKey: String) : MenuTarget
    data class Library(val appKey: String) : MenuTarget
}

data class MenuRequest(val target: MenuTarget, val anchor: Rect)

data class AlertButton(val text: String, val style: Style = Style.Default, val action: () -> Unit = {}) {
    enum class Style { Default, Bold, Destructive }
}

data class AlertRequest(val title: String, val message: String? = null, val buttons: List<AlertButton>)

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val latte = application.latte
    val appRepo = latte.apps
    private val layoutRepo = latte.layout
    val settingsRepo = latte.settings
    val usageTracker = latte.usage

    val apps = appRepo.apps
    val appsByKey: StateFlow<Map<String, AppEntry>> =
        apps.map { list -> list.associateBy { it.key } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val layout = layoutRepo.layout
    val settings = settingsRepo.settings
    val wallpaper = latte.wallpaper.image
    val usage = usageTracker.scores
    val badges = Badges.counts

    // ---- Transient UI state -------------------------------------------------------------------

    var editMode by mutableStateOf(false)
        private set
    var folder by mutableStateOf<OpenFolder?>(null)
    var menu by mutableStateOf<MenuRequest?>(null)
    var spotlight by mutableStateOf(false)
    var librarySearch by mutableStateOf(false)
    var alert by mutableStateOf<AlertRequest?>(null)

    /** Folder whose title field should grab focus when opened (from "Rename"). */
    var renameFolderId by mutableStateOf<String?>(null)

    /** 0..1 visibility of each blurred overlay; drives the window-blur fallback. */
    val overlayProgress = mutableStateMapOf<String, Float>()

    /** 0..1 how far the App Library has slid in. */
    var libraryBlur by mutableFloatStateOf(0f)

    /** How strongly the window should blur the (unreadable) system wallpaper behind it. */
    val windowBlur: Float get() = maxOf(libraryBlur, overlayProgress.values.maxOrNull() ?: 0f)

    val drag = DragController(this, viewModelScope)

    private val _pageRequests = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val pageRequests = _pageRequests.asSharedFlow()

    fun requestPage(page: Int) {
        _pageRequests.tryEmit(page)
    }

    val capacity get() = settingsRepo.current.grid.capacity

    // ---- Edit mode ----------------------------------------------------------------------------

    fun enterEditMode() {
        menu = null
        editMode = true
    }

    fun exitEditMode() {
        editMode = false
        renameFolderId = null
        layoutRepo.update { LayoutOps.normalize(it, capacity) }
    }

    // ---- Launching ----------------------------------------------------------------------------

    fun launch(entry: AppEntry, bounds: Rect?, view: View?) {
        if (editMode) return
        val opts = if (bounds != null && view != null) {
            ActivityOptions.makeScaleUpAnimation(
                view, bounds.left.toInt(), bounds.top.toInt(), bounds.width.toInt(), bounds.height.toInt(),
            )
        } else null
        appRepo.launch(entry, bounds?.toAndroid(), opts?.toBundle())
        usageTracker.recordLaunch(entry.key)
        spotlight = false
        menu = null
    }

    fun launchShortcut(info: ShortcutInfo, bounds: Rect?, view: View?) {
        val opts = if (bounds != null && view != null) {
            ActivityOptions.makeScaleUpAnimation(view, bounds.left.toInt(), bounds.top.toInt(), bounds.width.toInt(), bounds.height.toInt())
        } else null
        appRepo.startShortcut(info, bounds?.toAndroid(), opts)
        menu = null
    }

    fun startActivity(intent: Intent) {
        runCatching { getApplication<Application>().startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { if (it !is ActivityNotFoundException) throw it }
    }

    fun openSettings() {
        menu = null
        startActivity(Intent(getApplication(), SettingsActivity::class.java))
    }

    // ---- Folders ------------------------------------------------------------------------------

    fun openFolder(item: FolderItem, anchor: Rect) {
        folder = OpenFolder(item.id, item.name, anchor)
    }

    fun openLibraryFolder(title: String, apps: List<String>, anchor: Rect) {
        folder = OpenFolder(null, title, anchor, apps)
    }

    fun renameFolder(id: String, name: String) {
        val clean = name.trim().ifEmpty { "Folder" }
        layoutRepo.update { LayoutOps.renameFolder(it, id, clean) }
    }

    // ---- Removing -----------------------------------------------------------------------------

    fun confirmRemove(item: HomeItem) {
        menu = null
        val byKey = appsByKey.value
        alert = when (item) {
            is AppItem -> {
                val entry = byKey[item.appKey]
                val name = entry?.label ?: "App"
                AlertRequest(
                    title = "Remove “$name”?",
                    message = "Removing from Home Screen will keep the app in your App Library.",
                    buttons = listOfNotNull(
                        entry?.let { AlertButton("Delete App", AlertButton.Style.Destructive) { startActivity(appRepo.uninstallIntent(it)) } },
                        AlertButton("Remove from Home Screen") { removeItem(item.id) },
                        AlertButton("Cancel", AlertButton.Style.Bold),
                    ),
                )
            }
            is FolderItem -> AlertRequest(
                title = "Remove “${item.name}”?",
                message = "The apps in this folder will be moved to your App Library.",
                buttons = listOf(
                    AlertButton("Remove from Home Screen", AlertButton.Style.Destructive) { removeItem(item.id) },
                    AlertButton("Cancel", AlertButton.Style.Bold),
                ),
            )
        }
    }

    fun confirmRemoveFromFolder(folderId: String, appKey: String) {
        menu = null
        val entry = appsByKey.value[appKey]
        alert = AlertRequest(
            title = "Remove “${entry?.label ?: "App"}”?",
            message = "Removing from Home Screen will keep the app in your App Library.",
            buttons = listOfNotNull(
                entry?.let { AlertButton("Delete App", AlertButton.Style.Destructive) { startActivity(appRepo.uninstallIntent(it)) } },
                AlertButton("Remove from Home Screen") {
                    layoutRepo.update { LayoutOps.normalize(LayoutOps.removeFromFolder(it, folderId, appKey), capacity) }
                },
                AlertButton("Cancel", AlertButton.Style.Bold),
            ),
        )
    }

    fun confirmDelete(entry: AppEntry) {
        menu = null
        alert = AlertRequest(
            title = "Delete “${entry.label}”?",
            message = "Deleting this app will also delete its data.",
            buttons = listOf(
                AlertButton("Delete", AlertButton.Style.Destructive) { startActivity(appRepo.uninstallIntent(entry)) },
                AlertButton("Cancel", AlertButton.Style.Bold),
            ),
        )
    }

    private fun removeItem(id: String) {
        layoutRepo.update { LayoutOps.normalize(LayoutOps.remove(it, id), capacity) }
    }

    fun isOnHome(appKey: String) = appKey in LayoutOps.allAppKeys(layout.value)

    fun addToHome(appKey: String) {
        menu = null
        if (isOnHome(appKey)) return
        layoutRepo.update { LayoutOps.append(it, listOf(appKey), capacity) }
    }

    fun hideApp(entry: AppEntry) {
        menu = null
        settingsRepo.update { it.copy(hiddenApps = it.hiddenApps + entry.key) }
    }

    fun commitLayout(next: HomeLayout) {
        layoutRepo.update { LayoutOps.normalize(next, capacity) }
    }

    fun folderName(keys: List<String>) = DefaultLayout.folderName(keys, appsByKey.value)

    // ---- System navigation --------------------------------------------------------------------

    /** Returns true if something was dismissed. */
    fun dismissTopmost(): Boolean {
        when {
            alert != null -> alert = null
            menu != null -> menu = null
            spotlight -> spotlight = false
            folder != null -> folder = null
            librarySearch -> librarySearch = false
            editMode -> exitEditMode()
            else -> return false
        }
        return true
    }

    /** Home button: peel back one layer, or return to the first page. */
    fun onHomePressed(wasVisible: Boolean) {
        if (!wasVisible) {
            alert = null; menu = null; spotlight = false; librarySearch = false
            if (editMode) exitEditMode()
            return
        }
        if (drag.session != null) return
        alert = null
        menu = null
        if (spotlight || folder != null || librarySearch || editMode) {
            spotlight = false
            folder = null
            librarySearch = false
            if (editMode) exitEditMode()
        } else {
            requestPage(0)
        }
    }

    fun onHidden() {
        drag.cancel()
        alert = null
        menu = null
        spotlight = false
        if (editMode) exitEditMode()
    }

    fun onSwipeDown(expandNotifications: () -> Unit) {
        if (settingsRepo.current.swipeDown == SwipeDownAction.Notifications) expandNotifications() else spotlight = true
    }
}

fun Rect.toAndroid() = android.graphics.Rect(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())
