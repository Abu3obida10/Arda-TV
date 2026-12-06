package com.uobidah.madridtv.screensearch

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.designkit.Glyphs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The keyboard's own rules, and the guard that every string this module can show is made of letters the TV font
 * carries. A missing glyph is a box on his screen, which is worse than a clipped word.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SearchKeyboardTest {

    @Test fun everyRowIsDrawnFromTheLettersTheArabicKeyboardUses() {
        assertEquals(3, SearchKeyboard.rows.size)
        for (row in SearchKeyboard.rows) {
            assertTrue(row.size >= 10)
            assertEquals(row.toSet().size, row.size) // no letter twice in a row
        }
        assertEquals(4, SearchKeyboard.commands.size)
        assertEquals(listOf(SearchKeyboard.SPACE, SearchKeyboard.DELETE, SearchKeyboard.CLEAR, SearchKeyboard.DONE), SearchKeyboard.commands)
    }

    @Test fun aKeyOutsideTheGridIsNotAKey() {
        assertNotNull(SearchKeyboard.keyAt(0, 0))
        assertEquals("ض", SearchKeyboard.keyAt(0, 0))
        assertEquals(SearchKeyboard.DONE, SearchKeyboard.keyAt(SearchKeyboard.commandRow, SearchKeyboard.commands.lastIndex))
        assertEquals(null, SearchKeyboard.keyAt(SearchKeyboard.commandRow + 1, 0))
        assertEquals(null, SearchKeyboard.keyAt(0, SearchKeyboard.rowLength(0)))
        assertEquals(null, SearchKeyboard.keyAt(-1, 0))
    }

    @Test fun theRowLengthFollowsTheRow() {
        assertEquals(SearchKeyboard.rows[0].size, SearchKeyboard.rowLength(0))
        assertEquals(SearchKeyboard.commands.size, SearchKeyboard.rowLength(SearchKeyboard.commandRow))
    }

    @Test fun spaceDeleteClearAndDoneDoWhatTheySay() {
        assertEquals("ريال ", SearchKeyboard.apply("ريال", SearchKeyboard.SPACE))
        assertEquals("ريا", SearchKeyboard.apply("ريال", SearchKeyboard.DELETE))
        assertEquals("", SearchKeyboard.apply("", SearchKeyboard.DELETE))
        assertEquals("", SearchKeyboard.apply("ريال", SearchKeyboard.CLEAR))
        assertEquals("ريال", SearchKeyboard.apply("ريال", SearchKeyboard.DONE))
        assertTrue(SearchKeyboard.staysOpen(SearchKeyboard.SPACE))
        assertTrue(SearchKeyboard.staysOpen("ر"))
        assertEquals(false, SearchKeyboard.staysOpen(SearchKeyboard.DONE))
    }

    @Test fun everyStringInThisModuleUsesLettersTheFontCarries() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val ids = R.string::class.java.fields.map { it.getInt(null) }
        assertTrue("no strings found", ids.size >= 30)
        val bad = ids.mapNotNull { id ->
            val s = ctx.resources.getString(id)
            val unsafe = Glyphs.firstUnsafe(s)
            if (unsafe == null) null else "%04X in %s".format(unsafe, s)
        }
        assertEquals("strings with a glyph the TV font may not carry: $bad", emptyList<String>(), bad)
    }

    @Test fun everyStringWithAPlaceholderSurvivesItsOwnSubstitution() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        for (f in R.string::class.java.fields) {
            val s = ctx.resources.getString(f.getInt(null))
            if (!s.contains("%1\$s")) continue
            val filled = ctx.resources.getString(f.getInt(null), "ريال مدريد")
            assertTrue("${f.name}: $filled", filled.contains("ريال مدريد"))
        }
    }
}
