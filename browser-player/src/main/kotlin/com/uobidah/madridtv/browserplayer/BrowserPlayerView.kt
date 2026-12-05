package com.uobidah.madridtv.browserplayer

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout

/** What the app supplies. The module never starts an Activity and never fires an external Intent. */
interface BrowserPlayerHost {
    /** The viewer left the player (Back at the top level). */
    fun onExit()

    /** The viewer pressed Save on a pane: the app decides where the address goes. */
    fun onSave(title: String, url: String) {}

    /** The viewer pressed OK on an empty pane: the app opens its own picker and answers with [BrowserPlayerView.openStream]. */
    fun onPickRequested(pane: Int) {}
}

/**
 * The in-launcher stream player: one full pane or two side by side, each with its own decoder, display size on every
 * video pane, one sound at a time. Arabic, right to left; in halves pane 1 sits on the right.
 *
 * Keys: LEFT/RIGHT move between panes, DOWN reaches the control bar, UP returns, OK plays or pauses (or asks the app
 * for a stream on an empty pane), BACK from the bar returns to the panes and from the panes leaves.
 */
class BrowserPlayerView(
    context: Context,
    private val host: BrowserPlayerHost,
    private val engineFactory: () -> PaneEngine = { Media3PaneEngine(context) },
) : FrameLayout(context) {

    private val prefs = PlayerPrefs(context)
    private val handler = Handler(Looper.getMainLooper())
    private val hideBar = Runnable { if (!bar.hasFocus()) bar.visibility = GONE else scheduleHide() }
    private var stripPx = 0

    private val stage = StageLayout(context)
    private val panes = ArrayList<PanePlayerView>()
    private val bar = LinearLayout(context)
    private var active = 0
    var aspect: AspectMode = prefs.aspect
        private set
    var split: SplitMode = prefs.split
        private set

    private val playButton = button(R.string.bp_play_pause, R.drawable.bp_ic_play) { active().togglePlay() }
    private val aspectButton = button(0, R.drawable.bp_ic_aspect) { cycleAspect() }
    private val splitButton = button(0, R.drawable.bp_ic_split) { cycleSplit() }
    private val swapButton = button(R.string.bp_swap, R.drawable.bp_ic_swap) { swapPanes() }
    private val fullButton = button(R.string.bp_back_full, R.drawable.bp_ic_full) { setSplit(SplitMode.FULL) }
    private val saveButton = button(R.string.bp_save, R.drawable.bp_ic_save) {
        active().currentRequest()?.let { host.onSave(it.url, it.url) }
    }
    private val closeButton = button(R.string.bp_close, R.drawable.bp_ic_close) { host.onExit() }

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        isFocusable = true
        isFocusableInTouchMode = true
        setBackgroundColor(android.graphics.Color.BLACK)
        stage.layoutDirection = LAYOUT_DIRECTION_RTL
        addView(stage, LayoutParams(-1, -1))

        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER
        // Fixed visual order, independent of when the layout direction resolves: Play sits on the right and Close on
        // the far left, the way an Arabic reader scans. The container is LTR and the children are added reversed.
        bar.layoutDirection = LAYOUT_DIRECTION_LTR
        bar.setBackgroundColor(BrowserTheme.barBg)
        val d = resources.displayMetrics.density
        bar.setPadding((16 * d).toInt(), (10 * d).toInt(), (16 * d).toInt(), (10 * d).toInt())
        val gap = (5 * d).toInt()
        for (b in logicalButtons().reversed()) {
            bar.addView(b, LinearLayout.LayoutParams(-2, -2).apply { setMargins(gap, 0, gap, 0) })
        }
        addView(bar, LayoutParams(-1, -2, Gravity.BOTTOM))

        buildPanes()
        refreshLabels()
        scheduleHide()
    }

    /**
     * Height in pixels of the launcher's score strip at the bottom of the screen, 0 when there is none.
     * The panes and the control bar both end above it, so nothing here ever covers the score.
     */
    fun setScoreStripHeight(px: Int) {
        stripPx = px.coerceAtLeast(0)
        (stage.layoutParams as LayoutParams).bottomMargin = stripPx
        (bar.layoutParams as LayoutParams).bottomMargin = stripPx
        requestLayout()
    }

    /** Shows the control bar and restarts the 3 second timer. The bar never hides while it holds focus. */
    fun showBar() {
        bar.visibility = VISIBLE
        scheduleHide()
    }

    fun isBarShown(): Boolean = bar.visibility == VISIBLE

    private fun scheduleHide() {
        handler.removeCallbacks(hideBar)
        handler.postDelayed(hideBar, BAR_HIDE_MS)
    }

    /** Control order as read right to left: the first one sits at the right end of the bar. */
    internal fun logicalButtons(): List<Button> =
        listOf(playButton, aspectButton, splitButton, swapButton, fullButton, saveButton, closeButton)

    private fun button(textRes: Int, icon: Int, click: () -> Unit) = Button(context).apply {
        if (textRes != 0) setText(textRes)
        isFocusable = true
        setOnClickListener { click() }
        BrowserTheme.styleButton(this, icon)
    }

    private fun active(): PanePlayerView = panes[active]

    private fun buildPanes() {
        while (panes.size < split.slotCount) {
            val p = PanePlayerView(context, panes.size, engineFactory)
            p.setOnClickListener { focusPane(p.index) }
            panes += p
            stage.addView(p)
        }
        while (panes.size > split.slotCount) {
            val p = panes.removeAt(panes.size - 1)
            p.stopVideo(); p.destroyPage()
            stage.removeView(p)
        }
        stage.split = split
        if (active >= panes.size) active = 0
        panes.forEachIndexed { i, p -> p.index = i }
        applyActive()
    }

    // ---- public API -----------------------------------------------------------------------------------------

    /** Plays [url] in the pane the viewer controls. A non-web address is refused, never handed to another app. */
    fun openStream(url: String) {
        val u = StreamUrl.normalize(url)
        if (!StreamUrl.allowedToLoad(u)) return
        // MP4 means "no forced type": the player sniffs .ts and extension-less addresses.
        val kind = StreamUrl.kind(u) ?: StreamKind.MP4
        active().playVideo(StreamRequest(u, kind, null, null), aspect)
        applyActive()
        requestFocus()
    }

    /** Opens a web page in the active pane. Streams the page reveals play in the same pane. */
    fun openPage(url: String) {
        val u = StreamUrl.normalize(url)
        if (!StreamUrl.allowedToLoad(u)) return
        val pane = active()
        pane.loadPage(u) { req -> pane.playVideo(req, aspect); applyActive() }
    }

    fun cycleAspect() = setAspect(aspect.next())

    fun setAspect(mode: AspectMode) {
        aspect = mode
        prefs.aspect = mode
        panes.forEach { it.setAspectMode(mode) }
        refreshLabels()
    }

    fun cycleSplit() = setSplit(split.next())

    fun setSplit(mode: SplitMode) {
        split = mode
        prefs.split = mode
        buildPanes()
        refreshLabels()
    }

    fun swapPanes() {
        if (panes.size < 2) return
        val first = panes[0]; val second = panes[1]
        // Swap what plays, not the views: each decoder stays tied to its surface.
        val a = first.currentRequest(); val b = second.currentRequest()
        val aPage = first.content == PanePlayerView.Content.PAGE; val bPage = second.content == PanePlayerView.Content.PAGE
        if (aPage || bPage) return // a page pane keeps its page
        first.showEmpty(); second.showEmpty()
        if (b != null) first.playVideo(b, aspect)
        if (a != null) second.playVideo(a, aspect)
        active = 1 - active
        applyActive()
    }

    fun paneCount(): Int = panes.size
    fun paneAt(i: Int): PanePlayerView? = panes.getOrNull(i)
    fun activeIndex(): Int = active
    fun controlBar(): View = bar

    /** Releases every decoder and web view. Call when the screen goes away. */
    fun release() {
        panes.forEach { it.stopVideo(); it.destroyPage() }
    }

    /** Call from the host's onStop: a stopped screen holds no decoder. */
    fun onHostStop() { panes.forEach { it.stopVideo() } }

    // ---- focus, labels, keys --------------------------------------------------------------------------------

    private fun focusPane(i: Int) {
        if (i !in panes.indices) return
        active = i
        applyActive()
        requestFocus()
    }

    private fun applyActive() {
        panes.forEachIndexed { i, p ->
            p.setActive(i == active && panes.size > 1)
            p.setMuted(AudioFocus.mutedFor(i, active))
        }
    }

    private fun refreshLabels() {
        aspectButton.setText(
            when (aspect) {
                AspectMode.FIT -> R.string.bp_aspect_fit
                AspectMode.FILL -> R.string.bp_aspect_fill
                AspectMode.ZOOM -> R.string.bp_aspect_zoom
                AspectMode.STRETCH -> R.string.bp_aspect_stretch
                AspectMode.ORIGINAL -> R.string.bp_aspect_original
            }
        )
        splitButton.setText(if (split == SplitMode.FULL) R.string.bp_split_full else R.string.bp_split_halves)
        val multi = split != SplitMode.FULL
        swapButton.visibility = if (multi) VISIBLE else GONE
        fullButton.visibility = if (multi) VISIBLE else GONE
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(e)
        showBar()
        val inBar = bar.hasFocus()
        when (e.keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                if (inBar) { requestFocus() } else host.onExit()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { active().togglePlay(); return true }
        }
        if (inBar) {
            if (e.keyCode == KeyEvent.KEYCODE_DPAD_UP) { requestFocus(); return true }
            return super.dispatchKeyEvent(e)
        }
        if (!hasFocus()) return super.dispatchKeyEvent(e)
        when (e.keyCode) {
            // Right to left: pane 1 is on the right, so RIGHT reaches pane 1 and LEFT reaches pane 2.
            KeyEvent.KEYCODE_DPAD_RIGHT -> { if (panes.size > 1) focusPane(0); return true }
            KeyEvent.KEYCODE_DPAD_LEFT -> { if (panes.size > 1) focusPane(1); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { bar.visibility = VISIBLE; playButton.requestFocus(); return true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (active().content == PanePlayerView.Content.EMPTY) host.onPickRequested(active) else active().togglePlay()
                return true
            }
        }
        return super.dispatchKeyEvent(e)
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(hideBar)
        release()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val BAR_HIDE_MS = 3000L
    }
}
