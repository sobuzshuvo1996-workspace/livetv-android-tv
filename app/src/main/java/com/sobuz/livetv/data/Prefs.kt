package com.sobuz.livetv.data

import android.content.Context

enum class Quality(val label: String, val bn: String) {
    AUTO("Auto (recommended)", "অটো (সুপারিশকৃত)"),
    HIGH("Best quality", "সেরা কোয়ালিটি"),
    SAVER("Data saver (480p)", "ডাটা সাশ্রয় (480p)"),
}

enum class Aspect(val label: String, val bn: String) {
    FIT("Fit", "ফিট"),
    FILL("Stretch", "পুরো স্ক্রিন"),
    ZOOM("Zoom", "জুম"),
}

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    private fun lines(key: String): List<String> = (sp.getString(key, "") ?: "").split('\n').filter { it.isNotBlank() }
    private fun putLines(key: String, v: Collection<String>) = sp.edit().putString(key, v.joinToString("\n")).apply()

    var playlistUrls: String
        get() = sp.getString("playlist_url", DEFAULT_PLAYLISTS) ?: DEFAULT_PLAYLISTS
        set(v) = sp.edit().putString("playlist_url", v.trim()).apply()

    /** Extra playlists (e.g. from your ISP) loaded in addition to the main link. */
    var extraPlaylists: String
        get() = sp.getString("extra_playlists", "") ?: ""
        set(v) = sp.edit().putString("extra_playlists", v.trim()).apply()

    var lastChannelUrl: String?
        get() = sp.getString("last_channel", null)
        set(v) = sp.edit().putString("last_channel", v).apply()

    /** Ordered favorites (first = number 1 in the Favorites tab). */
    var favorites: List<String>
        get() {
            val l = lines("favorites_list")
            if (l.isNotEmpty() || sp.contains("favorites_list")) return l
            return sp.getStringSet("favorites", emptySet())?.toList() ?: emptyList() // migrate old format
        }
        set(v) = putLines("favorites_list", v)

    var recent: List<String>
        get() = lines("recent")
        set(v) = putLines("recent", v)

    var hidden: Set<String>
        get() = lines("hidden").toSet()
        set(v) = putLines("hidden", v)

    var quality: Quality
        get() = runCatching { Quality.valueOf(sp.getString("quality", null) ?: "AUTO") }.getOrDefault(Quality.AUTO)
        set(v) = sp.edit().putString("quality", v.name).apply()

    var aspect: Aspect
        get() = runCatching { Aspect.valueOf(sp.getString("aspect", null) ?: "FIT") }.getOrDefault(Aspect.FIT)
        set(v) = sp.edit().putString("aspect", v.name).apply()

    var hideOffline: Boolean
        get() = sp.getBoolean("hide_offline", true)
        set(v) = sp.edit().putBoolean("hide_offline", v).apply()

    var resumeLast: Boolean
        get() = sp.getBoolean("resume_last", true)
        set(v) = sp.edit().putBoolean("resume_last", v).apply()

    var autoSkip: Boolean
        get() = sp.getBoolean("auto_skip", true)
        set(v) = sp.edit().putBoolean("auto_skip", v).apply()

    var autoStart: Boolean
        get() = sp.getBoolean(KEY_AUTOSTART, false)
        set(v) = sp.edit().putBoolean(KEY_AUTOSTART, v).apply()

    var bangla: Boolean
        get() = sp.getBoolean("bangla", false)
        set(v) = sp.edit().putBoolean("bangla", v).apply()

    /** null = automatic (on for low-memory devices). */
    var lite: Boolean?
        get() = if (sp.contains("lite")) sp.getBoolean("lite", false) else null
        set(v) = if (v == null) sp.edit().remove("lite").apply() else sp.edit().putBoolean("lite", v).apply()

    var epgEnabled: Boolean
        get() = sp.getBoolean("epg", true)
        set(v) = sp.edit().putBoolean("epg", v).apply()

    var epgExtra: String
        get() = sp.getString("epg_extra", "") ?: ""
        set(v) = sp.edit().putString("epg_extra", v.trim()).apply()

    var pin: String?
        get() = sp.getString("pin", null)
        set(v) = sp.edit().putString("pin", v).apply()

    var lockedCategories: Set<String>
        get() = lines("locked_cats").toSet()
        set(v) = putLines("locked_cats", v)

    var lockedChannels: Set<String>
        get() = lines("locked_channels").toSet()
        set(v) = putLines("locked_channels", v)

    var introEnabled: Boolean
        get() = sp.getBoolean("intro", true)
        set(v) = sp.edit().putBoolean("intro", v).apply()

    var introSound: Boolean
        get() = sp.getBoolean("intro_sound", true)
        set(v) = sp.edit().putBoolean("intro_sound", v).apply()

    var lastUpdateCheck: Long
        get() = sp.getLong("last_update_check", 0L)
        set(v) = sp.edit().putLong("last_update_check", v).apply()

    companion object {
        const val NAME = "livetv"
        const val KEY_AUTOSTART = "auto_start"

        /** Loaded automatically on first start (Bangladesh + India free-to-air lists from iptv-org). */
        const val DEFAULT_PLAYLISTS =
            "https://iptv-org.github.io/iptv/countries/bd.m3u https://iptv-org.github.io/iptv/countries/in.m3u"

        /** Free XMLTV guides tried in addition to any guide link inside the playlist. */
        val DEFAULT_EPG = listOf(
            "https://epgshare01.online/epgshare01/epg_ripper_BD1.xml.gz",
            "https://epgshare01.online/epgshare01/epg_ripper_IN1.xml.gz",
        )
    }
}
