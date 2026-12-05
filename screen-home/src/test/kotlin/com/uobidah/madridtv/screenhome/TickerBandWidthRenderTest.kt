package com.uobidah.madridtv.screenhome

import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.designkit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * The band at his 1559 width with the religious slot in place: what the news line is left with, at its real width and at
 * the widest the slot is ever allowed to be. These are harness renders, drawn by the same code the screen draws, with a
 * fixture headline long enough to overflow so both halves are visible at once.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1559dp-h720dp-mdpi-notouch")
class TickerBandWidthRenderTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private val skin = HomeSkins.of(DEFAULT_HOME_STYLE)
    /** 1559 minus the two 41-unit margins: the width the screen hands the band. */
    private val W = 1477f
    private val H = 50f
    private val out = File("build/home-shots").apply { mkdirs() }

    private val sentence =
        "الأهلي يستعد لمواجهة القادسية في الدوري السعودي والنصر ينتظر نتيجة الاختبار الطبي قبل مواجهة الاتحاد"
    /** Long enough to overflow whatever the religious slot takes: the render must show the line being cut. */
    private val long = TickerEntry.Headline(listOf(sentence, sentence, sentence).joinToString(" و"), null)

    private fun band(religious: List<ReligiousLine>): TickerView {
        val v = TickerView(ctx)
        v.bind(listOf(long, TickerEntry.Headline("خبر ثان", null)), skin, W, religious = religious)
        val w = ctx.dp(W); val h = ctx.dp(H)
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        return v
    }

    private fun textWidth(v: View, match: (String) -> Boolean): Float {
        var found = 0f
        fun walk(x: View) {
            if (x is TextView && match(x.text.toString())) found = x.width / ctx.resources.displayMetrics.density
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i))
        }
        walk(v)
        return found
    }

    private fun dump(v: View) {
        val d = ctx.resources.displayMetrics.density
        fun walk(x: View, depth: Int) {
            if (x is TextView) println("TV w=${x.width / d} l=${x.left / d} d=$depth text=" + x.text.toString().take(24))
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i), depth + 1)
        }
        walk(v, 0)
    }

    private fun shoot(v: View, name: String) {
        val w = ctx.dp(W); val h = ctx.dp(H)
        val bmp = HomeAudit.render(v, w, h)
        FileOutputStream(File(out, "${name}_1559x${H.toInt()}_harness.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // The same strip at 3x, so a reader can see the type without a magnifier.
        val big = Bitmap.createScaledBitmap(bmp, w * 3, h * 3, true)
        FileOutputStream(File(out, "${name}_1559x${H.toInt()}_3x_harness.png")).use { big.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The state he will actually see: his eight lines, and a headline longer than what is left of the band. */
    @Test fun theBandAtItsRealWidth() {
        val v = band(Religious.LINES)
        val news = v.newsViewport.width / ctx.resources.displayMetrics.density
        val rel = textWidth(v) { it.startsWith("آية") || it.startsWith("حديث") || it.startsWith("موعظة") }
        println("REAL news=${news} religious=${rel} band=$W share=${rel / W}")
        dump(v)
        assertTrue("the fixture headline must overflow for this render to show the cut", v.scrolls)
        assertTrue("the religious slot must stay inside its share", rel <= W * 0.34f + 1f)
        shoot(v, "ticker_band_real")
    }

    /** The worst case: a line that cannot fit even at the smallest type, so the slot takes its whole 34 percent. */
    @Test fun theBandWithTheReligiousSlotAtItsWidest() {
        val cap = listOf(ReligiousLine(ReligiousKind.HADITH, "من كان يؤمن بالله واليوم الآخر فليقل خيرًا أو ليصمت، ومن كان يؤمن بالله واليوم الآخر فليكرم ضيفه، ومن كان يؤمن بالله واليوم الآخر فليقل خيرًا", "متفق عليه"))
        val v = band(cap)
        val news = v.newsViewport.width / ctx.resources.displayMetrics.density
        val rel = textWidth(v) { it.startsWith("حديث") }
        println("CAP news=${news} religious=${rel} band=$W share=${rel / W}")
        assertTrue("the fixture headline must overflow for this render to show the cut", v.scrolls)
        assertEquals("the slot takes the whole 34 percent", W * 0.34f, rel, 1f)
        shoot(v, "ticker_band_relcap")
    }
}
