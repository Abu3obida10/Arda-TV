package com.uobidah.madridtv.screenhome

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class HomeHostTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val now = LocalDateTime.of(2026, 12, 2, 15, 50).toInstant(ZoneOffset.ofHours(2)).toEpochMilli()
    private val gate = CountDownLatch(1)

    private fun texts(v: View, out: MutableList<String> = ArrayList()): List<String> {
        if (v is TextView) out += v.text.toString()
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
        return out
    }

    private fun feeds(matchSlow: Boolean, weatherDead: Boolean) = HomeFeeds(
        matches = object : MatchFeed { override fun matches(): DataResult<List<MatchDay>> { if (matchSlow) gate.await(10, TimeUnit.SECONDS); return DataResult.Ok(emptyList()) } },
        prayer = object : PrayerFeed {
            override fun today() = DataResult.Ok(PrayerTimes("05:03", "06:33", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", "02 Dec 2026", "22-06-1448"))
            override fun tomorrow(): PrayerTimes? = null
        },
        weather = object : WeatherFeed {
            override fun forecast(): DataResult<WeatherForecast> { if (weatherDead) Thread.sleep(5_000); return DataResult.Failure(FailureReason.NO_DATA, "none") }
            override fun placeName(): String? = null
        },
        dock = object : DockSource { override fun tiles() = listOf(DockTile("yt", "YouTube", "dk_ic_tv_live")) },
        crests = object : CrestArt { override fun crest(teamKey: String) = null },
        favourites = { listOf(Favourite("real-madrid", "ريال مدريد"), Favourite("al-ahly", "الأهلي")) }
    )

    private fun waitFor(cond: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + 4_000
        while (System.currentTimeMillis() < end) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            if (cond()) return true
            Thread.sleep(25)
        }
        return false
    }

    @Test fun theFirstFrameIsRealChromeBeforeAnyFeedAnswers() {
        val h = HomeHost(ctx, feeds(matchSlow = true, weatherDead = true), clock = { now }, tzOffsetMinutes = { 120 })
        // Nothing has been started and no feed has answered: bar, cards, dock and ticker band already exist.
        // Cards plus slots is three, which is the rule CardColumnsTest states: the held place holds its column and is not a card.
        assertEquals("cards on the first frame", 2, h.view.cardViews.size)
        assertEquals("columns on the first frame", 3, h.view.cardSlots)
        assertTrue("dock tiles ${h.view.dockViews.size}", h.view.dockViews.size >= 2)
        assertNotNull(h.view.ticker.parent)
        // The bar reads the 24-hour clock the approved bar carries: the home's own commit moved it off the twelve-hour
        // text with a meridiem, and this check moves with it.
        assertTrue("the bar reads twenty-four hour: " + texts(h.view), texts(h.view).contains("15:50:00"))
        gate.countDown()
    }

    @Test fun prayerFillsItsBandWhileMatchesAreStillInFlightAndAHungFeedDoesNotHoldTheHome() {
        val h = HomeHost(ctx, feeds(matchSlow = true, weatherDead = true), HomeHostConfig(weatherTimeoutMs = 300, matchTimeoutMs = 8_000), { now }, { 120 })
        assertFalse(texts(h.view).contains("الفجر"))
        h.start()
        assertTrue("prayer band did not fill while matches were still pending", waitFor { texts(h.view).contains("الفجر") })
        // The match feed has not been released yet, and the dead weather feed timed out by itself.
        assertEquals(1, gate.count)
        h.stop()
        gate.countDown()
    }

    @Test fun aLateFeedBindsOnArrivalAndStopMeansStop() {
        val h = HomeHost(ctx, feeds(matchSlow = false, weatherDead = false), HomeHostConfig(), { now }, { 120 })
        h.start()
        assertTrue(waitFor { texts(h.view).contains("الفجر") })
        h.stop()
        val before = h.view.childCount
        Thread.sleep(100)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(before, h.view.childCount)
    }
    /** Each stored layout id builds its own view, and the default is the shipped one, so the host switches on the id alone. */
    @Test fun eachLayoutIdBuildsItsOwnView() {
        for (layout in HomeLayout.entries) {
            val v = HomeLayout.of(layout.id).create(ctx)
            when (layout) {
                HomeLayout.MATCH_CARDS -> assertTrue("${layout.id} built ${v.javaClass.simpleName}", v is MatchesFirstHomeView)
                HomeLayout.CINEMATIC -> assertTrue("${layout.id} built ${v.javaClass.simpleName}", v is HeroHomeView)
            }
        }
        assertTrue("no stored value must give the shipped layout", HomeLayout.of(null).create(ctx) is MatchesFirstHomeView)
    }
}
