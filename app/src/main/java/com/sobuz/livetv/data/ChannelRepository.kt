package com.sobuz.livetv.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class ChannelRepository(private val context: Context) {

    enum class Source { REMOTE, CACHE, BUILT_IN }

    data class LoadResult(val channels: List<Channel>, val source: Source, val error: String?)

    private val prefs = context.getSharedPreferences("livetv", Context.MODE_PRIVATE)
    private val cacheFile get() = File(context.filesDir, "playlist_cache.txt")

    /** One or more playlist URLs, separated by new lines, spaces or semicolons. */
    var playlistUrls: String
        get() = prefs.getString("playlist_url", DEFAULT_PLAYLISTS) ?: DEFAULT_PLAYLISTS
        set(value) = prefs.edit().putString("playlist_url", value.trim()).apply()

    var lastChannelUrl: String?
        get() = prefs.getString("last_channel", null)
        set(value) = prefs.edit().putString("last_channel", value).apply()

    fun urlList(): List<String> =
        playlistUrls.split('\n', ' ', ';', '\t').map { it.trim() }.filter { it.startsWith("http", true) }

    suspend fun load(): LoadResult = withContext(Dispatchers.IO) {
        val urls = urlList()
        var error: String? = null
        if (urls.isNotEmpty()) {
            try {
                val texts = coroutineScope {
                    urls.map { u -> async { u to runCatching { download(u) }.getOrNull() } }.awaitAll()
                }
                val ok = texts.filter { it.second != null }
                if (ok.isNotEmpty()) {
                    val channels = build(ok.map { it.first to it.second!! })
                    if (channels.isNotEmpty()) {
                        // cache: store each source separated by a marker
                        cacheFile.writeText(ok.joinToString("\n") { "#LIVETV-SOURCE:${it.first}\n${it.second}" })
                        val failed = texts.size - ok.size
                        return@withContext LoadResult(
                            channels, Source.REMOTE,
                            if (failed > 0) "$failed playlist link(s) could not be loaded" else null,
                        )
                    }
                    error = "Playlist has no playable channels"
                } else error = "Could not download playlist (check link / internet)"
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            }
            if (cacheFile.exists()) {
                val cached = runCatching { build(splitCache(cacheFile.readText())) }.getOrDefault(emptyList())
                if (cached.isNotEmpty()) return@withContext LoadResult(cached, Source.CACHE, error)
            }
        }
        val builtIn = context.assets.open("channels.m3u").bufferedReader().use { it.readText() }
        LoadResult(build(listOf("" to builtIn)), Source.BUILT_IN, error)
    }

    private fun splitCache(text: String): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        var src = ""
        val sb = StringBuilder()
        text.lineSequence().forEach { line ->
            if (line.startsWith("#LIVETV-SOURCE:")) {
                if (sb.isNotEmpty()) out += src to sb.toString()
                sb.setLength(0)
                src = line.removePrefix("#LIVETV-SOURCE:")
            } else sb.append(line).append('\n')
        }
        if (sb.isNotEmpty()) out += src to sb.toString()
        return out
    }

    private fun build(sources: List<Pair<String, String>>): List<Channel> {
        val raws = ArrayList<PlaylistParser.Raw>()
        val hints = ArrayList<String?>()
        val seen = HashSet<String>()
        for ((url, text) in sources) {
            val hint = PlaylistParser.countryHintFor(url)
            for (r in PlaylistParser.parse(text)) {
                if (seen.add(r.url)) { raws += r; hints += hint }
            }
        }
        return PlaylistParser.toChannels(raws, hints)
    }

    companion object {
        /** Loaded automatically on first start (Bangladesh + India free-to-air lists from iptv-org). */
        const val DEFAULT_PLAYLISTS =
            "https://iptv-org.github.io/iptv/countries/bd.m3u https://iptv-org.github.io/iptv/countries/in.m3u"
    }

    private fun download(startUrl: String): String {
        var url = startUrl
        repeat(6) {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android TV) AmarLiveTV/1.0")
                setRequestProperty("Accept", "*/*")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: throw IllegalStateException("Bad redirect")
                    url = URL(URL(url), loc).toString()
                    return@repeat
                }
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                return conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Too many redirects")
    }
}
