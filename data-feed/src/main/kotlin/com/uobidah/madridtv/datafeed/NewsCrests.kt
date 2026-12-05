package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.CrestSource
import com.uobidah.madridtv.contracts.TickerItem

/** A strip item with the link back to where it was posted. [link] is null when the source gave none. */
data class LinkedItem(val item: TickerItem, val link: String?)

object NewsParser {
    /** Entities seen in the feed text. Only these are decoded, to the character the source meant. */
    private val ENTITIES = mapOf("&rlm;" to "\u200F", "&lrm;" to "\u200E", "&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&nbsp;" to " ")
    fun clean(raw: String): String = ENTITIES.entries.fold(raw) { s, e -> s.replace(e.key, e.value) }.trim()

    /** live_news.json to ticker items, newest first. Blank posts and repeated ids are dropped. Nothing is trimmed to a length. */
    /** Kinds the sports strip does not take: prayer and hadith posts, captions and the like. Counted, never shown. */
    val DEFAULT_DROP_KINDS: Set<String> = setOf("other")

    class NewsRead(val linked: List<LinkedItem>, val updatedMs: Long?, val rejectedByKind: Int, val titleDrops: List<TitleDrop> = emptyList(), val untitled: List<TitleDrop> = emptyList()) {
        val items: List<TickerItem> get() = linked.map { it.item }
        operator fun component1() = items
        operator fun component2() = updatedMs
    }

    /** An item with no kind field is kept (unknown is not rejected). */
    fun parse(text: String, dropKinds: Set<String> = DEFAULT_DROP_KINDS): Parsed<NewsRead> {
        val issues = ArrayList<ParseIssue>()
        val root = try { (Json.parse(text) as? JsonObj)?.let { Obj(it, "$", issues) } } catch (e: JsonException) { issues.add(ParseIssue("$", "invalid JSON: ${e.message}")); null }
            ?: return Parsed(null, issues)
        val sch = root.entries()["schema"]
        if ((sch as? JsonNum)?.raw != "1") { issues.add(ParseIssue("$.schema", "unsupported schema")); return Parsed(null, issues) }
        val items = root.objs("items") ?: run { issues.add(ParseIssue("$.items", "missing")); return Parsed(null, issues) }
        val seen = HashSet<String>()
        var rejected = 0
        val titleDrops = ArrayList<TitleDrop>(); val untitled = ArrayList<TitleDrop>()
        val rows = items.mapNotNull { o ->
            if (o.str("kind") in dropKinds) { rejected++; return@mapNotNull null }
            val t = o.str("text")?.let { clean(it) }
            if (t.isNullOrEmpty()) { o.drop("empty text"); return@mapNotNull null }
            val id = o.str("id") ?: t
            if (!seen.add(id)) { o.drop("repeated id"); return@mapNotNull null }
            val channel = o.str("channel_title")
            // A video-tagged post is not published. A post with no headline (credit or role line, no sentence) keeps title = null: the strip does not draw it,
            // and its precise reason stays in the strip's own drop log (StripFilter) instead of being hidden here.
            val title = when (val r = Titles.of(TELEGRAM_ID, t, channel)) {
                is TitleResult.Title -> r.headline.text
                is TitleResult.Dropped -> { if (r.reason == TitleDropReason.VIDEO) { titleDrops.add(TitleDrop(TELEGRAM_ID, t, r.reason)); return@mapNotNull null }; untitled.add(TitleDrop(TELEGRAM_ID, t, r.reason)); null }
            }
            LinkedItem(TickerItem(t, channel, o.time("post_time_utc"), title = title), o.str("link")?.takeIf { it.startsWith("https://") })
        }
        // newest first; items with no time keep feed order after the timed ones
        val sorted = rows.withIndex().sortedWith(compareByDescending<IndexedValue<LinkedItem>> { it.value.item.publishedAtMs ?: Long.MIN_VALUE }.thenBy { it.index }).map { it.value }
        return Parsed(NewsRead(sorted, root.time("updated_at") ?: root.time("generated_utc"), rejected, titleDrops, untitled), issues)
    }
}

/**
 * Crest lookup over team_crests.json. Accepted keys: "ys:<id>", "fotmob:<id>", the Arabic name, or the Latin name
 * (case-insensitive, exact). A key that matches entries with different crests answers null. No fuzzy matching.
 */
class CrestIndex internal constructor(private val byKey: Map<String, Set<String>>) : CrestSource {
    override fun crestUrl(teamKey: String): String? {
        val k = norm(teamKey)
        val urls = byKey[k] ?: return null
        return if (urls.size == 1) urls.first() else null
    }
    val size: Int get() = byKey.size
    internal companion object { fun norm(s: String) = s.trim().lowercase() }
}

object CrestParser {
    fun parse(text: String): Parsed<CrestIndex> {
        val issues = ArrayList<ParseIssue>()
        val root = try { (Json.parse(text) as? JsonObj)?.let { Obj(it, "$", issues) } } catch (e: JsonException) { issues.add(ParseIssue("$", "invalid JSON: ${e.message}")); null }
            ?: return Parsed(null, issues)
        val teams = root.objs("teams") ?: run { issues.add(ParseIssue("$.teams", "missing")); return Parsed(null, issues) }
        val map = HashMap<String, MutableSet<String>>()
        fun put(k: String?, url: String) { if (!k.isNullOrBlank()) map.getOrPut(CrestIndex.norm(k)) { HashSet() }.add(url) }
        for (t in teams) {
            val url = t.str("crest")
            if (url == null || !url.startsWith("https://")) { t.drop("no https crest url"); continue }
            t.int("ys_team_id")?.let { put("ys:$it", url) }
            t.int("fotmob_id")?.let { put("fotmob:$it", url) }
            put(t.str("name_ar"), url); put(t.str("name_latin"), url)
        }
        return Parsed(CrestIndex(map), issues)
    }
}
