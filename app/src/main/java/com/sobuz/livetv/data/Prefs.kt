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
        get() = sp.getString("playlist_url", defaultPlaylists()) ?: defaultPlaylists()
        set(v) = sp.edit().putString("playlist_url", v.trim()).apply()

    /** Key for the phone setup page. Stays the same, so a saved QR / bookmark keeps working. */
    val setupKey: String
        get() = sp.getString("setup_key", null) ?: (1000 + kotlin.random.Random.nextInt(9000)).toString()
            .also { sp.edit().putString("setup_key", it).apply() }

    /** Entertainment link (your ISP movies & series). Its items go to the Movies / TV Series sections only. */
    var entertainmentUrl: String
        get() = sp.getString("entertainment_url", "") ?: ""
        set(v) = sp.edit().putString("entertainment_url", v.trim()).apply()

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

    var evenVolume: Boolean
        get() = sp.getBoolean("even_volume", true)
        set(v) = sp.edit().putBoolean("even_volume", v).apply()

    var nightMode: Boolean
        get() = sp.getBoolean("night_mode", false)
        set(v) = sp.edit().putBoolean("night_mode", v).apply()

    /** Hours without any button press before "Are you still watching?" (0 = off). */
    var stillWatchingHours: Int
        get() = sp.getInt("still_watching", 3)
        set(v) = sp.edit().putInt("still_watching", v).apply()

    var watermark: Boolean
        get() = sp.getBoolean("watermark", true)
        set(v) = sp.edit().putBoolean("watermark", v).apply()

    var previewEnabled: Boolean
        get() = sp.getBoolean("preview", true)
        set(v) = sp.edit().putBoolean("preview", v).apply()

    /** Programme reminders, one per line: channelUrl|startMs|title|channelName */
    var reminders: List<String>
        get() = lines("reminders")
        set(v) = putLines("reminders", v)

    /** Everything as JSON (for backup). */
    fun exportJson(): String {
        val o = org.json.JSONObject()
        sp.all.forEach { (k, v) ->
            val e = org.json.JSONObject()
            when (v) {
                is Boolean -> e.put("t", "b").put("v", v)
                is Int -> e.put("t", "i").put("v", v)
                is Long -> e.put("t", "l").put("v", v)
                is Float -> e.put("t", "f").put("v", v.toDouble())
                is String -> e.put("t", "s").put("v", v)
                is Set<*> -> e.put("t", "set").put("v", org.json.JSONArray(v.map { it.toString() }))
                else -> return@forEach
            }
            o.put(k, e)
        }
        return org.json.JSONObject().put("app", "AmarLiveTV").put("version", 1).put("prefs", o).toString(2)
    }

    /** Restores a backup made by [exportJson]. Returns false if the text is not a valid backup. */
    fun importJson(text: String): Boolean = runCatching {
        val root = org.json.JSONObject(text)
        if (root.optString("app") != "AmarLiveTV") return false
        val o = root.getJSONObject("prefs")
        val ed = sp.edit().clear()
        o.keys().forEach { k ->
            val e = o.getJSONObject(k)
            when (e.getString("t")) {
                "b" -> ed.putBoolean(k, e.getBoolean("v"))
                "i" -> ed.putInt(k, e.getInt("v"))
                "l" -> ed.putLong(k, e.getLong("v"))
                "f" -> ed.putFloat(k, e.getDouble("v").toFloat())
                "s" -> ed.putString(k, e.getString("v"))
                "set" -> { val a = e.getJSONArray("v"); ed.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
            }
        }
        ed.commit()
    }.getOrDefault(false)

    var lastUpdateCheck: Long
        get() = sp.getLong("last_update_check", 0L)
        set(v) = sp.edit().putLong("last_update_check", v).apply()

    companion object {
        const val NAME = "livetv"
        const val KEY_AUTOSTART = "auto_start"

        /** Loaded automatically on first start (Bangladesh + India free-to-air lists from iptv-org). */
        const val DEFAULT_PLAYLISTS =
            "https://iptv-org.github.io/iptv/countries/bd.m3u https://iptv-org.github.io/iptv/countries/in.m3u"

        /** Extra free Bangla/Indian lists added by default on Android TV boxes only. */
        val TV_EXTRA_PLAYLISTS = listOf(
            "https://raw.githubusercontent.com/Shadmanislam/bdiptv/master/BD%20IPTV.m3u",
            "https://raw.githubusercontent.com/saeidrahmanbd/BDIX-IPTV/main/IPTV-Playlist.m3u",
            "https://github.com/abusaeeidx/Mrgify-BDIX-IPTV/raw/main/playlist.m3u",
        )

        /** Default playlist list for this build: TV boxes get the extra lists too. */
        fun defaultPlaylists(): String =
            if (com.sobuz.livetv.BuildConfig.IS_TV) (listOf(DEFAULT_PLAYLISTS) + TV_EXTRA_PLAYLISTS).joinToString(" ")
            else DEFAULT_PLAYLISTS

        /** Free XMLTV guides tried in addition to any guide link inside the playlist. */
        val DEFAULT_EPG = listOf(
            "https://epgshare01.online/epgshare01/epg_ripper_BD1.xml.gz",
            "https://epgshare01.online/epgshare01/epg_ripper_IN1.xml.gz",
        )
    }
}
