package com.sobuz.livetv.data

import android.content.Context
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.GZIPInputStream

data class Programme(val start: Long, val stop: Long, val title: String, val desc: String?)

/**
 * Free TV guide (XMLTV, plain or .gz). Only programmes for channels in the
 * current list and for the next ~14 hours are kept, so memory stays small.
 */
class EpgRepository(private val context: Context) {

    private val cacheFile get() = File(context.filesDir, "epg_cache.json")

    /** Map of channel url (id) -> programmes sorted by start time. */
    suspend fun load(urls: List<String>, channels: List<Channel>, force: Boolean): Map<String, List<Programme>> =
        withContext(Dispatchers.IO) {
            if (!force) readCache(channels)?.let { return@withContext it }
            val byTvg = HashMap<String, Channel>()
            val byName = HashMap<String, Channel>()
            channels.forEach { ch ->
                if (ch.tvgId.isNotBlank()) byTvg[ch.tvgId.lowercase().substringBefore('@')] = ch
                byName.putIfAbsent(ch.normName, ch)
            }
            val result = HashMap<String, MutableList<Programme>>()
            for (u in urls.distinct()) {
                runCatching { parseUrl(u, byTvg, byName, result) }
            }
            val sorted = result.mapValues { (_, v) -> v.distinctBy { it.start }.sortedBy { it.start } }
            if (sorted.isNotEmpty()) writeCache(sorted)
            sorted
        }

    private fun readCache(channels: List<Channel>): Map<String, List<Programme>>? = runCatching {
        if (!cacheFile.exists() || System.currentTimeMillis() - cacheFile.lastModified() > 8 * 3600_000L) return null
        val ids = channels.mapTo(HashSet()) { it.url }
        val o = JSONObject(cacheFile.readText())
        val out = HashMap<String, List<Programme>>()
        o.keys().forEach { k ->
            if (k !in ids) return@forEach
            val a = o.getJSONArray(k)
            out[k] = (0 until a.length()).map {
                val p = a.getJSONArray(it)
                Programme(p.getLong(0), p.getLong(1), p.getString(2), p.optString(3).ifEmpty { null })
            }
        }
        out
    }.getOrNull()

    private fun writeCache(map: Map<String, List<Programme>>) {
        runCatching {
            val o = JSONObject()
            map.forEach { (k, list) ->
                o.put(k, JSONArray(list.map { JSONArray().put(it.start).put(it.stop).put(it.title).put(it.desc ?: "") }))
            }
            cacheFile.writeText(o.toString())
        }
    }

    private fun parseUrl(
        url: String,
        byTvg: Map<String, Channel>,
        byName: Map<String, Channel>,
        out: HashMap<String, MutableList<Programme>>,
    ) {
        val req = Request.Builder().url(url).header("User-Agent", Net.UA).build()
        Net.client.newBuilder().readTimeout(30, java.util.concurrent.TimeUnit.SECONDS).build()
            .newCall(req).execute().use { r ->
                if (!r.isSuccessful) return
                val raw = BufferedInputStream(r.body?.byteStream() ?: return)
                raw.mark(4)
                val b1 = raw.read(); val b2 = raw.read()
                raw.reset()
                val input: InputStream = if (b1 == 0x1f && b2 == 0x8b) GZIPInputStream(raw, 65536) else raw
                input.use { parseXml(it, byTvg, byName, out) }
            }
    }

    private fun parseXml(
        input: InputStream,
        byTvg: Map<String, Channel>,
        byName: Map<String, Channel>,
        out: HashMap<String, MutableList<Programme>>,
    ) {
        val fmt = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)
        val fmtNoZone = SimpleDateFormat("yyyyMMddHHmmss", Locale.US)
        fun time(s: String?): Long? = s?.trim()?.let {
            runCatching { fmt.parse(it)?.time }.getOrNull() ?: runCatching { fmtNoZone.parse(it.take(14))?.time }.getOrNull()
        }

        val now = System.currentTimeMillis()
        val from = now - 2 * 3600_000L
        val to = now + 14 * 3600_000L
        val idToChannel = HashMap<String, Channel?>()

        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(input, null)

        var curChannelId: String? = null
        var progChannel: Channel? = null
        var progStart = 0L
        var progStop = 0L
        var title: String? = null
        var desc: String? = null
        var tag: String? = null

        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> {
                    tag = p.name
                    when (p.name) {
                        "channel" -> {
                            val cid = p.getAttributeValue(null, "id")
                            curChannelId = cid
                            if (cid != null && idToChannel[cid] == null) {
                                val id = cid.lowercase().substringBefore('@')
                                idToChannel[cid] = byTvg[id] ?: byName[normalizeName(id.substringBeforeLast('.'))]
                            }
                        }
                        "programme" -> {
                            val cid = p.getAttributeValue(null, "channel")
                            progChannel = cid?.let { idToChannel[it] ?: byTvg[it.lowercase().substringBefore('@')] }
                            progStart = time(p.getAttributeValue(null, "start")) ?: 0L
                            progStop = time(p.getAttributeValue(null, "stop")) ?: 0L
                            title = null; desc = null
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = p.text?.trim().orEmpty()
                    if (text.isNotEmpty()) when (tag) {
                        "display-name" -> {
                            val id = curChannelId
                            if (id != null && idToChannel[id] == null) idToChannel[id] = byName[normalizeName(text)]
                        }
                        "title" -> if (progChannel != null && title == null) title = text
                        "desc" -> if (progChannel != null && desc == null) desc = text.take(300)
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (p.name) {
                        "channel" -> curChannelId = null
                        "programme" -> {
                            val ch = progChannel
                            val t = title
                            if (ch != null && t != null && progStop > from && progStart < to && progStop > progStart) {
                                out.getOrPut(ch.url) { ArrayList() }.add(Programme(progStart, progStop, t, desc))
                            }
                            progChannel = null
                        }
                    }
                    tag = null
                }
            }
            ev = p.next()
        }
    }
}

fun List<Programme>.nowAndNext(time: Long = System.currentTimeMillis()): Pair<Programme?, Programme?> {
    val i = indexOfFirst { time >= it.start && time < it.stop }
    if (i >= 0) return this[i] to getOrNull(i + 1)
    return null to firstOrNull { it.start > time }
}
