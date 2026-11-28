package app.latte.ui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.latte.MenuRequest
import app.latte.MenuTarget
import app.latte.data.AppEntry
import app.latte.ui.Glyphs
import app.latte.ui.IosColors
import app.latte.ui.LocalLook
import app.latte.ui.LocalMetrics
import app.latte.ui.LocalVm
import app.latte.ui.Materials
import app.latte.ui.components.AppIconImage
import app.latte.ui.components.BadgeBubble
import app.latte.ui.components.Glyph
import app.latte.ui.components.iconGestures
import app.latte.ui.frosted
import kotlinx.coroutines.launch

private data class LibraryGroup(val title: String, val apps: List<AppEntry>, val cluster: Boolean = true)

@Composable
fun AppLibraryPage(visible: Boolean) {
    val vm = LocalVm.current
    val apps by vm.apps.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val shown = remember(apps, settings.hiddenApps) { apps.filter { it.key !in settings.hiddenApps } }
    Box(Modifier.fillMaxSize()) {
        if (vm.librarySearch && visible) LibrarySearch(shown) else LibraryGrid(shown)
    }
}

@Composable
private fun LibraryGrid(apps: List<AppEntry>) {
    val vm = LocalVm.current
    val m = LocalMetrics.current
    val dark = LocalLook.current.dark
    val usage by vm.usage.collectAsStateWithLifecycle()

    val groups = remember(apps, usage) {
        val score = { e: AppEntry -> usage[e.key] ?: 0f }
        val suggestions = apps.filter { score(it) > 0f }.sortedByDescending(score).take(4)
            .ifEmpty { apps.sortedByDescending { it.firstInstallTime }.take(4) }
        val recent = apps.sortedByDescending { it.firstInstallTime }.take(8)
        val categories = apps.groupBy { it.category }
            .map { (cat, list) -> LibraryGroup(cat.title, list.sortedWith(compareByDescending<AppEntry>(score).thenBy { it.label.lowercase() })) }
            .sortedWith(compareByDescending<LibraryGroup> { g -> g.apps.sumOf { score(it).toDouble() } }.thenByDescending { it.apps.size })
        buildList {
            if (suggestions.isNotEmpty()) add(LibraryGroup("Suggestions", suggestions, cluster = false))
            if (recent.isNotEmpty()) add(LibraryGroup("Recently Added", recent))
            addAll(categories)
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = m.statusTop + 70.dp, bottom = m.navBottom + 28.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(groups, key = { it.title }) { LibraryTile(it) }
        }
        // Search field, pinned.
        Row(
            Modifier
                .padding(top = m.statusTop + 12.dp, start = 22.dp, end = 22.dp)
                .fillMaxWidth()
                .height(40.dp)
                .frosted(Materials.pill(dark), RoundedCornerShape(12.dp))
                .clickable { vm.librarySearch = true }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            val tint = IosColors.secondaryLabel(dark)
            Glyph(Glyphs.Search, tint, 18.dp)
            Spacer(Modifier.width(6.dp))
            Text("App Library", color = tint, fontSize = 17.sp)
        }
    }
}

