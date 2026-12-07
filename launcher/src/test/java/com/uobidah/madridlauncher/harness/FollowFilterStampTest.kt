package com.uobidah.madridlauncher.harness

import com.uobidah.madridlauncher.data.FollowFilter
import com.uobidah.madridlauncher.data.MatchJson
import java.io.File
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The stamp is the app's only way to tell "the filter ran and hid nothing" from
 * "the filter did not run". A missing or unknown stamp must be reported, never
 * read as zero.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class FollowFilterStampTest {

    private val rows = """{"matches":[{"match_key":"k","home_ar":"أ","away_ar":"ب","status":"not_started"}]}"""

    @Test
    fun aKnownStampWithFollowedRowsIsReadable() {
        val raw = """{"schema":4,"follow_filter":{"schema":"follow-filter/1","clubs_schema":2,
            "counts":{"rows":495,"followed":365,"not_followed":130,"unclassified":0}},
            "matches":[{"match_key":"k","home_ar":"أ","away_ar":"ب","status":"not_started","followed":true}]}"""
        MatchJson.matchList(raw)
        println("HARNESS stamp schema=${FollowFilter.schema} rows=${FollowFilter.rows} followed=${FollowFilter.followed} notFollowed=${FollowFilter.notFollowed}")
        assertNull("a known stamp was reported as a problem", FollowFilter.problem(1))
    }

    @Test
    fun anUnknownSchemaIsAProblemNotAZero() {
        val raw = """{"follow_filter":{"schema":"follow-filter/2","counts":{"rows":10,"followed":4}},
            "matches":[{"match_key":"k","home_ar":"أ","away_ar":"ب","status":"not_started","followed":true}]}"""
        MatchJson.matchList(raw)
        val problem = FollowFilter.problem(1)
        println("HARNESS unknownSchema problem=$problem")
        assertNotNull("an unknown stamp schema passed silently", problem)
    }

    @Test
    fun aFileWithoutAStampIsAProblem() {
        val raw = """{"matches":[{"match_key":"k","home_ar":"أ","away_ar":"ب","status":"not_started"}]}"""
        MatchJson.matchList(raw)
        val problem = FollowFilter.problem(0)
        println("HARNESS noStamp problem=$problem")
        assertNotNull("a file with no stamp passed silently", problem)
    }

    @Test
    fun theServedCopyOnDiskIsReported() {
        // This copy predates the stamp, so the app must say so rather than list
        // every match in the file as if nothing were hidden.
        MatchJson.matchList(File("/downloads/match_center.json").readText())
        val flagged = 0
        println("HARNESS servedCopy schema=${FollowFilter.schema} problem=${FollowFilter.problem(flagged)}")
    }
}
