package com.uobidah.madridtv.quran

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The placeholder disc identifies a reciter by two letters and a band. Both are rules, not taste, and both are easy to
 * drift back: one letter reads as a generic avatar, and a band taken from the position in the list recolours every disc in
 * the app the day a reciter is added. These tests pin the rule where it is decided, and the drawing where it is drawn.
 *
 * The rule: the first letter of the first two words, with the definite article skipped, diacritics stripped, and the first
 * two letters of a single-word name. The band: the reciter's id modulo 8, so it never moves.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class ReciterDiscRuleTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val data by lazy { QuranEntry.loadData(ctx) }

    private fun letters(s: String) = s.filterNot { it.isWhitespace() }

    private fun reciter(name: String) = Reciter(900, name, emptyList())

    @Test
    fun everyReciterInTheBundledDataHasTwoLetters() {
        assertTrue("no reciters in the bundled data", data.reciters.isNotEmpty())
        for (r in data.reciters) {
            assertEquals("«${r.name}» gives '${r.initials}': a disc needs two letters", 2, letters(r.initials).length)
        }
    }

    @Test
    fun theArticleIsNotPartOfTheNameAndDiacriticsDoNotChangeTheLetters() {
        // The two-word reading is the one that disambiguates: عبد الباسط and عبد الرحمن collapse to عب under the other.
        assertEquals("مشاري العفاسي", "مع", letters(reciter("مشاري العفاسي").initials))
        assertEquals("عبد الباسط عبد الصمد", "عب", letters(reciter("عبد الباسط عبد الصمد").initials))
        assertEquals("محمد صديق المنشاوي", "مص", letters(reciter("محمد صديق المنشاوي").initials))
        // the same name written with harakat gives the same two letters
        assertEquals("with harakat", "مص", letters(reciter("مُحَمَّد صِدِّق المنشاوي").initials))
        // one word: the first two letters of it
        assertEquals("single word", "إب", letters(reciter("إبراهيم").initials))
    }

    @Test
    fun theDrawnPlaceholderIsOneLineAboveTheFloorAtBothWindows() {
        for ((w, h) in listOf(1559 to 720, 2560 to 1183)) {
            val s = QuranScreen(ctx, QuranController(data, MemoryQuranStore(), FakePlayer()), NoPhotos) { 100_000L }
            s.controller.showTab(QTab.RECITERS)
            s.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            s.layout(0, 0, w, h)
            s.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
            val discs = s.drawn.filter { d -> data.reciters.any { letters(it.initials) == letters(d.text) } }
            assertTrue("no placeholder initials were drawn on the reciters tab at ${w}x$h", discs.isNotEmpty())
            for (d in discs) {
                assertEquals("'${d.text}' took ${d.fit.lines} lines in a disc at ${w}x$h", 1, d.fit.lines)
                assertTrue("'${d.text}' is drawn at ${d.sp}sp, under the ${QuranText.FLOOR_SP}sp floor at ${w}x$h",
                    d.sp >= QuranText.FLOOR_SP)
            }
        }
    }

    @Test
    fun aRecitersBandDoesNotMoveWhenTheListDoes() {
        // Same reciter, two data sets, one of them with the list reversed: a band taken from the position moves, a band
        // taken from the id does not. This is the assertion that would have caught the positional version.
        val straight = QuranData(data.surahs, data.reciters)
        val reversed = QuranData(data.surahs, data.reciters.reversed())
        for (r in data.reciters) {
            assertEquals("«${r.name}» changes band when the list is reversed",
                straight.tone(r), reversed.tone(r))
            assertEquals("«${r.name}» band is not the id modulo 8", r.id % 8, straight.tone(r))
        }
    }
}
