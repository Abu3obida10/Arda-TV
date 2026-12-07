package com.uobidah.madridlauncher.feature.audio

import com.uobidah.madridlauncher.feature.prayer.AdhanSchedule
import java.time.Duration
import java.time.LocalDateTime

/**
 * When each sound starts, and where it gets cut.
 *
 * A sound never plays over the event after it: whatever is left of it is dropped at that moment.
 * The deadline is always the next scheduled event, not a guessed duration, so a long adhan is
 * truncated by the iqama rather than by a timer that happens to be nearby.
 */
object AlertAudioTiming {

    /** The before-prayer reminder sits on the adhan card's own lead, never on a second number. */
    fun beforePrayerAt(adhan: LocalDateTime): LocalDateTime = adhan.minus(AdhanSchedule.LEAD)

    fun iqamaAt(adhan: LocalDateTime, settings: AlertAudioSettings): LocalDateTime? = settings.iqamaAt(adhan)

    /**
     * Every moment the audio lane cares about, so a sound can be cut at the next one.
     * Events whose slot is disabled (an iqama with no delay) are simply not in the list.
     */
    fun eventsFor(adhan: LocalDateTime, settings: AlertAudioSettings): List<LocalDateTime> {
        val events = arrayListOf(beforePrayerAt(adhan), adhan)
        settings.iqamaAt(adhan)?.let { events.add(it) }
        return events
    }

    /** The next event after [now], which is where a sound playing now must stop. */
    fun deadline(now: LocalDateTime, events: List<LocalDateTime>): LocalDateTime? =
        events.filter { it.isAfter(now) }.minOrNull()

    /** How much of a sound may play from [now] before the next event. Null means no deadline. */
    fun allowedMillis(now: LocalDateTime, deadline: LocalDateTime?): Long? =
        deadline?.let { Duration.between(now, it).toMillis().coerceAtLeast(0L) }
}
