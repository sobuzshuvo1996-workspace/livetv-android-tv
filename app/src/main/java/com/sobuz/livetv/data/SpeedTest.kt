package com.sobuz.livetv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.util.concurrent.TimeUnit

object SpeedTest {
    /** Downloads for up to ~8 s and returns the speed in Mbps (null if it failed). */
    suspend fun run(onProgress: (Double) -> Unit): Double? = withContext(Dispatchers.IO) {
        runCatching {
            val client = Net.client.newBuilder().readTimeout(15, TimeUnit.SECONDS).build()
            val req = Request.Builder().url("https://speed.cloudflare.com/__down?bytes=50000000")
                .header("User-Agent", Net.UA).build()
            client.newCall(req).execute().use { r ->
                val input = r.body?.byteStream() ?: return@runCatching null
                val buf = ByteArray(64 * 1024)
                val start = System.nanoTime()
                var bytes = 0L
                var lastReport = start
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    bytes += n
                    val now = System.nanoTime()
                    val secs = (now - start) / 1e9
                    if (now - lastReport > 500_000_000L && secs > 0) {
                        lastReport = now
                        val mbps = bytes * 8 / secs / 1e6
                        withContext(Dispatchers.Main) { onProgress(mbps) }
                    }
                    if (secs >= 8) break
                }
                val secs = (System.nanoTime() - start) / 1e9
                if (secs <= 0) null else bytes * 8 / secs / 1e6
            }
        }.getOrNull()
    }
}
