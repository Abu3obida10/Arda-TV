package com.uobidah.madridtv.screendetails

import android.os.Looper
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * team_stats.json is published data, and the row it holds for a fixture is read on the main thread and then handed to a
 * screen. Both of those were bare: a reader that threw went straight up the main looper and closed the app over a team
 * block, and a screen that threw while drawing its answer took the callers queued behind it down with it, so their block
 * never appeared and nothing said why.
 *
 * Written as the things that would go red: a throwing reader answers null instead of killing the thread, and one screen
 * that throws does not stop the next one from being answered.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class TeamStatsDeliverySurvivesAThrowingReaderTest {

    /** The fetch is a seam here: these tests are about the delivery, not about the network. */
    private fun source(reader: (org.json.JSONObject?, String?, String?) -> TeamStatsMatch?): HttpTeamStatsSource =
        HttpTeamStatsSource(
            url = "https://example.test/team_stats.json",
            fetchText = { """{"schema":1,"matches":{}}""" },
            reader = reader
        )

    private fun idleUntil(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 3_000
        while (!condition() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun aReaderThatThrowsAnswersNullInsteadOfKillingTheMainThread() {
        var answered = false
        var answer: TeamStatsMatch? = null
        source { _, _, _ -> throw IllegalStateException("the reader threw") }
            .load("2026-12-05|17:00|home|away", null) { s -> answer = s; answered = true }

        idleUntil { answered }

        assertTrue("the screen waiting for its team block was never answered", answered)
        assertNull("a reader that threw produced a block anyway", answer)
    }

    @Test
    fun aScreenThatThrowsWhileDrawingDoesNotStopTheNextOne() {
        var secondAnswered = false
        val s = source { _, _, _ -> null }
        s.load("first", null) { throw IllegalStateException("this screen threw while drawing") }
        s.load("second", null) { secondAnswered = true }

        idleUntil { secondAnswered }

        assertTrue("one throwing screen left the next one unanswered", secondAnswered)
    }
}
