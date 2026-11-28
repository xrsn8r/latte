package app.latte.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.Telephony

/** Builds a sensible first-run home screen, loosely modelled on a fresh iPhone. */
object DefaultLayout {

    fun build(context: Context, apps: List<AppEntry>, capacity: Int): HomeLayout {
        val pm = context.packageManager
        val personal = apps.filterNot { it.isWorkProfile }
        val byPackage = personal.groupBy { it.packageName }
        val used = mutableSetOf<String>()

        fun take(entry: AppEntry?): String? = entry?.takeIf { it.key !in used }?.also { used += it.key }?.key
        fun forPackage(pkg: String?): AppEntry? = pkg?.let { byPackage[it]?.firstOrNull() }
        fun forIntent(intent: Intent): AppEntry? {
            val resolved = runCatching { pm.resolveActivity(intent, 0) }.getOrNull()?.activityInfo?.packageName
            if (resolved != null && resolved != "android") return forPackage(resolved)
            val candidates = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
            return candidates.firstNotNullOfOrNull { forPackage(it.activityInfo.packageName) }
        }
        fun firstMatch(vararg words: String): AppEntry? = personal.firstOrNull { e ->
            val hay = e.packageName.lowercase() + " " + e.label.lowercase()
            words.any { hay.contains(it) } && e.key !in used
        }

        val dock = listOfNotNull(
            take(forIntent(Intent(Intent.ACTION_DIAL)) ?: firstMatch("dialer", "phone")),
            take(forPackage(runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()) ?: firstMatch("messag", "sms")),
            take(
                forIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE))
                    ?: firstMatch("chrome", "browser", "firefox"),
            ),
            take(forIntent(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) ?: firstMatch("camera")),
        ).map { AppItem(LayoutOps.newId(), it) }

        val firstPage = mutableListOf<HomeItem>()
        val essentials = listOf(
            arrayOf("calendar"), arrayOf("photos", "gallery"), arrayOf("maps"), arrayOf("weather"),
            arrayOf("clock", "deskclock"), arrayOf("gmail", "email", ".mail"), arrayOf("keep", "notes"),
            arrayOf("youtube"), arrayOf("music", "spotify"), arrayOf("vending", "play store", "app store"),
            arrayOf("contacts"), arrayOf("wallet", "pay"),
            arrayOf("app.latte.settings", "latte settings"), arrayOf("com.android.settings", "settings"),
        )
        for (words in essentials) {
            take(firstMatch(*words))?.let { firstPage += AppItem(LayoutOps.newId(), it) }
            if (firstPage.size >= capacity - 1) break
        }

        // A "Utilities" folder of remaining system tools, like iOS ships with.
        val utilities = personal
            .filter { it.key !in used && it.category == LibraryCategory.Utilities }
            .take(12)
            .map { it.key }
        if (utilities.size >= 2) {
            used += utilities
            firstPage += FolderItem(LayoutOps.newId(), "Utilities", utilities)
        }

        return LayoutOps.normalize(HomeLayout(pages = listOf(firstPage), dock = dock), capacity)
    }

    /** Folder name for two apps dropped together: their shared category, iOS-style. */
    fun folderName(keys: List<String>, appsByKey: Map<String, AppEntry>): String {
        val cats = keys.mapNotNull { appsByKey[it]?.category }.distinct()
        return when {
            cats.size == 1 && cats[0] != LibraryCategory.Other -> cats[0].title.substringBefore(" &")
            else -> "Folder"
        }
    }
}
