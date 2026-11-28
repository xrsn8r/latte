package app.latte.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerId
import app.latte.LauncherViewModel
import app.latte.data.AppItem
import app.latte.data.FolderItem
import app.latte.data.HomeItem
import app.latte.data.HomeLayout
import app.latte.data.LayoutOps
import app.latte.ui.HomeMetrics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

sealed interface DropTarget {
    data class Page(val page: Int, val index: Int) : DropTarget
    data class Dock(val index: Int) : DropTarget
    data class Folder(val folderId: String, val index: Int) : DropTarget
}

/** What a grid, dock or folder renders: real items plus at most one gap for the dragged icon. */
sealed interface Slot {
    val key: String

    data class Item(val item: HomeItem) : Slot {
        override val key: String get() = item.id
    }

    data object Placeholder : Slot {
        override val key: String = "__placeholder__"
    }
}

/**
 * @param base the layout with the dragged item removed. Nothing is written to the repository
 * until the drop, so cancelling simply restores the original layout.
 */
data class DragSession(
    val item: HomeItem,
    val base: HomeLayout,
    val grabOffset: Offset,
    val fromFolderId: String?,
)

/** Geometry of the open folder's current page, reported by the folder overlay. */
data class FolderGrid(
    val folderId: String,
    val rect: Rect,
    val columns: Int,
    val rows: Int,
    val pageOffset: Int,
)

