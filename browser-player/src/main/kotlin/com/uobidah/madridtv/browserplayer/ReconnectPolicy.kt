package com.uobidah.madridtv.browserplayer

/** Backoff for playback retries: 1s, 2s, 4s, 8s, 8s... up to [maxAttempts]. */
class ReconnectPolicy(val maxAttempts: Int = 6, private val baseMs: Long = 1000L, private val capMs: Long = 8000L) {
    private var attempts = 0

    /** The delay before the next retry, or null when retries are used up. */
    fun nextDelayMs(): Long? {
        if (attempts >= maxAttempts) return null
        val d = minOf(capMs, baseMs shl attempts)
        attempts++
        return d
    }

    fun reset() { attempts = 0 }
    val used: Int get() = attempts
}
