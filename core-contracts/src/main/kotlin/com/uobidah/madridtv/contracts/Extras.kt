package com.uobidah.madridtv.contracts

/** One ticker headline. text is exactly what the feed printed; source and publishedAtMs stay null when the feed gives none. */
/**
 * One line for the news band.
 *
 * [title] is the headline as published, and it is the only field the band draws. [text] is the raw line the source gave,
 * kept so nothing is lost and so a producer that has not been converted yet still has somewhere to put its string.
 * A producer that cannot name a headline leaves [title] null rather than filling it with a credit, a name or a role.
 */
data class TickerItem(val text: String, val source: String?, val publishedAtMs: Long?, val title: String? = null)

/** Where a team crest comes from. The host supplies it; modules never fetch crests themselves. null means no crest known. */
interface CrestSource {
    fun crestUrl(teamKey: String): String?
}

/** The verse of the day, same all day. Absent when the host has none; never a placeholder verse. */
interface AyahSource {
    fun ayahFor(nowMs: Long): Ayah?
}
