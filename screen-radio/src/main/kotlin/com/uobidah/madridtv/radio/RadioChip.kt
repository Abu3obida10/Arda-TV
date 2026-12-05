package com.uobidah.madridtv.radio

import android.content.Context

/**
 * What the home bar's radio chip calls. The chip is drawn by the home, but what a press means is the radio's, so it
 * lives here and is tested here: a press starts the station the user last chose (not just "some callback fired"),
 * pauses or resumes the one that is playing, and cancels one that is still loading.
 *
 * The home reads [label] and [isPlaying] from the same controller, so the chip and the screen can never disagree
 * about what is on.
 */
object RadioChip {

    /** "الراديو" when idle, the station name while it plays. Never a cut name: the bar decides if it fits. */
    fun label(controller: RadioController): String =
        controller.nowPlaying?.name ?: "الراديو"

    fun isPlaying(controller: RadioController): Boolean = controller.status == RadioStatus.PLAYING

    /** True when the press did something, so a caller can tell a dead press from a handled one. */
    fun press(controller: RadioController): Boolean = when (controller.status) {
        RadioStatus.PLAYING -> { controller.pause(); true }
        RadioStatus.PAUSED -> { controller.resume(); true }
        RadioStatus.LOADING -> { controller.stop(); true }
        RadioStatus.IDLE, RadioStatus.ERROR -> controller.select(controller.selected)
    }

    /** The host's form: the chip's handler with the app's context. */
    fun onPressed(context: Context): Boolean = press(RadioSession.controller(context))
}
