package com.uobidah.madridtv.radio

/**
 * The decoder behind the screen. Plain Kotlin on purpose: a fake in tests, [Media3RadioEngine] on the TV.
 * Nothing here touches Android, so the whole state machine is testable without a device.
 */
interface RadioEngine {
    interface Listener {
        fun onBuffering()
        fun onPlaying()
        fun onPaused()
        fun onFailed(reason: String)
    }

    var listener: Listener?

    /** Starts [url] from the beginning of the live edge. Any previous stream is replaced. */
    fun play(url: String)
    fun pause()
    fun resume()
    fun stop()
    fun release()
}
