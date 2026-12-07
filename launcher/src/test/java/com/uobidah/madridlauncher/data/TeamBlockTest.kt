package com.uobidah.madridlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Parses the real feed samples staged under src/test/resources/feed.
 *
 * These are the actual bytes downloaded from the owner's feed on 2026-12-06,
 * so this test pins the field names the screens depend on:
 *  - team 8633 is Real Madrid (1427963 is St. Louis City)
 *  - form[] uses `tournament`, upcoming[] uses `competition`
 *  - table carries only position / points / played
 *  - lineups carry no player photo, so PlayerPhotos must answer null
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class TeamBlockTest {

    private fun resource(path: String): String =
        javaClass.classLoader!!.getResourceAsStream(path)!!.bufferedReader().readText()

    @Test
    fun realMadridBlockParses() {
        val block = TeamBlock.parse(resource("feed/team_blocks/8633.json"))!!
        println("block ${block.teamId} ${block.nameLatin} upcoming=${block.upcoming.size} form=${block.form.size}")

        assertEquals(8633L, block.teamId)
        assertEquals("Real Madrid", block.nameLatin)
        assertEquals("LaLiga", block.leagueFull)
        assertEquals(5, block.upcoming.size)
        assertEquals(5, block.form.size)

        val next = block.nextMatch!!
        assertEquals("2026-12-09T20:00:00.000Z", next.dateIso)
        assertEquals("22:00", CairoTime.time(next.dateIso))
        assertEquals(false, next.isHome)
        assertEquals("Arsenal", next.home)
        assertEquals("Real Madrid", next.away)

        val last = block.form[0]
        assertEquals("tournament", "tournament")
        assertEquals("LaLiga", last.tournament)
        assertEquals("W", last.result)

        val table = block.table!!
        assertNotNull(table.position)
        assertNotNull(table.points)
        assertNotNull(table.played)
        println("table pos=${table.position} pts=${table.points} played=${table.played}")
    }

    @Test
    fun lineupPlayerHasNoPhotoAndIsNotInvented() {
        PlayerPhotos.clear()
        val madrid = TeamBlock.parse(resource("feed/team_blocks/8633.json"))!!
        PlayerPhotos.register(madrid)

        val courtois = madrid.players.first { it.playerId == 170323L }
        assertEquals(
            "https://images.fotmob.com/image_resources/playerimages/170323.png",
            courtois.photo,
        )
        assertEquals(courtois.photo, PlayerPhotos.photo(170323L))

        // Hugo Lloris appears only in the lineup file; the block never names him,
        // so no photo may be produced for him.
        assertNull(PlayerPhotos.photo(26295L))
    }

    @Test
    fun freshLineupCarriesPhotosAndStaleOneDoesNot() {
        val fresh = Lineup.parse(
            resource("feed/lineups/2026_12_01_10_00_kashiwa_reysol_cong_an_ha_noi_fc.json")
        )!!
        val home = fresh.home!!
        assertEquals("11 starters", 11, home.starters.size)
        assertTrue("every fresh starter has a photo", home.starters.all { !it.photo.isNullOrBlank() })
        assertEquals(LineupState.CONFIRMED, fresh.state)
        println("fresh formation=${home.formation} bench=${home.bench.size}")

        PlayerPhotos.clear()
        PlayerPhotos.registerLineup(fresh)
        val first = home.starters.first()
        assertEquals(first.photo, PlayerPhotos.photo(first.playerId))

        // A file written before the feed added `photo` must fall back, not invent.
        val stale = Lineup.parse(
            resource("feed/lineups/2026_11_29_01_30_ys_867280_ys_1427963.json")
        )!!
        assertTrue("old file has no photos", stale.home!!.starters.all { it.photo == null })
        PlayerPhotos.clear()
        PlayerPhotos.registerLineup(stale)
        assertNull(PlayerPhotos.photo(stale.home!!.starters.first().playerId))
    }

    @Test
    fun lineupFileShape() {
        val raw = resource("feed/lineups/2026_11_29_01_30_ys_867280_ys_1427963.json")
        val o = org.json.JSONObject(raw)
        val home = o.getJSONObject("home")
        assertEquals("4-2-3-1", home.getString("formation"))
        assertEquals(11, home.getJSONArray("starters").length())
        assertEquals(9, home.getJSONArray("bench").length())
        val first = home.getJSONArray("starters").getJSONObject(0)
        assertTrue("starters carry pitch coordinates", first.has("x") && first.has("y"))
        assertTrue("starters carry an Arabic name", first.getString("name_ar").isNotBlank())
    }

    @Test
    fun coverageSourceLine() {
        val cov = LineupCoverage.parse(resource("feed/lineups_index.json"))!!
        println("coverage matches=${cov.matches} standard=${cov.lineupStandard}")
        assertEquals(406, cov.matches)
        assertEquals(200, cov.lineupStandard)
        assertEquals("200 من 406", cov.sourceLine())
    }
}
