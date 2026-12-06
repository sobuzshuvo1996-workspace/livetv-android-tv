package com.sobuz.livetv.data

import android.content.Context
import org.json.JSONObject

/** Logos for channels whose playlist has none (Bangladesh + India, from the iptv-org database, bundled). */
object LogoFallback {
    @Volatile private var map: Map<String, String>? = null

    private fun load(context: Context): Map<String, String> {
        map?.let { return it }
        val m = runCatching {
            val o = JSONObject(context.assets.open("logos.json").bufferedReader().use { it.readText() })
            val out = HashMap<String, String>(o.length() * 2)
            o.keys().forEach { k -> out[k] = o.getString(k) }
            out
        }.getOrDefault(HashMap())
        map = m
        return m
    }

    fun find(context: Context, tvgId: String, name: String): String? {
        val m = load(context)
        if (tvgId.isNotBlank()) m["#" + tvgId.lowercase().substringBefore('@')]?.let { return it }
        val n = normalizeName(name)
        return m[n] ?: m[n.removeSuffix("hd")] ?: m[n + "tv"] ?: m[n.removeSuffix("tv")]
    }
}
