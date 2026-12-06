package com.uobidah.madridtv

import com.uobidah.madridtv.adhkar.AdhkarSettings
import com.uobidah.madridtv.screensettings.ChoiceKey
import com.uobidah.madridtv.screensettings.Settings

/** The adhkar reminder's settings as the settings screen stores them: read on every tick, so a press takes effect at once. */
object AdhkarSettingsBridge {
    fun read(s: Settings): AdhkarSettings = AdhkarSettings(
        enabled = s.choice(ChoiceKey.ADHKAR_REMINDER).id == "on",
        morningAfterFajrMin = s.choice(ChoiceKey.ADHKAR_MORNING).id.toIntOrNull() ?: AdhkarSettings.DEFAULT_MORNING_AFTER_FAJR,
        eveningBeforeMaghribMin = s.choice(ChoiceKey.ADHKAR_EVENING).id.toIntOrNull() ?: AdhkarSettings.DEFAULT_EVENING_BEFORE_MAGHRIB,
    ).clamped()
}
