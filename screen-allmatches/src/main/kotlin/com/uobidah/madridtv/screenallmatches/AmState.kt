package com.uobidah.madridtv.screenallmatches

import com.uobidah.madridtv.contracts.MatchDay
import java.time.LocalDate

/** The three structurally different directions. The grid is the default. One control, not three screens. */
enum class AmLayout { GRID, LIST, COMPACT }

/** The day tabs, in reading order (right to left): today, tomorrow, yesterday, the day before, then the whole schedule. */
enum class AmTab { TODAY, TOMORROW, YESTERDAY, TWO_DAYS_AGO, SCHEDULE }

/** Everything the screen remembers between renders. Pure data: the view only draws it. */
data class AmState(
    val days: List<MatchDay> = emptyList(),
    /** yyyy-MM-dd in the caller's zone; the tabs are relative to it. */
    val today: String = "",
    val tab: AmTab = AmTab.TODAY,
    val layout: AmLayout = AmLayout.GRID,
    val favouritesOnly: Boolean = false
)

sealed interface AmEvent {
    data class DaysChanged(val days: List<MatchDay>, val today: String) : AmEvent
    data class SelectTab(val tab: AmTab) : AmEvent
    data class SetLayout(val layout: AmLayout) : AmEvent
    data object ToggleFavouritesOnly : AmEvent
}

/** What Back did. [consumed] false means the screen was already at its first level and the host should leave. */
data class AmBackResult(val state: AmState, val consumed: Boolean)

object AmController {
    /** The date a tab shows, or null for the schedule, which shows every listed day. */
    fun dateFor(tab: AmTab, today: String): String? {
        val d = runCatching { LocalDate.parse(today) }.getOrNull() ?: return null
        return when (tab) {
            AmTab.TODAY -> d
            AmTab.TOMORROW -> d.plusDays(1)
            AmTab.YESTERDAY -> d.minusDays(1)
            AmTab.TWO_DAYS_AGO -> d.minusDays(2)
            AmTab.SCHEDULE -> return null
        }.toString()
    }

    /** Whole days from [today] to [date]; null when either does not parse. */
    fun offset(date: String, today: String): Int? {
        val a = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
        val b = runCatching { LocalDate.parse(today) }.getOrNull() ?: return null
        return (a.toEpochDay() - b.toEpochDay()).toInt()
    }

    fun reduce(state: AmState, event: AmEvent): AmState = when (event) {
        is AmEvent.DaysChanged -> state.copy(days = event.days, today = event.today)
        is AmEvent.SelectTab -> state.copy(tab = event.tab)
        is AmEvent.SetLayout -> state.copy(layout = event.layout)
        AmEvent.ToggleFavouritesOnly -> state.copy(favouritesOnly = !state.favouritesOnly)
    }

    /** Back goes up exactly one level: the favourites filter, then any tab other than today, then out of the screen. */
    fun back(state: AmState): AmBackResult {
        if (state.favouritesOnly) return AmBackResult(state.copy(favouritesOnly = false), true)
        if (state.tab != AmTab.TODAY) return AmBackResult(state.copy(tab = AmTab.TODAY), true)
        return AmBackResult(state, false)
    }
}
