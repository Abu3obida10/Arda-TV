package com.uobidah.madridtv

import com.uobidah.madridtv.adhkar.AdhkarSettings
import com.uobidah.madridtv.screensettings.ChoiceKey
import com.uobidah.madridtv.screensettings.MemoryStore
import com.uobidah.madridtv.screensettings.Settings
import org.junit.Assert.assertEquals
import org.junit.Test

class AdhkarSettingsBridgeTest {
    @Test fun unwrittenSettingsAreTheTwoDefaults() {
        assertEquals(AdhkarSettings(true, 60, 20), AdhkarSettingsBridge.read(Settings(MemoryStore())))
    }

    @Test fun aPressOnTheSettingsRowReachesTheReminderLogic() {
        val s = Settings(MemoryStore())
        s.setChoice(ChoiceKey.ADHKAR_MORNING, ChoiceKey.ADHKAR_MORNING.byId("90"))
        s.setChoice(ChoiceKey.ADHKAR_EVENING, ChoiceKey.ADHKAR_EVENING.byId("45"))
        s.setChoice(ChoiceKey.ADHKAR_REMINDER, ChoiceKey.ADHKAR_REMINDER.byId("off"))
        assertEquals(AdhkarSettings(false, 90, 45), AdhkarSettingsBridge.read(s))
    }
}
