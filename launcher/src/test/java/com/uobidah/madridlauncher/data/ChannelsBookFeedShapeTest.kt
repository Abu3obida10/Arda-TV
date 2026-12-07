package com.uobidah.madridlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The live channels_frequencies.json writes the transponder as `frequency`
 * (99 of 99 satellites in the file served today); an older copy of the same
 * file wrote `frequency_mhz`. The book has to read both, or it loads nothing
 * and every match shows a channel with no frequency.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class ChannelsBookFeedShapeTest {

    private val live = """
        {"schema":"channels-frequencies/2","channels":[
          {"channel_ar":"beIN 1 HD","aliases_ar":["beIN 1"],
           "satellites":[{"satellite":"Badr","position":"26.0E","frequency":11270.0,"polarity":"H","symbol_rate":27500}]}
        ]}
    """.trimIndent()

    private val older = """
        {"channels":[
          {"channel_ar":"beIN 1 HD","aliases_ar":["beIN 1"],
           "satellites":[{"satellite":"Badr","position":"26.0E","frequency_mhz":11270.0,"polarity":"H"}]}
        ]}
    """.trimIndent()

    @Test
    fun theLiveShapeLoads() {
        val book = ChannelsBook.parse(live)
        val sats = book["beIN 1 HD"]
        assertTrue("channel did not load from the live shape", sats != null && sats.isNotEmpty())
        assertEquals(11270.0, sats!!.first().mhz, 0.001)
        assertEquals("26.0E", sats.first().position)
        assertTrue("alias did not resolve", book["beIN 1"] != null)
    }

    @Test
    fun theOlderShapeStillLoads() {
        val book = ChannelsBook.parse(older)
        val sats = book["beIN 1 HD"]
        assertTrue("channel did not load from the older shape", sats != null && sats.isNotEmpty())
        assertEquals(11270.0, sats!!.first().mhz, 0.001)
    }
}
