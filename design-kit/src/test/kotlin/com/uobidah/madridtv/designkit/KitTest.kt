package com.uobidah.madridtv.designkit

import android.app.Activity
import android.view.View
import android.widget.FrameLayout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KitTest {
    private fun act() = Robolectric.buildActivity(Activity::class.java).setup().get()

    @Test fun digitsFoldToLatin() {
        assertEquals("2026 10", Digits.toLatin("\u0662\u0660\u0662\u0666 \u06F1\u06F0"))
    }

    @Test fun glyphGuardRejectsSymbolsAndAcceptsArabicText() {
        assertTrue(Glyphs.isSafe("\u0627\u0644\u0623\u0647\u0644\u064A 2 - 1"))
        assertEquals(0x2605, Glyphs.firstUnsafe("a\u2605"))
        assertEquals(0xD7, Glyphs.firstUnsafe("x \u00D7"))
        assertEquals(0x1F600, Glyphs.firstUnsafe("\uD83D\uDE00"))
        assertNotNull(Glyphs.firstUnsafe("\u0662"))
    }

    @Test fun kitSourcesAndResourcesCarryNoUnsafeGlyph() {
        val roots = listOf(File("src/main/kotlin"), File("src/main/res"))
        var files = 0
        roots.forEach { r -> r.walkTopDown().filter { it.isFile }.forEach { f ->
            files++
            assertNull("${f.name} has a symbol glyph", Glyphs.firstUnsafe(f.readText()))
        } }
        assertTrue(files > 10)
    }

    @Test fun textPassesContrastOnEveryCardSurface() {
        for (bg in listOf(Palette.bgDeep, Palette.bgRaise, Palette.card, Palette.cardStrong)) {
            for (fg in listOf(Palette.textPrimary, Palette.textSecondary, Palette.textMuted)) {
                assertTrue("text $fg on $bg", Contrast.ratio(fg, bg) >= Contrast.TEXT_MIN)
            }
            assertTrue("stroke on $bg", Contrast.ratio(Palette.strokeHi, bg) >= Contrast.NON_TEXT_MIN)
        }
        for (bg in listOf(Palette.card, Palette.cardStrong)) assertTrue(Contrast.ratio(Palette.stroke, bg) >= Contrast.NON_TEXT_MIN)
    }

    @Test fun txtIsRtlLatinDigitsAndNeverBelowMinSize() {
        val a = act()
        val t = Txt.make(a, "\u0662\u0663 \u0647\u062F\u0641", sp = 4f)
        assertEquals("23 \u0647\u062F\u0641", t.text.toString())
                assertTrue(t.textSize / a.resources.displayMetrics.density >= Type.MIN - 0.01f)
        assertNotNull(t.typeface)
    }

    @Test fun everyIconIsAVectorResource() {
        val a = act()
        for (n in listOf("home", "football", "clock", "calendar", "settings", "prayer", "bell", "chevron")) {
            val id = a.resources.getIdentifier("dk_ic_$n", "drawable", a.packageName)
            assertTrue(n, id != 0)
            assertNotNull(a.getDrawable(id))
        }
    }

    @Test fun focusFrameReservesTheRingOutset() {
        val a = act()
        val f = FocusFrame(a)
        val o = a.dp(FocusFrame.OUTSET_DP)
        assertEquals(o, f.paddingLeft); assertEquals(o, f.paddingBottom)
        assertTrue(f.clipChildren.not())
    }

    @Test fun tvStageCoversAnyWindowInBothAxes() {
        val a = act()
        val stage = TvStage(a)
        val inner = FrameLayout(a)
        stage.setContent(inner)
        // 1920x1080 is what every harness render assumed and what a 16:9 panel gives; 2560x1183 is his TV, which is
        // 2.16 to 1. Both must come out covered in both axes, with no bar on either side.
        for ((w, h) in listOf(1920 to 1080, 2560 to 1183, 1280 to 720)) {
            stage.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            stage.layout(0, 0, w, h)
            assertEquals("the surface must cover the window's width at " + w + "x" + h, w.toFloat(), inner.width * inner.scaleX, 1f)
            assertEquals("and its height at " + w + "x" + h, h.toFloat(), inner.height * inner.scaleY, 1f)
            assertEquals(0f, inner.translationX, 0.5f)
            assertEquals(0f, inner.translationY, 0.5f)
        }
    }
}
