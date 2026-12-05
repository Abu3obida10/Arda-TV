package com.uobidah.madridtv.screendetails

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.Side
import com.uobidah.madridtv.designkit.PageFit
import com.uobidah.madridtv.designkit.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The page as a host sees it, in the state his television was in on the night of the report: a league match with no
 * scorers and no live feed, the team card present, both crests loaded.
 *
 * These tests refuse the failure his photographs showed and nothing narrower than that:
 *  - the page must answer a host that ASKS its width (UNSPECIFIED) with the kit's 1280-unit surface, not with the
 *    width its own weighted rows collapse to (it answered 480 px, 240 dp, and the host drew that sliver at 5.33x);
 *  - a host that asks must therefore draw the page at the kit's own scale, with the header card inside the window;
 *  - no text may be wrapped in a box narrower than its longest word, because a box narrower than one word is what put
 *    the club names one letter per line down the edge of his screen;
 *  - the two club names and the competition stay on one line at every window the page is asked to lay out at, including
 *    the 320 dp window where the page used to wrap them itself;
 *  - nothing may be laid out past the bottom of the page's own column.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PageWidthTest {

    private class Crests : DetailsImages {
        override fun crest(side: Side, header: HeaderUi): Drawable? {
            val b = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
            Canvas(b).drawColor(if (side == Side.HOME) 0xFF1E7B3C.toInt() else 0xFF1B4F9C.toInt())
            return BitmapDrawable(null, b)
        }
        override fun playerPhoto(playerId: String?, playerName: String, imageUrl: String): Drawable? = null
    }

    private val stats = object : TeamStatsSource {
        override fun load(matchKey: String?, ysMatchId: String?, onDone: (TeamStatsMatch?) -> Unit) { onDone(TeamStatsFixtures.full) }
    }

    private val home = "الداخلية"
    private val away = "طنطا"
    private val league = "دوري الدرجة الثانية المصري"

    /** His page: no scorers, no live feed, team card present. [live] adds a finished 0-0 for the other state he saw. */
    private fun page(w: Int, h: Int, density: Float, live: Boolean = false): DetailsScreen {
        RuntimeEnvironment.setQualifiers("w${(w / density).toInt()}dp-h${(h / density).toInt()}dp-land-${(density * 160).toInt()}dpi")
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        ctx.applicationInfo.flags = ctx.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
        val s = DetailsScreen(ctx, Crests(), TimeZone.getTimeZone("Africa/Cairo"), stats)
        val card = Fixtures.card(if (live) Fixtures.live(LiveStatus.FINISHED, 0, 0) else null)
            .copy(homeNameAr = home, awayNameAr = away, competitionAr = league)
        s.open(card)
        s.show(DataResult.Ok(Fixtures.bareDetails()))
        return s
    }

    private fun lay(root: View, w: Int, h: Int) {
        repeat(3) {
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, w, h)
            forceLayout(root)
        }
    }

    private fun forceLayout(v: View) { v.forceLayout(); if (v is ViewGroup) for (i in 0 until v.childCount) forceLayout(v.getChildAt(i)) }

    private fun all(v: View, out: MutableList<View> = ArrayList()): List<View> { out += v; if (v is ViewGroup) for (i in 0 until v.childCount) all(v.getChildAt(i), out); return out }

    private fun textViews(v: View): List<TextView> = all(v).filterIsInstance<TextView>()

    private fun longestWordWidth(tv: TextView): Float =
        tv.text.toString().split(' ', '\n').filter { it.isNotBlank() }.maxOfOrNull { tv.paint.measureText(it) } ?: 0f

    private fun hosted(s: DetailsScreen, w: Int, h: Int): PageFit =
        PageFit(s.context).also { it.setContent(s, scrolls = true) }.also { lay(it, w, h) }

    /** A host that asks: exactly what PageFit does, and exactly what left his page at 240 dp wide. */
    @Test fun answersTheKitSurfaceWhenAHostAsksItsWidth() {
        for (density in listOf(1f, 2f, 3f, 4f, 5.99375f, 8f)) {
            val w = 2560; val h = 1183
            val s = page(w, h, density)
            // Twice, the way a host does: the scroll's content settles on the second pass.
            repeat(2) { s.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)) }
            val design = (Stage.W_DP * density).roundToInt()
            assertEquals("asked its width at density $density the page must answer the kit's 1280 units, not a collapsed row",
                design, s.measuredWidth)
            // The answer above is the load-bearing fact: a host that asks this page its width and is told the kit's
            // 1280 units draws it at the kit's scale. Remove the page's declaration and this returns 480 px at density
            // 2 and the host draws a 240 dp sliver at 5.33x, which is the page on his television.
        }
    }

    /** His window: the page is drawn at the kit's scale, its header card inside the window, nothing clipped off the side. */
    @Test fun hisWindowDrawsThePageAtTheDesignScaleWithItsHeaderOnScreen() {
        val w = 2560; val h = 1183
        for (density in listOf(2f, 3f)) {
            val s = page(w, h, density)
            val fit = hosted(s, w, h)
            // PageFit lays the page out on a surface as tall as the kit's 720 units and as wide as this window's own
            // aspect asks: 3116 px here at density 2, not the kit's 2560. The page is measured on that surface, so the
            // width assertion belongs in surface px. The kit's own 1280-unit answer is proven separately, by
            // answersTheKitSurfaceWhenAHostAsksItsWidth.
            val surfaceW = fit.surface(w, h, density).first
            assertEquals("page width at density $density, in the kit's surface px", surfaceW, s.measuredWidth)
            val expected = w.toFloat() / surfaceW
            assertTrue("at density $density the page must be drawn at the kit's scale $expected, was ${fit.scale}", abs(fit.scale - expected) < 0.001f)
            assertTrue("the page must cover the window's width at density $density", abs(s.measuredWidth * fit.scale - w) < 2f)
            val header = s.details.content.getChildAt(0)
            assertTrue("the header card must end inside the window at density $density (drawn bottom ${header.bottom * fit.scale} of $h)",
                header.bottom * fit.scale <= h)
            for (name in listOf(home, away)) {
                val box = textViews(s).first { it.text.toString() == name }
                assertEquals("'$name' must be on one line at density $density", 1, box.lineCount)
                assertTrue("'$name' must be drawn inside the window at density $density",
                    box.width * fit.scale >= box.paint.measureText(name) * 0.95f)
            }
        }
    }

    /** No word broken across lines, and the header's own labels on one line, at every window the page lays out at. */
    @Test fun breaksNoWordAndKeepsTheHeaderLabelsOnOneLine() {
        val windows = listOf(
            Triple(1280, 720, 1f),
            Triple(1559, 720, 1f),
            Triple(2560, 1183, 2f),
            Triple(2560, 1183, 3f),
            Triple(2560, 1183, 8f)      // a 320 dp window: the page itself wrapped here before the width answer
        )
        for ((w, h, density) in windows) {
            val s = page(w, h, density)
            hosted(s, w, h)
            for (tv in textViews(s)) {
                if (tv.lineCount <= 1) continue
                val word = longestWordWidth(tv)
                assertTrue("'${tv.text}' is wrapped in a ${tv.width}px box that is narrower than its longest word (${word}px) " +
                    "at ${w}x$h density $density", tv.width >= word)
            }
            for (label in listOf(home, away)) {
                val boxes = textViews(s).filter { it.text.toString() == label }
                assertTrue("$label missing at ${w}x$h", boxes.isNotEmpty())
                for (tv in boxes) assertEquals("'$label' must be on one line at ${w}x$h density $density", 1, tv.lineCount)
            }
            // The header line carries the competition and the round together, so it is matched by its start.
            val comp = textViews(s).filter { it.text.toString().contains(league) }
            assertTrue("the competition line is missing at ${w}x$h", comp.isNotEmpty())
            for (tv in comp) assertEquals("the competition line must be on one line at ${w}x$h density $density", 1, tv.lineCount)
        }
    }

    /** Nothing is laid out past the bottom of the page's own column, in either state. */
    @Test fun nothingIsLaidOutPastThePageColumn() {
        for ((w, h, density) in listOf(Triple(1280, 720, 1f), Triple(1559, 720, 1f), Triple(2560, 1183, 2f), Triple(2560, 1183, 3f), Triple(2560, 1183, 8f))) {
            for (live in listOf(false, true)) {
                val s = page(w, h, density, live)
                hosted(s, w, h)
                val column = s.details.content
                assertTrue("the page column must have a height at ${w}x$h", column.height > 0)
                for (child in all(column).filter { it.parent === column }) {
                    assertTrue("a child of the page column ends at ${child.bottom}, past the column's ${column.height}, " +
                        "at ${w}x$h density $density live=$live", child.bottom <= column.height + 1)
                }
            }
        }
    }
}
