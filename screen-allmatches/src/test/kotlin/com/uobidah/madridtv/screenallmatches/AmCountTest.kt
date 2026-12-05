package com.uobidah.madridtv.screenallmatches

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.MatchDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The count is on screen all the time, so its Arabic has to be right for every number people actually see. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AmCountTest {
    private val ctx = ApplicationProvider.getApplicationContext<Application>()

    @Test fun theFourFormsAreChosenByTheNumber() {
        assertEquals(AmCount.Form.MANY, AmCount.form(0))
        assertEquals(AmCount.Form.ONE, AmCount.form(1))
        assertEquals(AmCount.Form.DUAL, AmCount.form(2))
        assertEquals(AmCount.Form.FEW, AmCount.form(3))
        assertEquals(AmCount.Form.FEW, AmCount.form(10))
        assertEquals(AmCount.Form.MANY, AmCount.form(11))
        assertEquals(AmCount.Form.MANY, AmCount.form(100))
    }

    @Test fun everyFormReadsAsArabic() {
        assertEquals("مباراة واحدة", AmCount.text(ctx, 1))
        assertEquals("مباراتان", AmCount.text(ctx, 2))
        assertEquals("3 مباريات", AmCount.text(ctx, 3))
        assertEquals("10 مباريات", AmCount.text(ctx, 10))
        assertEquals("11 مباراة", AmCount.text(ctx, 11))
        assertEquals("0 مباراة", AmCount.text(ctx, 0))
        assertEquals("100 مباراة", AmCount.text(ctx, 100))
    }

    @Test fun theHeaderShowsTheDualForTwoMatches() {
        val day = MatchDay(Samples.TODAY, Samples.stressDay(Samples.TODAY).cards.take(2))
        val s = Harness.screen(Harness.tv, result = DataResult.Ok(listOf(day)))
        assertEquals(2, Harness.byPrefix(s, "card:").size)
        assertTrue("the header says مباراتان for two: ${Harness.texts(s)}", Harness.texts(s).contains("مباراتان"))
    }

    @Test fun theHeaderShowsThePluralForSix() {
        val s = Harness.screen(Harness.tv)
        assertTrue(Harness.texts(s).contains("6 مباريات"))
    }
}
