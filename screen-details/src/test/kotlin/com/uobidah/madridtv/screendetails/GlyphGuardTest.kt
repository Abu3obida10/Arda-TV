package com.uobidah.madridtv.screendetails

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** No emoji, arrows, geometric shapes or dingbats in this module's sources: icons are vectors. */
class GlyphGuardTest {
    @Test fun noGlyphIcons() {
        val bad = ArrayList<String>()
        File("src/main").walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }.forEach { f ->
            f.readText().forEachIndexed { i, ch ->
                val c = ch.code
                val glyph = c in 0x2190..0x2BFF || c in 0x1F000..0x1FFFF || c in 0xD800..0xDFFF || c in 0xFE00..0xFE0F || c == 0x2014 || c == 0x2026
                if (glyph) bad += "${f.name}@$i U+${c.toString(16)}"
            }
        }
        assertTrue(bad.isEmpty(), bad.toString())
    }
}

/** The kit's own glyph rule applied to every string the page can show. */
class KitGlyphTest {
    @Test fun everyShownStringIsSafe() {
        val strings = ArrayList<String>()
        Ar::class.java.declaredFields.forEach { f -> f.isAccessible = true; (f.get(null) as? String)?.let(strings::add) }
        Ar.STAT_LABELS.values.forEach(strings::add)
        val full = DetailsModel.build(Fixtures.card(Fixtures.live(com.uobidah.madridtv.contracts.LiveStatus.FINISHED, 1, 2)), com.uobidah.madridtv.contracts.DataResult.Ok(Fixtures.fullDetails()))
        fun walk(s: SectionUi) { when (s) {
            is SectionUi.Goals -> s.rows.forEach { strings += it.minute; strings += it.player; it.note?.let(strings::add) }
            is SectionUi.Awaiting -> { strings += s.title; strings += s.note }
            is SectionUi.Cards -> { strings += s.title; s.note?.let(strings::add); s.rows.forEach { r -> strings += r.minute; r.name?.let(strings::add) } }
            is SectionUi.Subs -> { strings += s.title; s.note?.let(strings::add); s.rows.forEach { r -> strings += r.minute; r.inName?.let(strings::add); r.outName?.let(strings::add) } }
            is SectionUi.Lineup -> {
                strings += s.title; strings += s.homeName; strings += s.awayName
                for (side in listOf(s.home, s.away)) {
                    side.formation?.let(strings::add)
                    for (p in side.starters) { strings += p.name; p.number?.let(strings::add); p.position?.let(strings::add) }
                }
            }
            is SectionUi.Lineups -> listOf(s.home, s.away).forEach { l -> strings += l.starters + l.bench + l.out }
            is SectionUi.Stats -> s.rows.forEach { strings += it.label; it.homeText?.let(strings::add) }
            is SectionUi.H2h -> s.rows.forEach { r -> listOfNotNull(r.date, r.competition, r.home, r.away, r.score).forEach(strings::add) }
            is SectionUi.Teams -> s.rows.forEach { strings += it.label; it.home?.let(strings::add); it.away?.let(strings::add) }
            is SectionUi.TeamStats -> {
                strings += s.homeName; strings += s.awayName
                s.blocks.forEach { b -> when (b) {
                    is TeamBlockUi.Compare -> { strings += b.title; b.note?.let(strings::add); b.rows.forEach { r -> strings += r.label; r.homeText?.let(strings::add); r.awayText?.let(strings::add) } }
                    is TeamBlockUi.Text -> { strings += b.title; b.rows.forEach { r -> strings += r.label; r.home?.let(strings::add); r.away?.let(strings::add) } }
                    is TeamBlockUi.Form -> { strings += b.title; (b.home + b.away).forEach { p -> strings += p.result; p.score?.let(strings::add); p.opponent?.let(strings::add) } }
                    is TeamBlockUi.Players -> { strings += b.title; (b.home + b.away).forEach { p -> strings += p.name; p.value?.let(strings::add); p.rank?.let(strings::add) } }
                    is TeamBlockUi.Note -> { strings += b.title; strings += b.line }
                    is TeamBlockUi.Cards -> { strings += b.title; (b.home + b.away).forEach { e -> strings += e.minute; e.name?.let(strings::add) } }
                    is TeamBlockUi.Subs -> { strings += b.title; (b.home + b.away).forEach { e -> strings += e.minute; e.inName?.let(strings::add); e.outName?.let(strings::add) } }
                } }
            }
        } }
        full.sections.forEach(::walk)
        full.header.kickoff?.let(strings::add)
        strings += full.header.infoLines
        val bad = strings.filter { !com.uobidah.madridtv.designkit.Glyphs.isSafe(it) }
        assertTrue(bad.isEmpty(), bad.map { s -> s to com.uobidah.madridtv.designkit.Glyphs.firstUnsafe(s) }.toString())
    }
}
