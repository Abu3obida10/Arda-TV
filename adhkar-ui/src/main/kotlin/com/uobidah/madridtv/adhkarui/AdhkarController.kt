package com.uobidah.madridtv.adhkarui

import android.content.Context
import com.uobidah.madridtv.adhkar.AdhkarKind
import com.uobidah.madridtv.adhkar.AdhkarReminder
import com.uobidah.madridtv.adhkar.AdhkarShownLog
import com.uobidah.madridtv.adhkar.AdhkarWindow
import com.uobidah.madridtv.contracts.PrayerTimes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Drives the banner from the launcher's existing one-second clock tick. There is no timer, alarm or wake lock of its own:
 * [tick] is a pure read of the clock, so a TV that was off simply answers from the time it wakes up at.
 *
 * LIMIT, on purpose and silent unless handled: a launcher reminder only fires while the launcher is what is on screen. If
 * he is inside another app, in the player, or the TV is off, nothing fires and the window passes. [onLaunch] makes that
 * visible: the next time the launcher comes up it says a reminder was missed, once.
 */
class AdhkarController(
    val view: AdhkarBannerView,
    private val log: AdhkarShownLog,
    private val settings: () -> com.uobidah.madridtv.adhkar.AdhkarSettings,
    private val zone: () -> ZoneId,
    private val days: () -> Map<LocalDate, PrayerTimes>,
    private val openAdhkar: () -> Unit,
) {
    constructor(
        context: Context, prefs: AdhkarPrefs, zone: () -> ZoneId, days: () -> Map<LocalDate, PrayerTimes>, openAdhkar: () -> Unit,
    ) : this(AdhkarBannerView(context), prefs, { prefs.settings() }, zone, days, openAdhkar)

    private var current: AdhkarWindow? = null
    private var missedKey: String? = null

    init { view.onPress = { open() } }

    /** Call once a second while the home is the screen. Cheap: three days of two windows. */
    fun tick(nowMs: Long) {
        val now = Instant.ofEpochMilli(nowMs)
        val due = AdhkarReminder.due(now, zone(), days(), settings(), log)
        if (due == null) {
            // Window over, switched off, or acted on elsewhere: a live reminder goes, a missed notice stays until dismissed.
            if (current != null) { current = null; if (missedKey == null) view.hide() }
            return
        }
        if (current?.key == due.key) return
        current = due; missedKey = null
        log.markSeen(due.key)
        view.show(titleOf(due.kind), "حان وقتها")
    }

    /** Call when the launcher comes to the front. Shows at most one note, for the oldest missed reminder. */
    fun onLaunch(nowMs: Long) {
        val now = Instant.ofEpochMilli(nowMs)
        if (AdhkarReminder.due(now, zone(), days(), settings(), log) != null) return
        val m = AdhkarReminder.missed(now, zone(), days(), settings(), log).firstOrNull() ?: return
        log.markSeen(m.key)
        missedKey = m.key
        view.show(titleOf(m.kind), "فاتك موعدها الذي كان في " + clock(m.start, zone()))
    }

    /** The launcher is no longer the screen (another destination): hide without retiring, so it returns with the home. */
    fun suspend() { current = null; missedKey = null; view.hide() }

    /** Pressing the card: opens the adhkar screen and retires the reminder for good. */
    fun open() { retire(); openAdhkar() }

    /** BACK: true when it hid the card (the host stops there), false when there was nothing to dismiss. */
    fun back(): Boolean {
        if (!view.showing) return false
        retire()
        return true
    }

    private fun retire() {
        (current?.key ?: missedKey)?.let { log.mark(it) }
        current = null; missedKey = null
        view.hide()
    }

    companion object {
        fun titleOf(k: AdhkarKind) = if (k == AdhkarKind.MORNING) "أذكار الصباح" else "أذكار المساء"

        /** 12-hour clock with the Arabic meridiem, as the home prints prayer times. */
        fun clock(at: Instant, zone: ZoneId): String {
            val t = at.atZone(zone).toLocalTime()
            val h12 = ((t.hour + 11) % 12) + 1
            return "%d:%02d %s".format(java.util.Locale.ENGLISH, h12, t.minute, if (t.hour < 12) "ص" else "م")
        }
    }
}
