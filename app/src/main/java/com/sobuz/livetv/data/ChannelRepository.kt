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

    data class LoadResult(val channels: List<Channel>, val source: Source, val error: String?)

    private val cacheFile get() = File(context.filesDir, "playlist_cache.txt")

    fun urlList(): List<String> =
        prefs.playlistUrls.split('\n', ' ', ';', '\t').map { it.trim() }.filter { it.startsWith("http", true) }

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
                    val channels = build(ok.map { it.first to it.second!! })
                    if (channels.isNotEmpty()) {
                        cacheFile.writeText(ok.joinToString("\n") { "#LIVETV-SOURCE:${it.first}\n${it.second}" })
                        val failed = texts.size - ok.size
                        return@withContext LoadResult(
                            channels, Source.REMOTE,
                            if (failed > 0) "$failed playlist link(s) could not be loaded" else null,
                        )
                    }
                    error = "Playlist has no playable channels"
                } else error = "Could not download playlist (check internet)"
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

    private fun download(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", Net.UA).build()
        Net.client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IllegalStateException("HTTP ${r.code}")
            return r.body?.string() ?: ""
        }
    }
}
