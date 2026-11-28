package app.latte.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.latte.MenuRequest
import app.latte.MenuTarget
import app.latte.data.AppItem
import app.latte.data.FolderItem
import app.latte.data.HomeItem
import app.latte.ui.Glyphs
import app.latte.ui.LocalHaze
import app.latte.ui.LocalLook
import app.latte.ui.LocalMetrics
import app.latte.ui.LocalVm
import app.latte.ui.Materials
import app.latte.ui.components.AppIconImage
import app.latte.ui.components.BadgeBubble
import app.latte.ui.components.FolderIconView
import app.latte.ui.components.Glyph
import app.latte.ui.components.IconLabel
import app.latte.ui.components.RemoveBadge
import app.latte.ui.components.SquircleShape
import app.latte.ui.components.iconGestures
import app.latte.ui.components.jiggle
import app.latte.ui.frosted
import app.latte.ui.library.AppLibraryPage
import dev.chrisbanes.haze.hazeSource
import kotlin.math.abs

@Composable
fun HomeScreen(expandNotifications: () -> Unit) {
    val vm = LocalVm.current
    val m = LocalMetrics.current
    val dark = LocalLook.current.dark
    val haze = LocalHaze.current
    val layout by vm.layout.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val session = vm.drag.session

    val pages: List<List<Slot>> = if (session != null) {
        List(vm.drag.displayPageCount(session)) { vm.drag.pageSlots(session, it) }
    } else {
        layout.pages.map { page -> page.map { Slot.Item(it) } }
    }
    val dock: List<Slot> = if (session != null) vm.drag.dockSlots(session) else layout.dock.map { Slot.Item(it) }
    val homeCount = pages.size
    val pageCount = if (session != null) homeCount else homeCount + 1

    val pagerState = rememberPagerState(pageCount = { pageCount })

    LaunchedEffect(pagerState) {
        vm.pageRequests.collect { page ->
            if (page in 0 until pagerState.pageCount) pagerState.animateScrollToPage(page)
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { vm.drag.currentPage = it }
    }

    // How far the App Library has slid in. Read in draw/layout lambdas where possible so a swipe
    // doesn't recompose the whole home screen every frame.
    val dragging = session != null
    val libraryFraction = remember(pagerState, homeCount, dragging) {
        derivedStateOf {
            if (dragging) 0f
            else (pagerState.currentPage + pagerState.currentPageOffsetFraction - (homeCount - 1)).coerceIn(0f, 1f)
        }
    }
    val showLibraryBlur by remember { derivedStateOf { libraryFraction.value > 0.001f } }
    val onLibrary = pagerState.currentPage >= homeCount && session == null
    LaunchedEffect(libraryFraction) { snapshotFlow { libraryFraction.value }.collect { vm.libraryBlur = it } }
    LaunchedEffect(onLibrary) { if (!onLibrary) vm.librarySearch = false }

    Box(Modifier.fillMaxSize()) {
        // Progressive blur of the wallpaper as the App Library slides in.
        if (showLibraryBlur) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = libraryFraction.value }
                    .frosted(Materials.library(dark), wallpaperOnly = true),
            )
        }

        val swipeEnabled = !vm.editMode && !onLibrary
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(swipeEnabled) {
                    if (!swipeEnabled) return@pointerInput
                    var total = 0f
                    var fired = false
                    detectVerticalDragGestures(
                        onDragStart = { total = 0f; fired = false },
                        onVerticalDrag = { change, dy ->
                            total += dy
                            if (!fired && total > 64.dp.toPx()) {
                                fired = true
                                vm.onSwipeDown(expandNotifications)
                            }
                            change.consume()
                        },
                    )
                },
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize().hazeSource(haze, zIndex = 1f),
                userScrollEnabled = session == null,
                beyondViewportPageCount = 1,
                key = { if (it < homeCount) "home$it" else "library" },
            ) { page ->
                if (page < homeCount) {
                    HomePage(pages[page])
                } else {
                    AppLibraryPage(visible = pagerState.currentPage == page)
                }
            }
        }

        PageIndicator(
            pageCount = homeCount,
            current = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
            searchEnabled = settings.searchPill,
            showSearch = settings.searchPill && !pagerState.isScrollInProgress && !vm.editMode && session == null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = m.dockBottom + m.dockHeight)
                .height(m.indicatorHeight)
                .graphicsLayer { alpha = 1f - libraryFraction.value },
        )

        Dock(
            slots = dock,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .graphicsLayer {
                    alpha = 1f - libraryFraction.value
                    translationY = libraryFraction.value * (m.dockHeight + m.dockBottom).toPx()
                },
        )

        EditModeButtons()
    }
}

