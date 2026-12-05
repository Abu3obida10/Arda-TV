package com.uobidah.madridtv.screenhome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Gold is live on the home card too: the live pill fill and its ink follow the skin's gold and ink on gold. */
class SkinLiveIsGoldTest {
    private val skins = listOf("ROYAL" to HomeSkins.ROYAL, "EMERALD" to HomeSkins.EMERALD)

    @Test
    fun theLivePillIsTheSkinsGold() {
        skins.forEach { (name, s) ->
            assertEquals("$name live fill", s.accent, s.live)
            assertEquals("$name live ink", s.onAccent, s.onLive)
            assertEquals("$name live text", s.accent, s.liveText)
        }
    }

    @Test
    fun theLivePillIsNotAFailureRed() {
        skins.forEach { (name, s) ->
            val r = (s.live shr 16) and 0xFF
            val g = (s.live shr 8) and 0xFF
            val b = s.live and 0xFF
            assertNotEquals("$name live must not be a pure red fill", true, r > 0xC0 && g < 0x60 && b < 0x60)
            assertEquals("$name", s.accent, s.live)
        }
    }
}
