package com.uobidah.madridtv

import android.app.NotificationManager
import android.content.Context
import com.uobidah.madridtv.contracts.CommentatorState
import com.uobidah.madridtv.contracts.LiveScore
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchAlert
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.screensettings.MemoryStore
import com.uobidah.madridtv.screensettings.SettingKey
import com.uobidah.madridtv.screensettings.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * What the match alerts are allowed to say, and what they must never say.
 *
 * Three of these were live defects, each measured against the published `match_alerts.json` of 2026-12-05 (50 alerts,
 * 24 hour window): the file names its kinds `yellow_card`, `red_card`, `pre_15` and `second_half` while the app only
 * knew `card` and `prematch`, so ten cards and three pre-match alerts were dropped in silence; an alert about a match
 * that was not on his home was posted anyway; and the day the app was first opened the whole file was posted at once,
 * including matches that had finished hours before.
 *
 * Harness, not a device: the notifications are read back off Robolectric's shadow of the notification service.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class MatchAlertRulesTest {
    private val now = 1_800_000_000_000L
    private val min = 60_000L
    private val kick = now - 30 * min

    private val context: Context get() = RuntimeEnvironment.getApplication()

    private fun card(
        key: String = "kA",
        kickoff: Long = kick,
        status: LiveStatus? = LiveStatus.LIVE,
        homeSlug: String = "real-madrid",
        awaySlug: String = "man-united"
    ) = MatchCard(
        key, kickoff, "دوري أبطال أوروبا", null, "ريال مدريد", "مانشستر يونايتد", homeSlug, awaySlug,
        null, null, status?.let { live(key, kickoff, it) }, emptyList(), emptyList(),
        CommentatorState.NOT_ANNOUNCED_YET, null
    )

    private fun live(key: String, kickoff: Long, status: LiveStatus) = LiveScore(
        key, null, "2026-12-04", kickoff, "ريال مدريد", "مانشستر يونايتد", "دوري أبطال أوروبا", status,
        null, 1, 0, null, null, null, null, "two_source_agree", null, 0L, false
    )

    private fun alert(
        id: String = "a1",
        kind: String = "goal",
        key: String = "kA",
        ts: Long = now,
        kickoff: Long? = kick,
        minute: Int? = 67,
        player: String? = "بنزيمة",
        team: String? = "ريال مدريد"
    ) = MatchAlert(
        id = id, kind = kind, matchKey = key, tsUtcMs = ts, minute = minute, teamAr = team, playerAr = player,
        competitionAr = "دوري أبطال أوروبا", kickoffUtcMs = kickoff
    )

    private fun settings(vararg off: SettingKey) = Settings(MemoryStore()).apply {
        off.forEach { this[it] = false }
    }

    private fun alerts(settings: Settings = settings(), favourites: Set<String> = emptySet()) =
        MatchAlerts(context, settings, favouriteSlugs = { favourites })

    private fun posted(): List<android.app.Notification> {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return shadowOf(nm).allNotifications.toList()
    }

    private fun titles(): List<String> = posted().map { shadowOf(it).contentTitle.toString() }

    @Test fun aGoalForAMatchThatIsNotOnHisHomeIsNeverAnnounced() {
        alerts().evaluateAlerts(listOf(alert(key = "someOtherMatch")), listOf(card()), watching = false, nowMs = now)
        assertEquals(0, posted().size)
    }

    @Test fun aGoalAfterTheWhistleIsNotAnnounced() {
        val finished = card(status = LiveStatus.FINISHED)
        alerts().evaluateAlerts(listOf(alert()), listOf(finished), watching = false, nowMs = now)
        assertEquals(0, posted().size)
    }

    @Test fun aGoalThatArrivesAfterTheResultIsNotAnnounced() {
        val a = alerts()
        val cards = listOf(card())
        // The result and a goal in the same read: the whistle closes the match for everything behind it.
        a.evaluateAlerts(
            listOf(alert(id = "ft", kind = "full_time", minute = null), alert(id = "g9", ts = now + 1_000)),
            cards, watching = false, nowMs = now
        )
        assertEquals(listOf("انتهت المباراة"), titles())
        // And a goal the file publishes afterwards, with its own id, is still refused.
        a.evaluateAlerts(listOf(alert(id = "g10", ts = now + 2_000)), cards, watching = false, nowMs = now + 2_000)
        assertEquals(1, posted().size)
    }

    @Test fun theSameAlertTwicePostsOnce() {
        val a = alerts()
        val cards = listOf(card())
        a.evaluateAlerts(listOf(alert(id = "g1")), cards, watching = false, nowMs = now)
        a.evaluateAlerts(listOf(alert(id = "g1")), cards, watching = false, nowMs = now + min)
        assertEquals(1, posted().size)
    }

    @Test fun theCardsAndTheHalfAreTheKindsTheFeedActuallyPublishes() {
        alerts().evaluateAlerts(
            listOf(
                alert(id = "y1", kind = "yellow_card"),
                alert(id = "r1", kind = "red_card"),
                alert(id = "h2", kind = "second_half"),
                alert(id = "p1", kind = "pre_15")
            ),
            listOf(card()), watching = false, nowMs = now
        )
        assertEquals(
            listOf("بطاقة صفراء", "بطاقة حمراء", "بداية الشوط الثاني", "المباراة بعد ربع ساعة").sorted(),
            titles().sorted()
        )
    }

    @Test fun aLineupForAMatchThatEndedHoursAgoIsDropped() {
        // The collector stamps a lineup with the file's own build time, so it always looks fresh; the kickoff is what
        // says the match is history.
        val old = card(kickoff = now - 5 * 60 * min, status = null)
        alerts().evaluateAlerts(listOf(alert(kind = "lineup", minute = null, kickoff = now - 5 * 60 * min)),
            listOf(old), watching = false, nowMs = now)
        assertEquals(0, posted().size)
    }

    @Test fun aMomentTheCollectorSawLongAgoIsDropped() {
        alerts().evaluateAlerts(listOf(alert(ts = now - 90 * min)), listOf(card()), watching = false, nowMs = now)
        assertEquals(0, posted().size)
    }

    @Test fun theResultIsSaidOnceWhenTheCardAlsoDerivesIt() {
        val a = alerts()
        // Seen live, then finished: the old path would derive its own "match over" line from the card.
        a.evaluate(listOf(card()), watching = false, nowMs = now)
        a.evaluateAlerts(listOf(alert(id = "ft", kind = "full_time", minute = null)),
            listOf(card(status = LiveStatus.FINISHED)), watching = false, nowMs = now)
        a.evaluate(listOf(card(status = LiveStatus.FINISHED)), watching = false, nowMs = now + 1_000)
        assertEquals(1, posted().size)
        assertEquals("انتهت المباراة", titles().single())
    }

    @Test fun theNotificationCarriesTheMatchIconAndNotTheSystemOne() {
        alerts().evaluateAlerts(listOf(alert()), listOf(card()), watching = false, nowMs = now)
        @Suppress("DEPRECATION")
        assertEquals(R.drawable.notify_match, posted().single().icon)
    }

    @Test fun favouritesOnlySkipsAMatchThatIsNotHis() {
        val s = Settings(MemoryStore()).apply { this[SettingKey.ALERT_FAVOURITES_ONLY] = true }
        val a = alerts(s, favourites = setOf("al-hilal"))
        a.evaluateAlerts(listOf(alert()), listOf(card()), watching = false, nowMs = now)
        assertEquals(0, posted().size)
        // His own club, on the same switch, still speaks.
        val b = alerts(s, favourites = setOf("real-madrid"))
        b.evaluateAlerts(listOf(alert()), listOf(card()), watching = false, nowMs = now)
        assertEquals(1, posted().size)
    }

    @Test fun theQuarterHourBeforeAKickoffIsSaidOnceEvenWhenTheFileHasNoAlertForIt() {
        // Three of the six matches in the published window carried a `pre_15`; the rest had none, so the app says it
        // from the kickoff it already has.
        val a = alerts()
        val soon = card(kickoff = now + 10 * min, status = LiveStatus.NOT_STARTED)
        a.evaluate(listOf(soon), watching = false, nowMs = now)
        assertEquals(listOf("المباراة بعد ربع ساعة"), titles())
        a.evaluate(listOf(soon), watching = false, nowMs = now + min)
        assertEquals(1, posted().size)
        // And the file's own pre_15 for the same match is not a second warning.
        a.evaluateAlerts(
            listOf(alert(id = "p1", kind = "pre_15", kickoff = now + 10 * min, minute = null)),
            listOf(soon), watching = false, nowMs = now + min
        )
        assertEquals(1, posted().size)
    }

    @Test fun aKickoffHoursAwayGetsNoQuarterHourLine() {
        alerts().evaluate(listOf(card(kickoff = now + 2 * 60 * min, status = LiveStatus.NOT_STARTED)),
            watching = false, nowMs = now)
        assertTrue(posted().isEmpty())
    }

    @Test fun aKindHeSwitchedOffIsNotPosted() {
        alerts(settings(SettingKey.ALERT_EVENTS)).evaluateAlerts(
            listOf(alert(id = "y1", kind = "yellow_card")), listOf(card()), watching = false, nowMs = now
        )
        assertEquals(0, posted().size)
    }

    @Test fun aKindTheAppDoesNotKnowIsDroppedRatherThanGuessedAt() {
        alerts().evaluateAlerts(listOf(alert(kind = "var_review")), listOf(card()), watching = false, nowMs = now)
        assertTrue(posted().isEmpty())
    }
}