@Composable
private fun LibraryTile(group: LibraryGroup) {
    val vm = LocalVm.current
    val dark = LocalLook.current.dark
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(Materials.panelFill(dark), RoundedCornerShape(26.dp)),
        ) {
            val pad = maxWidth * 0.1f
            val gap = maxWidth * 0.08f
            val big = (maxWidth - pad * 2 - gap) / 2
            val useCluster = group.cluster && group.apps.size > 4
            Column(Modifier.padding(pad), verticalArrangement = Arrangement.spacedBy(gap)) {
                for (r in 0 until 2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (c in 0 until 2) {
                            val i = r * 2 + c
                            if (i == 3 && useCluster) {
                                Cluster(group, big)
                            } else {
                                val app = group.apps.getOrNull(i)
                                if (app != null) LibraryIcon(app, big) else Spacer(Modifier.size(big))
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            group.title,
            color = IosColors.label(dark),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Cluster(group: LibraryGroup, size: Dp) {
    val vm = LocalVm.current
    val rect = remember { arrayOf(Rect.Zero) }
    val gap = size * 0.1f
    val mini = (size - gap) / 2
    Column(
        Modifier
            .size(size)
            .onGloballyPositioned { rect[0] = it.boundsInRoot() }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                vm.openLibraryFolder(group.title, group.apps.map { it.key }, rect[0])
            },
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        for (r in 0 until 2) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (c in 0 until 2) {
                    val app = group.apps.getOrNull(3 + r * 2 + c)
                    if (app != null) AppIconImage(app, mini) else Spacer(Modifier.size(mini))
                }
            }
        }
    }
}

/** App icon inside the App Library: tap to open, hold for the menu, hold-and-drag to place on Home. */
@Composable
fun LibraryIcon(app: AppEntry, size: Dp, modifier: Modifier = Modifier) {
    val vm = LocalVm.current
    val view = LocalView.current
    val badges by vm.badges.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var pressed by remember { mutableStateOf(false) }
    val rect = remember { arrayOf(Rect.Zero) }
    val menu = vm.menu
    val lifted = menu != null && menu.target is MenuTarget.Library && menu.target.appKey == app.key && menu.anchor == rect[0]
    Box(
        modifier
            .size(size)
            .onGloballyPositioned { rect[0] = it.boundsInRoot() }
            .graphicsLayer { alpha = if (lifted) 0f else 1f }
            .iconGestures(
                key = app.key,
                editMode = false,
                onPressedChange = { pressed = it },
                onTap = { vm.launch(app, rect[0], view) },
                onLongPress = { vm.menu = MenuRequest(MenuTarget.Library(app.key), rect[0]) },
                onDragStart = { id, at -> vm.drag.startFromLibrary(app.key, id, at, at - rect[0].topLeft) },
            ),
    ) {
        AppIconImage(app, size, dimmed = pressed)
        val badge = if (settings.badges) badges[app.packageName] ?: 0 else 0
        if (badge > 0) BadgeBubble(badge, Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibrarySearch(apps: List<AppEntry>) {
    val vm = LocalVm.current
    val m = LocalMetrics.current
    val dark = LocalLook.current.dark
    val view = LocalView.current
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var query by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val labelColor = IosColors.label(dark)

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val filtered = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }
    val sections = remember(filtered) {
        filtered.groupBy { e -> e.label.firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' } ?: '#' }
            .toSortedMap(compareBy { if (it == '#') '{' else it })
    }
    // Index of each section header in the flattened list.
    val headerIndex = remember(sections) {
        var i = 0
        sections.map { (letter, list) -> (letter to i).also { i += list.size + 1 } }.toMap()
    }

    Column(Modifier.fillMaxSize().padding(top = m.statusTop + 12.dp).imePadding()) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .frosted(Materials.pill(dark), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(Glyphs.Search, IosColors.secondaryLabel(dark), 18.dp)
                Spacer(Modifier.width(6.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("App Library", color = IosColors.secondaryLabel(dark), fontSize = 17.sp)
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = labelColor, fontSize = 17.sp),
                        cursorBrush = SolidColor(IosColors.blue(dark)),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { filtered.firstOrNull()?.let { vm.launch(it, null, view) } }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
            }
            Text(
                "Cancel",
                color = IosColors.blue(dark),
                fontSize = 17.sp,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .clickable {
                        keyboard?.hide()
                        focusManager.clearFocus()
                        vm.librarySearch = false
                    },
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f)) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 30.dp, bottom = m.navBottom + 16.dp)) {
                sections.forEach { (letter, list) ->
                    stickyHeader(key = "h$letter") {
                        // Same frosted wallpaper as the page, so rows slide cleanly under the header.
                        Text(
                            letter.toString(),
                            color = IosColors.secondaryLabel(dark),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .fillMaxWidth()
                                .frosted(Materials.library(dark), wallpaperOnly = true)
                                .padding(vertical = 6.dp),
                        )
                    }
                    items(list, key = { it.key }) { app ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LibraryIcon(app, 42.dp)
                            Spacer(Modifier.width(14.dp))
                            Text(
                                app.label,
                                color = labelColor,
                                fontSize = 17.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                        vm.launch(app, null, view)
                                    },
                            )
                        }
                    }
                }
            }
            if (query.isBlank() && sections.size > 1) {
                val letters = sections.keys.toList()
                AlphabetIndex(letters, Modifier.align(Alignment.CenterEnd)) { letter ->
                    headerIndex[letter]?.let { scope.launch { listState.scrollToItem(it) } }
                }
            }
        }
    }
}

@Composable
private fun AlphabetIndex(letters: List<Char>, modifier: Modifier, onSelect: (Char) -> Unit) {
    val dark = LocalLook.current.dark
    var height by remember { mutableStateOf(1f) }
    fun pick(y: Float) {
        val i = (y / height * letters.size).toInt().coerceIn(0, letters.lastIndex)
        onSelect(letters[i])
    }
    Column(
        modifier
            .width(24.dp)
            .fillMaxHeight(0.8f)
            .onGloballyPositioned { height = it.size.height.toFloat().coerceAtLeast(1f) }
            .pointerInput(letters) { detectTapGestures { pick(it.y) } }
            .pointerInput(letters) { detectVerticalDragGestures { change, _ -> pick(change.position.y); change.consume() } },
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        letters.forEach {
            Text(it.toString(), color = IosColors.blue(dark), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
