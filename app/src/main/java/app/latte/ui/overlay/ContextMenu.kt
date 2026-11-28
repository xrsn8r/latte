package app.latte.ui.overlay

import android.content.pm.ShortcutInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.latte.MenuRequest
import app.latte.MenuTarget
import app.latte.data.AppEntry
import app.latte.data.AppItem
import app.latte.data.FolderItem
import app.latte.ui.Glyphs
import app.latte.ui.IosColors
import app.latte.ui.LocalLook
import app.latte.ui.LocalMetrics
import app.latte.ui.LocalVm
import app.latte.ui.Materials
import app.latte.ui.components.AppIconImage
import app.latte.ui.components.FolderIconView
import app.latte.ui.components.Glyph
import app.latte.ui.frosted
import app.latte.ui.rememberLingering

private data class MenuEntry(
    val title: String,
    val glyph: ImageVector? = null,
    val image: ImageBitmap? = null,
    val destructive: Boolean = false,
    val action: () -> Unit,
)

@Composable
fun ContextMenuOverlay() {
    val vm = LocalVm.current
    val (req, progress) = rememberLingering(vm.menu)
    SideEffect { vm.overlayProgress["menu"] = progress }
    if (req != null) MenuContent(req, progress)
}

@Composable
private fun MenuContent(req: MenuRequest, p: Float) {
    val vm = LocalVm.current
    val m = LocalMetrics.current
    val dark = LocalLook.current.dark
    val view = LocalView.current
    val density = LocalDensity.current
    val byKey by vm.appsByKey.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()

    val appKey: String? = when (val t = req.target) {
        is MenuTarget.Home -> (t.item as? AppItem)?.appKey
        is MenuTarget.InFolder -> t.appKey
        is MenuTarget.Library -> t.appKey
    }
    val entry: AppEntry? = appKey?.let { byKey[it] }
    val shortcuts by produceState(emptyList<Pair<ShortcutInfo, ImageBitmap?>>(), entry?.key) {
        value = entry?.let { e -> vm.appRepo.shortcuts(e).map { it to vm.appRepo.shortcutIcon(it) } }.orEmpty()
    }

    val sections: List<List<MenuEntry>> = buildList {
        if (shortcuts.isNotEmpty()) {
            add(shortcuts.map { (info, icon) ->
                MenuEntry(info.shortLabel?.toString() ?: info.`package`, image = icon) { vm.launchShortcut(info, req.anchor, view) }
            })
        }
        when (val t = req.target) {
            is MenuTarget.Home -> when (val item = t.item) {
                is AppItem -> {
                    if (entry != null) {
                        add(listOf(
                            MenuEntry("Share App", Glyphs.Share) { vm.menu = null; vm.startActivity(vm.appRepo.shareIntent(entry)) },
                            MenuEntry("Edit Home Screen", Glyphs.Apps) { vm.enterEditMode() },
                            MenuEntry("App Info", Glyphs.Info) { vm.menu = null; vm.appRepo.openAppInfo(entry, null) },
                        ))
                    }
                    add(listOf(MenuEntry("Remove App", Glyphs.Minus, destructive = true) { vm.confirmRemove(item) }))
                }
                is FolderItem -> {
                    add(listOf(
                        MenuEntry("Rename", Glyphs.Pencil) {
                            vm.enterEditMode()
                            vm.renameFolderId = item.id
                            vm.openFolder(item, req.anchor)
                        },
                        MenuEntry("Edit Home Screen", Glyphs.Apps) { vm.enterEditMode() },
                    ))
                    add(listOf(MenuEntry("Remove Folder", Glyphs.Minus, destructive = true) { vm.confirmRemove(item) }))
                }
            }
            is MenuTarget.InFolder -> {
                if (entry != null) {
                    add(listOf(
                        MenuEntry("Share App", Glyphs.Share) { vm.menu = null; vm.startActivity(vm.appRepo.shareIntent(entry)) },
                        MenuEntry("Edit Home Screen", Glyphs.Apps) { vm.enterEditMode() },
                        MenuEntry("App Info", Glyphs.Info) { vm.menu = null; vm.appRepo.openAppInfo(entry, null) },
                    ))
                }
                add(listOf(MenuEntry("Remove App", Glyphs.Minus, destructive = true) { vm.confirmRemoveFromFolder(t.folderId, t.appKey) }))
            }
            is MenuTarget.Library -> if (entry != null) {
                add(buildList {
                    if (!vm.isOnHome(entry.key)) add(MenuEntry("Add to Home Screen", Glyphs.Plus) { vm.addToHome(entry.key) })
                    add(MenuEntry("Share App", Glyphs.Share) { vm.menu = null; vm.startActivity(vm.appRepo.shareIntent(entry)) })
                    add(MenuEntry("App Info", Glyphs.Info) { vm.menu = null; vm.appRepo.openAppInfo(entry, null) })
                    add(MenuEntry("Hide App", Glyphs.Hide) { vm.hideApp(entry) })
                })
                add(listOf(MenuEntry("Delete App", Glyphs.Trash, destructive = true) { vm.confirmDelete(entry) }))
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = p }
                .frosted(Materials.overlay(dark))
                .pointerInput(Unit) { detectTapGestures { vm.menu = null } },
        )

        // The lifted icon.
        val anchor = req.anchor
        with(density) {
            Box(
                Modifier
                    .offset(anchor.left.toDp(), anchor.top.toDp())
                    .size(anchor.width.toDp(), anchor.height.toDp())
                    .graphicsLayer {
                        val s = 1f + 0.07f * p
                        scaleX = s
                        scaleY = s
                    },
            ) {
                when (val t = req.target) {
                    is MenuTarget.Home -> when (val item = t.item) {
                        is AppItem -> AppIconImage(byKey[item.appKey], anchor.width.toDp())
                        is FolderItem -> {
                            val live = (layout.pages.flatten() + layout.dock).firstOrNull { it.id == item.id } as? FolderItem
                            FolderIconView((live ?: item).apps, anchor.width.toDp(), wallpaperOnly = false)
                        }
                    }
                    else -> AppIconImage(entry, anchor.width.toDp())
                }
            }
        }

        val statusPx = with(density) { m.statusTop.toPx() }
        val navPx = with(density) { (m.navBottom + 12.dp).toPx() }
        Layout(
            content = { MenuPanel(sections, dark) },
            modifier = Modifier.fillMaxSize(),
        ) { measurables, constraints ->
            val panel = measurables.first().measure(Constraints(maxWidth = 250.dp.roundToPx(), maxHeight = constraints.maxHeight))
            layout(constraints.maxWidth, constraints.maxHeight) {
                val margin = 14.dp.roundToPx()
                val gap = 12.dp.roundToPx()
                val leftSide = anchor.center.x < constraints.maxWidth / 2f
                val x = (if (leftSide) anchor.left.toInt() else anchor.right.toInt() - panel.width)
                    .coerceIn(margin, constraints.maxWidth - margin - panel.width)
                val below = anchor.bottom + gap + panel.height <= constraints.maxHeight - navPx
                val y = if (below) (anchor.bottom + gap).toInt()
                else (anchor.top - gap - panel.height).toInt().coerceAtLeast(statusPx.toInt())
                panel.placeWithLayer(x, y) {
                    alpha = p
                    val s = 0.4f + 0.6f * p
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(if (leftSide) 0f else 1f, if (below) 0f else 1f)
                }
            }
        }
    }
}

@Composable
private fun MenuPanel(sections: List<List<MenuEntry>>, dark: Boolean) {
    val textColor = IosColors.label(dark)
    Column(
        Modifier
            .width(250.dp)
            .frosted(Materials.menu(dark), RoundedCornerShape(14.dp)),
    ) {
        sections.forEachIndexed { si, section ->
            if (si > 0) Box(Modifier.fillMaxWidth().height(7.dp).background(if (dark) Color(0x66000000) else Color(0x1A000000)))
            section.forEachIndexed { i, item ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(0.5.dp).background(IosColors.separator(dark)))
                val color = if (item.destructive) IosColors.red(dark) else textColor
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clickable(onClick = item.action)
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(item.title, color = color, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    when {
                        item.image != null -> Image(item.image, null, Modifier.size(22.dp))
                        item.glyph != null -> Glyph(item.glyph, color, 20.dp)
                    }
                }
            }
        }
    }
}
