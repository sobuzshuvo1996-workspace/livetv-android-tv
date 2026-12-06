package com.sobuz.livetv.data

enum class Category(val label: String, val bn: String, val special: Boolean = false) {
    ALL("All Channels", "সব চ্যানেল"),
    FAVORITES("★ Favorites", "★ প্রিয়", special = true),
    BANGLADESHI("Bangladeshi", "বাংলাদেশি"),
    YOUTUBE("▶ BD on YouTube", "▶ ইউটিউবে বাংলাদেশ", special = true),
    INDIAN("Indian", "ভারতীয়"),
    SPORTS("Sports", "খেলা"),
    NEWS("News", "সংবাদ"),
    ENTERTAINMENT("Entertainment", "বিনোদন"),
    RECENT("Recent", "সাম্প্রতিক", special = true),
}

/** One playable link. A channel can have several (backup links). */
data class StreamSource(val url: String, val userAgent: String? = null, val referrer: String? = null)

data class Channel(
    val number: Int,
    val name: String,
    val streams: List<StreamSource>,
    val logo: String?,
    val group: String,
    val tvgId: String,
    val categories: Set<Category>,
) {
    /** Stable id of the channel (first link) – used for favorites, recent, locks. */
    val url: String get() = streams.first().url
    val key: String get() = "$number|$url"
    val normName: String = normalizeName(name)

    val primaryCategory: Category
        get() = listOf(Category.SPORTS, Category.NEWS, Category.BANGLADESHI, Category.INDIAN, Category.ENTERTAINMENT)
            .firstOrNull { it in categories } ?: Category.ENTERTAINMENT
}

private val bracketRegex = Regex("""\(.*?\)|\[.*?]""")
private val nonAlnum = Regex("""[^a-z0-9ঀ-৿]""")

/** "Somoy TV (720p) [Geo-blocked]" -> "somoytv" — used to merge duplicates and match the TV guide. */
fun normalizeName(s: String): String = s.lowercase().replace(bracketRegex, "").replace(nonAlnum, "")
