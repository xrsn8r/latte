package app.latte.ui.settings

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.latte.AlertButton
import app.latte.AlertRequest
import app.latte.data.Appearance
import app.latte.data.Badges
import app.latte.data.GridSize
import app.latte.data.LatteSettings
import app.latte.data.SwipeDownAction
import app.latte.data.WallpaperChoice
import app.latte.data.WallpaperPresets
import app.latte.data.drawPreset
import app.latte.latte
import app.latte.ui.Glyphs
import app.latte.ui.LatteLook
import app.latte.ui.BlurMode
import app.latte.ui.LocalLook
import app.latte.ui.overlay.IosAlertCard
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent { SettingsApp(onClose = ::finish) }
    }
}

private enum class Page { Main, Wallpaper, HiddenApps }

@Composable
private fun SettingsApp(onClose: () -> Unit) {
    val context = LocalContext.current
    val latte = context.latte
    val settings by latte.settings.settings.collectAsStateWithLifecycle()
    val dark = when (settings.appearance) {
        Appearance.Automatic -> isSystemInDarkTheme()
        Appearance.Light -> false
        Appearance.Dark -> true
    }
    val colors = ListColors.of(dark)
    var page by remember { mutableStateOf(Page.Main) }
    var alert by remember { mutableStateOf<AlertRequest?>(null) }

    BackHandler {
        when {
            alert != null -> alert = null
            page != Page.Main -> page = Page.Main
            else -> onClose()
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalLook provides LatteLook(dark, BlurMode.Off)) {
        Box(Modifier.fillMaxSize().background(colors.background)) {
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val forward = targetState != Page.Main
                    (slideInHorizontally(tween(320)) { if (forward) it else -it / 3 }) togetherWith
                        (slideOutHorizontally(tween(320)) { if (forward) -it / 3 else it })
                },
                label = "page",
            ) { p ->
                Box(Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.systemBars)) {
                    when (p) {
                        Page.Main -> MainPage(colors, settings, onNavigate = { page = it }, onAlert = { alert = it })
                        Page.Wallpaper -> WallpaperPage(colors, settings) { page = Page.Main }
                        Page.HiddenApps -> HiddenAppsPage(colors, settings) { page = Page.Main }
                    }
                }
            }
            alert?.let { req ->
                Box(Modifier.fillMaxSize().background(Color(0x47000000)).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
                    IosAlertCard(req) { b -> alert = null; b.action() }
                }
            }
        }
    }
}

@Composable
private fun rememberIsDefaultLauncher(): Boolean {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var isDefault by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val pkg = context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
            isDefault = pkg == context.packageName
        }
    }
    return isDefault
}

@Composable
private fun rememberResumeTick(): Int {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { tick++ } }
    return tick
}

