package com.uobidah.madridtv.designkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The user's rule: gold is the live colour across the app, red is failure only, because a red badge reads as a
 * red card. The kit derives the live slots from the theme's gold, so this test fails if a theme ever hands a
 * screen a live colour that is not gold.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiveIsGoldTest {
    private val themes = listOf(
        "ROYAL" to Themes.ROYAL,
        "TEAL_MINT" to Themes.TEAL_MINT,
        "EMERALD_GOLD" to Themes.EMERALD_GOLD,
        "NAVY_GOLD_PATTERN" to Themes.NAVY_GOLD_PATTERN,
        "DAY" to Themes.DAY,
        "SILVER_GREY" to Themes.SILVER_GREY
    )

    @Test
    fun liveIsTheThemesGold() {
        themes.forEach { (name, t) ->
            assertEquals("$name live must be the theme gold", t.slots.focus, t.slots.live)
            val ramp = listOf(t.slots.gold700, t.slots.gold600, t.slots.gold500, t.slots.gold400, t.slots.gold300, t.slots.gold200, t.slots.gold100)
            assertTrue("$name live text must be a step of the theme gold", ramp.contains(t.slots.liveText))
            listOf(t.slots.bgDeep, t.slots.bgRaise, t.slots.card, t.slots.cardStrong).forEach { bg ->
                assertTrue("$name live text on $bg", Contrast.ratio(t.slots.liveText, bg) >= Contrast.TEXT_MIN)
            }
            assertEquals("$name live soft must be the deep gold", t.slots.gold600, t.slots.liveSoft)
        }
    }

    @Test
    fun liveIsNeverTheFailureRed() {
        themes.forEach { (name, t) ->
            assertNotEquals("$name live must not be the failure red", t.slots.error, t.slots.live)
            assertNotEquals("$name live text must not be the failure red", t.slots.error, t.slots.liveText)
        }
    }

    @Test
    fun theTokenMapCarriesLive() {
        themes.forEach { (name, t) ->
            val map = t.slots.all()
            assertEquals("$name", t.slots.live, map["live"])
            assertEquals("$name", t.slots.liveText, map["liveText"])
        }
    }
}
