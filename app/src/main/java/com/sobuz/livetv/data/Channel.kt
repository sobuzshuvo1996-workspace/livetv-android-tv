package com.sobuz.livetv.data

enum class Category(val label: String, val special: Boolean = false) {
    ALL("All Channels"),
    FAVORITES("★ Favorites", special = true),
    BANGLADESHI("Bangladeshi"),
    INDIAN("Indian"),
    SPORTS("Sports"),
    NEWS("News"),
    ENTERTAINMENT("Entertainment"),
    RECENT("Recent", special = true),
}

data class Channel(
    val number: Int,
    val name: String,
    val url: String,
    val logo: String?,
    val group: String,
    val categories: Set<Category>,
    val userAgent: String? = null,
    val referrer: String? = null,
) {
    val key: String get() = "$number|$url"

    val primaryCategory: Category
        get() = listOf(Category.SPORTS, Category.NEWS, Category.BANGLADESHI, Category.INDIAN, Category.ENTERTAINMENT)
            .firstOrNull { it in categories } ?: Category.ENTERTAINMENT

    val categoryLabel: String
        get() = categories.filter { it != Category.ALL && !it.special }.joinToString(" · ") { it.label }
}
