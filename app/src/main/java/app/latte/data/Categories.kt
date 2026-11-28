package app.latte.data

import android.content.pm.ApplicationInfo

/** App Library groupings, modelled on the iOS App Library. */
enum class LibraryCategory(val title: String) {
    Social("Social"),
    Productivity("Productivity & Finance"),
    Utilities("Utilities"),
    Creativity("Creativity"),
    Entertainment("Entertainment"),
    Reading("Information & Reading"),
    Games("Games"),
    Health("Health & Fitness"),
    Shopping("Shopping & Food"),
    Travel("Travel"),
    Education("Education"),
    Other("Other"),
}

object Categorizer {

    // Ordered: first matching keyword wins. Matched against package name and lowercase label.
    private val keywordRules: List<Pair<LibraryCategory, List<String>>> = listOf(
        LibraryCategory.Games to listOf("game", "games", "puzzle", "chess", "solitaire", "minecraft", "roblox", "supercell", "king.candy", "playgames"),
        LibraryCategory.Social to listOf(
            "whatsapp", "facebook", "instagram", "twitter", "messenger", "telegram", "snapchat", "discord",
            "reddit", "tiktok", "musically", "signal", "linkedin", "threads", "mastodon", "bluesky", "wechat",
            "viber", "skype", "messaging", "messages", "mms", "sms", "dialer", "contacts", "phone", "zoom", "teams",
            "slack", "meet", "duo", "pinterest", "tumblr", "bereal",
        ),
        LibraryCategory.Health to listOf("fit", "health", "strava", "sleep", "workout", "fitbit", "calm", "headspace", "peloton", "myfitnesspal", "garmin", "samsung.shealth"),
        LibraryCategory.Travel to listOf("maps", "uber", "lyft", "airbnb", "booking", "expedia", "flight", "airline", "transit", "citymapper", "waze", "travel", "trip", "hotel", "bolt"),
        LibraryCategory.Shopping to listOf(
            "amazon", "ebay", "shop", "store.app", "etsy", "aliexpress", "temu", "shein", "walmart", "target",
            "doordash", "ubereats", "grubhub", "deliveroo", "instacart", "food", "grocery", "starbucks", "mcdonalds", "ikea",
        ),
        LibraryCategory.Productivity to listOf(
            "bank", "pay", "wallet", "finance", "money", "venmo", "paypal", "revolut", "monzo", "cash", "invest", "crypto",
            "docs", "sheets", "slides", "office", "word", "excel", "powerpoint", "outlook", "calendar", "mail", "gmail",
            "drive", "dropbox", "onedrive", "notes", "keep", "notion", "evernote", "todo", "tasks", "trello", "asana", "obsidian",
        ),
        LibraryCategory.Creativity to listOf("camera", "photo", "gallery", "lightroom", "snapseed", "canva", "picsart", "vsco", "editor", "draw", "sketch", "procreate", "capcut", "inshot", "recorder"),
        LibraryCategory.Entertainment to listOf(
            "music", "spotify", "netflix", "youtube", "video", "player", ".tv", "podcast", "twitch", "hulu", "disney",
            "primevideo", "hbo", "max", "plex", "soundcloud", "deezer", "tidal", "shazam", "crunchyroll", "radio",
        ),
        LibraryCategory.Education to listOf("duolingo", "learn", "edu", "classroom", "khan", "coursera", "udemy", "quizlet", "babbel", "brilliant", "translate"),
        LibraryCategory.Reading to listOf("news", "kindle", "reader", "books", "wiki", "medium", "pocket", "feedly", "audible", "magazine", "weather", "comics", "scribd"),
        LibraryCategory.Utilities to listOf(
            "settings", "clock", "alarm", "calculator", "files", "filemanager", "documentsui", "vpn", "launcher", "browser",
            "chrome", "firefox", "brave", "opera", "duckduckgo", "authenticator", "password", "bitwarden", "1password",
            "flashlight", "compass", "scanner", "battery", "cleaner", "backup", "wear", "watch", "remote", "vending", "playstore",
        ),
    )

    fun categorize(info: ApplicationInfo?, packageName: String, label: String): LibraryCategory {
        val haystack = packageName.lowercase() + " " + label.lowercase()
        if (info != null) {
            when (info.category) {
                ApplicationInfo.CATEGORY_GAME -> return LibraryCategory.Games
                ApplicationInfo.CATEGORY_SOCIAL -> return LibraryCategory.Social
                ApplicationInfo.CATEGORY_MAPS -> return LibraryCategory.Travel
                ApplicationInfo.CATEGORY_NEWS -> return LibraryCategory.Reading
                ApplicationInfo.CATEGORY_IMAGE -> return LibraryCategory.Creativity
                ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> return LibraryCategory.Entertainment
                ApplicationInfo.CATEGORY_ACCESSIBILITY -> return LibraryCategory.Utilities
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> {
                    // Many vendors mark everything productive; let strong keywords override.
                    val kw = byKeyword(haystack)
                    return if (kw != null && kw != LibraryCategory.Utilities) kw else LibraryCategory.Productivity
                }
            }
        }
        byKeyword(haystack)?.let { return it }
        if (info != null && info.flags and ApplicationInfo.FLAG_SYSTEM != 0) return LibraryCategory.Utilities
        return LibraryCategory.Other
    }

    private fun byKeyword(haystack: String): LibraryCategory? =
        keywordRules.firstOrNull { (_, words) -> words.any { haystack.contains(it) } }?.first
}
