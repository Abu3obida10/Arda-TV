package com.uobidah.madridlauncher.iptv

import java.io.BufferedReader

/**
 * Reads a provider's channel list.
 *
 * Written against what providers actually emit, not against the M3U spec:
 * quoted and unquoted attributes, #EXTGRP instead of group-title, player
 * option lines between an entry and its URL, bare URL lists with no #EXTINF at
 * all, an HLS media manifest pasted in by mistake, and Xtream's JSON catalogs.
 *
 * Two entry points, one rule set:
 *  - [parse] over a String, for tests and small in-memory cases;
 *  - [parse] over a [BufferedReader], which is what the app uses: a real
 *    provider list is read line by line and never held in memory as text, so a
 *    1 GB box can open a 200 MB playlist.
 *
 * Pure Kotlin on purpose: no Android types, so the whole parser runs under a
 * plain JVM test.
 */
object M3uParser {

    /** The schemes a stream URL can start with in a real playlist. */
    private val SCHEME = Regex("^(?i)(https?|rtmps?|rtsp|rtp|udp|mms|mmsh|plugin|file)://")

    /** key=value, with the value quoted either way or bare. */
    private val ATTR = Regex(
        """([A-Za-z0-9_\-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s,"']+))""",
    )

    /** Lines that mean "this file is one HLS stream, not a channel list". */
    private val HLS_MARKERS = listOf("#EXT-X-TARGETDURATION", "#EXT-X-STREAM-INF", "#EXT-X-MEDIA-SEQUENCE")

    /**
     * A ceiling on channels held in memory, not on the file. Measured at about
     * 335 bytes per channel, 200k is roughly 67 MB: well above any real provider
     * list, and still something a 1 GB box can hold. Over it, the list loads the
     * first 200k and warns in Arabic rather than failing.
     */
    const val MAX_CHANNELS: Int = 200_000

    /** JSON has to be held whole; this is the ceiling for that one case. */
    const val MAX_JSON_CHARS: Int = 64 * 1024 * 1024

    // ------------------------------------------------------------ entry points

    /**
     * @param sourceUrl the URL the text came from, if any. Only used to name a
     *   single stream when the file turns out to be an HLS manifest.
     */
    fun parse(text: String, sourceUrl: String? = null): ParseResult {
        val body = text.removePrefix("\uFEFF")
        if (body.isBlank()) return ParseResult.Failure(ParseFailure(ParseErrorKind.EMPTY))
        val head = body.trimStart()
        if (head.startsWith("{") || head.startsWith("[")) return parseJson(body)
        return parseLines(body.lineSequence(), sourceUrl)
    }

    /**
     * The streaming path. Reads one line at a time and keeps only the channels,
     * never the playlist text.
     */
    fun parse(reader: BufferedReader, sourceUrl: String? = null): ParseResult {
        val it = reader.lineSequence().iterator()
        var first: String? = null
        while (it.hasNext()) {
            val line = it.next()
            if (line.isNotBlank()) { first = line.removePrefix("\uFEFF").trim(); break }
        }
        if (first == null) return ParseResult.Failure(ParseFailure(ParseErrorKind.EMPTY))

        if (first.startsWith("{") || first.startsWith("[")) {
            val sb = StringBuilder(4096)
            sb.append(first)
            var chars = first.length
            while (it.hasNext()) {
                val line = it.next()
                chars += line.length + 1
                if (chars > MAX_JSON_CHARS) {
                    return ParseResult.Failure(ParseFailure(ParseErrorKind.TOO_LARGE, "json over $MAX_JSON_CHARS chars"))
                }
                sb.append('\n').append(line)
            }
            return parseJson(sb.toString())
        }

        return parseLines(sequenceOf(first) + it.asSequence(), sourceUrl)
    }

    // ------------------------------------------------------------------ M3U

    private class Entry(
        val name: String,
        val logo: String?,
        val tvgId: String?,
        val chno: String?,
        val group: String?,
    )