class DragController(
    private val vm: LauncherViewModel,
    private val scope: CoroutineScope,
) {
    var session by mutableStateOf<DragSession?>(null)
        private set
    var pointer by mutableStateOf(Offset.Zero)
        private set
    var target by mutableStateOf<DropTarget?>(null)
        private set
    var mergeTargetId by mutableStateOf<String?>(null)
        private set
    var dropAnimation by mutableStateOf<Animatable<Offset, AnimationVector2D>?>(null)
        private set

    var pointerId: PointerId? = null
        private set

    // ---- Geometry reported by the UI (root coordinates, px) -----------------------------------
    var density = 1f
    var metrics: HomeMetrics? = null
    var screenWidth = 0f
    var dockRect = Rect.Zero
    var folderGrid: FolderGrid? = null
    var currentPage = 0
    var placeholderRect: Rect? = null
    val itemRects = HashMap<String, Rect>()

    private var pendingKey: String? = null
    private var appliedKey: String? = null
    private var pendingJob: Job? = null
    private var edgeJob: Job? = null
    private var edgeDir = 0

    val isActive: Boolean get() = session != null

    // ---- Starting -----------------------------------------------------------------------------

    fun startFromHome(item: HomeItem, id: PointerId, at: Offset, grab: Offset) {
        if (session != null) return
        val layout = vm.layout.value
        val page = LayoutOps.pageOf(layout, item.id) ?: return
        val t = if (page == -1) {
            DropTarget.Dock(layout.dock.indexOfFirst { it.id == item.id })
        } else {
            DropTarget.Page(page, layout.pages[page].indexOfFirst { it.id == item.id })
        }
        begin(DragSession(item, LayoutOps.remove(layout, item.id), grab, null), t, id, at)
    }

    fun startFromFolder(folderId: String, appKey: String, id: PointerId, at: Offset, grab: Offset) {
        if (session != null) return
        val layout = vm.layout.value
        val folder = LayoutOps.find(layout, folderId) as? FolderItem ?: return
        val base = LayoutOps.removeFromFolder(layout, folderId, appKey)
        begin(
            DragSession(AppItem(LayoutOps.newId(), appKey), base, grab, folderId),
            DropTarget.Folder(folderId, folder.apps.indexOf(appKey)),
            id, at,
        )
    }

    /** Dragging an app out of the App Library onto the home screen. */
    fun startFromLibrary(appKey: String, id: PointerId, at: Offset, grab: Offset) {
        if (session != null) return
        var base = vm.layout.value
        val existing = (base.pages.flatten() + base.dock).firstOrNull { it is AppItem && it.appKey == appKey }
        base = if (existing != null) {
            LayoutOps.remove(base, existing.id)
        } else {
            val folder = (base.pages.flatten() + base.dock).firstOrNull { it is FolderItem && appKey in it.apps }
            if (folder != null) LayoutOps.removeFromFolder(base, folder.id, appKey) else base
        }
        val last = base.pages.lastIndex
        begin(
            DragSession(AppItem(LayoutOps.newId(), appKey), base, grab, null),
            DropTarget.Page(last, base.pages[last].size),
            id, at,
        )
        currentPage = last
        vm.requestPage(last)
    }

    private fun begin(s: DragSession, t: DropTarget, id: PointerId, at: Offset) {
        vm.menu = null
        vm.librarySearch = false
        if (s.fromFolderId == null) vm.folder = null
        if (!vm.editMode) vm.enterEditMode()
        session = s
        target = t
        mergeTargetId = null
        pointerId = id
        pointer = at
        pendingKey = null
        appliedKey = null
    }

    // ---- What to render -----------------------------------------------------------------------

    /** Home pages while dragging include a trailing empty page so icons can start a new one. */
    fun displayPageCount(s: DragSession): Int =
        s.base.pages.size + if (s.base.pages.last().isNotEmpty()) 1 else 0

    fun pageSlots(s: DragSession, page: Int): List<Slot> {
        val items = s.base.pages.getOrNull(page).orEmpty().map { Slot.Item(it) }
        val t = target
        return if (t is DropTarget.Page && t.page == page && mergeTargetId == null) {
            items.toMutableList<Slot>().apply { add(t.index.coerceIn(0, size), Slot.Placeholder) }
        } else items
    }

    fun dockSlots(s: DragSession): List<Slot> {
        val items = s.base.dock.map { Slot.Item(it) }
        val t = target
        return if (t is DropTarget.Dock && mergeTargetId == null) {
            items.toMutableList<Slot>().apply { add(t.index.coerceIn(0, size), Slot.Placeholder) }
        } else items
    }

    /** App keys of a folder during a drag, with null marking the gap. */
    fun folderSlots(s: DragSession, folderId: String): List<String?> {
        val apps = (LayoutOps.find(s.base, folderId) as? FolderItem)?.apps.orEmpty()
        val t = target
        return if (t is DropTarget.Folder && t.folderId == folderId) {
            apps.toMutableList<String?>().apply { add(t.index.coerceIn(0, size), null) }
        } else apps
    }

    // ---- Moving -------------------------------------------------------------------------------

    fun move(p: Offset) {
        val s = session ?: return
        if (dropAnimation != null) return
        pointer = p
        val m = metrics ?: return
        val dp = density

        mergeTargetId?.let { id ->
            if (itemRects[id]?.contains(p) != true) {
                mergeTargetId = null
                appliedKey = null
            }
        }

        // 1. Inside the open folder.
        folderGrid?.let { fg ->
            if (fg.rect.contains(p)) {
                cancelEdge()
                val cw = fg.rect.width / fg.columns
                val ch = fg.rect.height / fg.rows
                val col = ((p.x - fg.rect.left) / cw).toInt().coerceIn(0, fg.columns - 1)
                val row = ((p.y - fg.rect.top) / ch).toInt().coerceIn(0, fg.rows - 1)
                val count = (LayoutOps.find(s.base, fg.folderId) as? FolderItem)?.apps?.size ?: 0
                val idx = min(fg.pageOffset + row * fg.columns + col, count)
                schedule("folder:${fg.folderId}:$idx", 110) { target = DropTarget.Folder(fg.folderId, idx) }
                return
            }
            // Dragged out of the folder: close it and continue on the home screen.
            folderGrid = null
            vm.folder = null
            val page = currentPage.coerceIn(0, s.base.pages.lastIndex)
            target = DropTarget.Page(page, s.base.pages[page].size)
            appliedKey = null
        }

        // 2. Dock.
        val dockHit = Rect(dockRect.left, dockRect.top - 14 * dp, dockRect.right, dockRect.bottom + 30 * dp)
        if (dockRect != Rect.Zero && dockHit.contains(p)) {
            cancelEdge()
            val n = s.base.dock.size
            val canInsert = n < LayoutOps.DOCK_CAPACITY
            val shown = max(if (canInsert) n + 1 else n, 1)
            val pad = 8 * dp
            val cw = (dockRect.width - pad * 2) / shown
            val slot = ((p.x - dockRect.left - pad) / cw).toInt().coerceIn(0, shown - 1)
            val under = dockSlots(s).getOrNull(slot) as? Slot.Item
            if (under != null && s.item is AppItem && inCenter(under.item.id, p)) {
                schedule("merge:${under.item.id}", 380) { mergeTargetId = under.item.id }
                return
            }
            if (canInsert) {
                val idx = min(slot, n)
                schedule("dock:$idx", 90) {
                    mergeTargetId = null
                    target = DropTarget.Dock(idx)
                }
            }
            return
        }

        // 3. Screen edges flip pages.
        val edge = 24 * dp
        when {
            p.x < edge -> scheduleEdge(-1)
            p.x > screenWidth - edge -> scheduleEdge(1)
            else -> cancelEdge()
        }

        // 4. Home grid.
        val page = currentPage
        if (page >= displayPageCount(s)) return
        val left = m.gridPadH.value * dp
        val top = m.gridTop.value * dp
        val cw = m.cellWidth.value * dp
        val ch = m.cellHeight.value * dp
        val col = floor((p.x - left) / cw).toInt()
        val row = floor((p.y - top) / ch).toInt()
        if (col !in 0 until m.columns || row !in 0 until m.rows) return
        val slotIndex = row * m.columns + col
        val items = s.base.pages.getOrNull(page).orEmpty()
        val under = pageSlots(s, page).getOrNull(slotIndex) as? Slot.Item
        if (under != null && s.item is AppItem && inCenter(under.item.id, p)) {
            schedule("merge:${under.item.id}", 380) { mergeTargetId = under.item.id }
            return
        }
        val idx = min(slotIndex, items.size)
        val current = target
        if (current is DropTarget.Page && current.page == page && current.index == idx && mergeTargetId == null) {
            pendingJob?.cancel()
            pendingKey = null
            return
        }
        schedule("page:$page:$idx", if (under == null) 60 else 150) {
            mergeTargetId = null
            target = DropTarget.Page(page, idx)
        }
    }

    private fun inCenter(id: String, p: Offset): Boolean {
        val r = itemRects[id] ?: return false
        val inset = r.width * 0.2f
        return Rect(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset).contains(p)
    }

    private fun schedule(key: String, delayMs: Long, action: () -> Unit) {
        if (key == pendingKey || key == appliedKey) return
        pendingJob?.cancel()
        pendingKey = key
        pendingJob = scope.launch {
            delay(delayMs)
            if (session == null) return@launch
            action()
            appliedKey = key
            pendingKey = null
        }
    }

    private fun scheduleEdge(dir: Int) {
        if (edgeDir == dir && edgeJob?.isActive == true) return
        edgeJob?.cancel()
        edgeDir = dir
        edgeJob = scope.launch {
            delay(600)
            while (isActive) {
                val s = session ?: break
                val next = currentPage + dir
                if (next < 0 || next >= displayPageCount(s)) break
                currentPage = next
                vm.requestPage(next)
                mergeTargetId = null
                appliedKey = null
                target = DropTarget.Page(next, s.base.pages.getOrNull(next)?.size ?: 0)
                delay(950)
            }
        }
    }

    private fun cancelEdge() {
        edgeJob?.cancel()
        edgeJob = null
        edgeDir = 0
    }

    // ---- Dropping -----------------------------------------------------------------------------

    fun end() {
        val s = session ?: return
        if (pointerId == null) return
        pointerId = null
        cancelEdge()
        pendingJob?.cancel()
        val capacity = vm.capacity
        val merge = mergeTargetId
        val t = target
        val item = s.item
        val result = when {
            merge != null && item is AppItem -> LayoutOps.merge(s.base, merge, item.appKey, vm::folderName)
            t is DropTarget.Page -> LayoutOps.insertOnPage(s.base, t.page, t.index, item, capacity)
            t is DropTarget.Dock -> LayoutOps.insertInDock(s.base, t.index, item)
            t is DropTarget.Folder && item is AppItem -> LayoutOps.insertIntoFolder(s.base, t.folderId, t.index, item.appKey)
            else -> vm.layout.value
        }
        val dest = if (merge != null) itemRects[merge] else placeholderRect
        scope.launch {
            if (dest != null) {
                val anim = Animatable(pointer - s.grabOffset, Offset.VectorConverter)
                dropAnimation = anim
                anim.animateTo(dest.topLeft, tween(220, easing = FastOutSlowInEasing))
            }
            vm.commitLayout(result)
            clear()
        }
    }

    fun cancel() {
        if (session == null) return
        pointerId = null
        cancelEdge()
        pendingJob?.cancel()
        clear()
    }

    private fun clear() {
        session = null
        target = null
        mergeTargetId = null
        dropAnimation = null
        placeholderRect = null
        pendingKey = null
        appliedKey = null
        folderGrid = null
    }
}
