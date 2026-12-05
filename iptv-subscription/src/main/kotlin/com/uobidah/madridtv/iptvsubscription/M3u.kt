package com.uobidah.madridtv.iptvsubscription

import com.uobidah.madridtv.contracts.IptvChannel
import com.uobidah.madridtv.contracts.IptvKind

/** What a playlist file holds: its own name when it has one, the channels in file order, and the groups in it. */
data class M3uList(
    val name: String?,
    val channels: List<IptvChannel>,
    /** Group names in first-appearance order, without blanks or duplicates. */
    val groups: List<String>,
    /** True when the file held more channels than the cap and the tail was dropped. Said, never hidden. */
    val truncated: Boolean
)

/**
 * The M3U reader: one pass, no regular expression over the whole file, and a hard cap, because the box this runs on
 * has 1 GB of memory and a provider list can be enormous.
 *
 * It keeps what the file says and nothing else. A row with no address is not a channel, a channel with no
 * group-title has no group (the screen names that state, it does not invent "Other"), and the order is the file's.
 */
object M3u {

    /** More than any provider sends, few enough that the parsed list still fits beside a player. */
    const val MAX_CHANNELS = 250_000

    private val ATTR = Regex("([A-Za-z0-9_-]+)=\"([^\"]*)\"")
    private val MOVIE_EXT = listOf(".mp4", ".mkv", ".avi", ".mov", ".m4v", ".wmv", ".flv", ".mpg", ".mpeg")

    fun parse(body: String, maxChannels: Int = MAX_CHANNELS): M3uList {
        val out = ArrayList<IptvChannel>()
        val groups = LinkedHashSet<String>()
        var pendingName: String? = null
        var pendingAttrs: Map<String, String> = emptyMap()
        var pendingGroup: String? = null
        var truncated = false
        var name: String? = null
        for (raw in body.lineSequence()) {
            val line = raw.trim().removePrefix("\uFEFF")
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTM3U", true) -> Unit
                line.startsWith("#PLAYLIST:", true) -> name = line.substringAfter(':').trim().ifEmpty { null }
                line.startsWith("#EXTGRP:", true) -> pendingGroup = line.substringAfter(':').trim().ifEmpty { null }
                line.startsWith("#EXTINF", true) -> {
                    val head = line.substringAfter(':')
                    pendingName = head.substringAfterLast(',', "").trim().ifEmpty { null }
                    pendingAttrs = ATTR.findAll(head).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                }
                line.startsWith("#") -> Unit
                else -> {
                    val n = pendingName
                    if (n != null && SourceUrl.isPlayable(line)) {
                        if (out.size >= maxChannels) { truncated = true; break }
                        val group = pendingAttrs["group-title"]?.trim()?.ifEmpty { null } ?: pendingGroup
                        if (group != null) groups += group
                        out += IptvChannel(
                            name = n,
                            streamUrl = line,
                            tvgId = pendingAttrs["tvg-id"]?.trim()?.ifEmpty { null },
                            logoUrl = pendingAttrs["tvg-logo"]?.trim()?.ifEmpty { null },
                            group = group,
                            kind = kindOf(line)
                        )
                    }
                    pendingName = null
                    pendingAttrs = emptyMap()
                    pendingGroup = null
                }
            }
        }
        return M3uList(name, out, groups.toList(), truncated)
    }

    /**
     * A file is a playlist when it declares itself or carries an #EXTINF line. A web page answering where a list was
     * expected is not a playlist, and saying that is better than reporting zero channels.
     */
    fun looksLikePlaylist(body: String): Boolean {
        val head = body.take(4096)
        if (head.isBlank()) return false
        if (head.contains("#EXTM3U", true)) return true
        if (head.contains("#EXTINF", true)) return true
        val low = head.lowercase()
        return !(low.contains("<html") || low.contains("<!doctype") || low.contains("<head"))
    }

    /** The file's own name, or null when it has none. */
    fun nameOf(body: String): String? = body.lineSequence()
        .firstOrNull { it.trimStart().startsWith("#PLAYLIST:", true) }
        ?.substringAfter(':')?.trim()?.takeIf { it.isNotEmpty() }

    /** Movies and episodes sit in their own folders on an Xtream panel; anything else is a live stream. */
    private fun kindOf(url: String): IptvKind {
        val path = url.substringBefore('?').lowercase()
        if (path.contains("/series/")) return IptvKind.SERIES
        if (MOVIE_EXT.any { path.endsWith(it) }) return IptvKind.MOVIE
        return IptvKind.LIVE
    }
}
