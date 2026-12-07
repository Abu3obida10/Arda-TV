package com.uobidah.madridlauncher.iptv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * One playlist the owner added. A source is either a URL he typed or a file he
 * picked; [ref] is the URL or the persisted content:// URI.
 */
data class PlaylistSource(
    val id: String,
    val name: String,
    val kind: Kind,
    val ref: String,
    val addedAt: Long,
    val lastRefreshAt: Long? = null,
    val channelCount: Int = 0,
    val lastError: String? = null,
) {
    enum class Kind { URL, FILE }
}

/**
 * Where playlists live between runs: one small JSON file for the sources, one
 * tab-separated file per source for its channels.
 *
 * Tab-separated rather than JSON because a big provider list is tens of
 * thousands of channels on a 1 GB box, and this reads straight back into the
 * order the provider wrote, which is the order the group list shows.
 */
class PlaylistStore(context: Context) {

    private val dir = File(context.filesDir, "iptv").apply { mkdirs() }
    private val sourcesFile = File(dir, "sources.json")

    fun sources(): List<PlaylistSource> {
        if (!sourcesFile.isFile) return emptyList()
        return runCatching {
            val arr = JSONArray(sourcesFile.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val ref = o.optString("ref").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                PlaylistSource(
                    id = o.optString("id", ref.hashCode().toString()),
                    name = o.optString("name", "قائمة"),
                    kind = if (o.optString("kind") == "FILE") PlaylistSource.Kind.FILE else PlaylistSource.Kind.URL,
                    ref = ref,
                    addedAt = o.optLong("addedAt", 0L),
                    lastRefreshAt = o.optLong("lastRefreshAt", 0L).takeIf { it > 0L },
                    channelCount = o.optInt("channelCount", 0),
                    lastError = o.optString("lastError").takeIf { it.isNotBlank() },
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(sources: List<PlaylistSource>) {
        val arr = JSONArray()
        sources.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("kind", s.kind.name)
                    .put("ref", s.ref)
                    .put("addedAt", s.addedAt)
                    .put("lastRefreshAt", s.lastRefreshAt ?: 0L)
                    .put("channelCount", s.channelCount)
                    .put("lastError", s.lastError ?: ""),
            )
        }
        val tmp = File(dir, "sources.json.tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(sourcesFile)) { sourcesFile.delete(); tmp.renameTo(sourcesFile) }
    }

    fun channels(id: String): Playlist? {
        val f = channelsFile(id)
        if (!f.isFile) return null
        return runCatching {
            val lines = f.bufferedReader().use { it.readLines() }
            if (lines.isEmpty()) return null
            val head = lines.first().split('\t')
            if (head.size < 2 || head[0] != VERSION) return null
            val format = runCatching { PlaylistFormat.valueOf(head[1]) }.getOrDefault(PlaylistFormat.M3U)
            val groups = LinkedHashMap<String, MutableList<Channel>>()
            for (line in lines.drop(1)) {
                if (line.isBlank()) continue
                val f6 = line.split('\t')
                if (f6.size < 3) continue
                val ch = Channel(
                    name = unescape(f6[0]),
                    url = unescape(f6[1]),
                    group = unescape(f6[2]),
                    logoUrl = f6.getOrNull(3)?.let(::unescape)?.takeIf { it.isNotEmpty() },
                    tvgId = f6.getOrNull(4)?.let(::unescape)?.takeIf { it.isNotEmpty() },
                    channelNo = f6.getOrNull(5)?.let(::unescape)?.takeIf { it.isNotEmpty() },
                    userAgent = f6.getOrNull(6)?.let(::unescape)?.takeIf { it.isNotEmpty() },
                    referrer = f6.getOrNull(7)?.let(::unescape)?.takeIf { it.isNotEmpty() },
                    origin = f6.getOrNull(8)?.let(::unescape)?.takeIf { it.isNotEmpty() },
                )
                groups.getOrPut(ch.group) { ArrayList() }.add(ch)
            }
            Playlist(format = format, groups = groups.map { (n, l) -> ChannelGroup(n, l) })
        }.getOrNull()
    }

    fun saveChannels(id: String, playlist: Playlist) {
        val f = channelsFile(id)
        val tmp = File(f.absolutePath + ".tmp")
        tmp.bufferedWriter().use { out ->
            out.write("$VERSION\t${playlist.format.name}\t${playlist.count}\n")
            playlist.groups.forEach { g ->
                g.channels.forEach { c ->
                    out.write(escape(c.name)); out.write('\t'.code)
                    out.write(escape(c.url)); out.write('\t'.code)
                    out.write(escape(c.group)); out.write('\t'.code)
                    out.write(escape(c.logoUrl ?: "")); out.write('\t'.code)
                    out.write(escape(c.tvgId ?: "")); out.write('\t'.code)
                    out.write(escape(c.channelNo ?: "")); out.write('\t'.code)
                    out.write(escape(c.userAgent ?: "")); out.write('\t'.code)
                    out.write(escape(c.referrer ?: "")); out.write('\t'.code)
                    out.write(escape(c.origin ?: ""))
                    out.write('\n'.code)
                }
            }
        }
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    fun delete(id: String) {
        channelsFile(id).delete()
    }

    private fun channelsFile(id: String) = File(dir, "channels-" + id.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".tsv")

    private fun escape(s: String): String {
        if (s.none { it == '\\' || it == '\t' || it == '\n' || it == '\r' }) return s
        val sb = StringBuilder(s.length + 8)
        s.forEach { c ->
            when (c) {
                '\\' -> sb.append("\\\\")
                '\t' -> sb.append("\\t")
                '\n' -> sb.append("\\n")
                '\r' -> Unit
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun unescape(s: String): String {
        if (!s.contains('\\')) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    't' -> sb.append('\t')
                    'n' -> sb.append('\n')
                    '\\' -> sb.append('\\')
                    else -> sb.append(s[i + 1])
                }
                i += 2
            } else { sb.append(c); i++ }
        }
        return sb.toString()
    }

    private companion object { const val VERSION = "IPV1" }
}
