package com.sobuz.livetv.data

/** Puts every channel into one or more of the fixed tabs using country, group and name keywords. */
object Categorizer {

    private fun words(vararg w: String) =
        Regex("(^|[^a-z0-9])(" + w.joinToString("|") { Regex.escape(it) } + ")($|[^a-z0-9])")

    private val bangladeshi = words(
        "bangladesh", "bangladeshi", "bd", "btv", "btv world", "btv news", "sangsad", "channel i", "channel 9",
        "channel 24", "ntv", "rtv", "atn bangla", "atn news", "atn", "ekattor", "somoy", "jamuna",
        "independent", "dbc", "maasranga", "deepto", "duronto", "gazi", "gtv", "nagorik", "boishakhi",
        "desh tv", "mohona", "bijoy", "asian tv", "sa tv", "ekushey", "etv", "my tv", "news24",
        "bangla tv", "bangla vision", "banglavision", "global tv", "ananda tv", "deshi", "t sports", "nexus",
    )
    private val westBengal = words(
        "jalsha", "star jalsha", "zee bangla", "colors bangla", "sony aath", "kolkata", "abp ananda",
        "news18 bangla", "akash aath", "sun bangla", "enterr10 bangla", "r plus", "calcutta",
    )
    private val indian = words(
        "india", "indian", "hindi", "star plus", "star bharat", "star gold", "star sports", "zee", "colors",
        "sony", "set", "sab", "aaj tak", "ndtv", "abp", "republic", "dd", "doordarshan", "tamil", "telugu",
        "kannada", "malayalam", "marathi", "punjabi", "gujarati", "bhojpuri", "sun tv", "times now",
        "india today", "news18", "zee news", "b4u", "and tv", "&tv", "zing", "mtv india",
    )
    private val sports = words(
        "sport", "sports", "cricket", "football", "soccer", "t sports", "ten", "ten sports", "ptv sports",
        "willow", "espn", "bein", "eurosport", "fifa", "nba", "wwe", "f1", "golf", "tennis", "olympic",
        "star sports", "sony ten", "sony six", "a sports", "fox sports", "sky sports", "dazn", "racing",
    )
    private val news = words(
        "news", "khobor", "somoy", "jamuna", "ekattor", "independent", "dbc", "atn news", "news24",
        "channel 24", "aaj tak", "ndtv", "cnn", "bbc", "al jazeera", "aljazeera", "sky news", "republic",
        "abp", "times now", "india today", "dw", "france 24", "euronews", "cnbc", "bloomberg", "weather",
        "sangsad", "btv news",
    )
    private val movies = words(
        "movie", "movies", "cinema", "cinemas", "film", "films", "hbo", "star movies", "zee cinema",
        "zee studio", "sony pix", "movies ok", "mgm",
    )
    private val drama = words(
        "drama", "dramas", "natok", "natak", "serial", "serials", "tv serial", "নাটক",
    )
    private val pakistaniDrama = words(
        "hum tv", "hum sitaray", "ary digital", "ary zindagi", "ary", "geo entertainment", "geo tv", "har pal geo",
        "express entertainment", "express tv", "tv one", "pakistan", "pakistani", "urdu", "ptv home", "ptv",
    )
    private val entertainmentGroups = words(
        "entertainment", "movie", "movies", "cinema", "film", "music", "kids", "cartoon", "animation",
        "drama", "general", "lifestyle", "comedy", "series", "family", "religious", "documentary",
        "culture", "travel", "cooking", "classic",
    )

    private val tvgIdCountry = Regex("""\.([a-z]{2})(@|$)""")

    fun categorize(name: String, group: String, country: String, tvgId: String, countryHint: String?): Set<Category> {
        val n = name.lowercase()
        val g = group.lowercase()
        val text = "$n | $g"
        val c = country.lowercase().split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
        tvgIdCountry.find(tvgId.lowercase())?.let { c += it.groupValues[1] }
        if (c.isEmpty() && countryHint != null) c += countryHint

        val result = mutableSetOf(Category.ALL)

        val isWestBengal = westBengal.containsMatchIn(text)
        when {
            "bd" in c -> result += Category.BANGLADESHI
            "in" in c -> result += Category.INDIAN
            isWestBengal -> result += Category.INDIAN
            bangladeshi.containsMatchIn(text) -> result += Category.BANGLADESHI
            indian.containsMatchIn(text) -> result += Category.INDIAN
        }
        if (sports.containsMatchIn(text)) result += Category.SPORTS
        if (news.containsMatchIn(text)) result += Category.NEWS
        if (movies.containsMatchIn(text)) result += Category.MOVIES
        if (drama.containsMatchIn(text) || g.contains("drama")) {
            when {
                "pk" in c || pakistaniDrama.containsMatchIn(text) -> result += Category.DRAMA_PK
                "bd" in c || bangladeshi.containsMatchIn(text) -> result += Category.DRAMA_BD
                "in" in c || isWestBengal || indian.containsMatchIn(text) -> result += Category.DRAMA_IN
            }
        }
        if (entertainmentGroups.containsMatchIn(g) ||
            (Category.SPORTS !in result && Category.NEWS !in result)
        ) result += Category.ENTERTAINMENT
        return result
    }
}
