package com.sobuz.livetv.data

import android.content.Context

enum class Quality(val label: String) {
    AUTO("Auto (recommended)"),
    HIGH("Best quality"),
    SAVER("Data saver (480p)"),
}

enum class Aspect(val label: String) {
    FIT("Fit"),
    FILL("Stretch"),
    ZOOM("Zoom"),
}

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("livetv", Context.MODE_PRIVATE)

    var playlistUrls: String
        get() = sp.getString("playlist_url", DEFAULT_PLAYLISTS) ?: DEFAULT_PLAYLISTS
        set(v) = sp.edit().putString("playlist_url", v.trim()).apply()

    var lastChannelUrl: String?
        get() = sp.getString("last_channel", null)
        set(v) = sp.edit().putString("last_channel", v).apply()

    var favorites: Set<String>
        get() = sp.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("favorites", HashSet(v)).apply()

    var recent: List<String>
        get() = (sp.getString("recent", "") ?: "").split('\n').filter { it.isNotBlank() }
        set(v) = sp.edit().putString("recent", v.joinToString("\n")).apply()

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

    companion object {
        /** Loaded automatically on first start (Bangladesh + India free-to-air lists from iptv-org). */
        const val DEFAULT_PLAYLISTS =
            "https://iptv-org.github.io/iptv/countries/bd.m3u https://iptv-org.github.io/iptv/countries/in.m3u"
    }
}
