package app.latte.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

class LayoutRepository(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    @Serializable
    private data class Stored(val layout: HomeLayout, val knownApps: Set<String> = emptySet())

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val file = File(context.filesDir, "home_layout.json")
    private val ioLock = Mutex()
    private var saveJob: Job? = null

    private var knownApps: Set<String> = emptySet()
    private var initialized = false

    private val _layout = MutableStateFlow(HomeLayout())
    val layout: StateFlow<HomeLayout> = _layout.asStateFlow()

    init {
        runCatching {
            if (file.exists()) {
                val stored = json.decodeFromString<Stored>(file.readText())
                _layout.value = stored.layout
                knownApps = stored.knownApps
                initialized = true
            }
        }.onFailure { Log.w("LatteLayout", "Could not read layout, starting fresh", it) }
    }

    fun update(transform: (HomeLayout) -> HomeLayout) {
        val next = transform(_layout.value)
        if (next == _layout.value) return
        _layout.value = next
        scheduleSave()
    }

    /** Reconciles the saved layout with the installed apps. Call whenever the app list changes. */
    fun sync(apps: List<AppEntry>, settings: LatteSettings) {
        if (apps.isEmpty()) return
        val installed = apps.mapTo(HashSet()) { it.key }
        val capacity = settings.grid.capacity
        if (!initialized) {
            _layout.value = DefaultLayout.build(context, apps, capacity)
            knownApps = installed
            initialized = true
            scheduleSave()
            return
        }
        val newKeys = apps.filter { it.key !in knownApps && it.key !in settings.hiddenApps }.map { it.key }
        // Hidden apps leave the Home Screen as well as the App Library.
        var next = LayoutOps.prune(_layout.value, installed - settings.hiddenApps, capacity)
        if (settings.newAppsToHome) next = LayoutOps.append(next, newKeys, capacity)
        val knownChanged = knownApps != installed
        knownApps = installed
        if (next != _layout.value || knownChanged) {
            _layout.value = next
            scheduleSave()
        }
    }

    fun reset(apps: List<AppEntry>, settings: LatteSettings) {
        _layout.value = DefaultLayout.build(context, apps, settings.grid.capacity)
        knownApps = apps.mapTo(HashSet()) { it.key }
        initialized = true
        scheduleSave()
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch(Dispatchers.IO) {
            delay(300)
            val text = json.encodeToString(Stored(_layout.value, knownApps))
            ioLock.withLock {
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(text)
                tmp.renameTo(file)
            }
        }
    }
}
