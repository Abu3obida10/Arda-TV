package com.uobidah.madridtv.scorers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScorersPrefsTest {

    private class Memory : ScPrefStore {
        val map = HashMap<String, String>()
        override fun readString(key: String): String? = map[key]
        override fun writeString(key: String, value: String) {
            map[key] = value
        }
    }

    @Test fun nothingStoredReadsTheDefault() {
        assertEquals(ScDesign.CARDS, ScorersPrefs.DEFAULT)
        assertEquals(ScDesign.CARDS, ScorersPrefs.read(Memory()))
    }

    @Test fun aStoredChoiceWins() {
        val store = Memory()
        ScorersPrefs.options.forEach { design ->
            ScorersPrefs.write(store, design)
            assertEquals(design, ScorersPrefs.read(store))
        }
        assertEquals("bars", store.map[ScorersPrefs.KEY])
    }

    @Test fun anUnknownIdFallsBackToTheDefault() {
        val store = Memory()
        store.map[ScorersPrefs.KEY] = "gallery"
        assertEquals(ScorersPrefs.DEFAULT, ScorersPrefs.read(store))
        assertEquals(ScorersPrefs.DEFAULT, ScorersPrefs.normalize(null))
    }

    @Test fun theKeyAndIdsAreStable() {
        assertEquals("sc_theme", ScorersPrefs.KEY)
        assertEquals(listOf("podium", "cards", "bars"), ScorersPrefs.options.map { it.id })
        assertTrue(ScorersPrefs.options.all { it.labelAr.isNotBlank() })
        assertTrue(ScorersPrefs.options.contains(ScorersPrefs.DEFAULT))
    }
}
