package app.latte.data

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val TAG = "LatteApps"

open class AppRepository(
    protected val context: Context,
    private val scope: CoroutineScope,
) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    /** Bumped whenever icons may have changed so UI can re-request them. */
    private val _iconGeneration = MutableStateFlow(0)
    val iconGeneration: StateFlow<Int> = _iconGeneration.asStateFlow()

    @Volatile
    private var infos: Map<String, LauncherActivityInfo> = emptyMap()

    private val density = context.resources.displayMetrics.density
    private val densityDpi = context.resources.displayMetrics.densityDpi

    /** Rendered at the largest size we display (large-icon mode) for crisp scaling. */
    private val iconPx = (78 * density).roundToInt()

    private val iconCache = object : LruCache<String, ImageBitmap>(
        (Runtime.getRuntime().maxMemory() / 1024 / 10).toInt(),
    ) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 / 1024
    }

    private var refreshJob: Job? = null

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = onChanged(packageName)
        override fun onPackageAdded(packageName: String, user: UserHandle) = onChanged(packageName)
        override fun onPackageChanged(packageName: String, user: UserHandle) = onChanged(packageName)
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            packageNames.forEach(::onChanged)
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            packageNames.forEach(::onChanged)
    }

    /** Call once after construction. */
    fun start() {
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        refresh()
    }

    private fun onChanged(packageName: String) {
        synchronized(iconCache) {
            iconCache.snapshot().keys.filter { it.contains(packageName) }.forEach { iconCache.remove(it) }
        }
        refresh(debounce = true)
    }

    fun refresh(debounce: Boolean = false) {
        refreshJob?.cancel()
        refreshJob = scope.launch(Dispatchers.IO) {
            if (debounce) delay(250)
            val list = runCatching { queryApps() }.getOrElse {
                Log.w(TAG, "App query failed", it)
                return@launch
            }
            _apps.value = list
            _loaded.value = true
            _iconGeneration.value++
        }
    }

    /** Lists launchable activities across profiles. Overridable for tests. */
    protected open fun queryApps(): List<AppEntry> {
        val (list, map) = queryLauncherApps()
        infos = map
        return list
    }

    /** The raw (unshaped) icon for [entry]. Overridable for tests. */
    protected open fun rawIcon(entry: AppEntry): Drawable? = infos[entry.key]?.getIcon(densityDpi)

    private fun queryLauncherApps(): Pair<List<AppEntry>, Map<String, LauncherActivityInfo>> {
        val map = HashMap<String, LauncherActivityInfo>()
        val list = ArrayList<AppEntry>()
        val selfHome = ComponentName(context, "app.latte.MainActivity")
        for (user in userManager.userProfiles) {
            val serial = userManager.getSerialNumberForUser(user)
            val activities = runCatching { launcherApps.getActivityList(null, user) }.getOrDefault(emptyList())
            for (info in activities) {
                if (info.componentName == selfHome) continue
                val key = "${info.componentName.flattenToShortString()}#$serial"
                val label = info.label?.toString()?.trim().orEmpty().ifEmpty { info.componentName.packageName }
                map[key] = info
                list += AppEntry(
                    key = key,
                    label = label,
                    packageName = info.componentName.packageName,
                    component = info.componentName,
                    user = user,
                    isWorkProfile = user != Process.myUserHandle(),
                    category = Categorizer.categorize(info.applicationInfo, info.componentName.packageName, label),
                    firstInstallTime = info.firstInstallTime,
                )
            }
        }
        list.sortWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
        return list to map
    }

    // ---- Icons -------------------------------------------------------------------------------

    fun cachedIcon(key: String): ImageBitmap? = synchronized(iconCache) { iconCache.get(key) }

    suspend fun icon(entry: AppEntry): ImageBitmap? {
        cachedIcon(entry.key)?.let { return it }
        return withContext(Dispatchers.Default) {
            val bitmap = runCatching {
                val raw: Drawable = rawIcon(entry) ?: return@runCatching null
                var bmp = IconRenderer.render(raw, iconPx)
                if (entry.isWorkProfile) {
                    val badged = context.packageManager.getUserBadgedIcon(BitmapDrawable(context.resources, bmp), entry.user)
                    bmp = drawableToBitmap(badged, iconPx)
                }
                bmp.asImageBitmap()
            }.getOrNull() ?: return@withContext null
            synchronized(iconCache) { iconCache.put(entry.key, bitmap) }
            bitmap
        }
    }

    private fun drawableToBitmap(d: Drawable, px: Int): android.graphics.Bitmap {
        if (d is BitmapDrawable && d.bitmap.width == px) return d.bitmap
        val bmp = androidx.core.graphics.createBitmap(px, px)
        val c = android.graphics.Canvas(bmp)
        d.setBounds(0, 0, px, px)
        d.draw(c)
        return bmp
    }

    // ---- Actions -----------------------------------------------------------------------------

    fun launch(entry: AppEntry, sourceBounds: Rect?, options: Bundle?) {
        runCatching { launcherApps.startMainActivity(entry.component, entry.user, sourceBounds, options) }
            .onFailure { Log.w(TAG, "Launch failed for ${entry.key}", it) }
    }

    fun openAppInfo(entry: AppEntry, sourceBounds: Rect?) {
        runCatching { launcherApps.startAppDetailsActivity(entry.component, entry.user, sourceBounds, null) }
    }

    fun uninstallIntent(entry: AppEntry): Intent =
        Intent(Intent.ACTION_DELETE, Uri.fromParts("package", entry.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun shareIntent(entry: AppEntry): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, entry.label)
            putExtra(Intent.EXTRA_TEXT, "https://play.google.com/store/apps/details?id=${entry.packageName}")
        }
        return Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    val canUseShortcuts: Boolean
        get() = runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)

    suspend fun shortcuts(entry: AppEntry): List<ShortcutInfo> = withContext(Dispatchers.IO) {
        if (!canUseShortcuts) return@withContext emptyList()
        runCatching {
            val q = LauncherApps.ShortcutQuery()
                .setPackage(entry.packageName)
                .setActivity(entry.component)
                .setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST,
                )
            launcherApps.getShortcuts(q, entry.user).orEmpty()
                .filter { it.isEnabled }
                .sortedWith(compareBy<ShortcutInfo> { if (it.isDeclaredInManifest) 0 else 1 }.thenBy { it.rank })
                .take(4)
        }.getOrDefault(emptyList())
    }

    suspend fun shortcutIcon(info: ShortcutInfo): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val d = launcherApps.getShortcutIconDrawable(info, densityDpi) ?: return@runCatching null
            val px = (28 * density).roundToInt()
            drawableToBitmap(d, px).asImageBitmap()
        }.getOrNull()
    }

    fun startShortcut(info: ShortcutInfo, sourceBounds: Rect?, options: ActivityOptions?) {
        runCatching { launcherApps.startShortcut(info, sourceBounds, options?.toBundle()) }
            .onFailure { Log.w(TAG, "Shortcut failed", it) }
    }
}