@Composable
private fun MainPage(colors: ListColors, s: LatteSettings, onNavigate: (Page) -> Unit, onAlert: (AlertRequest) -> Unit) {
    val context = LocalContext.current
    val latte = context.latte
    val isDefault = rememberIsDefaultLauncher()
    val tick = rememberResumeTick()
    val badgeAccess = remember(tick) { Badges.isAccessGranted(context) }
    val update: ((LatteSettings) -> LatteSettings) -> Unit = { latte.settings.update(it) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        LargeTitle("Latte", colors)

        Section(colors, footer = if (isDefault) null else "Make Latte your Home app so the Home button brings you here.") {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                val icon by produceState<ImageBitmap?>(null) {
                    value = runCatching { context.packageManager.getApplicationIcon(context.packageName).toBitmap(160, 160).asImageBitmap() }.getOrNull()
                }
                icon?.let { Image(it, null, Modifier.size(58.dp).clip(RoundedCornerShape(13.dp))) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Latte", color = colors.label, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (isDefault) "Your Home app" else "Not your Home app yet", color = colors.secondary, fontSize = 14.sp)
                }
            }
            if (!isDefault) {
                Separator(colors)
                ListRow(colors, "Set as Default Home App", titleColor = colors.tint, onClick = {
                    var requested = false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val rm = context.getSystemService(RoleManager::class.java)
                        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                            roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
                            requested = true
                        }
                    }
                    if (!requested) runCatching { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
                })
            }
        }

        Section(colors, header = "Home Screen") {
            ListRow(colors, "Wallpaper", icon = { SettingsIcon(Glyphs.Photo, Color(0xFF32ADE6)) }, chevron = true, onClick = { onNavigate(Page.Wallpaper) })
            Separator(colors, 59)
            ListRow(colors, "Hidden Apps", value = s.hiddenApps.size.takeIf { it > 0 }?.toString(), icon = { SettingsIcon(Glyphs.Hide, Color(0xFF8E8E93)) }, chevron = true, onClick = { onNavigate(Page.HiddenApps) })
        }

        Section(colors, header = "Layout") {
            GridSize.entries.forEachIndexed { i, g ->
                if (i > 0) Separator(colors)
                ListRow(colors, g.label + if (g == GridSize.G4x6) "  (Default)" else "", checked = s.grid == g, onClick = { update { it.copy(grid = g) } })
            }
        }

        Section(colors, header = "Icons") {
            ToggleRow(colors, "Show App Names", s.showLabels && !s.largeIcons) { v -> update { it.copy(showLabels = v, largeIcons = if (v) false else it.largeIcons) } }
            Separator(colors)
            ToggleRow(colors, "Large Icons", s.largeIcons) { v -> update { it.copy(largeIcons = v) } }
            Separator(colors)
            ToggleRow(colors, "Search Button on Home Screen", s.searchPill) { v -> update { it.copy(searchPill = v) } }
        }

        Section(colors, header = "Newly Downloaded Apps") {
            ListRow(colors, "Add to Home Screen", checked = s.newAppsToHome, onClick = { update { it.copy(newAppsToHome = true) } })
            Separator(colors)
            ListRow(colors, "App Library Only", checked = !s.newAppsToHome, onClick = { update { it.copy(newAppsToHome = false) } })
        }

        Section(
            colors,
            header = "Notification Badges",
            footer = if (badgeAccess) null else "Latte needs notification access to count unread notifications for badges.",
        ) {
            ToggleRow(colors, "Show Badges", s.badges) { v -> update { it.copy(badges = v) } }
            if (!badgeAccess) {
                Separator(colors)
                ListRow(colors, "Allow Notification Access", titleColor = colors.tint, chevron = true, onClick = {
                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                            Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                            ComponentName(context, app.latte.data.LatteNotificationListener::class.java).flattenToString(),
                        )
                    } else Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    runCatching { context.startActivity(intent) }.onFailure {
                        runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                    }
                })
            }
        }

        Section(colors, header = "Swipe Down on Home Screen") {
            ListRow(colors, "Search", checked = s.swipeDown == SwipeDownAction.Spotlight, onClick = { update { it.copy(swipeDown = SwipeDownAction.Spotlight) } })
            Separator(colors)
            ListRow(colors, "Notifications", checked = s.swipeDown == SwipeDownAction.Notifications, onClick = { update { it.copy(swipeDown = SwipeDownAction.Notifications) } })
        }

        Section(colors, header = "Appearance", footer = "Reduce Transparency replaces blur with solid backgrounds.") {
            Appearance.entries.forEachIndexed { i, a ->
                if (i > 0) Separator(colors)
                ListRow(colors, a.name, checked = s.appearance == a, onClick = { update { it.copy(appearance = a) } })
            }
            Separator(colors)
            ToggleRow(colors, "Reduce Transparency", s.reduceTransparency) { v -> update { it.copy(reduceTransparency = v) } }
        }

        Section(colors) {
            ListRow(colors, "Reset Home Screen Layout", titleColor = colors.destructive, onClick = {
                onAlert(
                    AlertRequest(
                        title = "Reset Home Screen?",
                        message = "Your Home Screen will return to its original layout. Your apps stay in the App Library.",
                        buttons = listOf(
                            AlertButton("Cancel"),
                            AlertButton("Reset", AlertButton.Style.Destructive) {
                                latte.layout.reset(latte.apps.apps.value, latte.settings.current)
                            },
                        ),
                    ),
                )
            })
        }

        Text(
            "Latte ${runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""}",
            color = colors.secondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp),
        )
    }
}

