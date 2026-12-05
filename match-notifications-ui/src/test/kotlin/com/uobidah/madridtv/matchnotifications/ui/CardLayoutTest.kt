package com.uobidah.madridtv.matchnotifications.ui

import com.uobidah.madridtv.contracts.Goal
import com.uobidah.madridtv.contracts.GoalState
import com.uobidah.madridtv.contracts.Side
import com.uobidah.madridtv.matchnotifications.Moment
import com.uobidah.madridtv.matchnotifications.MomentKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CardLayoutTest {
    private val widths = mapOf(
        "2 - 1" to 215.7,
        "21:00" to 256.6,
        "90+5'" to 249.1,
        "ريال مدريد — أتلتيكو بيلباو" to 1168.9,
        "آينتراخت فرانكفورت — بروسيا دورتموند" to 1682.5,
        "فينيسيوس جونيور" to 785.9,
        "محمود صلاح" to 529.2,
        "هدف" to 235.7,
        "اسم طويل جدا جدا جدا" to 1900.0
    )

    private val metrics = object : TextMetrics {
        override fun width(text: String, size: Float, role: PlacedText.Role): Float =
            (widths[text] ?: 500.0).toFloat() * size / 100f
    }

    private fun goal(name: String = "فينيسيوس جونيور") =
        Goal(name, Side.HOME, 67, null, "normal", null, null, GoalState.CONFIRMED)

    private fun moment(
        goals: List<Goal> = listOf(goal()),
        minute: String? = "90+5'",
        homeSlug: String? = "real-madrid",
        awaySlug: String? = "atletico-bilbao",
        home: String = "ريال مدريد",
        away: String = "أتلتيكو بيلباو",
        scoreHome: Int? = 2,
        scoreAway: Int? = 1
    ) = Moment(
        key = "k|END",
        kind = MomentKind.END,
        matchKey = "k",
        homeAr = home,
        awayAr = away,
        competitionAr = null,
        homeSlug = homeSlug,
        awaySlug = awaySlug,
        kickoffUtcMs = 1_800_000_000_000L,
        scoreHome = scoreHome,
        scoreAway = scoreAway,
        minuteAr = minute,
        goals = goals
    )

    private fun frame(m: Moment = moment(), figure: String = "2 - 1", scale: Float = 1f) =
        CardLayout.layout(m, figure, scale, metrics)

    @Test fun theCardIsTheLockedSizeAt720AndAt1080() {
        val small = frame(scale = 1f)
        assertEquals(320f, small.width); assertEquals(135f, small.height)
        val big = frame(scale = 1.5f)
        assertEquals(480f, big.width); assertEquals(202.5f, big.height)
        assertEquals(27f, big.radius); assertEquals(2.25f, big.stroke)
    }

    @Test fun eachExtraScorerAddsExactlyOneLine() {
        assertEquals(135f, CardLayout.baseHeight(1))
        assertEquals(183f, CardLayout.baseHeight(2))
        assertEquals(231f, CardLayout.baseHeight(3))
        assertEquals(274.5f, CardLayout.baseHeight(2) * 1.5f)
        assertEquals(346.5f, CardLayout.baseHeight(3) * 1.5f)
    }

    @Test fun aKickoffHasNoPeopleBlockAndNoDivider() {
        val f = frame(moment(goals = emptyList()))
        assertEquals(94f, f.height)
        assertTrue(f.people.isEmpty())
        assertNull(f.divider)
        assertEquals("2 - 1", f.score.text)
    }

    @Test fun aMissingCrestDrawsNothingAndMovesNothing() {
        val withCrests = frame(moment())
        val without = frame(moment(homeSlug = null, awaySlug = null))
        assertEquals(2, withCrests.crests.size)
        assertTrue(without.crests.isEmpty())
        assertEquals(withCrests.score.x, without.score.x)
        assertEquals(withCrests.clubs.x, without.clubs.x)
        assertEquals(withCrests.height, without.height)
    }

    @Test fun aMissingMinuteDrawsNothingAndKeepsTheScoreAnchor() {
        val withMinute = frame(moment())
        val without = frame(moment(minute = null))
        assertEquals("90+5'", withMinute.minute?.text)
        assertNull(without.minute)
        assertEquals(304f, without.score.x)
        assertEquals(withMinute.score.x, without.score.x)
        assertEquals(withMinute.height, without.height)
    }

    @Test fun oneScorerGivesAPhotoANameAndTheTag() {
        val f = frame()
        assertEquals(1, f.people.size)
        val p = f.people.first()
        assertEquals(289f, p.photo?.cx); assertEquals(106f, p.photo?.cy); assertEquals(15f, p.photo?.r)
        assertEquals("فينيسيوس جونيور", p.name?.text)
        assertEquals(266f, p.name?.x); assertEquals(11.5f, p.name?.size)
        assertEquals("هدف", p.tag?.text)
        assertEquals(18f, p.tag?.x); assertEquals(9.5f, p.tag?.size)
    }

    @Test fun twoScorersStackOneLineApart() {
        val f = frame(moment(goals = listOf(goal("فينيسيوس جونيور"), goal("محمود صلاح"))))
        assertEquals(2, f.people.size)
        assertEquals(48f, f.people[1].photo!!.cy - f.people[0].photo!!.cy)
        assertEquals(48f, f.people[1].name!!.y - f.people[0].name!!.y)
        assertEquals(48f, f.people[1].tag!!.y - f.people[0].tag!!.y)
    }

    @Test fun theLongestRealNamesAndClubLinesFitTheirBoxes() {
        val f = frame(moment(home = "آينتراخت فرانكفورت", away = "بروسيا دورتموند", goals = listOf(goal("محمود صلاح"))))
        assertTrue(f.notes.isEmpty(), f.notes.toString())
        assertEquals(11.5f, f.people.first().name?.size)
    }

    @Test fun aNameThatCannotFitIsReportedNotTruncated() {
        val f = frame(moment(goals = listOf(goal("اسم طويل جدا جدا جدا"))))
        val name = f.people.first().name!!
        assertEquals("اسم طويل جدا جدا جدا", name.text)
        assertEquals(11f, name.size)
        assertTrue(f.notes.any { it.contains("does not fit") }, f.notes.toString())
    }

    @Test fun theFigureRunsIntoTheMinuteOnlyWhenTheyActuallyCollide() {
        assertTrue(frame(moment(), figure = "2 - 1").notes.none { it.contains("runs into") })
        assertTrue(frame(moment(), figure = "21:00").notes.any { it.contains("runs into") })
    }

    @Test fun theAccentBarRunsTheCardHeightKeepingTheLockedTopAndInset() {
        val one = frame(moment(goals = listOf(goal("محمود صلاح"))))
        assertEquals(20f, one.accent.y)
        assertEquals(95f, one.accent.h)
        val two = frame(moment(goals = listOf(goal("محمود صلاح"), goal("فينيسيوس جونيور"))))
        assertEquals(two.height - 40f, two.accent.h)
        assertEquals(20f, two.accent.y)
    }

    @Test fun twoScorerRowsIsTheMostTheCardCanReachWhateverItIsGiven() {
        val max = CardLayout.baseHeight(2)
        for (n in 0..9) {
            val goals = List(n) { goal("محمود صلاح") }
            for (scale in listOf(1f, 1.5f)) {
                val f = frame(moment(goals = goals), scale = scale)
                assertTrue(f.height <= max * scale, "n=$n scale=$scale height=${f.height}")
                assertTrue(f.people.size <= 2)
            }
        }
        assertEquals(CardLayout.MAX_HEIGHT, max)
        assertEquals(183f, max)
    }

    @Test fun aThirdScorerAddsACountOnTheLastRowAndNeverGrowsTheCard() {
        val three = frame(moment(goals = List(3) { goal("محمود صلاح") }))
        val two = frame(moment(goals = List(2) { goal("محمود صلاح") }))
        assertEquals(two.height, three.height)
        assertEquals("+1", three.more?.text)
        assertEquals(three.people.last().tag?.y, three.more?.y)
        assertTrue(three.more!!.x > three.people.last().tag!!.x)
        assertTrue(three.notes.isEmpty(), three.notes.toString())
        assertEquals(null, two.more)
        assertEquals("+4", frame(moment(goals = List(6) { goal("محمود صلاح") })).more?.text)
    }

    @Test fun theCardShowsTheNewestTwoGoalsMostRecentFirst() {
        fun at(name: String, minute: Int, added: Int? = null) = goal(name).copy(minute = minute, added = added)
        val f = frame(moment(goals = listOf(at("أ", 12), at("ب", 90, 5), at("ج", 45), at("د", 90))))
        assertEquals(listOf("ب", "د"), f.people.map { it.name?.text })
        assertEquals("+2", f.more?.text)
    }

    @Test fun noGoalsDataMeansNoScorerBlockAndNoClaimOfNoScorer() {
        for (scale in listOf(1f, 1.5f)) {
            val f = frame(moment(goals = emptyList()), scale = scale)
            assertEquals(CardLayout.HEIGHT_WITHOUT_PEOPLE * scale, f.height)
            assertTrue(f.people.isEmpty() && f.divider == null && f.more == null)
            assertTrue(f.notes.isEmpty())
        }
    }

    @Test fun everyScorerRowCarriesItsGoalSoItsOwnImageCanBeDrawn() {
        val a = goal("أ").copy(minute = 80)
        val b = goal("ب").copy(minute = 85)
        val f = frame(moment(goals = listOf(a, b)))
        assertEquals(listOf(b, a), f.people.map { it.goal })
    }
}
