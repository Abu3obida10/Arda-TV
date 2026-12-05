package com.uobidah.madridtv.quran

class FakePlayer : QuranPlayer {
    private var queue: List<PlayRequest> = emptyList()
    private var idx = 0
    private var st = PlayerState()
    override var onState: (() -> Unit)? = null
    val calls = ArrayList<String>()
    override val state get() = st
    private fun sync(status: PlayStatus = st.status, pos: Long = st.positionMs) {
        st = st.copy(status = status, request = queue.getOrNull(idx), positionMs = pos, durationMs = 1_800_000); onState?.invoke()
    }
    override fun play(request: PlayRequest, queue: List<PlayRequest>) { calls += "play ${request.surahNumber}"; this.queue = queue; idx = queue.indexOf(request).coerceAtLeast(0); sync(PlayStatus.PLAYING, 0) }
    override fun toggle() { calls += "toggle"; sync(if (st.status == PlayStatus.PLAYING) PlayStatus.PAUSED else PlayStatus.PLAYING) }
    override fun next() { calls += "next"; if (idx < queue.size - 1) idx++; sync(pos = 0) }
    override fun prev() { calls += "prev"; if (idx > 0) idx--; sync(pos = 0) }
    override fun seekBy(ms: Long) { calls += "seek $ms"; sync(pos = (st.positionMs + ms).coerceIn(0, 1_800_000)) }
    override fun setSpeed(speed: Float) { calls += "speed $speed"; st = st.copy(speed = speed); onState?.invoke() }
    override fun setRepeat(on: Boolean) { calls += "repeat $on"; st = st.copy(repeat = on); onState?.invoke() }
    override fun release() { calls += "release" }
    fun at(ms: Long) { st = st.copy(positionMs = ms) }
    /** Playback stopped: no request, so the bar is not on screen any more and the grid gets its row back. */
    fun stop() { queue = emptyList(); idx = 0; st = st.copy(status = PlayStatus.PAUSED, request = null, positionMs = 0); onState?.invoke() }
}
