package com.uobidah.madridtv

import com.uobidah.madridtv.island.PlaybackSnapshot
import com.uobidah.madridtv.radio.RadioController
import com.uobidah.madridtv.radio.RadioSession
import com.uobidah.madridtv.radio.RadioStatus

/**
 * What the island's audio lane shows, read from the sound the launcher itself plays.
 *
 * The radio is the only sound that outlives its screen: [RadioSession] holds one controller for the life of the process,
 * and the radio's own foreground service keeps that process alive while it plays, so the home can ask [RadioSession.peek]
 * and get the station that is really on. The Quran screen releases its player with the screen, so once the home is in
 * front there is nothing of it left to show: an island card for a sound that has already stopped would be a lie.
 */
object IslandPlayback {

    /** The sound playing now, or null when nothing is: idle, tuning and failed all mean no card. */
    fun snapshot(): PlaybackSnapshot? = of(RadioSession.peek())

    /** The same read from a given controller, so a test can drive it without a session. */
    fun of(radio: RadioController?): PlaybackSnapshot? {
        val controller = radio ?: return null
        val station = controller.nowPlaying ?: return null
        val playing = when (controller.status) {
            RadioStatus.PLAYING -> true
            RadioStatus.PAUSED -> false
            // Nothing on air: a station still tuning, a failure, or a stop. A card would claim a sound that is not there.
            RadioStatus.IDLE, RadioStatus.LOADING, RadioStatus.ERROR -> return null
        }
        return PlaybackSnapshot(
            title = station.name,
            subtitle = station.subtitle,
            elapsedMs = 0L,
            totalMs = null,
            playing = playing,
            // The launcher is the app that is playing: drawing its own icon in its own island says nothing, so the card
            // uses the play/pause glyph instead.
            sourcePackage = null,
            live = true
        )
    }
}
