package com.uobidah.madridtv.browserplayer

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.SurfaceView
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector

/**
 * Media3 behind a pane: a small buffer for a 1 GB TV, hardware codecs with software fallback, retry with backoff,
 * the stream's own tracks offered to the viewer, and subtitles drawn from the stream's own text tracks.
 *
 * Nothing here invents a track: [tracks] reports what the stream carries, and a stream that carries no text track
 * reports none, which is what the player tells the viewer.
 *
 * Opt-in is class-level (androidx OptIn for media3 1.3.1 UnstableApi) because the whole class is media3-facing.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class Media3PaneEngine(context: Context, private val policy: ReconnectPolicy = ReconnectPolicy()) : PaneEngine {
    override var listener: PaneEngine.Listener? = null
    private val handler = Handler(Looper.getMainLooper())
    private var request: StreamRequest? = null
    private var released = false
    /** The last failure, in the engine's own words: this is what the diagnostic view shows. */
    private var lastError: String = ""
    private var bufferingSince = 0L
    private val selector = DefaultTrackSelector(context.applicationContext)
    private val exo: ExoPlayer

    override val isPlaying: Boolean get() = exo.isPlaying

    /** One tick a second is all the bar needs, and it costs a weak box nothing to draw. */
    private val tick = object : Runnable {
        override fun run() {
            if (released) return
            // A pane that buffers forever is the frozen picture he must never see: after the stall window it is
            // treated as a dropped connection and goes through the same reconnect with backoff.
            if (hasStalled()) {
                lastError = "stalled while buffering"
                reconnect()
            }
            listener?.onState(state)
            handler.postDelayed(this, TICK_MS)
        }
    }

    init {
        val load = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 40_000, 2_500, 5_000)
            .setTargetBufferBytes(20 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        val renderers = DefaultRenderersFactory(context.applicationContext)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
            .setEnableDecoderFallback(true)
        exo = ExoPlayer.Builder(context.applicationContext, renderers)
            .setLoadControl(load)
            .setTrackSelector(selector)
            .build()
        exo.playWhenReady = true
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                listener?.onBuffering(state == Player.STATE_BUFFERING)
                if (state == Player.STATE_READY) policy.reset()
                listener?.onState(this@Media3PaneEngine.state)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) listener?.onVideoSize(videoSize.width, videoSize.height)
            }

            override fun onTracksChanged(tracks: Tracks) {
                listener?.onTracks(this@Media3PaneEngine.tracks())
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                listener?.onState(this@Media3PaneEngine.state)
            }

            // The stream's own subtitle track. Nothing is translated here and nothing is invented: a stream with no
            // text track sends no cue and the band stays empty.
            override fun onCues(cueGroup: CueGroup) {
                val lines = cueGroup.cues.mapNotNull { cue -> cue.text?.toString()?.trim()?.takeIf { it.isNotEmpty() } }
                listener?.onCues(lines)
            }

            override fun onPlayerError(error: PlaybackException) = handleError(error)
        })
    }

    override fun attach(surface: SurfaceView?) { exo.setVideoSurfaceView(surface) }

    override fun play(req: StreamRequest) {
        request = req
        policy.reset()
        prepare(req)
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, TICK_MS)
    }

    private fun prepare(req: StreamRequest) {
        val headers = HashMap<String, String>()
        req.pageUrl?.let { headers["Referer"] = it }
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
            .setDefaultRequestProperties(headers)
        req.userAgent?.let { http.setUserAgent(it) }
        val item = MediaItem.Builder().setUri(Uri.parse(req.url)).apply {
            when (req.kind) {
                StreamKind.HLS -> setMimeType(MimeTypes.APPLICATION_M3U8)
                StreamKind.DASH -> setMimeType(MimeTypes.APPLICATION_MPD)
                StreamKind.MP4 -> {} // no forced type: the player sniffs .ts and extension-less urls
            }
        }.build()
        exo.setMediaSource(DefaultMediaSourceFactory(http).createMediaSource(item))
        exo.prepare()
    }

    /** True once a pane has sat buffering past the stall window; resets the timer when it is playing again. */
    private fun hasStalled(): Boolean {
        val buffering = exo.playbackState == Player.STATE_BUFFERING
        if (!buffering) { bufferingSince = 0L; return false }
        if (bufferingSince == 0L) { bufferingSince = System.currentTimeMillis(); return false }
        if (System.currentTimeMillis() - bufferingSince <= stallMs()) return false
        bufferingSince = 0L
        return true
    }

    /**
     * How long a pane may sit buffering before it is treated as a dropped connection. A live picture that has not moved
     * for eight seconds has already missed most of an attack, and rejoining costs nothing he was watching because the
     * rejoin goes to the live edge. A film can honestly be filling its buffer on a slow line, and interrupting it costs
     * him a re-buffer and his place, so it gets twenty.
     */
    private fun stallMs(): Long = runCatching { if (exo.isCurrentMediaItemLive) LIVE_STALL_MS else VOD_STALL_MS }.getOrDefault(VOD_STALL_MS)

    private fun handleError(error: PlaybackException) {
        if (released) return
        lastError = error.errorCodeName + (error.cause?.javaClass?.simpleName?.let { " / $it" } ?: "")
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            // Not a failure: a live stream moved on while we were away, so it rejoins at the live edge.
            exo.seekToDefaultPosition()
            exo.prepare()
            return
        }
        val unsupported = error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
        // Decoder fallback is armed in the renderers, so a codec the hardware refuses has already been tried in
        // software by the time we get here. If it still failed, no decoder on this box can play it.
        if (unsupported) { listener?.onFailed(true); return }
        reconnect()
    }

    /** One reconnect with backoff. When the attempts run out the viewer gets the failure state, not a black pane. */
    private fun reconnect() {
        val req = request ?: return
        val delay = policy.nextDelayMs()
        if (delay == null) { listener?.onFailed(false); return }
        listener?.onRetrying(policy.used)
        handler.postDelayed({ if (!released) prepare(req) }, delay)
    }

    override fun retry() {
        if (released) return
        val req = request ?: return
        lastError = ""
        policy.reset()
        bufferingSince = 0L
        prepare(req)
    }

    override fun diagnostics(): PaneDiagnostics? {
        val req = request ?: return null
        val groups = runCatching { exo.currentTracks.groups }.getOrDefault(emptyList())
        fun codec(type: Int): String {
            for (g in groups.filter { it.type == type }) for (i in 0 until g.length) {
                if (!g.isTrackSelected(i)) continue
                val f = g.getTrackFormat(i)
                val name = f.sampleMimeType ?: f.codecs ?: return "unknown"
                return name + (if (f.codecs != null && f.codecs != f.sampleMimeType) " (${f.codecs})" else "")
            }
            return "none"
        }
        val container = when (req.kind) {
            StreamKind.HLS -> "HLS"
            StreamKind.DASH -> "DASH"
            StreamKind.MP4 -> "progressive"
        }
        return PaneDiagnostics(
            url = req.url,
            kind = container,
            container = runCatching { exo.currentMediaItem?.localConfiguration?.mimeType }.getOrNull() ?: "sniffed",
            videoCodec = codec(C.TRACK_TYPE_VIDEO),
            audioCodec = codec(C.TRACK_TYPE_AUDIO),
            bufferedMs = exo.bufferedPosition.coerceAtLeast(0L),
            attempts = policy.used,
            lastError = lastError.ifBlank { "none" },
        )
    }

    override fun setPlaying(playing: Boolean) { if (playing) exo.play() else exo.pause() }

    override fun setMuted(muted: Boolean) { exo.volume = if (muted) 0f else 1f }
    override fun setPlaybackSpeed(speed: Float) { exo.setPlaybackSpeed(speed) }
    override fun playbackSpeed(): Float = exo.playbackParameters.speed

    /**
     * What a track is called on screen: the language he reads, then the name the stream carries for it, the way the
     * design prints «عربي · عصام الشوالي». A stream that names nothing falls back to the engine's own counter.
     */
    private fun trackLabel(f: Format, fallback: String): String {
        val language = arabicLanguage(f.language)
        val name = f.label?.trim()?.takeIf { it.isNotEmpty() && !it.equals(f.language, ignoreCase = true) }
        val parts = listOfNotNull(language, name)
        return if (parts.isEmpty()) fallback else parts.joinToString(" · ")
    }

    private fun arabicLanguage(code: String?): String? = when (code?.lowercase()?.substringBefore('-')) {
        null, "", "und" -> null
        "ar" -> "عربي"
        "en" -> "إنجليزي"
        "fr" -> "فرنسي"
        "es" -> "إسباني"
        "de" -> "ألماني"
        "it" -> "إيطالي"
        "tr" -> "تركي"
        "pt" -> "برتغالي"
        "ru" -> "روسي"
        else -> code
    }

    // ---- tracks -----------------------------------------------------------------------------------------------

    override fun tracks(): PaneTracks {
        val groups = runCatching { exo.currentTracks.groups }.getOrDefault(emptyList())
        fun options(type: Int, label: (Format, Int) -> String): List<TrackOption> {
            val out = ArrayList<TrackOption>()
            groups.filter { it.type == type }.forEach { g ->
                for (i in 0 until g.length) {
                    if (!g.isTrackSupported(i)) continue
                    out += TrackOption(idOf(g, i), label(g.getTrackFormat(i), out.size + 1))
                }
            }
            return out
        }
        val text = options(C.TRACK_TYPE_TEXT) { f, n -> trackLabel(f, "ترجمة $n") }
        val audio = options(C.TRACK_TYPE_AUDIO) { f, n -> trackLabel(f, "صوت $n") }
        val video = options(C.TRACK_TYPE_VIDEO) { f, _ -> if (f.height > 0) "${f.height}p" else (f.label ?: "بث") }
        return PaneTracks(
            text = text,
            audio = audio,
            video = video.distinctBy { it.label },
            selectedText = selectedId(C.TRACK_TYPE_TEXT),
            selectedAudio = selectedId(C.TRACK_TYPE_AUDIO),
            selectedVideo = selectedId(C.TRACK_TYPE_VIDEO),
        )
    }

    private fun idOf(g: Tracks.Group, index: Int): String = "${g.type}:${g.mediaTrackGroup.id}:$index"

    private fun selectedId(type: Int): String? {
        val groups = runCatching { exo.currentTracks.groups }.getOrDefault(emptyList())
        for (g in groups.filter { it.type == type }) {
            for (i in 0 until g.length) if (g.isTrackSupported(i) && g.isTrackSelected(i)) return idOf(g, i)
        }
        return null
    }

    /** The override for [id], or null when the stream no longer carries that track. */
    private fun overrideOf(id: String): Pair<Int, TrackSelectionOverride>? {
        val groups = runCatching { exo.currentTracks.groups }.getOrDefault(emptyList())
        for (g in groups) for (i in 0 until g.length) {
            if (idOf(g, i) == id) return g.type to TrackSelectionOverride(g.mediaTrackGroup, i)
        }
        return null
    }

    private fun apply(type: Int, id: String?, disableWhenOff: Boolean) {
        val params = exo.trackSelectionParameters.buildUpon()
        val found = id?.let { overrideOf(it) }
        when {
            id == null -> {
                params.clearOverridesOfType(type)
                if (disableWhenOff) params.setTrackTypeDisabled(type, true)
            }
            found != null && found.first == type -> {
                if (disableWhenOff) params.setTrackTypeDisabled(type, false)
                params.setOverrideForType(found.second)
            }
            else -> return // the stream does not carry it any more: leave the choice alone rather than crash
        }
        exo.trackSelectionParameters = params.build()
        listener?.onTracks(tracks())
    }

    override fun selectText(id: String?) = apply(C.TRACK_TYPE_TEXT, id, disableWhenOff = true)
    override fun selectAudio(id: String?) = apply(C.TRACK_TYPE_AUDIO, id, disableWhenOff = false)
    override fun selectVideo(id: String?) = apply(C.TRACK_TYPE_VIDEO, id, disableWhenOff = false)

    // ---- position ---------------------------------------------------------------------------------------------

    override val state: PlaybackState
        get() {
            val duration = exo.duration
            return PlaybackState(
                positionMs = exo.currentPosition.coerceAtLeast(0L),
                durationMs = if (duration == C.TIME_UNSET || duration <= 0) 0L else duration,
                live = exo.isCurrentMediaItemLive,
                playing = exo.isPlaying,
            )
        }

    override fun seekTo(positionMs: Long) {
        val d = state.durationMs
        val target = if (d > 0) positionMs.coerceIn(0L, d) else positionMs.coerceAtLeast(0L)
        exo.seekTo(target)
        listener?.onState(state)
    }

    override fun seekBy(deltaMs: Long) = seekTo(state.positionMs + deltaMs)

    override fun release() {
        released = true
        handler.removeCallbacksAndMessages(null)
        exo.release()
    }

    private companion object {
        const val TICK_MS = 1000L
        /** Live: a still picture on a match is broken. */
        const val LIVE_STALL_MS = 8_000L
        /** VOD: give a slow line its chance before interrupting his place in a film. */
        const val VOD_STALL_MS = 20_000L
    }
}
