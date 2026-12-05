package com.uobidah.madridtv.datafeed

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Real ys_lineups.json read 2026-12-04 19:39Z (generated_at 19:39:52Z): 11 rows, 10 confirmed, 1 not_yet. */
class LineupsTest {
    private val text = LineupsTest::class.java.getResourceAsStream("/real/ys_lineups_1204_1939.json")!!.readBytes().toString(Charsets.UTF_8)
    private val p = LineupParser.parse(text)
    private val feed = p.value!!

    @Test fun readsAllElevenRowsWithNoIssues() { assertEquals(11, feed.rows.size); assertEquals(emptyList(), p.issues.filter { "kept as published" !in it.message && "name_latin used" !in it.message }) }

    @Test fun fotmobSideWithoutArabicNamesUsesLatinNamesAndSaysSo() {
        val r = feed.byYsId("5868151")!!
        assertEquals(11, r.home!!.starters.size); assertEquals("Antonio Sivera", r.home!!.starters.first().name); assertEquals(1, r.home!!.starters.first().number)
        assertNull(r.home!!.starters.first().slug)
        assertEquals(22, p.issues.count { "name_latin used" in it.message }) // the only rows in the file that need it
    }

    @Test fun notYetIsNoLineupNotAnEmptyOne() {
        val r = feed.byYsId("5795551")!!
        assertNull(r.home); assertNull(r.away)
    }

    @Test fun confirmedRowCarriesFormationCoachAndStarters() {
        val r = feed.byYsId("5846035")!!
        assertEquals("3-4-3", r.home!!.formation); assertEquals("Ognjen Zaric", r.home!!.coach); assertEquals(11, r.home!!.starters.size)
        assertEquals("4-2-3-1", r.away!!.formation)
        assertTrue(r.home!!.bench.isEmpty() && r.home!!.absent.isEmpty())
        assertTrue(r.home!!.starters.all { it.pos == null && it.reason == null })
    }

    @Test fun absentCoachStaysAbsentAndAbsentNumbersStayAbsent() {
        val r = feed.byYsId("20498196")!! // Mouloudia v Zamalek: no coach, no shirt number on any starter
        assertNull(r.home!!.coach); assertNull(r.away!!.coach)
        assertTrue(r.home!!.starters.all { it.number == null })
        assertEquals("Abdellatif-Ramdane", r.home!!.starters.first().slug)
    }

    @Test fun numbersAreParsedFromStringsWhereTheFileHasThem() {
        val r = feed.byYsId("5846035")!!
        assertEquals(8, r.home!!.starters.count { it.number != null }); assertEquals(3, r.home!!.starters.count { it.number == null })
        assertTrue(r.home!!.starters.mapNotNull { it.number }.all { it in 1..99 })
    }

    @Test fun joinKeysAndKickoffs() {
        assertEquals(IsoTime.parse("2026-12-04T19:00:00Z"), feed.byYsId("20498196")!!.kickoffUtcMs)
        assertEquals(IsoTime.parse("2026-12-04T19:39:52Z"), feed.generatedAtUtcMs)
        assertNull(feed.byYsId("nope"))
    }

    @Test fun unknownStatusIsNoLineupAndIsReported() {
        val t = text.replace("\"lineup_status\": \"confirmed\"", "\"lineup_status\": \"predicted\"")
        val q = LineupParser.parse(t)
        assertTrue(q.value!!.rows.all { it.home == null && it.away == null })
        assertTrue(q.issues.any { "predicted" in it.message })
    }

    @Test fun badInputIsFailureNotEmpty() {
        assertNull(LineupParser.parse("{}").value); assertNull(LineupParser.parse("nope").value)
        assertNotNull(LineupParser.parse("""{"rows":[]}""").value)
    }

    @Test fun numberEdgeCases() {
        val j = """{"rows":[{"id":"1","kickoff_utc":"2026-12-04T19:00:00Z","home_name":"a","away_name":"b","lineup_status":"confirmed",
            "home":{"formation":"4-4-2","coach":"  ","starters":[{"name":"x","number":"07"},{"name":"y","number":"x9"},{"name":"z","number":9},{"name":"w","number":null}]},"away":{"starters":[]}}]}"""
        val q = LineupParser.parse(j); val r = q.value!!.rows.single()
        assertEquals(listOf(7, null, 9, null), r.home!!.starters.map { it.number })
        assertNull(r.home!!.coach); assertNull(r.away)
        assertTrue(q.issues.any { "shirt number" in it.message })
    }
}
