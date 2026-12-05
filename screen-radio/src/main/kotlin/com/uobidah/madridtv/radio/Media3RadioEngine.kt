package com.uobidah.madridtv.radio

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

/**
 * Media3 behind [RadioEngine]: the same player stack the browser-player module already ships, tuned for a 1 GB TV
 * (small buffer, no video surface, audio focus handled by the player). Nothing here decides anything: failures go
 * back to the controller, which owns the fallback and the error state.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class Media3RadioEngine(context: Context) : RadioEngine {

    override var listener: RadioEngine.Listener? = null

    private val exo: ExoPlayer
    private var released = false

    init {
        val load = DefaultLoadControl.Builder()
            .setBufferDurationsMs(10_000, 30_000, 2_000, 4_000)
            .setTargetBufferBytes(8 * 1024 * 1024)
            .build()
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
        exo = ExoPlayer.Builder(context.applicationContext)
            .setLoadControl(load)
            .setMediaSourceFactory(DefaultMediaSourceFactory(http))
            .build()
        exo.setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
            /* handleAudioFocus = */ true
        )
        exo.setHandleAudioBecomingNoisy(true)
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_BUFFERING) listener?.onBuffering()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) listener?.onPlaying()
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!released) listener?.onFailed(error.errorCodeName)
            }
        })
    }

    override fun play(url: String) {
        exo.setMediaItem(MediaItem.fromUri(url))
        exo.playWhenReady = true
        exo.prepare()
    }

    override fun pause() {
        exo.pause()
        listener?.onPaused()
    }

    override fun resume() {
        exo.play()
    }

    override fun stop() {
        exo.stop()
        exo.clearMediaItems()
    }

    override fun release() {
        released = true
        listener = null
        exo.release()
    }
}
