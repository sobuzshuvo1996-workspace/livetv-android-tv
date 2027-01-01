package com.sobuz.livetv.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

class ChannelRepository(private val context: Context, private val prefs: Prefs) {

    enum class Source { REMOTE, CACHE, BUILT_IN }

    data class LoadResult(val channels: List<Channel>, val source: Source, val error: String?, val epgUrls: List<String> = emptyList())

    private val seriesPattern = Regex("""(?i)\bS\d{1,2}\s*E\d{1,3}\b|\bseason\b|\bepisode\b|\bseries\b|\bep\.?\s?\d+\b|সিরিজ|নাটক|পর্ব""")

    private val cacheFile get() = File(context.filesDir, "playlist_cache.txt")

    fun urlList(): List<String> =
        (prefs.extraPlaylists + " " + prefs.playlistUrls + " " + prefs.entertainmentUrl).split('\n', ' ', ';', '\t')
            .map { it.trim() }.filter { it.startsWith("http", true) }.distinct()

    suspend fun load(): LoadResult = withContext(Dispatchers.IO) {
        val urls = urlList()
        var error: String? = null
        if (urls.isNotEmpty()) {
            try {
                val texts = coroutineScope {
                    urls.map { u -> async { u to runCatching { download(u) }.getOrNull() } }.awaitAll()
                }
                val ok = texts.filter { !it.second.isNullOrBlank() }
                if (ok.isNotEmpty()) {
                    val (channels, epg) = build(ok.map { it.first to it.second!! })
                    if (channels.isNotEmpty()) {
                        cacheFile.writeText(ok.joinToString("\n") { "#LIVETV-SOURCE:${it.first}\n${it.second}" })
                        val failed = texts.size - ok.size
                        return@withContext LoadResult(
                            channels, Source.REMOTE,
                            if (failed > 0) "$failed playlist link(s) could not be loaded" else null,
                            epg,
                        )
                    }
                    error = "Playlist has no playable channels"
                } else error = "Could not download playlist (check internet)"
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            }
            if (cacheFile.exists()) {
                val cached = runCatching { build(splitCache(cacheFile.readText())) }.getOrNull()
                if (cached != null && cached.first.isNotEmpty()) {
                    return@withContext LoadResult(cached.first, Source.CACHE, error, cached.second)
                }
            }
        }
        val builtIn = context.assets.open("channels.m3u").bufferedReader().use { it.readText() }
        LoadResult(build(listOf("" to builtIn)).first, Source.BUILT_IN, error)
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

    /** Parses all playlists and merges channels with the same name into one entry with backup links. */
    private fun build(sources: List<Pair<String, String>>): Pair<List<Channel>, List<String>> {
        val groups = LinkedHashMap<String, MutableList<Pair<PlaylistParser.Raw, String?>>>()
        val idToKey = HashMap<String, String>()
        val seenUrls = HashSet<String>()
        val epg = LinkedHashSet<String>()
        val entLinks = HashSet<String>()  // stream urls that came from the entertainment link
        val entPlaylist = prefs.entertainmentUrl.trim()
        for ((url, text) in sources) {
            val hint = PlaylistParser.countryHintFor(url)
            val parsed = PlaylistParser.parse(text)
            epg += parsed.epgUrls
            for (r in parsed.raws) {
                if (!seenUrls.add(r.url)) continue
                if (entPlaylist.isNotEmpty() && url == entPlaylist) entLinks += r.url
                // Same tvg-id = same channel, even if the name differs; otherwise match by cleaned name.
                val id = r.tvgId.lowercase().substringBefore('@').trim()
                val nameKey = channelNameKey(r.name).ifEmpty { r.url }
                val key = (if (id.isNotEmpty()) idToKey[id] else null) ?: nameKey
                if (id.isNotEmpty()) idToKey.putIfAbsent(id, key)
                groups.getOrPut(key) { ArrayList() }.add(r to hint)
            }
        }
        val channels = groups.values.mapIndexed { i, list ->
            val first = list[0].first
            Channel(
                number = i + 1,
                name = first.name.replace(Regex("""\s*\((\d{3,4}p|\d{3,4}i)\)"""), "").trim(),
                streams = list.map { (r, _) -> StreamSource(r.url, r.userAgent, r.referrer) },
                logo = list.firstNotNullOfOrNull { it.first.logo }
                    ?: LogoFallback.find(context, list.firstOrNull { it.first.tvgId.isNotBlank() }?.first?.tvgId ?: "", first.name),
                group = first.group,
                tvgId = list.firstOrNull { it.first.tvgId.isNotBlank() }?.first?.tvgId ?: "",
                categories = if (list[0].first.url in entLinks) {
                    // Entertainment link: everything is a movie or a series, never a live channel.
                    setOf(if (seriesPattern.containsMatchIn(first.name + " " + first.group)) Category.SERIES else Category.MOVIES)
                } else Categorizer.categorize(
                    first.name, list.joinToString(";") { it.first.group }, first.country, first.tvgId, list[0].second,
                ),
                isEntertainment = list[0].first.url in entLinks,
            )
        }
        return channels to epg.toList()
    }

    private fun download(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", Net.UA).build()
        Net.client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IllegalStateException("HTTP ${r.code}")
            return r.body?.string() ?: ""
        }
    }
}
