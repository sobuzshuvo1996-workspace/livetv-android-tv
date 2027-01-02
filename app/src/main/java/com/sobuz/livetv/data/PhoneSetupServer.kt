package com.sobuz.livetv.data

import android.os.Handler
import android.os.Looper
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import kotlin.concurrent.thread
import kotlin.random.Random

/**
 * Tiny web server on the local Wi-Fi, used while the "Set up from phone" screen is open.
 * The phone scans a QR code, gets a page to paste playlist links, and can download / restore a backup.
 * A random key in the address keeps other people on the network out.
 */
class PhoneSetupServer(
    val key: String,
    private val current: () -> Map<String, String>,
    private val backupJson: () -> String,
    private val onSave: (main: String, extra: String, epg: String, ent: String) -> Unit,
    private val onRestore: (json: String) -> Boolean,
) {
    private val main = Handler(Looper.getMainLooper())
    private var socket: ServerSocket? = null
    @Volatile private var running = false
    var port = 0; private set

    fun start(): String? {
        for (p in listOf(8765, 8766, 8767, 8788, 0)) {
            val s = runCatching { ServerSocket(p) }.getOrNull() ?: continue
            socket = s
            port = s.localPort
            break
        }
        val s = socket ?: return null
        running = true
        thread(name = "phone-setup", isDaemon = true) {
            while (running) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { handle(c) }; runCatching { c.close() } }
            }
        }
        val ip = localIp() ?: return null
        return "http://$ip:$port/?k=$key"
    }

    fun stop() {
        running = false
        runCatching { socket?.close() }
        socket = null
    }

    private fun handle(c: Socket) {
        c.soTimeout = 15_000
        val input = BufferedInputStream(c.getInputStream())
        val requestLine = readLine(input) ?: return
        val headers = HashMap<String, String>()
        while (true) {
            val l = readLine(input) ?: break
            if (l.isEmpty()) break
            val i = l.indexOf(':')
            if (i > 0) headers[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim()
        }
        val parts = requestLine.split(' ')
        if (parts.size < 2) return
        val method = parts[0]
        val pathQ = parts[1]
        val path = pathQ.substringBefore('?')
        val query = parse(pathQ.substringAfter('?', ""))
        val len = headers["content-length"]?.toIntOrNull()?.coerceAtMost(2_000_000) ?: 0
        val body = if (len > 0) String(readN(input, len), Charsets.UTF_8) else ""
        val form = if (method == "POST") parse(body) else emptyMap()
        val k = query["k"] ?: form["k"]
        val out = c.getOutputStream()
        fun send(code: String, type: String, content: String, extra: String = "") {
            val bytes = content.toByteArray(Charsets.UTF_8)
            out.write(("HTTP/1.1 $code\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\n$extra" +
                "Cache-Control: no-store\r\nConnection: close\r\n\r\n").toByteArray())
            out.write(bytes)
            out.flush()
        }
        if (k != key) { send("403 Forbidden", "text/plain; charset=utf-8", "Wrong key - scan the QR code on the TV again."); return }

        when {
            method == "GET" && path == "/backup" -> send(
                "200 OK", "application/json; charset=utf-8", backupJson(),
                "Content-Disposition: attachment; filename=\"amar-live-tv-backup.json\"\r\n",
            )
            method == "POST" && path == "/save" -> {
                val m = form["main"].orEmpty(); val e = form["extra"].orEmpty(); val g = form["epg"].orEmpty(); val en = form["ent"].orEmpty()
                main.post { onSave(m, e, g, en) }
                send("200 OK", "text/html; charset=utf-8", page(current(), "Saved! The TV is reloading the channels. / সেভ হয়েছে! টিভিতে চ্যানেল রিলোড হচ্ছে।"))
            }
            method == "POST" && path == "/restore" -> {
                val json = form["data"].orEmpty()
                val lock = Object()
                var ok = false
                main.post { ok = onRestore(json); synchronized(lock) { lock.notifyAll() } }
                synchronized(lock) { lock.wait(3000) }
                send("200 OK", "text/html; charset=utf-8", page(current(),
                    if (ok) "Backup restored – the TV app is restarting. / ব্যাকআপ ফেরত এসেছে – অ্যাপ নতুন করে চালু হচ্ছে।"
                    else "That is not a valid Amar Live TV backup. / এটি সঠিক ব্যাকআপ ফাইল নয়।"))
            }
            else -> send("200 OK", "text/html; charset=utf-8", page(current(), null))
        }
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun page(v: Map<String, String>, msg: String?): String = """
<!DOCTYPE html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Amar Live TV – Phone setup</title>
<style>
body{margin:0;font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;background:#05110b;color:#f0f8f3}
.w{max-width:560px;margin:0 auto;padding:22px 18px 40px}
h1{font-size:22px;margin:0 0 4px}h1 b{color:#22d184}.sub{color:#9db8aa;font-size:14px;margin-bottom:18px}
.card{background:#0f2119;border:1px solid #1d3b2c;border-radius:14px;padding:16px;margin:14px 0}
label{display:block;font-weight:600;margin:10px 0 6px}small{color:#9db8aa;display:block;margin-bottom:6px}
textarea,input[type=text]{width:100%;box-sizing:border-box;background:#06150e;color:#fff;border:1px solid #2a4a3a;border-radius:10px;padding:10px;font-size:15px}
textarea{min-height:70px}
button,.btn{display:inline-block;margin-top:12px;background:#22d184;color:#04130b;border:0;border-radius:10px;padding:12px 18px;font-size:16px;font-weight:700;text-decoration:none}
.sec{background:#1d3b2c;color:#f0f8f3}.msg{background:#123d29;border-radius:10px;padding:12px;margin:10px 0}
</style></head><body><div class="w">
<h1>amar <b>tv</b> · Phone setup</h1><div class="sub">ফোন থেকে লিংক বসান · Paste links from your phone</div>
${if (msg != null) "<div class=\"msg\">${esc(msg)}</div>" else ""}
<form class="card" method="post" action="/save">
<input type="hidden" name="k" value="$key">
<label>Main playlist / মূল প্লেলিস্ট</label><small>M3U / M3U8 – several links separated by a space</small>
<textarea name="main">${esc(v["main"].orEmpty())}</textarea>
<label>My ISP / extra playlist / ISP প্লেলিস্ট</label><small>Added on top of the main list</small>
<textarea name="extra">${esc(v["extra"].orEmpty())}</textarea>
<label>Extra TV guide (XMLTV) / টিভি গাইড</label><small>Optional</small>
<input type="text" name="epg" value="${esc(v["epg"].orEmpty())}">
<label>Movies &amp; TV series / মুভি ও টিভি সিরিজ</label><small>Your ISP movie/series M3U link. Shows only in the Movies and TV Series sections.</small>
<input type="text" name="ent" value="${esc(v["ent"].orEmpty())}">
<button type="submit">Save to TV / টিভিতে সেভ</button>
</form>
<div class="card"><label>Backup / ব্যাকআপ</label><small>Favorites, locks, settings – everything in one file.</small>
<a class="btn" href="/backup?k=$key">Download backup</a></div>
<form class="card" method="post" action="/restore" id="rf">
<input type="hidden" name="k" value="$key">
<label>Restore / ফেরত আনুন</label><small>Choose a backup file (or paste its text).</small>
<input type="file" id="f" accept=".json,application/json"><br><br>
<textarea name="data" id="d" placeholder="{ ... }"></textarea>
<button type="submit" class="sec">Restore to TV</button>
</form>
<div class="sub">Designed &amp; developed by Sobuz Islam Shuvo</div>
</div>
<script>document.getElementById('f').onchange=function(e){var r=new FileReader();r.onload=function(){document.getElementById('d').value=r.result};r.readAsText(e.target.files[0]);};</script>
</body></html>
""".trimIndent()

    private fun readLine(inp: InputStream): String? {
        val b = ByteArrayOutputStream()
        while (true) {
            val c = inp.read()
            if (c < 0) return if (b.size() == 0) null else b.toString("UTF-8")
            if (c == '\n'.code) break
            if (c != '\r'.code) b.write(c)
            if (b.size() > 16_384) break
        }
        return b.toString("UTF-8")
    }

    private fun readN(inp: InputStream, n: Int): ByteArray {
        val buf = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = inp.read(buf, off, n - off)
            if (r < 0) break
            off += r
        }
        return if (off == n) buf else buf.copyOf(off)
    }

    private fun parse(s: String): Map<String, String> =
        s.split('&').filter { it.isNotEmpty() }.associate {
            val k = URLDecoder.decode(it.substringBefore('='), "UTF-8")
            val v = URLDecoder.decode(it.substringAfter('=', ""), "UTF-8")
            k to v
        }

    companion object {
        fun localIp(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("eth")) 0 else 1 }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
        }.getOrNull()
    }
}
