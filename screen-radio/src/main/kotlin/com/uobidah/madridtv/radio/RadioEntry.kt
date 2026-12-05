package com.uobidah.madridtv.radio

import android.content.Context

/**
 * The one entry point the integrator wires: `RadioEntry.create(context)` returns the screen, full size, focusable,
 * RTL, already bound to the process-wide [RadioSession] so a station that is playing keeps playing and shows up
 * again when the screen is reopened.
 *
 * Set `onExit` to close the screen on BACK. The first play starts [RadioPlaybackService], so the sound survives the
 * launcher going to the background.
 */
object RadioEntry {

    fun create(context: Context, controller: RadioController = RadioSession.controller(context)): RadioScreen =
        RadioScreen(context, controller).apply {
            onPlaybackStarted = { RadioPlaybackService.start(context) }
        }

    /** Stops the radio and the service. For a settings action or a shutdown path. */
    fun stop(context: Context) {
        RadioSession.peek()?.stop()
        RadioPlaybackService.stop(context)
    }
}
