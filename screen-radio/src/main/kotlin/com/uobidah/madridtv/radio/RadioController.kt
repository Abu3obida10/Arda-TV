package com.uobidah.madridtv.radio

enum class HKey { UP, DOWN, LEFT, RIGHT, OK, BACK }

enum class RadioStatus { IDLE, LOADING, PLAYING, PAUSED, ERROR }

/**
 * A focus stop on the screen. [controls] is the single source of truth: the view draws exactly the controls the
 * controller can handle, and every one of them changes something when it is pressed. There is no fourth kind of
 * thing that is drawn and does nothing.
 */
sealed class Control {
    data class StationRow(val index: Int) : Control()
    object PlayPause : Control()
    object Retry : Control()
}

/**
 * The whole radio state machine, no Android in it: focus, the station list, the loading/playing/error states, the
 * url fallback and what each remote key does. The view draws this and forwards keys; a test drives it with a fake
 * engine and a fake clock.
 *
 * Playback lives here and not in the view, so leaving the screen does not stop the radio: the same controller keeps
 * playing and a new screen shows the station that is already on.
 */
class RadioController(
    val stations: List<Station> = RadioStations.ALL,
    private val engine: RadioEngine
) : RadioEngine.Listener {

    private val listeners = ArrayList<() -> Unit>()

    var status: RadioStatus = RadioStatus.IDLE
        private set
    var nowPlaying: Station? = null
        private set
    var focus: Control = Control.StationRow(0)
        private set
    var errorText: String? = null
        private set

    /** The station the user last chose. The bar's chip starts this one, so it is not always the first in the list. */
    var selected: Int = 0
        private set

    /** Which url of [nowPlaying] is playing: 0 is the primary, 1 the fallback. */
    var attempt: Int = 0
        private set

    /**
     * The first station row the column is showing. The list scrolls by whole rows only, so a row is never half
     * drawn at the top or the bottom edge, and it scrolls only as far as the focused row needs.
     */
    var firstVisible: Int = 0
        private set

    init {
        engine.listener = this
    }

    fun addListener(l: () -> Unit) {
        if (!listeners.contains(l)) listeners.add(l)
    }

    fun removeListener(l: () -> Unit) {
        listeners.remove(l)
    }

    private fun changed() {
        keepFocusValid()
        keepFocusVisible()
        listeners.toList().forEach { it() }
    }

    /**
     * Bring the focused station into view and stop. The page moves one row at a time and never past its own ends,
     * and a focus that has left the list (the play button) leaves the page exactly where it was.
     */
    private fun keepFocusVisible() {
        val vis = RadioLayout.VISIBLE_ROWS
        val f = (focus as? Control.StationRow)?.index
        if (f != null) {
            if (f < firstVisible) firstVisible = f
            if (f > firstVisible + vis - 1) firstVisible = f - vis + 1
        }
        firstVisible = firstVisible.coerceIn(0, maxOf(0, stations.size - vis))
    }

    /**
     * Exactly the controls the screen may draw, in D-pad order: the stations, then play/pause while there is
     * something to pause, or retry while the last attempt failed. Idle has no button: nothing is playing, so a
     * play/pause button would have nothing to act on.
     */
    fun controls(): List<Control> {
        val out = ArrayList<Control>(stations.size + 1)
        for (i in stations.indices) out.add(Control.StationRow(i))
        when (status) {
            RadioStatus.LOADING, RadioStatus.PLAYING, RadioStatus.PAUSED -> out.add(Control.PlayPause)
            RadioStatus.ERROR -> out.add(Control.Retry)
            RadioStatus.IDLE -> Unit
        }
        return out
    }

    private fun keepFocusValid() {
        val cs = controls()
        if (cs.contains(focus)) return
        // The control under the focus went away (the button after a stop, a retry after a recovery). The focus goes
        // back to the station it was acting on, not to the end of the list: that is the row he was looking at.
        focus = Control.StationRow(selected.coerceIn(0, (stations.size - 1).coerceAtLeast(0)))
    }

    // ---- actions ----

    /** OK on a station: start it, or pause/resume it when it is the one already on. */
    fun select(index: Int): Boolean {
        val s = stations.getOrNull(index) ?: return false
        selected = index
        selected = index
        val cur = nowPlaying
        if (cur != null && cur.id == s.id) {
            when (status) {
                RadioStatus.PLAYING -> { pause(); return true }
                RadioStatus.PAUSED -> { resume(); return true }
                RadioStatus.LOADING -> { stop(); return true }
                else -> Unit
            }
        }
        start(s)
        return true
    }

    fun start(s: Station) {
        nowPlaying = s
        attempt = 0
        errorText = null
        status = RadioStatus.LOADING
        engine.play(s.urls[attempt])
        changed()
    }

    fun toggle(): Boolean = when (status) {
        RadioStatus.PLAYING -> { pause(); true }
        RadioStatus.PAUSED -> { resume(); true }
        RadioStatus.LOADING -> { stop(); true }
        else -> false
    }

    fun pause() {
        engine.pause()
        status = RadioStatus.PAUSED
        changed()
    }

    fun resume() {
        engine.resume()
        status = RadioStatus.PLAYING
        changed()
    }

    /** Stops the stream and forgets the station: the screen goes back to the list alone. */
    fun stop() {
        engine.stop()
        status = RadioStatus.IDLE
        nowPlaying = null
        errorText = null
        changed()
    }

    /** Retry starts the same station again from its primary url, not from the edge that failed. */
    fun retry(): Boolean {
        val s = nowPlaying ?: return false
        start(s)
        return true
    }

    /** One remote key. Returns true when the screen used it, false so the host can act on it. */
    fun key(k: HKey): Boolean {
        val cs = controls()
        val i = cs.indexOf(focus)
        return when (k) {
            HKey.DOWN -> {
                if (i >= 0 && i < cs.size - 1) { focus = cs[i + 1]; changed(); true } else false
            }
            HKey.UP -> {
                if (i > 0) { focus = cs[i - 1]; changed(); true } else false
            }
            HKey.OK -> when (val f = focus) {
                is Control.StationRow -> select(f.index)
                Control.PlayPause -> toggle()
                Control.Retry -> retry()
            }
            HKey.LEFT, HKey.RIGHT, HKey.BACK -> false
        }
    }

    // ---- engine callbacks ----

    /** The loading state belongs to [start]; a short buffer in the middle of a stream is not a new screen state. */
    override fun onBuffering() = Unit

    override fun onPlaying() {
        if (status == RadioStatus.PLAYING) return
        status = RadioStatus.PLAYING
        errorText = null
        changed()
    }

    override fun onPaused() {
        if (status == RadioStatus.PAUSED) return
        status = RadioStatus.PAUSED
        changed()
    }

    override fun onFailed(reason: String) {
        val s = nowPlaying
        if (s != null && attempt + 1 < s.urls.size) {
            attempt += 1
            status = RadioStatus.LOADING
            errorText = null
            engine.play(s.urls[attempt])
            changed()
            return
        }
        status = RadioStatus.ERROR
        errorText = reason
        changed()
    }

    fun release() {
        engine.release()
    }
}
