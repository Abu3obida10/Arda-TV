package com.uobidah.madridtv.quran

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.designkit.Palette
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The surah list's footer puts two things on one line: the pin hint and, when there are more rows below, a gold
 * chevron. The chevron is placed from PIN_HINT_LEFT, the pin hint's right edge, so the two must not meet: a chevron
 * placed a step to the left of that edge lands inside the hint's own box and draws on its letters.
 *
 * This draws the footer at the owner's window and at his panel and reads the two apart by colour, because the pixel is
 * the only place the collision shows: the chevron is the only warm ink in the band, the pin hint the only cool ink.
 * The band is taken from the chevron's own rows, so the card grid above it cannot stand in for the hint.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class ChevronStaysClearOfThePinHintTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val data by lazy { QuranEntry.loadData(ctx) }

    private fun draw(w: Int, h: Int): Bitmap {
        val s = QuranScreen(ctx, QuranController(data, MemoryQuranStore(), FakePlayer())) { 100_000L }
        s.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        s.layout(0, 0, w, h)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        s.draw(Canvas(b))
        return b
    }

    private fun ch(p: Int, s: Int) = (p shr s) and 0xFF

    /** Columns carrying the chevron and columns carrying the pin hint on the chevron's own rows, split by ink colour. */
    private fun columns(b: Bitmap): Pair<Set<Int>, Set<Int>> {
        val gold = Palette.gold300; val muted = Palette.textMuted
        val x0 = (b.width * 0.25).toInt(); val x1 = (b.width * 0.60).toInt()
        val y0 = b.height - 100; val y1 = b.height - 20   // the footer line, below the grid's last row
        fun ink(p: Int): Int {   // 1 warm (gold), 2 cool (muted), 0 background
            val dr = ch(p, 16) - ch(gold, 16); val dg = ch(p, 8) - ch(gold, 8); val db = ch(p, 0) - ch(gold, 0)
            val warm = Math.abs(dr) + Math.abs(dg) + Math.abs(db) < 90
            if (warm) return 1
            val mr = ch(p, 16) - ch(muted, 16); val mg = ch(p, 8) - ch(muted, 8); val mb = ch(p, 0) - ch(muted, 0)
            return if (Math.abs(mr) + Math.abs(mg) + Math.abs(mb) < 90) 2 else 0
        }
        var top = Int.MAX_VALUE; var bottom = -1
        val goldCols = HashSet<Int>()
        for (y in y0 until y1) for (x in x0 until x1) if (ink(b.getPixel(x, y)) == 1) {
            goldCols.add(x); if (y < top) top = y; if (y > bottom) bottom = y
        }
        if (goldCols.isEmpty()) return goldCols to HashSet()
        val textCols = HashSet<Int>()
        for (y in maxOf(top - 2, 0)..minOf(bottom + 2, b.height - 1)) for (x in x0 until x1)
            if (ink(b.getPixel(x, y)) == 2) textCols.add(x)
        return goldCols to textCols
    }

    @Test fun theMoreChevronDoesNotSitInThePinHintText() {
        for ((w, h) in listOf(2560 to 1183, 1920 to 1080)) {
            val (gold, text) = columns(draw(w, h))
            assertTrue("$w x $h: no gold chevron in the footer band, so this proves nothing", gold.isNotEmpty())
            assertTrue("$w x $h: no pin hint ink on the chevron's rows, so this proves nothing", text.isNotEmpty())
            val gap = gold.minOf { g -> text.minOf { t -> Math.abs(g - t) } }
            assertTrue(
                "$w x $h: the more chevron is $gap px from the pin hint's letters, inside the hint's own box " +
                    "(chevron columns ${gold.min()}..${gold.max()}, hint columns ${text.min()}..${text.max()})",
                gap >= 12
            )
        }
    }
}
