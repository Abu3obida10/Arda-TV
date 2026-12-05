package com.uobidah.madridtv.browserplayer

import android.view.SurfaceView

/** What a stream says it carries, and what is chosen from it. An empty list means the stream carries none of that. */
data class PaneTracks(
    val text: List<TrackOption> = emptyList(),
    val audio: List<TrackOption> = emptyList(),
    val video: List<TrackOption> = emptyList(),
    val selectedText: String? = null,
    val selectedAudio: String? = null,
    val selectedVideo: String? = null,
)

/**
 * Where playback is. [live] says the stream has no seekable timeline, so the player draws no progress and no skips
 * rather than a bar that cannot move.
 */
data class PlaybackState(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val live: Boolean = false,
    val playing: Boolean = false,
)

/**
 * The facts a diagnostic view shows. Every field is something the engine read, not something the player guessed: a
 * field the engine cannot fill says so in the field itself.
 */
data class PaneDiagnostics(
    val url: String,
    val kind: String,
    val container: String,
    val videoCodec: String,
    val audioCodec: String,
    val bufferedMs: Long,
    val attempts: Int,
    val lastError: String,
)

/** One decoder behind one pane. A fake in tests, [Media3PaneEngine] on the TV. */
interface PaneEngine {
    interface Listener {
        fun onBuffering(buffering: Boolean)
        fun onVideoSize(width: Int, height: Int)
        fun onRetrying(attempt: Int)
        fun onFailed(unsupported: Boolean)
        /** The stream's tracks changed, or a choice was applied. */
        fun onTracks(tracks: PaneTracks) {}
        /** Position, duration, live and playing, on a slow tick while this pane plays. */
        fun onState(state: PlaybackState) {}
        /** Subtitle lines to draw now; an empty list clears the band. */
        fun onCues(lines: List<String>) {}
    }

    var listener: Listener?
    val isPlaying: Boolean
    fun attach(surface: SurfaceView?)
    fun play(req: StreamRequest)
    fun setPlaying(playing: Boolean)
    fun setMuted(muted: Boolean)
    /** 1 is normal speed. An engine that cannot change speed keeps normal speed. */
    fun setPlaybackSpeed(speed: Float) {}
    fun playbackSpeed(): Float = 1f
    fun release()

    // Tracks: the stream decides what exists, the viewer decides what is chosen.
    fun tracks(): PaneTracks = PaneTracks()
    fun selectText(id: String?) {}
    fun selectAudio(id: String?) {}
    /** null means automatic: the player picks the variant the connection can carry. */
    fun selectVideo(id: String?) {}
    fun seekTo(positionMs: Long) {}
    fun seekBy(deltaMs: Long) {}
    /** What to show when he asks why it failed. null means this engine has nothing to report. */
    fun diagnostics(): PaneDiagnostics? = null
    /** Open the same stream again from a fresh connection, keeping his place. */
    fun retry() {}
    val state: PlaybackState get() = PlaybackState()
}
