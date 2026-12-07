package com.uobidah.madridlauncher.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** One layout, seven palettes, and every one of them is complete. */
class PaletteTest {

    private fun Color.lum(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

    @Test
    fun sevenPalettesAndTheDarkOneIsTheDefault() {
        assertEquals(7, Palettes.all.size)
        assertEquals("navy", Palettes.default.id)
        assertEquals(
            listOf("navy", "olive", "violet", "magenta", "white", "amber", "red"),
            Palettes.all.map { it.id },
        )
    }

    @Test
    fun anUnknownIdFallsBackToTheDefault() {
        assertEquals(Palettes.default, Palettes.byId(null))
        assertEquals(Palettes.default, Palettes.byId("nonsense"))
        assertEquals(Palettes.Violet, Palettes.byId("violet"))
    }

    @Test
    fun palettesAreDistinct() {
        val backgrounds = Palettes.all.map { it.background.value }
        assertEquals("no two palettes share a backdrop", backgrounds.size, backgrounds.toSet().size)
        assertNotEquals(Palettes.Navy.accent, Palettes.White.accent)
    }

    @Test
    fun theLightPaletteFlipsItsInk() {
        assertTrue("white is the light one", Palettes.White.light)
        assertTrue("its ink is dark", Palettes.White.textPrimary.lum() < 0.2f)
        assertTrue("navy's ink is light", Palettes.Navy.textPrimary.lum() > 0.7f)
    }
}
