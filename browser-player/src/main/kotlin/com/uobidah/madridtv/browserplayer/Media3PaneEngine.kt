package com.uobidah.madridtv.browserplayer

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.SurfaceView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.common.util.UnstableApi

/** Media3 behind a pane: a small buffer for a 1 GB TV, hardware codecs with software fallback, retry with backoff.
 * Opt-in is class-level (androidx OptIn for media3 1.3.1 UnstableApi) because the whole class is media3-facing. */
@androidx.annotation.OptIn(UnstableApi::class)
class Media3PaneEngine(context: Context, private val policy: ReconnectPolicy = ReconnectPolicy()) : PaneEngine {
    override var listener: PaneEngine.Listener? = null
    private val handler = Handler(Looper.getMainLooper())
    private var request: StreamRequest? = null
    private var released = false
    private val exo: ExoPlayer

    override val isPlaying: Boolean get() = exo.isPlaying

    init {
        val load = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 40_000, 2_500, 5_000)
            .setTargetBufferBytes(20 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        val renderers = DefaultRenderersFactory(context.applicationContext)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
            .setEnableDecoderFallback(true)
        exo = ExoPlayer.Builder(context.applicationContext, renderers).setLoadControl(load).build()
        exo.playWhenReady = true
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                listener?.onBuffering(state == Player.STATE_BUFFERING)
                if (state == Player.STATE_READY) policy.reset()
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) listener?.onVideoSize(videoSize.width, videoSize.height)
            }

            override fun onPlayerError(error: PlaybackException) = handleError(error)
        })
    }

    override fun attach(surface: SurfaceView?) { exo.setVideoSurfaceView(surface) }

    override fun play(req: StreamRequest) {
        request = req
        policy.reset()
        prepare(req)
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

    private fun handleError(error: PlaybackException) {
        if (released) return
        val req = request ?: return
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            exo.seekToDefaultPosition()
            exo.prepare()
            return
        }
        val unsupported = error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
        if (unsupported) { listener?.onFailed(true); return }
        val delay = policy.nextDelayMs()
        if (delay == null) { listener?.onFailed(false); return }
        listener?.onRetrying(policy.used)
        handler.postDelayed({ if (!released) prepare(req) }, delay)
    }

    override fun setPlaying(playing: Boolean) { if (playing) exo.play() else exo.pause() }

    override fun setMuted(muted: Boolean) { exo.volume = if (muted) 0f else 1f }

    override fun release() {
        released = true
        handler.removeCallbacksAndMessages(null)
        exo.release()
    }
}
