package com.uobidah.madridtv.screensettings.pages

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every card and row on the three pages is pressed here, and every press has to reach the host or the clipboard.
 * A card that draws and does nothing fails this class, the same rule the settings screen is held to.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class PagesPressTest {

    private val now = 1_767_000_000_000L
    private val photos = object : Photos {
        override fun team(id: String): Bitmap? = null
        override fun player(id: String): Bitmap? = null
    }

    private fun activity(): Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private fun all(v: View): List<View> = if (v is ViewGroup) listOf(v) + (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else listOf(v)
    private fun layout(v: View) {
        v.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1280, 720)
    }
    private fun targets(v: View): List<View> = all(v).filter { it.isFocusable && it.isClickable }

    private fun f(id: String, opp: String, state: FixtureState, h: Int?, a: Int?, min: Int?) =
        Fixture(id, opp, opp, "الدوري", now, true, state, h, a, min, listOf(Scorer("p$id", "لاعب", 12, true)), null)

    private val teams = listOf(
        TeamPage(TeamRef("a", "الأهلي"), f("f1", "الزمالك", FixtureState.FINISHED, 2, 1, null), f("f2", "بيراميدز", FixtureState.LIVE, 1, 1, 63), f("f3", "المصري", FixtureState.UPCOMING, null, null, null)),
        TeamPage(TeamRef("b", "ريال مدريد"), f("f4", "برشلونة", FixtureState.FINISHED, 3, 2, null), null, f("f5", "أتلتيكو", FixtureState.UPCOMING, null, null, null)),
        TeamPage(TeamRef("c", "مانشستر يونايتد"), null, null, null)
    )
    private val sources = listOf(
        SourceRow("ysscores", "يلا شوت", "site", SourceState.LIVE, now - 40_000, 240, 812, 3),
        SourceRow("filgoal", "في الجول", "site", SourceState.STALE, now - 3_600_000, null, 90, 41),
        SourceRow("onside", "أون سايد", "telegram", SourceState.DOWN, now - 7_200_000, 1800, 12, 260),
        SourceRow("livefeed", "قناة البث", "site", SourceState.NEVER, null, null, 0, 0)
    )
    private val device = DeviceFacts("JVC", "JVC", "11", 30, 1000, 4000, "1920x1080", "1.10.42", 42, 6)
    private val network = NetworkFacts(true, "Wi-Fi", "192.168.1.24", 38, now - 120_000)
    private val feeds = listOf(
        FeedRow("matches", "خلاصة المباريات", true, now - 900_000, 128, null),
        FeedRow("teams", "خلاصة الفرق", true, now - 900_000, 0, null),
        FeedRow("sites", "خلاصة المواقع", false, null, null, "الملف تالف أو ناقص")
    )
    private val faults = listOf(Fault(now - 600_000, "MatchesFeed", "تعذر قراءة الملف"))

    @Test fun everyCardOnTheTeamsPageOpensItsOwnFixtureAndAddTeamFires() {
        val opened = ArrayList<String>()
        var added = 0
        val p = FavouriteTeamsPage(activity(), teams, photos, { opened.add(it) }, { added++ }, {})
        layout(p)
        val cards = teams.sumOf { listOf(it.last, it.current, it.next).count { fi -> fi != null } }
        assertEquals("targets = cards with a fixture + the add-team row", cards + 1, targets(p).size)
        targets(p).forEach { it.performClick() }
        assertEquals(cards, opened.size)
        assertEquals("a card opened the same fixture twice", cards, opened.toSet().size)
        assertEquals(listOf("f1", "f2", "f3", "f4", "f5"), opened)
        assertEquals(1, added)
    }

    @Test fun everySourceRowRefreshesItsOwnSourceAndRefreshAllFiresOnce() {
        val asked = ArrayList<String>()
        var all = 0
        val p = ScoreSourcesPage(activity(), sources, now, { asked.add(it) }, { all++ }, {})
        layout(p)
        assertEquals("four source rows plus refresh all", 5, targets(p).size)
        targets(p).forEach { it.performClick() }
        assertEquals(listOf("ysscores", "filgoal", "onside", "livefeed"), asked)
        assertEquals(1, all)
    }

    @Test fun everyDiagnosticsRowCopiesItsOwnValueAndRefreshFires() {
        var refreshed = 0
        val p = DeviceDiagnosticsPage(activity(), device, feeds, network, faults, now, { refreshed++ }, {})
        layout(p)
        val rows = targets(p).filter { it.contentDescription != "تحديث التشخيص" }
        assertTrue("no rows to press", rows.size >= 15)
        val cm = p.context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        rows.forEach { row ->
            row.performClick()
            val copied = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
            assertTrue("pressing '${row.contentDescription}' copied nothing", copied.isNotBlank())
            assertTrue("'${row.contentDescription}' copied '$copied', which is not its own value", row.contentDescription.endsWith(copied))
        }
        targets(p).first { it.contentDescription == "تحديث التشخيص" }.performClick()
        assertEquals(1, refreshed)
    }
}
