package com.uobidah.madridtv.radio

import android.content.Context

/**
 * The one radio in the launcher, for the life of the process.
 *
 * Playback is held here and not in the screen, so leaving the radio screen does not stop the station: the same
 * controller keeps playing, the home strip and the island can read [peek], and coming back shows what is on.
 * [RadioPlaybackService] keeps the process (and so this session) alive while something is playing.
 */
object RadioSession {
    @Volatile
    private var shared: RadioController? = null

    /** The session's controller, created on first use with the real Media3 engine. */
    fun controller(context: Context): RadioController {
        shared?.let { return it }
        synchronized(this) {
            shared?.let { return it }
            val created = RadioController(RadioStations.ALL, Media3RadioEngine(context.applicationContext))
            shared = created
            return created
        }
    }

    /** The controller if the radio has ever been opened, else null. For the home strip and the island. */
    fun peek(): RadioController? = shared

    /** Test seam: install a controller built on a fake engine. */
    fun install(controller: RadioController?) {
        shared = controller
    }
}
