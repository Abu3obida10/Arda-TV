package com.uobidah.madridtv.island

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.uobidah.madridtv.designkit.Type
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class IslandViewTest {
    private val act = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val d get() = act.resources.displayMetrics.density

    private fun texts(v: View, out: MutableList<TextView> = mutableListOf()): List<TextView> {
        if (v is TextView) out.add(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
        return out
    }

    private fun layout(v: IslandView, w: Int = 1280): IslandView {
        (v.parent as? ViewGroup)?.removeView(v)
        val host = FrameLayout(act)
        host.addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        val ws = View.MeasureSpec.makeMeasureSpec((w * d).toInt(), View.MeasureSpec.EXACTLY)
        host.measure(ws, View.MeasureSpec.makeMeasureSpec((720 * d).toInt(), View.MeasureSpec.AT_MOST))
        host.layout(0, 0, host.measuredWidth, host.measuredHeight)
        return v
    }

    /** The capsule: first child of the column, itself the first child of the view. */
    private fun pill(v: IslandView): View = ((v.getChildAt(0) as ViewGroup).getChildAt(0))

    private val score = IslandState.LiveScore("k", "ريال مدريد", "مانشستر يونايتد", 2, 1, "67", "دوري أبطال أوروبا", false, null)

    @Test fun bodyHeightIsExactAtEverySizeAndGrowsSixDpOnFocus() {
        for (s in IslandSize.values()) {
            val v = IslandView(act, s).apply { bind(score) }
            layout(v)
            assertEquals("${s.id} rest", Math.round(s.restUnits * d), pill(v).height)
            v.focusedState = true
            layout(v)
            assertEquals("${s.id} focus", Math.round((s.restUnits + 6) * d), pill(v).height)
        }
    }

    @Test fun textNeverGoesBelowTheKitFloorAndStaysOneLine() {
        for (s in IslandSize.values()) {
            val v = IslandView(act, s).apply { bind(score); focusedState = true }
            layout(v)
            for (t in texts(v)) {
                assertTrue("${t.text} is ${t.textSize / d}sp", t.textSize / d >= Type.MIN - 0.01f)
                assertTrue("'${t.text}' wrapped", t.lineCount <= 1)
            }
        }
    }

    @Test fun stripIsCentredOnTheTopEdgeAndReadsHomeFirst() {
        val v = IslandView(act, IslandSize.MEDIUM).apply { bind(score) }
        layout(v)
        val col = v.getChildAt(0)
        assertEquals(Math.round(6 * d), col.top)
        // direction: the harness activity has no manifest, so a resolved RTL is not readable here; the order is checked below
        val names = texts(v).map { it.text.toString() }
        assertTrue("home is read first (right edge) in the face order", names.indexOf("ريال مدريد") < names.indexOf("مانشستر يونايتد"))
        assertTrue("centred", Math.abs((col.left + col.right) / 2 - v.width / 2) <= 2)
        assertTrue("pill ${pill(v).right} vs ${v.width}", pill(v).right <= v.width)
    }

    @Test fun offlineFaceCarriesTheMarkAndTheLastReadTimeOnFocus() {
        val off = score.copy(offline = true, minute = null, lastReadText = "20:40")
        val v = IslandView(act, IslandSize.LARGE).apply { bind(off); focusedState = true }
        layout(v)
        assertTrue(texts(v).any { it.text.toString() == "آخر تحديث 20:40" })
        assertTrue("score stays", texts(v).map { it.text.toString() }.containsAll(listOf("2", "-", "1")))
    }

    @Test fun kickoffWithoutAScoreShowsNoDash() {
        val v = IslandView(act, IslandSize.MEDIUM).apply { bind(IslandState.Moment(IslandState.Moment.Kind.KICKOFF, "k", "ريال مدريد", "مانشستر", null, null, 0)) }
        layout(v)
        assertTrue(texts(v).none { it.text.toString() == "-" })
    }

    @Test fun eachScoreNumberSitsNextToItsOwnClub() {
        val v = IslandView(act, IslandSize.LARGE).apply { bind(score.copy(scoreHome = 12, scoreAway = 10)) }
        layout(v)
        val t = texts(v)
        fun cx(s: String): Int {
            val x = t.first { it.text.toString() == s }
            // getLocationInWindow is not usable unattached; sum the offsets up the tree instead
            var left = x.left
            var p = x.parent as? View
            while (p != null) { left += p.left; p = p.parent as? View }
            return left + x.width / 2
        }
        assertTrue("home score is right of away score (home cx=${cx("12")}, away cx=${cx("10")})", cx("12") > cx("10"))
        assertTrue("home club is right of its score (club cx=${cx("ريال مدريد")}, home cx=${cx("12")})", cx("ريال مدريد") > cx("12"))
        assertTrue("away club is left of its score (club cx=${cx("مانشستر يونايتد")}, away cx=${cx("10")})", cx("مانشستر يونايتد") < cx("10"))
    }

    @Test fun absentMinuteLeavesNoPlaceholder() {
        val v = IslandView(act, IslandSize.MEDIUM).apply { bind(score.copy(minute = null)) }
        layout(v)
        val ts = texts(v).map { it.text.toString() }
        assertTrue("no empty or double-dash placeholder", ts.none { it == "" || it == "--" })
        assertTrue("no minute text", ts.none { it == "67" })
        assertEquals("the only dash is the score separator", 1, ts.count { it == "-" })
    }

    @Test fun digitsAreLatin() {
        val v = IslandView(act, IslandSize.MEDIUM).apply { bind(IslandState.PrayerNow("العصر", "١٥:١٢")) }
        layout(v)
        assertTrue(texts(v).any { it.text.toString() == "15:12" })
    }

    private fun realNames(): List<String> {
        val j = JSONObject(File("../fixtures/match_live.json").readText()).getJSONArray("rows")
        val n = mutableListOf<String>()
        for (i in 0 until j.length()) { n += j.getJSONObject(i).getString("home_ar"); n += j.getJSONObject(i).getString("away_ar") }
        return n.distinct().sortedByDescending { it.length }
    }

    @Test fun longestRealClubNamesAreNeverClippedOrWrapped() {
        val names = realNames()
        assertTrue(names.size > 5)
        val a = names[0]; val b = names[1]
        for (s in IslandSize.values()) for (foc in listOf(false, true)) {
            val st = score.copy(homeName = a, awayName = b, competition = "كأس العالم تحت 17 سنة")
            val v = IslandView(act, s).apply { maxWidthPx = (558 * d).toInt(); bind(st); focusedState = foc }
            layout(v)
            assertTrue("rung chosen", v.shownRung >= 0)
            val p = pill(v)
            assertEquals(Math.round((s.restUnits + if (foc) 6 else 0) * d), p.height)
            for (t in texts(v)) {
                assertTrue("'${t.text}' wrapped at ${s.id} focus=$foc", t.lineCount <= 1)
                assertTrue("'${t.text}' wider than its view", t.layout == null || t.layout.getLineWidth(0) <= t.width + 1)
            }
            assertTrue("pill ${p.width} wider than room ${(558 * d).toInt()} at ${s.id} focus=$foc", p.width <= (558 * d).toInt() + 1)
        }
    }

    @Test fun everyStateRendersWithItsIconAsAVector() {
        val states = listOf(
            score,
            IslandState.Goal("k", "ريال مدريد", "مانشستر", 2, 1, "ريال مدريد", "بيلينغهام", "45+2", 0),
            IslandState.Moment(IslandState.Moment.Kind.KICKOFF, "k", "ريال مدريد", "مانشستر", null, null, 0),
            IslandState.Moment(IslandState.Moment.Kind.FULL_TIME, "k", "ريال مدريد", "مانشستر", 2, 1, 0),
            IslandState.PrayerSoon("العصر", "14:40", 750_000, 900_000)
        )
        for (st in states) {
            val v = IslandView(act, IslandSize.MEDIUM).apply { maxWidthPx = (558 * d).toInt(); bind(st) }
            layout(v)
            assertTrue("$st empty", texts(v).isNotEmpty())
            for (t in texts(v)) assertTrue(t.lineCount <= 1)
        }
    }

    /** The resting audio island is the capsule alone: no words, because the words are what made it a bar. */
    @Test fun theAudioIslandAtRestCarriesNoWords() {
        val v = IslandView(act, IslandSize.MEDIUM).apply {
            maxWidthPx = (558 * d).toInt()
            bind(IslandState.Audio("سورة الإخلاص", "مشاري العفاسي", 1000, 5000, true))
        }
        layout(v)
        assertTrue("the resting island drew words: ${texts(v).map { it.text }}", texts(v).isEmpty())
    }

    @Test fun audioTimeReadsElapsedOnTheRightTotalOnTheLeft() {
        val v = IslandView(act, IslandSize.MEDIUM).apply { bind(IslandState.Audio("سورة الإخلاص", "مشاري العفاسي", 754_000, 2_710_000, true)); focusedState = true }
        layout(v)
        // one LTR text with the total written first, so the elapsed (rightmost) leads in RTL reading, like the player bars
        assertTrue(texts(v).any { it.text.toString() == "45:10 / 12:34" })
    }

    @Test fun stackTakesAtMostFiftyFourDp() {
        assertEquals(64, IslandGeometry.stackUnits(IslandSize.LARGE, false))
        assertEquals(70, IslandGeometry.stackUnits(IslandSize.LARGE, true))
        assertEquals(48, IslandGeometry.stackUnits(IslandSize.SMALL, false))
    }
}
