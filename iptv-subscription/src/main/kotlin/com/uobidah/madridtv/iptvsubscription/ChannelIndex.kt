package com.uobidah.madridtv.iptvsubscription

import com.uobidah.madridtv.contracts.IptvChannel

/**
 * What the keyboard types and what the list searches for are never the same string: a provider writes
 * "بي ان سبورت" and he types "بي إن", or writes "BEIN" and he types "bein". [ArabicKey.of] folds both sides
 * to one key so a search finds the channel either way.
 *
 * Rules, in order: lowercase, drop tashkeel and tatweel, fold the alef forms and alef maqsura, fold ta marbuta
 * to ha, fold Arabic-Indic digits to ASCII, collapse whitespace, and treat the definite article's lam as written.
 * The hamza carriers are folded rather than dropped so "أبو" and "ابو" both become "ابو".
 */
object ArabicKey {
    private val TASHKEEL = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]")

    fun of(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in TASHKEEL.replace(raw, "")) {
            val c = when (ch) {
                in '٠'..'٩' -> '0' + (ch - '٠')
                in '۰'..'۹' -> '0' + (ch - '۰')
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ى' -> 'ي'
                'ة' -> 'ه'
                'ؤ' -> 'و'
                'ئ' -> 'ي'
                'ـ' -> continue
                else -> ch
            }
            if (c.isWhitespace()) { if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ') } else sb.append(c.lowercaseChar())
        }
        return sb.toString().trim()
    }
}

/** One group-title as the provider wrote it, with how many channels sit in it. Order is the list's own order. */
data class ChannelGroup(val name: String, val count: Int)

/** The channels a group and a query leave, cut into one screenful. [start] is 0-based into [of]. */
data class ChannelPage(
    val items: List<IptvChannel>,
    val start: Int,
    val of: Int,
    val pageSize: Int
) {
    val index: Int get() = if (pageSize <= 0) 0 else start / pageSize
    val pageCount: Int get() = if (pageSize <= 0 || of == 0) 1 else (of + pageSize - 1) / pageSize
    val hasPrev: Boolean get() = start > 0
    val hasNext: Boolean get() = start + items.size < of
    /** "١–٨ من ١٢٤" as numbers; the view formats them with its own numeral style. */
    val firstShown: Int get() = if (items.isEmpty()) 0 else start + 1
    val lastShown: Int get() = start + items.size
}

/**
 * The whole playlist, indexed once: groups with counts, and the filter the screen asks for. No Android, no I/O,
 * so the paging and the Arabic matching are testable on the JVM and the screen only draws what this hands it.
 *
 * Playlist order is kept everywhere. A provider orders its list the way its customers watch it, so sorting by
 * name would be a change the user did not ask for.
 */
class ChannelIndex(private val all: List<IptvChannel>) {

    /** Groups in first-appearance order; a channel with no group-title lands in [UNGROUPED] last. */
    val groups: List<ChannelGroup> = run {
        val counts = LinkedHashMap<String, Int>()
        for (c in all) {
            val g = groupOf(c)
            if (g != null) counts[g] = (counts[g] ?: 0) + 1
        }
        val listed = counts.map { ChannelGroup(it.key, it.value) }
        val loose = all.count { groupOf(it) == null }
        if (loose > 0) listed + ChannelGroup(UNGROUPED, loose) else listed
    }

    val total: Int get() = all.size

    /**
     * Channels matching a group (null or [ALL] means every group) and a query. An empty query matches all;
     * a query matches the name or the group, so typing "رياضة" lists the whole sport group.
     */
    fun filter(group: String? = null, query: String = ""): List<IptvChannel> {
        val key = ArabicKey.of(query)
        val byGroup = when {
            group.isNullOrEmpty() || group == ALL -> all
            group == UNGROUPED -> all.filter { groupOf(it) == null }
            else -> all.filter { groupOf(it) == group }
        }
        if (key.isEmpty()) return byGroup
        return byGroup.filter { c ->
            ArabicKey.of(c.name).contains(key) || ArabicKey.of(groupOf(c) ?: "").contains(key)
        }
    }

    /** The screenful at [pageIndex] of an already filtered list. Out-of-range pages clamp to the nearest real one. */
    fun page(items: List<IptvChannel>, pageIndex: Int, pageSize: Int = PAGE): ChannelPage {
        val size = if (pageSize <= 0) PAGE else pageSize
        val pages = if (items.isEmpty()) 1 else (items.size + size - 1) / size
        val idx = pageIndex.coerceIn(0, pages - 1)
        val start = idx * size
        val end = minOf(start + size, items.size)
        return ChannelPage(items.subList(start, end).toList(), start, items.size, size)
    }

    /** The page holding a channel, so opening one and coming back lands where he was. */
    fun pageOf(items: List<IptvChannel>, streamUrl: String, pageSize: Int = PAGE): Int {
        val at = items.indexOfFirst { it.streamUrl == streamUrl }
        if (at < 0) return 0
        val size = if (pageSize <= 0) PAGE else pageSize
        return at / size
    }

    companion object {
        /** Nine rows fit under the header at 720p and stay legible at three metres; the tenth is cut off by design. */
        const val PAGE = 9
        const val ALL = "الكل"
        const val UNGROUPED = "بدون تصنيف"

        private fun groupOf(c: IptvChannel): String? = c.group?.trim()?.takeIf { it.isNotEmpty() }
    }
}
