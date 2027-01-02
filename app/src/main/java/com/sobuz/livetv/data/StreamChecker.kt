package com.sobuz.livetv.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

/**
 * Checks in the background which channels actually respond, so dead links
 * (very common in public playlists) can be hidden instead of spinning forever.
 */
class StreamChecker(private val context: Context) {

    data class Health(val checkedAt: Long, val offline: Set<String>, val latency: Map<String, Long> = emptyMap())

    /** Dead links, and how long each working link took to answer (ms). */
    data class Result(val dead: Set<String>, val latency: Map<String, Long>)

    private val file get() = File(context.filesDir, "health.json")

    fun loadCached(): Health? = runCatching {
        val o = JSONObject(file.readText())
        val a = o.getJSONArray("off")
        val lat = HashMap<String, Long>()
        o.optJSONObject("lat")?.let { m -> m.keys().forEach { k -> lat[k] = m.getLong(k) } }
        Health(o.getLong("t"), (0 until a.length()).map { a.getString(it) }.toSet(), lat)
    }.getOrNull()

    fun save(result: Result) {
        runCatching {
            val lat = JSONObject()
            result.latency.forEach { (k, v) -> lat.put(k, v) }
            file.writeText(JSONObject().put("t", System.currentTimeMillis())
                .put("off", JSONArray(result.dead.toList())).put("lat", lat).toString())
        }
    }

    suspend fun check(channels: List<Channel>, onProgress: (done: Int, total: Int) -> Unit): Result =
        withContext(Dispatchers.IO) {
            val unique = channels.flatMap { it.streams }.distinctBy { it.url }
            val total = unique.size
            val done = AtomicInteger(0)
            val offline = Collections.synchronizedSet(HashSet<String>())
            val latency = java.util.concurrent.ConcurrentHashMap<String, Long>()
            // TV boxes are weak: probe fewer streams at once so the UI stays smooth
            val sem = Semaphore(if (com.sobuz.livetv.BuildConfig.IS_TV) 6 else 16)
            coroutineScope {
                unique.map { st ->
                    async {
                        sem.withPermit {
                            val t0 = System.nanoTime()
                            val alive = isAlive(st)
                            if (alive) latency[st.url] = (System.nanoTime() - t0) / 1_000_000L
                            if (!alive) offline.add(st.url)
                        }
                        val n = done.incrementAndGet()
                        // Fewer UI updates: every progress change recomposes the whole home screen
                        if (n % 50 == 0 || n == total) withContext(Dispatchers.Main) { onProgress(n, total) }
                    }
                }.awaitAll()
            }
            Result(HashSet(offline), HashMap(latency))
        }

    private fun isAlive(ch: StreamSource): Boolean {
        if (!ch.url.startsWith("http", ignoreCase = true)) return true
        repeat(2) { attempt ->
            val result = probe(ch)
            if (result != null) return result
            if (attempt == 0) Thread.sleep(300)
        }
        return false
    }

    /** true = alive, false = definitely dead, null = network hiccup (try again). */
    private fun probe(ch: StreamSource): Boolean? = try {
        val req = Request.Builder()
            .url(ch.url)
            .header("User-Agent", ch.userAgent ?: Net.UA)
            .apply { ch.referrer?.let { header("Referer", it) } }
            .build()
        Net.checkClient.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return@use false
            val body = r.body ?: return@use true
            val type = r.header("Content-Type").orEmpty().lowercase()
            val isPlaylist = "mpegurl" in type || ".m3u8" in ch.url.lowercase()
            if (!isPlaylist) return@use true
            val buf = ByteArray(4096)
            var read = 0
            body.byteStream().use { input ->
                while (read < buf.size) {
                    val n = input.read(buf, read, buf.size - read)
                    if (n <= 0) break
                    read += n
                }
            }
            String(buf, 0, read).contains("#EXT")
        }
    } catch (e: java.net.UnknownHostException) {
        false
    } catch (e: java.io.InterruptedIOException) {
        null
    } catch (e: Exception) {
        false
    }
}
