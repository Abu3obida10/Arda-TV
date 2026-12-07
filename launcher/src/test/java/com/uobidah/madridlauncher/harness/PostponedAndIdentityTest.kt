package com.uobidah.madridlauncher.harness

import com.uobidah.madridlauncher.data.HomeCards
import com.uobidah.madridlauncher.data.MatchInfo
import com.uobidah.madridlauncher.data.MatchJson
import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Two rules that are invisible in a screenshot and obvious to him when wrong:
 * a called-off fixture never holds a home card and never shows a kickoff time,
 * and «الأهلي» on a card is his club (101745) and not one of the three others
 * that share the name.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class PostponedAndIdentityTest {

    private val all by lazy {
        // The parser resolves crests and player names through books that the
        // harness must fill first; without them every row is dropped and the
        // test would "pass" against an empty list.
        com.uobidah.madridlauncher.data.CrestBook.set(File("/downloads/team_crests.json").readText())
        com.uobidah.madridlauncher.data.StatsBook.rawOverride = File("/downloads/match_stats.json").readText()
        com.uobidah.madridlauncher.data.PlayerNames.rawOverride = File("/downloads/player_names_ar.json").readText()
        MatchJson.matchList(File("/downloads/match_center.json").readText())
    }

    private val now: Instant = Instant.parse("2026-12-07T15:00:00Z")

    @Test
    fun theServedCentreParsedAtAll() {
        println("HARNESS parsedRows=" + all.size)
        assertTrue("the served centre parsed to nothing", all.size > 400)
    }

    @Test
    fun postponedNeverHoldsAHomeCard() {
        val postponed = all.filter { it.isPostponed }
        println("HARNESS postponedRows=" + postponed.size)
        assertTrue("no postponed rows in the served centre", postponed.isNotEmpty())
        val cards = HomeCards.select(all, now = now)
        println("HARNESS cards=" + cards.joinToString(" | ") { it.home.name + " x " + it.away.name + " " + it.status })
        assertTrue("a postponed fixture took a home card", cards.none { it.isPostponed })
    }

    @Test
    fun postponedNeverRendersAKickoffTime() {
        val postponed = all.filter { it.isPostponed }
        postponed.take(5).forEach { m ->
            val label = MatchJson.matchWhenLabel(m)
            println("HARNESS postponedLabel=" + m.home.name + " x " + m.away.name + " kickoff=" + m.kickoff + " label=" + label)
            assertEquals("a called-off fixture printed something other than مؤجلة", "مؤجلة", label)
        }
    }

    @Test
    fun theTwoAhlysAreDifferentRows() {
        // The client does not match clubs by name any more - the centre's
        // `followed` flag decides. What still has to hold is that the two rows
        // are visibly different things: different id, different crest, different
        // competition. A card reading «الأهلي» in an Asian competition is the
        // Saudi club, and it must not look like his.
        val egyptian = all.first { it.home.teamId == 101745 || it.away.teamId == 101745 }
        val saudi = all.first { it.home.teamId == 2530 || it.away.teamId == 2530 }
        val eCrest = if (egyptian.home.teamId == 101745) egyptian.home.crestUrl else egyptian.away.crestUrl
        val sCrest = if (saudi.home.teamId == 2530) saudi.home.crestUrl else saudi.away.crestUrl
        println("HARNESS ahlyMine=" + egyptian.competition + " crest=" + eCrest)
        println("HARNESS ahlySaudi=" + saudi.competition + " crest=" + sCrest)
        assertTrue("the two الأهلي rows carry the same crest", eCrest != null && eCrest != sCrest)
        assertTrue("the two الأهلي rows carry the same competition", egyptian.competition != saudi.competition)
    }

    @Test
    fun tonightCarriesOnlyOpenFixtures() {
        val cards = HomeCards.select(all, now = now)
        println("HARNESS tonight=" + cards.joinToString(" | ") { it.home.name + " x " + it.away.name + " @" + it.kickoff })
        assertEquals("the frame does not carry three cards", 3, cards.size)
        assertTrue("a postponed fixture reached the frame", cards.none { it.isPostponed })
        assertTrue("a finished match reached the frame", cards.none { it.status == "finished" })
    }
}
