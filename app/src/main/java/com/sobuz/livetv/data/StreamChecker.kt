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

    data class Health(val checkedAt: Long, val offline: Set<String>)

    private val file get() = File(context.filesDir, "health.json")

    fun loadCached(): Health? = runCatching {
        val o = JSONObject(file.readText())
        val a = o.getJSONArray("off")
        Health(o.getLong("t"), (0 until a.length()).map { a.getString(it) }.toSet())
    }.getOrNull()

    fun save(offline: Set<String>) {
        runCatching {
            file.writeText(JSONObject().put("t", System.currentTimeMillis()).put("off", JSONArray(offline.toList())).toString())
        }
    }

    /** Returns the set of dead stream URLs. */
    suspend fun check(channels: List<Channel>, onProgress: (done: Int, total: Int) -> Unit): Set<String> =
        withContext(Dispatchers.IO) {
            val unique = channels.flatMap { it.streams }.distinctBy { it.url }
            val total = unique.size
            val done = AtomicInteger(0)
            val offline = Collections.synchronizedSet(HashSet<String>())
            val sem = Semaphore(24)
            coroutineScope {
                unique.map { st ->
                    async {
                        sem.withPermit { if (!isAlive(st)) offline.add(st.url) }
                        val n = done.incrementAndGet()
                        if (n % 10 == 0 || n == total) withContext(Dispatchers.Main) { onProgress(n, total) }
                    }
                }.awaitAll()
            }
            HashSet(offline)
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