    private fun parseLines(lines: Sequence<String>, sourceUrl: String?): ParseResult {
        val groups = LinkedHashMap<String, MutableList<Channel>>()
        val seenUrls = HashSet<String>()
        val warnings = ArrayList<String>()
        var pending: Entry? = null
        var pendingGroup: String? = null
        // Request headers from #EXTVLCOPT / #KODIPROP. They belong to the channel
        // that follows, whichever side of its #EXTINF they sit on, so they are
        // collected and cleared when a channel is emitted.
        val headers = HashMap<String, String>()
        var sawExtInf = false
        var sawHlsMarker = false
        var droppedNoUrl = 0
        var duplicates = 0
        var total = 0
        var capped = false

        fun emit(url: String, entry: Entry?) {
            if (!seenUrls.add(url)) { duplicates++; return }
            if (total >= MAX_CHANNELS) { capped = true; return }
            total++
            val group = entry?.group?.takeIf { it.isNotBlank() }
                ?: pendingGroup?.takeIf { it.isNotBlank() }
                ?: UNGROUPED
            val name = entry?.name?.takeIf { it.isNotBlank() } ?: nameFromUrl(url)
            groups.getOrPut(group) { ArrayList() }.add(
                Channel(
                    name = name, url = url, group = group, logoUrl = entry?.logo,
                    tvgId = entry?.tvgId, channelNo = entry?.chno,
                    userAgent = headers["user-agent"]?.takeIf { it.isNotBlank() },
                    referrer = (headers["referer"] ?: headers["referrer"])?.takeIf { it.isNotBlank() },
                    origin = headers["origin"]?.takeIf { it.isNotBlank() },
                ),
            )
            headers.clear()
        }

        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#")) {
                val upper = line.uppercase()
                when {
                    upper.startsWith("#EXTINF") -> {
                        sawExtInf = true
                        if (pending != null) droppedNoUrl++
                        pending = parseExtInf(line)
                        pendingGroup = null
                    }
                    upper.startsWith("#EXTGRP:") -> pendingGroup = line.substringAfter(':').trim()
                    upper.startsWith("#EXTVLCOPT:") -> readHeaderLine(line.substringAfter(':'), headers)
                    upper.startsWith("#KODIPROP:") -> readKodiProp(line.substringAfter(':'), headers)
                    upper.startsWith("#EXT-X-") -> sawHlsMarker = true
                    // #EXTM3U and anything else: nothing to read.
                    else -> Unit
                }
                continue
            }
            if (!looksLikeUrl(line)) continue
            emit(line, pending)
            pending = null
            pendingGroup = null
        }
        if (pending != null) droppedNoUrl++

        // A media manifest is one stream, not a list. Saying so is the
        // difference between an error the owner can act on and an empty screen.
        if (groups.isEmpty() && sawHlsMarker) {
            val url = sourceUrl?.trim().orEmpty()
            if (url.isEmpty()) {
                return ParseResult.Failure(ParseFailure(ParseErrorKind.NOT_A_PLAYLIST, "HLS media manifest"))
            }
            return ParseResult.Success(
                Playlist(
                    format = PlaylistFormat.HLS_SINGLE,
                    groups = listOf(
                        ChannelGroup(UNGROUPED, listOf(Channel(name = nameFromUrl(url), url = url, group = UNGROUPED))),
                    ),
                ),
            )
        }

        if (groups.isEmpty()) {
            return ParseResult.Failure(
                ParseFailure(
                    ParseErrorKind.NO_CHANNELS,
                    if (sawExtInf) "$droppedNoUrl entries without a stream URL" else "no #EXTINF and no URL lines",
                ),
            )
        }

        if (droppedNoUrl > 0) warnings.add("$droppedNoUrl قناة من غير رابط بث اتشالت")
        if (duplicates > 0) warnings.add("$duplicates قناة مكررة اتشالت")
        if (capped) warnings.add("القائمة أطول من الحد، اتحمّل أول $MAX_CHANNELS قناة")

        val ordered = groups.map { (name, list) -> ChannelGroup(name, list) }
        val format = if (sawExtInf) PlaylistFormat.M3U else PlaylistFormat.BARE_URLS
        return ParseResult.Success(Playlist(format = format, groups = ordered, warnings = warnings))
    }

    private fun parseExtInf(line: String): Entry {
        val body = line.substringAfter(':', "")
        val cut = firstUnquotedComma(body)
        val head = if (cut >= 0) body.substring(0, cut) else body
        val title = if (cut >= 0) body.substring(cut + 1).trim() else ""
        val attrs = parseAttrs(head)
        val name = title.ifBlank { attrs["tvg-name"] ?: attrs["tvg_name"] ?: "" }
        return Entry(
            name = name,
            logo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() } ?: attrs["tvg_logo"]?.takeIf { it.isNotBlank() },
            tvgId = attrs["tvg-id"]?.takeIf { it.isNotBlank() } ?: attrs["tvg_id"]?.takeIf { it.isNotBlank() },
            chno = attrs["tvg-chno"]?.takeIf { it.isNotBlank() } ?: attrs["channel-id"]?.takeIf { it.isNotBlank() },
            group = attrs["group-title"]?.takeIf { it.isNotBlank() } ?: attrs["group"]?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * #EXTVLCOPT:http-user-agent=Mozilla/5.0 and its siblings. Providers hand
     * these out per channel and refuse the request without them.
     */
    private fun readHeaderLine(body: String, out: MutableMap<String, String>) {
        val key = body.substringBefore('=', "").trim().lowercase()
        val value = body.substringAfter('=', "").trim()
        if (value.isEmpty()) return
        when (key) {
            "http-user-agent", "http-useragent", "user-agent" -> out["user-agent"] = value
            "http-referrer", "http-referer", "referer", "referrer" -> out["referer"] = value
            "http-origin", "origin" -> out["origin"] = value
        }
    }

    /**
     * #KODIPROP:inputstream.adaptive.stream_headers=User-Agent=..&Referer=..
     * (also manifest_headers / common_headers, same shape).
     */
    private fun readKodiProp(body: String, out: MutableMap<String, String>) {
        val key = body.substringBefore('=', "").trim().lowercase()
        if (!key.startsWith("inputstream.adaptive.stream_headers") &&
            !key.startsWith("inputstream.adaptive.manifest_headers") &&
            !key.startsWith("inputstream.adaptive.common_headers")
        ) return
        body.substringAfter('=', "").split('&').forEach { pair ->
            val k = pair.substringBefore('=', "").trim().lowercase()
            val v = pair.substringAfter('=', "").trim()
            if (v.isEmpty()) return@forEach
            when (k) {
                "user-agent", "useragent" -> out["user-agent"] = v
                "referer", "referrer" -> out["referer"] = v
                "origin" -> out["origin"] = v
            }
        }
    }

    private fun parseAttrs(head: String): Map<String, String> {
        val out = HashMap<String, String>()
        for (m in ATTR.findAll(head)) {
            val value = m.groupValues[2].ifEmpty { m.groupValues[3] }.ifEmpty { m.groupValues[4] }
            out[m.groupValues[1].lowercase()] = value
        }
        return out
    }

    /** The comma that separates the attributes from the channel name, skipping quoted ones. */
    private fun firstUnquotedComma(s: String): Int {
        var quote: Char? = null
        for (i in s.indices) {
            val c = s[i]
            if (quote != null) { if (c == quote) quote = null; continue }
            when (c) {
                '"', '\'' -> quote = c
                ',' -> return i
            }
        }
        return -1
    }

    private fun looksLikeUrl(line: String): Boolean =
        SCHEME.containsMatchIn(line) || (line.startsWith("/") && line.contains('.'))

    internal fun nameFromUrl(url: String): String {
        val noQuery = url.substringBefore('?').substringBefore('#')
        val last = noQuery.trimEnd('/').substringAfterLast('/')
        val base = last.substringBeforeLast('.', last).ifBlank { last }
        val host = noQuery.substringAfter("://", "").substringBefore('/').substringBefore(':')
        return base.ifBlank { host.ifBlank { url } }.replace('_', ' ').replace('-', ' ').trim()
    }

    // ----------------------------------------------------------------- JSON

    private fun parseJson(body: String): ParseResult {
        val root = try {
            MiniJson.parse(body)
        } catch (e: Exception) {
            return ParseResult.Failure(ParseFailure(ParseErrorKind.MALFORMED_JSON, e.message ?: ""))
        }

        val categoryNames = HashMap<String, String>()
        val entries: List<Map<*, *>> = when (root) {
            is List<*> -> root.filterIsInstance<Map<*, *>>()
            is Map<*, *> -> {
                (root["categories"] as? List<*>).orEmpty().forEach { c ->
                    if (c is Map<*, *>) {
                        val id = c.text("category_id", "id")
                        val name = c.text("category_name", "name")
                        if (id != null && name != null) categoryNames[id] = name
                    }
                }
                val list = listOf("channels", "available_channels", "live_streams", "streams", "data")
                    .firstNotNullOfOrNull { root[it] as? List<*> }
                list.orEmpty().filterIsInstance<Map<*, *>>()
            }
            else -> emptyList()
        }

        if (entries.isEmpty()) {
            return ParseResult.Failure(ParseFailure(ParseErrorKind.NO_CHANNELS, "JSON held no channel array"))
        }

        val groups = LinkedHashMap<String, MutableList<Channel>>()
        val seen = HashSet<String>()
        var noUrl = 0
        var total = 0
        var capped = false

        for (e in entries) {
            val url = e.text("url", "stream_url", "stream_uri", "direct_source", "stream", "link")?.trim()
            if (url.isNullOrBlank()) { noUrl++; continue }
            if (!seen.add(url)) continue
            if (total >= MAX_CHANNELS) { capped = true; break }
            total++
            val group = e.text("group-title", "group", "category_name")
                ?: e.text("category_id")?.let { categoryNames[it] }
                ?: UNGROUPED
            val name = e.text("name", "title", "tvg-name", "tvg_name") ?: nameFromUrl(url)
            groups.getOrPut(group.ifBlank { UNGROUPED }) { ArrayList() }.add(
                Channel(
                    name = name,
                    url = url,
                    group = group.ifBlank { UNGROUPED },
                    logoUrl = e.text("stream_icon", "tvg-logo", "tvg_logo", "logo", "icon"),
                    tvgId = e.text("epg_channel_id", "tvg-id", "tvg_id"),
                    channelNo = e.text("num", "channel_no", "tvg-chno"),
                ),
            )
        }

        if (total == 0) {
            // A real Xtream player_api response is a catalog: names and logos,
            // no stream URLs. Saying so is the difference between a dead end
            // and a fix the owner can act on.
            return ParseResult.Failure(
                ParseFailure(ParseErrorKind.JSON_WITHOUT_URLS, "$noUrl entries, none with a stream URL"),
            )
        }

        val warnings = ArrayList<String>()
        if (noUrl > 0) warnings.add("$noUrl قناة في الكتالوج من غير رابط بث اتشالت")
        if (capped) warnings.add("الكتالوج أطول من الحد، اتحمّل أول $MAX_CHANNELS قناة")
        return ParseResult.Success(
            Playlist(
                format = PlaylistFormat.XTREAM_JSON,
                groups = groups.map { (name, list) -> ChannelGroup(name, list) },
                warnings = warnings,
            ),
        )
    }

    private fun Map<*, *>.text(vararg keys: String): String? {
        for (k in keys) {
            val v = this[k] ?: continue
            val s = when (v) {
                is String -> v
                is Double -> if (v == Math.floor(v) && !v.isInfinite()) v.toLong().toString() else v.toString()
                is Number, is Boolean -> v.toString()
                else -> continue
            }
            if (s.isNotBlank()) return s
        }
        return null
    }
}
