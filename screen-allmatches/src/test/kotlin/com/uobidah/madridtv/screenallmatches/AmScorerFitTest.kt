package com.uobidah.madridtv.screenallmatches

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchDay
import com.uobidah.madridtv.contracts.Side
import com.uobidah.madridtv.designkit.Kufi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * Both branches of the scorer line in one frame, at the profile he watches. One side's every name is longer than the
 * column can hold, so that side says how many it scored, in words; the other side draws a whole name with its minute.
 * A name is never cut, and a bare number never replaces a whole name that would fit.
 *
 * The long names here are synthetic on purpose: a real over-long name is what makes the count branch fire, and this test
 * has to keep firing that branch whatever the feed holds today.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AmScorerFitTest {
    private val d = Harness.tv640

    // Long enough that no club column this screen runs at can hold one: the row now hands the clubs the width it
    // actually has, so a name has to be genuinely too long for the count branch to be the right answer.
    private val longNames = listOf(
        "عبد الرحمن محمد عبد المنعم عبد الرحمن كهربا الشحات عبد الله محمد عبد الرحمن عبد المنعم",
        "محمد عبد الرحمن عبد المنعم الشحات عبد الله محمد عبد الرحمن عبد المنعم كهربا الشحات عبد الله",
        "عبد الله محمد عبد الرحمن عبد المنعم كهربا الشحات محمد عبد الله عبد الرحمن عبد المنعم الشحات"
    )

    private fun day(): List<MatchDay> = listOf(MatchDay(Samples.TODAY, listOf(
        Samples.card("long", Samples.ms(Samples.TODAY, 18), "الأهلي", "الزمالك", hs = "al-ahly", aslug = "zamalek",
            live = Samples.live("long", LiveStatus.LIVE, 3, 1, "60'"),
            goals = longNames.mapIndexed { i, n -> Samples.goal(n, Side.HOME, 12 + i * 10) } +
                Samples.goal("أحمد سيد زيزو", Side.AWAY, 40)),
        Samples.card("mixed", Samples.ms(Samples.TODAY, 20), "ريال مدريد", "برشلونة", hs = "real-madrid", aslug = "barcelona",
            live = Samples.live("mixed", LiveStatus.NOT_STARTED, 0, 0))
    )))

    @Test fun oneSideCountsInWordsWhileTheOtherDrawsAWholeName() {
        RuntimeEnvironment.setQualifiers("+" + d.qualifiers)
        RuntimeEnvironment.setFontScale(1f)
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val s = AllMatchesScreen(ctx, Samples.cairo, clock = { Samples.nowMs })
        s.bind(DataResult.Ok(day()), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        val card = Harness.byPrefix(s, "card:").firstOrNull { it.tag == "card:long" } ?: error("no long card")
        val home = Harness.byTag<TextView>(card, "scorers:home")?.text?.toString() ?: error("no home scorers")
        val away = Harness.byTag<TextView>(card, "scorers:away")?.text?.toString() ?: error("no away scorers")
        val density = ctx.resources.displayMetrics.density
        val paint = TextView(ctx).apply { typeface = Kufi.medium(ctx); textSize = 16f }.paint
        for (n in longNames + "أحمد سيد زيزو") {
            println("PROBE 16sp dp=${(paint.measureText(n) / density).toInt()} [$n]")
        }
        val hv = Harness.byTag<TextView>(card, "scorers:home")
        println("PROBE homeView widthDp=${hv?.width?.div(density)?.toInt()} text=[$home]")
        assertEquals("a side whose every name is too long does not count in words", AmCount.goals(ctx, 3), home)
        assertTrue("the other side lost its whole name: [$away]", away.contains("أحمد سيد زيزو"))
        for (t in listOf(home, away)) {
            assertFalse("a name was cut: [$t]", t.contains("\u2026") || t.contains("..."))
            assertFalse("a bare count with no unit is back: [$t]", Regex("^\\+?\\d+\\s*$").matches(t))
            assertFalse("the +N count is back: [$t]", Regex("\\+\\d").containsMatchIn(t))
        }
        val out = File(System.getenv("AM_RENDER_DIR") ?: "/tmp")
        val bmp = Bitmap.createBitmap(d.wPx, d.hPx, Bitmap.Config.ARGB_8888)
        s.draw(Canvas(bmp))
        FileOutputStream(File(out, "scorer-both-branches-640dp.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