@Composable
private fun WallpaperPage(colors: ListColors, s: LatteSettings, onBack: () -> Unit) {
    val context = LocalContext.current
    val latte = context.latte
    val scope = rememberCoroutineScope()
    val tick = rememberResumeTick()
    val canRead = remember(tick, s.wallpaper) { latte.wallpaper.canReadSystemWallpaper }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { latte.wallpaper.setPhoto(uri) }
    }

    Column(Modifier.fillMaxSize()) {
        NavBar(colors, "Wallpaper", "Latte", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(20.dp))
            Section(colors, header = "Collection") {
                LazyRow(
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(WallpaperPresets.all, key = { it.id }) { preset ->
                        val selected = s.wallpaper == WallpaperChoice.Preset(preset.id)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Canvas(
                                Modifier
                                    .width(84.dp)
                                    .aspectRatio(9f / 19.5f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(if (selected) 3.dp else 0.dp, if (selected) colors.tint else Color.Transparent, RoundedCornerShape(14.dp))
                                    .clickable { scope.launch { latte.wallpaper.setPreset(preset) } },
                            ) { drawPreset(preset) }
                            Spacer(Modifier.height(6.dp))
                            Text(preset.name, color = if (selected) colors.tint else colors.label, fontSize = 13.sp)
                        }
                    }
                }
            }
            Section(
                colors,
                footer = "When on, wallpapers you choose here are also applied to the Lock Screen and to Android.",
            ) {
                ListRow(colors, "Choose a Photo…", titleColor = colors.tint, checked = s.wallpaper == WallpaperChoice.Photo, onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                })
                Separator(colors)
                ListRow(colors, "Use System Wallpaper", checked = s.wallpaper == WallpaperChoice.System, onClick = { latte.wallpaper.useSystem() })
                Separator(colors)
                ToggleRow(colors, "Also Set Lock Screen", s.applyWallpaperToSystem) { v -> latte.settings.update { it.copy(applyWallpaperToSystem = v) } }
            }
            if (s.wallpaper == WallpaperChoice.System && !canRead) {
                Section(
                    colors,
                    header = "Blur",
                    footer = "Android doesn't let apps read your system wallpaper, so Latte can't blur it behind the dock and folders " +
                        "(full-screen blur still works where your device supports it). Pick a wallpaper here for the full effect" +
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ", or allow file access so Latte can read the system wallpaper." else ".",
                ) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
                        ListRow(colors, "Allow Wallpaper Access", titleColor = colors.tint, chevron = true, onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")),
                                )
                            }
                        })
                    } else {
                        ListRow(colors, "Reload Wallpaper", titleColor = colors.tint, onClick = { latte.wallpaper.reload() })
                    }
                }
            }
        }
    }
    LaunchedEffect(tick) { if (s.wallpaper == WallpaperChoice.System) latte.wallpaper.reload() }
}

@Composable
private fun HiddenAppsPage(colors: ListColors, s: LatteSettings, onBack: () -> Unit) {
    val context = LocalContext.current
    val latte = context.latte
    val apps by latte.apps.apps.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        NavBar(colors, "Hidden Apps", "Latte", onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 20.dp, bottom = 24.dp)) {
            item {
                Section(colors, footer = "Hidden apps don't appear in the App Library or Search. They stay installed.") {
                    apps.forEachIndexed { i, app ->
                        if (i > 0) Separator(colors, 59)
                        val hidden = app.key in s.hiddenApps
                        ToggleRow(colors, app.label, hidden, icon = { SmallAppIcon(app) }) { v ->
                            latte.settings.update { it.copy(hiddenApps = if (v) it.hiddenApps + app.key else it.hiddenApps - app.key) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallAppIcon(app: app.latte.data.AppEntry) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(context.latte.apps.cachedIcon(app.key), app.key) { value = context.latte.apps.icon(app) }
    Box(Modifier.size(29.dp)) {
        icon?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
    }
}
