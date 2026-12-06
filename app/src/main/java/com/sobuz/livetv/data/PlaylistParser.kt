package com.sobuz.livetv.data

import org.json.JSONArray
import org.json.JSONObject

/** Parses M3U / M3U8 playlists and a simple JSON channel list format. */
object PlaylistParser {

    private val attrRegex = Regex("""([A-Za-z0-9_-]+)="([^"]*)"""")
    private val countryFromUrl = Regex("""countries/([a-z]{2})\.m3u""", RegexOption.IGNORE_CASE)

    data class Raw(
        val name: String, val url: String, val logo: String?, val group: String,
        val country: String, val tvgId: String, val userAgent: String?, val referrer: String?,
    )

    fun countryHintFor(sourceUrl: String?): String? =
        sourceUrl?.let { countryFromUrl.find(it)?.groupValues?.get(1)?.lowercase() }

    fun parse(text: String, countryHint: String? = null): List<Raw> {
        val t = text.trimStart('﻿', ' ', '\n', '\r', '\t')
        return if (t.startsWith("[") || t.startsWith("{")) parseJson(t) else parseM3u(t)
    }

    fun toChannels(raws: List<Raw>, hints: List<String?>): List<Channel> =
        raws.mapIndexed { i, r ->
            Channel(
                number = i + 1,
                name = r.name,
                url = r.url,
                logo = r.logo,
                group = r.group,
                categories = Categorizer.categorize(r.name, r.group, r.country, r.tvgId, hints.getOrNull(i)),
                userAgent = r.userAgent,
                referrer = r.referrer,
            )
        }

    private fun titleOf(line: String): String {
        val lastQuote = line.lastIndexOf('"')
        val comma = if (lastQuote >= 0) line.indexOf(',', lastQuote) else line.indexOf(',')
        return if (comma >= 0) line.substring(comma + 1).trim() else ""
    }

    private fun parseM3u(text: String): List<Raw> {
        val out = ArrayList<Raw>()
        var name: String? = null
        var logo: String? = null
        var group = ""
        var country = ""
        var tvgId = ""
        var ua: String? = null
        var ref: String? = null

        for (raw in text.lineSequence()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val attrs = attrRegex.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    name = titleOf(line).ifEmpty { attrs["tvg-name"] ?: "" }
                    logo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() }
                    group = attrs["group-title"] ?: ""
                    country = attrs["tvg-country"] ?: ""
                    tvgId = attrs["tvg-id"] ?: ""
                    attrs["user-agent"]?.let { ua = it }
                    attrs["http-user-agent"]?.let { ua = it }
                    attrs["http-referrer"]?.let { ref = it }
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> group = line.substringAfter(":").trim()
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substringAfter(":").trim()
                    val k = opt.substringBefore('=').lowercase()
                    val v = opt.substringAfter('=', "").trim()
                    when (k) {
                        "http-user-agent" -> ua = v
                        "http-referrer", "http-referer" -> ref = v
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    var url = line
                    if ('|' in url) {
                        val parts = url.split('|', limit = 2)
                        url = parts[0]
                        parts[1].split('&').forEach { kv ->
                            val k = kv.substringBefore('=').trim().lowercase()
                            val v = kv.substringAfter('=', "").trim()
                            when (k) {
                                "user-agent" -> ua = v
                                "referer", "referrer" -> ref = v
                            }
                        }
                    }
                    val lower = url.lowercase()
                    if (lower.startsWith("http://") || lower.startsWith("https://") ||
                        lower.startsWith("rtsp://") || lower.startsWith("rtmp://")
                    ) {
                        val title = name?.takeIf { it.isNotBlank() }
                            ?: url.substringBefore('?').trimEnd('/').substringAfterLast('/')
                        out += Raw(title, url, logo, group, country, tvgId, ua, ref)
                    }
                    name = null; logo = null; group = ""; country = ""; tvgId = ""; ua = null; ref = null
                }
            }
        }
        return out
    }

    private fun parseJson(text: String): List<Raw> {
        val arr: JSONArray = if (text.startsWith("[")) JSONArray(text) else {
            val o = JSONObject(text)
            o.optJSONArray("channels") ?: o.optJSONArray("items") ?: JSONArray()
        }
        val out = ArrayList<Raw>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val url = o.optString("url").ifEmpty { o.optString("stream").ifEmpty { o.optString("link") } }
            if (url.isEmpty()) continue
            out += Raw(
                name = o.optString("name").ifEmpty { "Channel ${i + 1}" },
                url = url,
                logo = o.optString("logo").takeIf { it.isNotBlank() },
                group = o.optString("group").ifEmpty { o.optString("category") },
                country = o.optString("country"),
                tvgId = o.optString("id"),
                userAgent = o.optString("userAgent").takeIf { it.isNotBlank() },
                referrer = o.optString("referrer").takeIf { it.isNotBlank() },
            )
        }
        return out
    }
}
