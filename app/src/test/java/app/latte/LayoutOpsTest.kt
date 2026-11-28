package app.latte

import app.latte.data.AppItem
import app.latte.data.FolderItem
import app.latte.data.HomeItem
import app.latte.data.HomeLayout
import app.latte.data.LayoutOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutOpsTest {
    private fun app(k: String) = AppItem("id-$k", k)
    private fun keys(page: List<HomeItem>) = page.map { (it as? AppItem)?.appKey ?: (it as FolderItem).name }

    @Test
    fun insertOverflowCascadesToNextPage() {
        val layout = HomeLayout(pages = listOf(listOf(app("a"), app("b"), app("c"), app("d")), listOf(app("e"))))
        val out = LayoutOps.insertOnPage(layout, 0, 1, app("x"), capacity = 4)
        assertEquals(listOf("a", "x", "b", "c"), keys(out.pages[0]))
        assertEquals(listOf("d", "e"), keys(out.pages[1]))
    }

    @Test
    fun insertOnNewTrailingPageCreatesIt() {
        val layout = HomeLayout(pages = listOf(listOf(app("a"))))
        val out = LayoutOps.insertOnPage(layout, 1, 0, app("b"), capacity = 4)
        assertEquals(2, out.pages.size)
        assertEquals(listOf("b"), keys(out.pages[1]))
    }

    @Test
    fun normalizeDropsEmptyPagesAndFolders() {
        val layout = HomeLayout(pages = listOf(emptyList(), listOf(FolderItem("f", "F", emptyList()), app("a")), emptyList()))
        val out = LayoutOps.normalize(layout, 4)
        assertEquals(1, out.pages.size)
        assertEquals(listOf("a"), keys(out.pages[0]))
    }

    @Test
    fun normalizeKeepsOnePage() {
        assertEquals(1, LayoutOps.normalize(HomeLayout(pages = emptyList()), 4).pages.size)
    }

    @Test
    fun mergeTwoAppsMakesFolder() {
        val layout = HomeLayout(pages = listOf(listOf(app("a"), app("b"))))
        val base = LayoutOps.remove(layout, "id-b")
        val out = LayoutOps.merge(base, "id-a", "b") { "Social" }
        val folder = out.pages[0].single() as FolderItem
        assertEquals("Social", folder.name)
        assertEquals(listOf("a", "b"), folder.apps)
    }

    @Test
    fun mergeIntoFolderAppends() {
        val layout = HomeLayout(pages = listOf(listOf(FolderItem("f", "F", listOf("a", "b")))))
        val out = LayoutOps.merge(layout, "f", "c") { "unused" }
        assertEquals(listOf("a", "b", "c"), (out.pages[0][0] as FolderItem).apps)
    }

    @Test
    fun pruneRemovesUninstalledEverywhere() {
        val layout = HomeLayout(
            pages = listOf(listOf(app("a"), FolderItem("f", "F", listOf("b", "gone")), FolderItem("g", "G", listOf("gone2")))),
            dock = listOf(app("gone3"), app("c")),
        )
        val out = LayoutOps.prune(layout, setOf("a", "b", "c"), 24)
        assertEquals(listOf("a", "F"), keys(out.pages[0]))
        assertEquals(listOf("b"), (out.pages[0][1] as FolderItem).apps)
        assertEquals(listOf("c"), keys(out.dock))
    }

    @Test
    fun appendSkipsAppsAlreadyPlaced() {
        val layout = HomeLayout(pages = listOf(listOf(app("a"))), dock = listOf(FolderItem("f", "F", listOf("b"))))
        val out = LayoutOps.append(layout, listOf("a", "b", "c"), 24)
        assertEquals(listOf("a", "c"), keys(out.pages[0]))
    }

    @Test
    fun dockRespectsCapacity() {
        val full = HomeLayout(dock = listOf(app("a"), app("b"), app("c"), app("d")))
        assertTrue(LayoutOps.insertInDock(full, 0, app("e")) === full)
        val roomy = HomeLayout(dock = listOf(app("a")))
        assertEquals(listOf("e", "a"), keys(LayoutOps.insertInDock(roomy, 0, app("e")).dock))
    }

    @Test
    fun folderReorderAndRemove() {
        val layout = HomeLayout(pages = listOf(listOf(FolderItem("f", "F", listOf("a", "b", "c")))))
        val moved = LayoutOps.insertIntoFolder(layout, "f", 0, "c")
        assertEquals(listOf("c", "a", "b"), (moved.pages[0][0] as FolderItem).apps)
        val removed = LayoutOps.removeFromFolder(moved, "f", "a")
        assertEquals(listOf("c", "b"), (removed.pages[0][0] as FolderItem).apps)
    }

    @Test
    fun reflowRepaginates() {
        val layout = HomeLayout(pages = listOf(listOf(app("a"), app("b")), listOf(app("c"), app("d"), app("e"))))
        val out = LayoutOps.reflow(layout, 4)
        assertEquals(listOf("a", "b", "c", "d"), keys(out.pages[0]))
        assertEquals(listOf("e"), keys(out.pages[1]))
    }
}
