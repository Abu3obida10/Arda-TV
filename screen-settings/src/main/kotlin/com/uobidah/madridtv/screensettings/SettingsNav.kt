package com.uobidah.madridtv.screensettings

/** What the host must do after a back press that left the settings screen. */
enum class LeaveTo { PREVIOUS_TAB, HOME }

enum class Zone { RAIL, CONTENT }

sealed interface BackResult {
    /** Stayed inside settings; focus belongs in [zone] now. */
    data class Stayed(val zone: Zone) : BackResult
    data class Left(val to: LeaveTo) : BackResult
}

/**
 * One section page at a time, chosen on the rail. Back from the content goes to the rail, back from the rail leaves.
 * Where "leave" goes is the BACK_TO_PREVIOUS_TAB switch, read at the moment of the press.
 */
class SettingsNav(private val settings: Settings, start: SectionId = SectionId.values().first(), startZone: Zone = Zone.RAIL) {
    var section: SectionId = start
        private set
    var zone: Zone = startZone

    fun select(id: SectionId) { section = id }

    fun back(): BackResult = when (zone) {
        Zone.CONTENT -> { zone = Zone.RAIL; BackResult.Stayed(zone) }
        Zone.RAIL -> BackResult.Left(if (settings[SettingKey.BACK_TO_PREVIOUS_TAB]) LeaveTo.PREVIOUS_TAB else LeaveTo.HOME)
    }
}
