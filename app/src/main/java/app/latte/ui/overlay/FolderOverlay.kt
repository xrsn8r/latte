package app.latte.ui.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.latte.MenuRequest
import app.latte.MenuTarget
import app.latte.OpenFolder
import app.latte.data.FolderItem
import app.latte.data.LayoutOps
import app.latte.ui.LocalLook
import app.latte.ui.LocalMetrics
import app.latte.ui.LocalVm
import app.latte.ui.Materials
import app.latte.ui.components.AppIconImage
import app.latte.ui.components.BadgeBubble
import app.latte.ui.components.IconLabel
import app.latte.ui.components.RemoveBadge
import app.latte.ui.components.iconGestures
import app.latte.ui.components.jiggle
import app.latte.ui.frosted
import app.latte.ui.home.FolderGrid
import app.latte.ui.rememberLingering

@Composable
fun FolderOverlay() {
    val vm = LocalVm.current
    val (open, progress) = rememberLingering(vm.folder)
    SideEffect { vm.overlayProgress["folder"] = progress }
    if (open != null) FolderContent(open, progress)
}

@Composable
private fun FolderContent(open: OpenFolder, p: Float) {
    val vm = LocalVm.current
    val m = LocalMetrics.current
    val dark = LocalLook.current.dark
    val density = LocalDensity.current
    val layout by vm.layout.collectAsStateWithLifecycle()
    val session = vm.drag.session
    val isActive = vm.folder?.id == open.id && vm.folder != null
    val library = open.libraryApps != null

    val folderItem = open.id?.let { LayoutOps.find(layout, it) as? FolderItem }
    val apps: List<String?> = when {
        open.libraryApps != null -> open.libraryApps
        session != null && open.id != null && session.fromFolderId == open.id -> vm.drag.folderSlots(session, open.id)
        else -> folderItem?.apps.orEmpty()
    }
    if (open.id != null && folderItem == null && session == null) {
        LaunchedEffect(Unit) { if (vm.folder?.id == open.id) vm.folder = null }
    }

    val columns = 3
    val rows = if (library) 4 else 3
    val perPage = columns * rows
    val panelWidth = min(m.width - 72.dp, 330.dp)
    val pad = 16.dp
    val cellW = (panelWidth - pad * 2) / columns
    val cellH = cellW * 1.06f
    val pageCount = maxOf(1, (apps.size + perPage - 1) / perPage)
    val panelHeight = cellH * rows + pad * 2 + if (pageCount > 1) 18.dp else 0.dp
    val panelTop = (m.height - panelHeight) / 2 - 10.dp
    val panelLeft = (m.width - panelWidth) / 2

    // Zoom from the folder icon.
    val anchor = open.anchor
    val panelCenterX = with(density) { (panelLeft + panelWidth / 2).toPx() }
    val panelCenterY = with(density) { (panelTop + panelHeight / 2).toPx() }
    val panelWidthPx = with(density) { panelWidth.toPx() }
    val startScale = if (anchor.width > 0f) anchor.width / panelWidthPx else 0.2f

    fun close() {
        if (vm.folder?.id == open.id) vm.folder = null
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = p }
                .frosted(Materials.overlay(dark))
                .pointerInput(Unit) { detectTapGestures { close() } },
        )

        // Title (editable in jiggle mode).
        Box(
            Modifier
                .offset(y = panelTop - 64.dp)
                .fillMaxWidth()
                .padding(horizontal = 40.dp)
                .graphicsLayer { alpha = p },
            contentAlignment = Alignment.Center,
        ) {
            if (!library && vm.editMode && folderItem != null) {
                FolderTitleField(folderItem)
            } else {
                Text(
                    text = folderItem?.name ?: open.title,
                    color = Color.White,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }

        val pagerState = rememberPagerState(pageCount = { pageCount })
        Column(
            Modifier
                .offset(x = panelLeft, y = panelTop)
                .size(panelWidth, panelHeight)
                .graphicsLayer {
                    val s = lerp(startScale, 1f, p)
                    scaleX = s
                    scaleY = s
                    translationX = (anchor.center.x - panelCenterX) * (1f - p)
                    translationY = (anchor.center.y - panelCenterY) * (1f - p)
                    alpha = (p * 2f).coerceAtMost(1f)
                }
                .background(Materials.panelFill(dark), RoundedCornerShape(38.dp))
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.padding(pad).height(cellH * rows),
                userScrollEnabled = session == null,
            ) { page ->
                val chunk = apps.drop(page * perPage).take(perPage)
                Column(
                    Modifier
                        .fillMaxSize()
                        .onGloballyPositioned {
                            if (isActive && open.id != null && page == pagerState.currentPage) {
                                vm.drag.folderGrid = FolderGrid(open.id, it.boundsInRoot(), columns, rows, page * perPage)
                            }
                        },
                ) {
                    for (r in 0 until rows) {
                        Row {
                            for (c in 0 until columns) {
                                Box(Modifier.size(cellW, cellH), contentAlignment = Alignment.TopCenter) {
                                    val i = r * columns + c
                                    if (i < chunk.size) {
                                        val key = chunk[i]
                                        if (key == null) {
                                            Box(
                                                Modifier
                                                    .padding(top = 6.dp)
                                                    .size(m.iconSize)
                                                    .onGloballyPositioned { vm.drag.placeholderRect = it.boundsInRoot() },
                                            )
                                        } else {
                                            FolderAppCell(key, open, cellW)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (pageCount > 1) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    repeat(pageCount) { i ->
                        Box(
                            Modifier
                                .padding(horizontal = 4.dp)
                                .size(6.dp)
                                .background(Color.White.copy(alpha = if (i == pagerState.currentPage) 1f else 0.4f), CircleShape),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderTitleField(folder: FolderItem) {
    val vm = LocalVm.current
    val dark = LocalLook.current.dark
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var text by remember(folder.id) { mutableStateOf(folder.name) }
    LaunchedEffect(vm.renameFolderId) {
        if (vm.renameFolderId == folder.id) {
            runCatching { focus.requestFocus() }
            vm.renameFolderId = null
        }
    }
    BasicTextField(
        value = text,
        onValueChange = {
            text = it
            if (it.isNotBlank()) vm.renameFolder(folder.id, it)
        },
        singleLine = true,
        textStyle = TextStyle(color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = Modifier
            .fillMaxWidth()
            .frosted(Materials.pill(dark), RoundedCornerShape(14.dp))
            .padding(vertical = 8.dp, horizontal = 12.dp)
            .focusRequester(focus),
    )
}

@Composable
private fun FolderAppCell(key: String, open: OpenFolder, cellW: Dp) {
    val vm = LocalVm.current
    val m = LocalMetrics.current
    val view = LocalView.current
    val byKey by vm.appsByKey.collectAsStateWithLifecycle()
    val badges by vm.badges.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val entry = byKey[key] ?: return
    var pressed by remember { mutableStateOf(false) }
    val rect = remember { arrayOf(Rect.Zero) }
    val library = open.id == null
    val editMode = vm.editMode && !library
    val menu = vm.menu
    val lifted = menu != null && when (val t = menu.target) {
        is MenuTarget.InFolder -> t.appKey == key
        is MenuTarget.Library -> t.appKey == key && library
        else -> false
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .padding(top = 6.dp)
            .graphicsLayer { alpha = if (lifted) 0f else 1f }
            .iconGestures(
                key = key,
                editMode = editMode,
                onPressedChange = { pressed = it },
                onTap = { vm.launch(entry, rect[0], view) },
                onLongPress = {
                    vm.menu = MenuRequest(
                        if (open.id != null) MenuTarget.InFolder(open.id, key) else MenuTarget.Library(key),
                        rect[0],
                    )
                },
                onDragStart = { id, at ->
                    val grab = at - rect[0].topLeft
                    if (open.id != null) vm.drag.startFromFolder(open.id, key, id, at, grab)
                    else vm.drag.startFromLibrary(key, id, at, grab)
                },
            ),
    ) {
        Box(
            Modifier
                .size(m.iconSize)
                .onGloballyPositioned { rect[0] = it.boundsInRoot() }
                .jiggle(editMode, key.hashCode()),
        ) {
            AppIconImage(entry, m.iconSize, dimmed = pressed)
            val badge = if (settings.badges) badges[entry.packageName] ?: 0 else 0
            if (badge > 0 && !editMode) BadgeBubble(badge, Modifier.align(Alignment.TopEnd).offset(x = 7.dp, y = (-7).dp))
            if (editMode && vm.drag.session == null && open.id != null) {
                RemoveBadge(
                    Modifier
                        .align(Alignment.TopStart)
                        .offset(x = (-7).dp, y = (-7).dp)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            vm.confirmRemoveFromFolder(open.id, key)
                        },
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        IconLabel(entry.label, Modifier.width(cellW - 6.dp))
    }
}
