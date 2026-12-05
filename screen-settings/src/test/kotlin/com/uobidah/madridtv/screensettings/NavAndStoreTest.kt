package com.uobidah.madridtv.screensettings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavAndStoreTest {
    @Test fun unwrittenKeyAnswersItsDefaultAndWriteSticks() {
        val s = Settings(MemoryStore())
        SettingKey.values().forEach { assertEquals(it.default, s[it]) }
        s[SettingKey.ISLAND_ENABLED] = false
        assertTrue(!s[SettingKey.ISLAND_ENABLED])
        assertTrue(!Settings(MemoryStore().also { it.write(SettingKey.ISLAND_ENABLED.id, false) })[SettingKey.ISLAND_ENABLED])
    }

    @Test fun choicesDefaultStoreAndRejectForeignValues() {
        val s = Settings(MemoryStore())
        ChoiceKey.values().forEach { assertEquals(it.default, s.choice(it)) }
        assertEquals("medium", s.choice(ChoiceKey.FONT_SIZE).id)
        s.setChoice(ChoiceKey.FONT_SIZE, ChoiceKey.FONT_SIZE.values.first { it.id == "large" })
        assertEquals("large", s.choice(ChoiceKey.FONT_SIZE).id)
        try { s.setChoice(ChoiceKey.FONT_SIZE, ChoiceKey.COLOR_SCHEME.values[0]); error("accepted a foreign value") } catch (_: IllegalArgumentException) {}
        val m = MemoryStore().also { it.writeText(ChoiceKey.FONT_SIZE.id, "garbage") }
        assertEquals("medium", Settings(m).choice(ChoiceKey.FONT_SIZE).id)
    }

    @Test fun choiceListenersHearOnlyRealChanges() {
        val s = Settings(MemoryStore()); val seen = ArrayList<String>()
        s.addChoiceListener { k, v -> seen.add(k.name + ":" + v.id) }
        val large = ChoiceKey.ISLAND_SIZE.values.first { it.id == "large" }
        s.setChoice(ChoiceKey.ISLAND_SIZE, large); s.setChoice(ChoiceKey.ISLAND_SIZE, large)
        assertEquals(listOf("ISLAND_SIZE:large"), seen)
    }

    @Test fun listenersHearOnlyRealChanges() {
        val s = Settings(MemoryStore()); val seen = ArrayList<Pair<SettingKey, Boolean>>()
        s.addListener { k, v -> seen.add(k to v) }
        s[SettingKey.BETA_CHANNEL] = true
        s[SettingKey.BETA_CHANNEL] = true
        s.toggle(SettingKey.BETA_CHANNEL)
        assertEquals(listOf(SettingKey.BETA_CHANNEL to true, SettingKey.BETA_CHANNEL to false), seen)
    }

    @Test fun backGoesContentToRailThenLeavesToPreviousTab() {
        val s = Settings(MemoryStore()); val n = SettingsNav(s, SectionId.ISLAND, Zone.CONTENT)
        assertEquals(BackResult.Stayed(Zone.RAIL), n.back())
        assertEquals(BackResult.Left(LeaveTo.PREVIOUS_TAB), n.back())
    }

    @Test fun backLeavesToHomeWhenSwitchIsOffAndReadsItAtPressTime() {
        val s = Settings(MemoryStore()); val n = SettingsNav(s)
        s[SettingKey.BACK_TO_PREVIOUS_TAB] = false
        assertEquals(BackResult.Left(LeaveTo.HOME), n.back())
        s[SettingKey.BACK_TO_PREVIOUS_TAB] = true
        assertEquals(BackResult.Left(LeaveTo.PREVIOUS_TAB), n.back())
    }

    @Test fun everyRowDescriptionIsShort() {
        SettingKey.values().forEach { assertTrue(it.name, it.descAr.length in 5..45) }
        ChoiceKey.values().forEach { assertTrue(it.name, it.descAr.length in 5..45) }
    }
}
