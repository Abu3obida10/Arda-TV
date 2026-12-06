package com.uobidah.madridtv

import com.uobidah.madridtv.contracts.CommentatorState
import com.uobidah.madridtv.contracts.LiveScore
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.screensettings.MemoryStore
import com.uobidah.madridtv.screensettings.SettingKey
import com.uobidah.madridtv.screensettings.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The match bar is one surface of [MatchAlerts], not a second notifier: a moment the notifier decides is posted as a
 * notification and queued for the bar from the same decision. These tests drive that one path and read the bar.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MatchAlertBannerTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private val kickoff = 1_800_000_000_000L
    private val now = kickoff + 60_000L

    private fun live(status: LiveStatus) = LiveScore(
        matchKey = "m1", ysMatchId = null, date = "2026-12-06", kickoffUtcMs = kickoff,
        homeAr = "الأهلي", awayAr = "الزمالك", competitionAr = "الدوري", status = status,
        minute = if (status == LiveStatus.LIVE) "د 1" else null, scoreHome = 0, scoreAway = 0,
        stadiumAr = null, refereeAr = null, channelAr = null, commentatorAr = null,
        state = "two_source_agree", sourceUrl = null, readAtMs = now
    )

    private fun card(status: LiveStatus) = MatchCard(
        matchKey = "m1", kickoffUtcMs = kickoff, competitionAr = "الدوري", roundAr = null,
        homeNameAr = "الأهلي", awayNameAr = "الزمالك", homeSlug = "ahly", awaySlug = "zamalek",
        homeFotmobId = null, awayFotmobId = null, live = live(status), goals = emptyList(),
        pairs = emptyList(), commentatorState = CommentatorState.UNKNOWN, commentatorNote = null
    )

    private fun alerts(settings: Settings, banner: MatchBannerView) = MatchAlerts(ctx, settings, { emptySet() }, banner)

    /** The feed has to say NOT_STARTED once before LIVE: a start is a transition, not a first sight. */
    private fun started(alerts: MatchAlerts, nowMs: Long = now) {
        alerts.evaluate(listOf(card(LiveStatus.NOT_STARTED)), watching = false, nowMs = nowMs - 1)
        alerts.evaluate(listOf(card(LiveStatus.LIVE)), watching = false, nowMs = nowMs)
    }

    @Test fun aStartTheFeedConfirmsIsShownOnTheBar() {
        val banner = MatchBannerView(ctx)
        val alerts = alerts(Settings(MemoryStore()), banner)
        started(alerts)
        alerts.tick(now, onHome = true)
        assertTrue("the bar is up after a start", banner.showing)
        assertTrue("the title names the start", banner.title.text.toString().startsWith("بدأت المباراة"))
        assertTrue("the body names both clubs", banner.body.text.toString().contains("الأهلي"))
        assertTrue(banner.body.text.toString().contains("الزمالك"))
    }

    @Test fun theBarWaitsWhileHeIsOnAnotherScreen() {
        val banner = MatchBannerView(ctx)
        val alerts = alerts(Settings(MemoryStore()), banner)
        started(alerts)
        alerts.tick(now, onHome = false)
        assertFalse("nothing is drawn off the home", banner.showing)
        alerts.tick(now + 1_000L, onHome = true)
        assertTrue("it is drawn when the home comes back", banner.showing)
    }

    @Test fun theBarComesDownOnItsOwn() {
        val banner = MatchBannerView(ctx)
        val alerts = alerts(Settings(MemoryStore()), banner)
        started(alerts)
        alerts.tick(now, onHome = true)
        assertTrue(banner.showing)
        alerts.tick(now + 12_001L, onHome = true)
        assertFalse("twelve seconds is the whole life of the bar", banner.showing)
        assertFalse("and it does not come back on its own", alerts.showing)
    }

    @Test fun backTakesTheBarDownAndSaysItDid() {
        val banner = MatchBannerView(ctx)
        val alerts = alerts(Settings(MemoryStore()), banner)
        started(alerts)
        alerts.tick(now, onHome = true)
        assertTrue("BACK is consumed by the bar", alerts.back())
        assertFalse(banner.showing)
        assertFalse("with no bar up BACK belongs to the screen", alerts.back())
    }

    @Test fun theKickoffSwitchOffMeansNoStartBar() {
        val banner = MatchBannerView(ctx)
        val settings = Settings(MemoryStore())
        settings[SettingKey.ALERT_KICKOFF] = false
        val alerts = alerts(settings, banner)
        started(alerts)
        alerts.tick(now, onHome = true)
        assertFalse("the switch the settings screen writes decides it", banner.showing)
        assertEquals(false, settings[SettingKey.ALERT_KICKOFF])
    }
}
