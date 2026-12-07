package com.uobidah.madridlauncher.feature.audio

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.time.Duration
import java.time.LocalDateTime

/** What actually happened when a slot was asked to play. */
enum class PlayOutcome {
    /** A library sound or a device file started playing. */
    STARTED,

    /** Nothing to play but the app's own sound, which is the caller's to play. */
    BUILT_IN,

    /** The build does not carry the named sound. Nothing is played in its place. */
    MISSING_RESOURCE,

    /** The chosen file is gone or unreadable: the caller plays the built-in sound instead. */
    MISSING_FILE,

    /** The player refused to start. Logged, swallowed, never a crash. */
    FAILED
}

/**
 * Plays one slot's sound, and stops it at the next event.
 *
 * The rules this class exists to keep:
 *  - a sound never runs over the event after it; it is cut at that moment, not faded or queued;
 *  - a sound the build does not carry is skipped in silence, with the reason logged, and nothing
 *    else is played in its place;
 *  - a file the user chose that has since gone away falls back to the app's built-in sound, with
 *    the reason logged: a prayer never goes silent because a file moved;
 *  - a failure to start is logged and swallowed: the launcher never crashes over audio.
 *
 * [AlertSound.BuiltIn] is the app's own sound, which is the caller's to play.
 */
class AlertAudioPlayer(
    private val context: Context,
    private val library: AlertAudioLibrary,
    private val log: (String) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private val stopTask = Runnable { stop("reached the next event") }

    fun play(sound: AlertSound, now: LocalDateTime, deadline: LocalDateTime?): PlayOutcome {
        stop("replaced by a newer sound")
        val opened = open(sound)
        val mp = opened.first ?: return opened.second

        val allowed = AlertAudioTiming.allowedMillis(now, deadline)
        val full = Duration.ofMillis(mp.duration.toLong()).toMillis()
        if (allowed != null && full > allowed) {
            log("«${describe(sound)}» is ${full}ms and only ${allowed}ms are free; cutting it at the next event")
            handler.postDelayed(stopTask, allowed)
        }
        return PlayOutcome.STARTED
    }

    /** A started player, or null and the outcome that says why there is none. */
    private fun open(sound: AlertSound): Pair<MediaPlayer?, PlayOutcome> {
        when (sound) {
            AlertSound.BuiltIn -> {
                log("no library sound for this slot; the built-in sound is the caller's to play")
                return null to PlayOutcome.BUILT_IN
            }
            is AlertSound.Resource -> {
                val id = library.resourceIdFor(sound.name)
                if (id == null) {
                    log("sound «${sound.name}» is not in this build; skipping, nothing played in its place")
                    return null to PlayOutcome.MISSING_RESOURCE
                }
                return start(describe(sound)) { it.setDataSource(context.resources.openRawResourceFd(id)) }
            }
            is AlertSound.File -> {
                if (!AlertAudioFiles.isReadable(context, sound.uri)) {
                    log("file «${sound.uri}» is gone or unreadable; falling back to the built-in sound")
                    return null to PlayOutcome.MISSING_FILE
                }
                return start(describe(sound)) { it.setDataSource(context, Uri.parse(sound.uri)) }
            }
        }
    }

    private fun start(name: String, source: (MediaPlayer) -> Unit): Pair<MediaPlayer?, PlayOutcome> {
        val mp = MediaPlayer()
        try {
            source(mp)
            mp.setOnCompletionListener { stop("finished") }
            mp.setOnErrorListener { _, what, extra ->
                log("player error $what/$extra on «$name»; stopped")
                stop("player error")
                true
            }
            mp.prepare()
            mp.start()
            player = mp
            return mp to PlayOutcome.STARTED
        } catch (e: Exception) {
            log("could not start «$name»: ${e.message}")
            runCatching { mp.release() }
            return null to PlayOutcome.FAILED
        }
    }

    private fun describe(sound: AlertSound): String = when (sound) {
        AlertSound.BuiltIn -> "the built-in sound"
        is AlertSound.Resource -> sound.name
        is AlertSound.File -> sound.uri
    }

    fun stop(reason: String) {
        handler.removeCallbacks(stopTask)
        val mp = player ?: return
        player = null
        runCatching { if (mp.isPlaying) mp.stop() }
        runCatching { mp.release() }
        log("stopped: $reason")
    }
}
