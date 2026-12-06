package com.sobuz.livetv.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.net.URLEncoder

/**
 * Official 24/7 live streams that Bangladeshi channels run on their own YouTube channels.
 * They open in the YouTube app (allowed by YouTube); they are not played inside this app.
 */
data class YtChannel(val name: String, val bn: String, val handle: String?, val query: String, val news: Boolean = true)

object YouTubeLive {

    val channels = listOf(
        // verified official handles
        YtChannel("Somoy TV", "সময় টিভি", "@somoynews360", "Somoy TV live"),
        YtChannel("Jamuna TV", "যমুনা টিভি", "@jamunatvbd", "Jamuna TV live"),
        YtChannel("Channel 24", "চ্যানেল ২৪", "@channel24digital", "Channel 24 live"),
        YtChannel("Independent TV", "ইনডিপেনডেন্ট টিভি", "@IndependentTelevision", "Independent Television live"),
        YtChannel("Ekattor TV", "একাত্তর টিভি", "@ekattortelevision", "Ekattor TV live"),
        // found through a live search on YouTube
        YtChannel("ATN News", "এটিএন নিউজ", null, "ATN News live"),
        YtChannel("DBC News", "ডিবিসি নিউজ", null, "DBC News live"),
        YtChannel("News24", "নিউজ২৪", null, "News24 Bangladesh live"),
        YtChannel("Channel i", "চ্যানেল আই", null, "Channel i live"),
        YtChannel("BTV", "বিটিভি", null, "BTV live Bangladesh Television"),
        YtChannel("BTV News", "বিটিভি নিউজ", null, "BTV News live"),
        YtChannel("RTV News", "আরটিভি নিউজ", null, "RTV News live"),
        YtChannel("NTV News", "এনটিভি নিউজ", null, "NTV News live"),
        YtChannel("Ekhon TV", "এখন টিভি", null, "Ekhon TV live"),
        YtChannel("Desh TV", "দেশ টিভি", null, "Desh TV live"),
        YtChannel("Bangla Vision", "বাংলাভিশন", null, "Bangla Vision News live"),
        YtChannel("Maasranga TV", "মাছরাঙা টিভি", null, "Maasranga TV live", news = false),
        YtChannel("Gazi TV", "গাজী টিভি", null, "Gazi TV live", news = false),
    )

    private val canonicalRegex = Regex("""<link rel="canonical" href="https://www\.youtube\.com/watch\?v=([\w-]{11})"""")
    private val videoIdRegex = Regex(""""videoId":"([\w-]{11})"""")

    /** Finds the id of the stream that is live right now (null if it can't be found). */
    suspend fun resolveLiveVideo(ch: YtChannel): String? = withContext(Dispatchers.IO) {
        runCatching {
            if (ch.handle != null) {
                fetch("https://www.youtube.com/${ch.handle}/live")?.let { html ->
                    canonicalRegex.find(html)?.groupValues?.get(1)?.let { return@runCatching it }
                }
            }
            val q = URLEncoder.encode(ch.query, "UTF-8")
            // sp=EgJAAQ%3D%3D = "Live" filter
            fetch("https://www.youtube.com/results?search_query=$q&sp=EgJAAQ%253D%253D")?.let { html ->
                videoIdRegex.find(html)?.groupValues?.get(1)
            }
        }.getOrNull()
    }

    private fun fetch(url: String): String? {
        val req = Request.Builder().url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36")
            .header("Accept-Language", "en-US,en;q=0.8")
            .header("Cookie", "CONSENT=YES+1")
            .build()
        return Net.client.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
    }

    private val ytPackages = listOf("com.google.android.youtube.tv", "com.google.android.youtube", "com.google.android.apps.youtube.kids")

    /** Opens the live stream (or a live search) in the YouTube app. Returns false if nothing could open it. */
    fun open(context: Context, ch: YtChannel, videoId: String?): Boolean {
        val pm = context.packageManager
        val installed = ytPackages.firstOrNull { pkg -> runCatching { pm.getPackageInfo(pkg, 0); true }.getOrDefault(false) }
        val intents = ArrayList<Intent>()
        if (videoId != null) {
            val uri = Uri.parse("https://www.youtube.com/watch?v=$videoId")
            if (installed != null) intents += Intent(Intent.ACTION_VIEW, uri).setPackage(installed)
            intents += Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$videoId"))
            intents += Intent(Intent.ACTION_VIEW, uri)
        }
        if (installed != null) intents += Intent(Intent.ACTION_SEARCH).setPackage(installed).putExtra("query", ch.query)
        val page = if (ch.handle != null) "https://www.youtube.com/${ch.handle}/live"
        else "https://www.youtube.com/results?search_query=" + URLEncoder.encode(ch.query, "UTF-8")
        intents += Intent(Intent.ACTION_VIEW, Uri.parse(page))
        for (i in intents) {
            try {
                context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        return false
    }
}
