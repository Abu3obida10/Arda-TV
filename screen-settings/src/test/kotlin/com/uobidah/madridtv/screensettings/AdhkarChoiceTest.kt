package com.uobidah.madridtv.screensettings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdhkarChoiceTest {
    @Test fun defaultsAreOneHourAfterFajrAndTwentyBeforeMaghribAndOn() {
        val s = Settings(MemoryStore())
        assertEquals("60", s.choice(ChoiceKey.ADHKAR_MORNING).id)
        assertEquals("20", s.choice(ChoiceKey.ADHKAR_EVENING).id)
        assertEquals("on", s.choice(ChoiceKey.ADHKAR_REMINDER).id)
    }

    @Test fun pressingCyclesEveryValueAndWrapsWithoutLosingTheDefault() {
        for (k in listOf(ChoiceKey.ADHKAR_MORNING, ChoiceKey.ADHKAR_EVENING)) {
            var v = k.default
            val seen = ArrayList<String>()
            repeat(k.values.size) { v = k.next(v); seen += v.id }
            assertEquals(k.values.map { it.id }.toSet(), seen.toSet())
            assertEquals(k.default, v)
        }
    }

    @Test fun everyMinuteValueIsAWholeNumberInsideTheLogicsRange() {
        for (k in listOf(ChoiceKey.ADHKAR_MORNING, ChoiceKey.ADHKAR_EVENING)) k.values.forEach {
            val n = it.id.toInt()
            assertTrue(n in 1..180)
            assertTrue("the label states the number it stores", it.labelAr.contains(it.id))
        }
    }

    @Test fun aStoredValueNobodyOffersFallsBackToTheDefault() {
        val st = MemoryStore(); st.writeText(ChoiceKey.ADHKAR_MORNING.id, "7")
        assertEquals("60", Settings(st).choice(ChoiceKey.ADHKAR_MORNING).id)
    }

    @Test fun theThreeRowsAreOnThePrayerPartOfTheBoard() {
        val entries = Board.sections.flatMap { it.parts }.first { it.id == PartId.PRAYER_TIMES }.entries
            .filterIsInstance<Entry.Choose>().map { it.key }
        assertTrue(entries.containsAll(listOf(ChoiceKey.ADHKAR_REMINDER, ChoiceKey.ADHKAR_MORNING, ChoiceKey.ADHKAR_EVENING)))
    }
}
