package app.latte.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
sealed class HomeItem {
    abstract val id: String
}

@Serializable
@SerialName("app")
data class AppItem(override val id: String, val appKey: String) : HomeItem()

@Serializable
@SerialName("folder")
data class FolderItem(override val id: String, val name: String, val apps: List<String>) : HomeItem()

/**
 * The home screen. Like iOS, each page is an ordered list of items that flows into the grid
 * left-to-right, top-to-bottom, so there are never holes in a page.
 */
@Serializable
data class HomeLayout(
    val pages: List<List<HomeItem>> = listOf(emptyList()),
    val dock: List<HomeItem> = emptyList(),
)

/** Pure, side-effect free layout transformations (unit tested). */
object LayoutOps {
    const val DOCK_CAPACITY = 4

    fun newId(): String = UUID.randomUUID().toString()

    fun appKeys(item: HomeItem): List<String> = when (item) {
        is AppItem -> listOf(item.appKey)
        is FolderItem -> item.apps
    }

    fun allAppKeys(layout: HomeLayout): Set<String> =
        (layout.pages.flatten() + layout.dock).flatMap(::appKeys).toSet()

    fun find(layout: HomeLayout, id: String): HomeItem? =
        layout.dock.firstOrNull { it.id == id } ?: layout.pages.firstNotNullOfOrNull { p -> p.firstOrNull { it.id == id } }

    /** Page index of a top level item, -1 for dock, null if absent. */
    fun pageOf(layout: HomeLayout, id: String): Int? {
        if (layout.dock.any { it.id == id }) return -1
        return layout.pages.indexOfFirst { p -> p.any { it.id == id } }.takeIf { it >= 0 }
    }

    fun remove(layout: HomeLayout, id: String): HomeLayout = layout.copy(
        pages = layout.pages.map { p -> p.filterNot { it.id == id } },
        dock = layout.dock.filterNot { it.id == id },
    )

    fun replace(layout: HomeLayout, id: String, transform: (HomeItem) -> HomeItem): HomeLayout = layout.copy(
        pages = layout.pages.map { p -> p.map { if (it.id == id) transform(it) else it } },
        dock = layout.dock.map { if (it.id == id) transform(it) else it },
    )

    fun removeFromFolder(layout: HomeLayout, folderId: String, appKey: String): HomeLayout =
        replace(layout, folderId) { if (it is FolderItem) it.copy(apps = it.apps - appKey) else it }

    fun insertIntoFolder(layout: HomeLayout, folderId: String, index: Int, appKey: String): HomeLayout =
        replace(layout, folderId) {
            if (it !is FolderItem) return@replace it
            val apps = (it.apps - appKey).toMutableList()
            apps.add(index.coerceIn(0, apps.size), appKey)
            it.copy(apps = apps)
        }

    fun renameFolder(layout: HomeLayout, folderId: String, name: String): HomeLayout =
        replace(layout, folderId) { if (it is FolderItem) it.copy(name = name) else it }

    fun insertOnPage(layout: HomeLayout, page: Int, index: Int, item: HomeItem, capacity: Int): HomeLayout {
        val pages = layout.pages.map { it.toMutableList() }.toMutableList()
        while (pages.size <= page) pages += mutableListOf<HomeItem>()
        val target = pages[page]
        target.add(index.coerceIn(0, target.size), item)
        return normalize(layout.copy(pages = pages), capacity)
    }

    fun insertInDock(layout: HomeLayout, index: Int, item: HomeItem): HomeLayout {
        if (layout.dock.size >= DOCK_CAPACITY) return layout
        val dock = layout.dock.toMutableList()
        dock.add(index.coerceIn(0, dock.size), item)
        return layout.copy(dock = dock)
    }

    /**
     * Drops [appKey] onto the item [targetId]. An app target becomes a new folder holding both;
     * a folder target simply gains the app.
     */
    fun merge(layout: HomeLayout, targetId: String, appKey: String, folderName: (List<String>) -> String): HomeLayout =
        replace(layout, targetId) { target ->
            when (target) {
                is FolderItem -> target.copy(apps = target.apps - appKey + appKey)
                is AppItem -> {
                    val apps = listOf(target.appKey, appKey)
                    FolderItem(id = newId(), name = folderName(apps), apps = apps)
                }
            }
        }

    /**
     * Pushes overflowing items onto following pages, removes empty folders and empty pages,
     * and always leaves at least one page.
     */
    fun normalize(layout: HomeLayout, capacity: Int): HomeLayout {
        val cleaned: (List<HomeItem>) -> List<HomeItem> = { items ->
            items.filterNot { it is FolderItem && it.apps.isEmpty() }
        }
        val pages = layout.pages.map { cleaned(it).toMutableList() }.toMutableList()
        var i = 0
        while (i < pages.size) {
            val page = pages[i]
            if (page.size > capacity) {
                val overflow = page.subList(capacity, page.size).toList()
                repeat(overflow.size) { page.removeAt(page.size - 1) }
                if (i + 1 >= pages.size) pages += mutableListOf<HomeItem>()
                pages[i + 1].addAll(0, overflow)
            }
            i++
        }
        val nonEmpty = pages.filter { it.isNotEmpty() }
        return layout.copy(
            pages = nonEmpty.ifEmpty { listOf(emptyList<HomeItem>()) },
            dock = cleaned(layout.dock).take(DOCK_CAPACITY),
        )
    }

    /** Removes apps that are no longer installed. */
    fun prune(layout: HomeLayout, installed: Set<String>, capacity: Int): HomeLayout {
        fun keep(item: HomeItem): HomeItem? = when (item) {
            is AppItem -> item.takeIf { it.appKey in installed }
            is FolderItem -> item.copy(apps = item.apps.filter { it in installed }).takeIf { it.apps.isNotEmpty() }
        }
        return normalize(
            layout.copy(
                pages = layout.pages.map { p -> p.mapNotNull(::keep) },
                dock = layout.dock.mapNotNull(::keep),
            ),
            capacity,
        )
    }

    /** Adds apps to the end of the last page, spilling onto new pages as required. */
    fun append(layout: HomeLayout, keys: List<String>, capacity: Int): HomeLayout {
        if (keys.isEmpty()) return layout
        val existing = allAppKeys(layout)
        val items = keys.filterNot { it in existing }.map { AppItem(newId(), it) }
        val pages = layout.pages.toMutableList()
        val last = pages.removeAt(pages.lastIndex)
        pages += last + items
        return normalize(layout.copy(pages = pages), capacity)
    }

    /** Moves everything into a single flow, so it can be re-paginated for a new grid size. */
    fun reflow(layout: HomeLayout, capacity: Int): HomeLayout {
        val all = layout.pages.flatten()
        return normalize(layout.copy(pages = listOf(all)), capacity)
    }
}