@Composable
private fun HomePage(slots: List<Slot>) {
    val vm = LocalVm.current
    val m = LocalMetrics.current
    val haptics = LocalHapticFeedback.current
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(vm.editMode) {
                detectTapGestures(
                    onTap = { if (vm.editMode) vm.exitEditMode() },
                    onLongPress = {
                        if (!vm.editMode) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            vm.enterEditMode()
                        }
                    },
                )
            },
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(m.columns),
            userScrollEnabled = false,
            modifier = Modifier
                .padding(top = m.gridTop, start = m.gridPadH, end = m.gridPadH)
                .fillMaxWidth()
                .height(m.gridHeight),
        ) {
            items(slots.take(m.capacity), key = { it.key }) { slot ->
                Box(
                    Modifier
                        .height(m.cellHeight)
                        .animateItem(fadeInSpec = null, fadeOutSpec = null),
                    contentAlignment = Alignment.Center,
                ) {
                    when (slot) {
                        is Slot.Item -> HomeItemCell(slot.item, showLabel = m.showLabels)
                        Slot.Placeholder -> PlaceholderCell(showLabel = m.showLabels)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceholderCell(showLabel: Boolean) {
    val vm = LocalVm.current
    val m = LocalMetrics.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(m.iconSize).onGloballyPositioned { vm.drag.placeholderRect = it.boundsInRoot() })
        if (showLabel) Spacer(Modifier.height(19.dp))
    }
}

/** An app or folder on the home screen or in the dock. */
@Composable
fun HomeItemCell(item: HomeItem, showLabel: Boolean) {
    val vm = LocalVm.current
    val m = LocalMetrics.current
    val view = LocalView.current
    val byKey by vm.appsByKey.collectAsStateWithLifecycle()
    val badges by vm.badges.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var pressed by remember { mutableStateOf(false) }
    val rect = remember { arrayOf(Rect.Zero) }

    val menu = vm.menu
    val liftedIntoMenu = menu != null && menu.target is MenuTarget.Home && menu.target.item.id == item.id
    val mergeTarget = vm.drag.mergeTargetId == item.id

    val label: String
    val badge: Int
    when (item) {
        is AppItem -> {
            val entry = byKey[item.appKey]
            label = entry?.label.orEmpty()
            badge = if (settings.badges && entry != null) badges[entry.packageName] ?: 0 else 0
        }
        is FolderItem -> {
            label = item.name
            badge = if (settings.badges) item.apps.sumOf { k -> byKey[k]?.let { badges[it.packageName] } ?: 0 } else 0
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .graphicsLayer { alpha = if (liftedIntoMenu) 0f else 1f }
            .iconGestures(
                key = item.id,
                editMode = vm.editMode,
                onPressedChange = { pressed = it },
                onTap = {
                    when (item) {
                        is AppItem -> byKey[item.appKey]?.let { vm.launch(it, rect[0], view) }
                        is FolderItem -> vm.openFolder(item, rect[0])
                    }
                },
                onLongPress = { vm.menu = MenuRequest(MenuTarget.Home(item), rect[0]) },
                onDragStart = { id, at -> vm.drag.startFromHome(item, id, at, at - rect[0].topLeft) },
            ),
    ) {
        Box(
            Modifier
                .size(m.iconSize)
                .onGloballyPositioned {
                    val r = it.boundsInRoot()
                    rect[0] = r
                    vm.drag.itemRects[item.id] = r
                }
                .jiggle(vm.editMode, item.id.hashCode()),
        ) {
            if (mergeTarget && item is AppItem) {
                Box(
                    Modifier
                        .size(m.iconSize)
                        .graphicsLayer { scaleX = 1.28f; scaleY = 1.28f }
                        .background(Color(0x66FFFFFF), SquircleShape),
                )
            }
            Box(Modifier.graphicsLayer { val s = if (mergeTarget && item is FolderItem) 1.15f else 1f; scaleX = s; scaleY = s }) {
                when (item) {
                    is AppItem -> AppIconImage(byKey[item.appKey], m.iconSize, dimmed = pressed)
                    is FolderItem -> FolderIconView(item.apps, m.iconSize, dimmed = pressed)
                }
            }
            if (badge > 0 && !vm.editMode) {
                BadgeBubble(badge, Modifier.align(Alignment.TopEnd).offset(x = 7.dp, y = (-7).dp))
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = vm.editMode && vm.drag.session == null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopStart).offset(x = (-7).dp, y = (-7).dp),
            ) {
                RemoveBadge(
                    Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        vm.confirmRemove(item)
                    },
                )
            }
        }
        if (showLabel) {
            Spacer(Modifier.height(5.dp))
            IconLabel(label, Modifier.width(m.cellWidth - 4.dp))
        }
    }
}

@Composable
private fun Dock(slots: List<Slot>, modifier: Modifier) {
    val vm = LocalVm.current
    val m = LocalMetrics.current
    val dark = LocalLook.current.dark
    val haze = LocalHaze.current
    Box(
        modifier
            .padding(start = m.dockSide, end = m.dockSide, bottom = m.dockBottom)
            .fillMaxWidth()
            .height(m.dockHeight)
            .hazeSource(haze, zIndex = 2f)
            .onGloballyPositioned { vm.drag.dockRect = it.boundsInRoot() },
    ) {
        Box(Modifier.fillMaxSize().frosted(Materials.dock(dark), RoundedCornerShape(31.dp), wallpaperOnly = true))
        Row(
            Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (slot in slots) {
                androidx.compose.runtime.key(slot.key) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        when (slot) {
                            is Slot.Item -> HomeItemCell(slot.item, showLabel = false)
                            Slot.Placeholder -> PlaceholderCell(showLabel = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PageIndicator(pageCount: Int, current: () -> Float, searchEnabled: Boolean, showSearch: Boolean, modifier: Modifier) {
    val vm = LocalVm.current
    val dark = LocalLook.current.dark
    if (!searchEnabled && pageCount <= 1) return
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Crossfade(targetState = showSearch || pageCount <= 1, label = "indicator") { search ->
            if (search) {
                Row(
                    Modifier
                        .frosted(Materials.pill(dark), CircleShape)
                        .clickable { vm.spotlight = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tint = if (dark) Color.White else Color(0xFF1C1C1E)
                    Glyph(Glyphs.Search, tint, 14.dp)
                    Spacer(Modifier.width(4.dp))
                    Text("Search", color = tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(pageCount) { i ->
                        Box(
                            Modifier
                                .size(7.dp)
                                .graphicsLayer { alpha = 0.38f + 0.62f * (1f - abs(current() - i)).coerceIn(0f, 1f) }
                                .background(Color.White, CircleShape),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.EditModeButtons() {
    val vm = LocalVm.current
    val m = LocalMetrics.current
    val dark = LocalLook.current.dark
    AnimatedVisibility(
        visible = vm.editMode && vm.drag.session == null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .padding(top = ((m.statusTop - 32.dp) / 2).coerceAtLeast(6.dp), start = 16.dp, end = 16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            EditPill("Customize", dark) { vm.openSettings() }
            EditPill("Done", dark) { vm.exitEditMode() }
        }
    }
}

@Composable
private fun EditPill(text: String, dark: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .frosted(Materials.pill(dark), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 7.dp),
    ) {
        Text(text, color = if (dark) Color.White else Color.Black, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}
