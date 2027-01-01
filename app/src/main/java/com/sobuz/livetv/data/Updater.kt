package com.sobuz.livetv.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File

/** Checks GitHub Releases for a newer APK and installs it. */
class Updater(private val context: Context) {

    data class Release(val versionCode: Int, val name: String, val apkUrl: String, val notes: String)

    fun currentVersionCode(): Int = runCatching {
        val pi = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode
    }.getOrDefault(0)

    /** Tries the GitHub API first, then the plain release page (no API rate limit). */
    suspend fun latest(): Release? = withContext(Dispatchers.IO) {
        runCatching { latestViaApi() }.getOrNull() ?: runCatching { latestViaRedirect() }.getOrNull()
    }

    private fun latestViaRedirect(): Release? {
        val req = Request.Builder()
            .url("https://github.com/$REPO/releases/latest")
            .header("User-Agent", "AmarLiveTV")
            .head()
            .build()
        Net.client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return null
            val tag = r.request.url.toString().substringAfterLast("/tag/", "")
            val code = tag.substringAfterLast('.').toIntOrNull() ?: return null
            val apk = "https://github.com/$REPO/releases/latest/download/${com.sobuz.livetv.BuildConfig.APK_NAME}"
            return Release(code, tag, apk, "")
        }
    }

    private fun latestViaApi(): Release? {
        val req = Request.Builder()
            .url("https://api.github.com/repos/$REPO/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "AmarLiveTV")
            .build()
        Net.client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return null
            val o = JSONObject(r.body?.string() ?: return null)
            val tag = o.optString("tag_name")
            val code = tag.substringAfterLast('.').toIntOrNull() ?: return null
            val assets = o.optJSONArray("assets") ?: return null
            var apk: String? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name") == com.sobuz.livetv.BuildConfig.APK_NAME) apk = a.optString("browser_download_url")
            }
            return Release(code, o.optString("name").ifEmpty { tag }, apk ?: return null, o.optString("body"))
        }
    }

    suspend fun download(url: String, onProgress: (Int) -> Unit): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val file = File(dir, "update.apk")
            val req = Request.Builder().url(url).header("User-Agent", "AmarLiveTV").build()
            Net.client.newBuilder().readTimeout(60, java.util.concurrent.TimeUnit.SECONDS).build()
                .newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@runCatching null
                    val body = r.body ?: return@runCatching null
                    val total = body.contentLength()
                    var done = 0L
                    var last = -1
                    file.outputStream().use { out ->
                        body.byteStream().use { input ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                if (total > 0) {
                                    val pct = (done * 100 / total).toInt()
                                    if (pct != last) { last = pct; withContext(Dispatchers.Main) { onProgress(pct) } }
                                }
                            }
                        }
                    }
                }
            file
        }.getOrNull()
    }

    /** true if the system installer was opened; false if the user must first allow installs. */
    fun install(file: File): Boolean {
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
    }

    companion object {
        const val REPO = "sobuzshuvo1996-workspace/livetv-android-tv"
    }
}
