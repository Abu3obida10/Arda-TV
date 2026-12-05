package com.uobidah.madridtv.radio

/** A decoder that records what it was asked to do and lets a test fire the callbacks the real one fires. */
class FakeEngine : RadioEngine {
    override var listener: RadioEngine.Listener? = null

    val played = ArrayList<String>()
    var pauses = 0
    var resumes = 0
    var stops = 0
    var released = false

    override fun play(url: String) { played.add(url) }
    override fun pause() { pauses++ }
    override fun resume() { resumes++ }
    override fun stop() { stops++ }
    override fun release() { released = true }

    fun playing() { listener?.onPlaying() }
    fun paused() { listener?.onPaused() }
    fun failed(reason: String = "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED") { listener?.onFailed(reason) }
}
