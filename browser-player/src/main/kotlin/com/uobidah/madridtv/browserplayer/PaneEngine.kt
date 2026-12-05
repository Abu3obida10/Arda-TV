package com.uobidah.madridtv.browserplayer

import android.view.SurfaceView

/** One decoder behind one pane. A fake in tests, [Media3PaneEngine] on the TV. */
interface PaneEngine {
    interface Listener {
        fun onBuffering(buffering: Boolean)
        fun onVideoSize(width: Int, height: Int)
        fun onRetrying(attempt: Int)
        fun onFailed(unsupported: Boolean)
    }

    var listener: Listener?
    val isPlaying: Boolean
    fun attach(surface: SurfaceView?)
    fun play(req: StreamRequest)
    fun setPlaying(playing: Boolean)
    fun setMuted(muted: Boolean)
    fun release()
}
