package com.uobidah.madridtv.browserplayer

import com.uobidah.madridtv.designkit.Type

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.SurfaceView
import android.view.View
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/**
 * One pane: a video (SurfaceView + engine), a web page (WebView), or an honest empty state. A gold frame marks the
 * pane the D-pad controls. The surface is laid out by [AspectMode] and refits at once when the pane changes size.
 */
@SuppressLint("ViewConstructor")
class PanePlayerView(
    context: Context,
    var index: Int,
    private val engineFactory: () -> PaneEngine,
) : FrameLayout(context) {

    private var speed: Float = 1f

    enum class Content { EMPTY, VIDEO, PAGE }

    var content: Content = Content.EMPTY
        private set

    private val surface = SurfaceView(context)
    private val placeholder = TextView(context).apply {
        BrowserTheme.styleText(this, Type.TITLE); gravity = Gravity.CENTER
        layoutDirection = LAYOUT_DIRECTION_RTL
        // This is the one line that explains an empty screen, and the pane it sits in is a quarter of the window in
        // split and corner modes. It wraps to three lines and shrinks to the kit's floor instead of losing the end of
        // its sentence: a message cut in the middle of a word tells him less than no message at all.
        maxLines = 3
        setPadding(
            (resources.displayMetrics.density * 24).toInt(), 0,
            (resources.displayMetrics.density * 24).toInt(), 0
        )
        setAutoSizeTextTypeUniformWithConfiguration(
            Type.MIN.toInt(), Type.TITLE.toInt(), 1, android.util.TypedValue.COMPLEX_UNIT_SP
        )
    }
    private val spinner = ProgressBar(context)
    private val status = TextView(context).apply {
        BrowserTheme.styleText(this, Type.CAPTION); gravity = Gravity.CENTER
        setBackgroundColor(BrowserTheme.scrim)
        layoutDirection = LAYOUT_DIRECTION_RTL
        val p = (resources.displayMetrics.density * 6).toInt(); setPadding(p * 2, p, p * 2, p)
    }

    /** The failure state: a reason he can read, and one press that tries the same stream again. */
    private val errorText = TextView(context).apply {
        BrowserTheme.styleText(this, Type.BODY_L); gravity = Gravity.CENTER
        layoutDirection = LAYOUT_DIRECTION_RTL
        setTextColor(com.uobidah.madridtv.designkit.Palette.textPrimary)
    }
    private val retryButton = Button(context).apply {
        text = context.getString(R.string.bp_retry)
        contentDescription = context.getString(R.string.bp_retry)
        isFocusable = true
        isFocusableInTouchMode = true
        BrowserTheme.styleChipShape(this, R.drawable.bp_ic_retry, BrowserTheme.ChipShape.PILL)
        setTextColor(BrowserTheme.textOnAccent)
        setCompoundDrawablePadding((resources.displayMetrics.density * 6).toInt())
        setOnClickListener {
            hideError()
            engine?.retry()
        }
    }
    private val errorPanel = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        layoutDirection = LAYOUT_DIRECTION_RTL
        visibility = GONE
        val d = resources.displayMetrics.density
        val p = (d * 24).toInt()
        setPadding(p * 2, p, p * 2, p)
        background = GradientDrawable().apply {
            setColor(BrowserTheme.scrim)
            cornerRadius = d * 20f
        }
        addView(errorText)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER
            addView(retryButton)
        }
        val diagnosticsButton = Button(context).apply {
            text = context.getString(R.string.bp_diag)
            contentDescription = context.getString(R.string.bp_diag)
            isFocusable = true
            BrowserTheme.styleChipShape(this, R.drawable.bp_ic_options, BrowserTheme.ChipShape.PILL)
            setTextColor(BrowserTheme.textOnAccent)
            setCompoundDrawablePadding((resources.displayMetrics.density * 6).toInt())
            setOnClickListener { onDiagnosticsRequested?.invoke() }
        }
        row.addView(diagnosticsButton, LinearLayout.LayoutParams(-2, -2).apply { marginStart = (d * 12).toInt() })
        addView(row, LinearLayout.LayoutParams(-2, -2).apply { topMargin = (d * 16).toInt() })
    }

    /**
     * The pane's frame, drawn above the surface. A SurfaceView is a hole in the window, so a stroke on the pane's own
     * background disappears under the video whenever the picture fills the pane (FILL, STRETCH, and FILL is the
     * default). This view is the window side of the same frame, so the pane the D-pad is on is marked in every mode.
     */
    private val frameOverlay = View(context)

    /** One press from a dead pane reaches the diagnostics: the host opens its panel. */
    var onDiagnosticsRequested: (() -> Unit)? = null

    /** The stream's subtitle lines, its track lists and its clock, forwarded to the host view. */
    var onCues: ((List<String>) -> Unit)? = null
    var onTracks: ((PaneTracks) -> Unit)? = null
    var onState: ((PlaybackState) -> Unit)? = null

    private var engine: PaneEngine? = null
    private var web: WebView? = null
    private var request: StreamRequest? = null
    private var videoW = 0
    private var videoH = 0
    private var aspect: AspectMode = AspectMode.FIT
    private var muted = false
    private var framed = false

    init {
        setBackgroundColor(android.graphics.Color.BLACK)
        isFocusable = false
        addView(surface, LayoutParams(-1, -1, Gravity.CENTER))
        // Full width, so the two lines wrap inside the pane instead of being clipped by its edge.
        addView(placeholder, LayoutParams(-1, -2, Gravity.CENTER))
        val sp = (resources.displayMetrics.density * 40).toInt()
        addView(spinner, LayoutParams(sp, sp, Gravity.CENTER))
        addView(status, LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        addView(errorPanel, LayoutParams(-2, -2, Gravity.CENTER))
        addView(frameOverlay, LayoutParams(-1, -1))
        surface.visibility = GONE
        spinner.visibility = GONE
        status.visibility = GONE
        showEmpty()
    }

    /** Gold frame on the pane the D-pad controls, thin blue frame otherwise. */
    fun setActive(active: Boolean) {
        val d = (resources.displayMetrics.density * 3).toInt()
        val stroke = if (active) d * 2 else d
        val color = if (active) BrowserTheme.accent else BrowserTheme.line
        background = GradientDrawable().apply {
            setColor(android.graphics.Color.BLACK)
            setStroke(stroke, color)
        }
        // The same stroke again, this time on the view that sits above the surface.
        frameOverlay.background = GradientDrawable().apply {
            setColor(android.graphics.Color.TRANSPARENT)
            setStroke(stroke, color)
        }
        frameOverlay.visibility = if (framed) VISIBLE else GONE
    }

    /** Split draws a frame on both panes; one pane draws none, because there is nothing to tell apart. */
    fun setFramed(on: Boolean) {
        framed = on
        frameOverlay.visibility = if (on) VISIBLE else GONE
    }

    /** Harness hook: the frame view, so a render can draw the window side above the picture. */
    fun frameViewForTest(): View = frameOverlay

    fun currentRequest(): StreamRequest? = request
    fun isPlaying(): Boolean = engine?.isPlaying == true

    /** No stream and no page: say so, and say how to get one. */
    fun showEmpty() {
        stopVideo()
        destroyPage()
        content = Content.EMPTY
        surface.visibility = GONE
        placeholder.text = context.getString(R.string.bp_no_stream) + "\n" + context.getString(R.string.bp_pick)
        placeholder.visibility = VISIBLE
    }

    fun playVideo(req: StreamRequest, mode: AspectMode) {
        destroyPage()
        stopVideo()
        hideError()
        placeholder.visibility = GONE
        content = Content.VIDEO
        request = req
        aspect = mode
        videoW = 0; videoH = 0
        surface.visibility = VISIBLE
        val e = engineFactory()
        e.listener = object : PaneEngine.Listener {
            override fun onBuffering(buffering: Boolean) { spinner.visibility = if (buffering) VISIBLE else GONE }
            override fun onVideoSize(width: Int, height: Int) { videoW = width; videoH = height; applyAspect() }
            override fun onRetrying(attempt: Int) { showStatus(context.getString(R.string.bp_retrying) + " ($attempt)") }
            override fun onFailed(unsupported: Boolean) {
                // No black pane and no dead end: a reason he can read, and a press that tries again.
                spinner.visibility = GONE
                status.visibility = GONE
                showError(unsupported)
            }

            override fun onTracks(tracks: PaneTracks) { onTracks?.invoke(tracks) }

            override fun onState(state: PlaybackState) {
                // A reconnect line stays up until the stream actually reports a state again.
                status.visibility = GONE
                onState?.invoke(state)
            }

            override fun onCues(lines: List<String>) { onCues?.invoke(lines) }
        }
        engine = e
        e.attach(surface)
        e.setMuted(muted)
        e.play(req)
        applyAspect()
    }

    fun stopVideo() {
        engine?.let { it.listener = null; it.attach(null); it.release() }
        engine = null
        request = null
        spinner.visibility = GONE
        status.visibility = GONE
        onCues?.invoke(emptyList())
    }

    // ---- the stream's own tracks and clock ---------------------------------------------------------------------

    fun tracks(): PaneTracks = engine?.tracks() ?: PaneTracks()
    fun selectText(id: String?) { engine?.selectText(id) }
    fun selectAudio(id: String?) { engine?.selectAudio(id) }
    fun selectVideo(id: String?) { engine?.selectVideo(id) }
    fun seekBy(deltaMs: Long) { engine?.seekBy(deltaMs) }
    fun seekTo(positionMs: Long) { engine?.seekTo(positionMs) }
    fun state(): PlaybackState = engine?.state ?: PlaybackState(playing = false)
    fun diagnostics(): PaneDiagnostics? = engine?.diagnostics()

    fun setMuted(m: Boolean) { muted = m; engine?.setMuted(m) }
    fun setSpeed(s: Float) { speed = s; engine?.setPlaybackSpeed(s) }

    fun togglePlay() { engine?.let { it.setPlaying(!it.isPlaying) } }

    /** Opens [url] in this pane. Streams the page reveals go to [onStream]; nothing else can start an app. */
    @SuppressLint("SetJavaScriptEnabled")
    fun loadPage(url: String, onStream: (StreamRequest) -> Unit) {
        if (!StreamUrl.allowedToLoad(url)) return
        stopVideo()
        placeholder.visibility = GONE
        surface.visibility = GONE
        content = Content.PAGE
        request = StreamRequest(url, StreamKind.MP4, null, null) // kind unused for pages
        val w = web ?: WebView(context).also { wv ->
            wv.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = true
                cacheMode = WebSettings.LOAD_DEFAULT
                setSupportMultipleWindows(false)
            }
            wv.webViewClient = PageClient(onStream)
            wv.isFocusable = true
            web = wv
        }
        if (w.parent == null) addView(w, LayoutParams(-1, -1))
        w.visibility = VISIBLE
        w.loadUrl(url)
    }

    fun pageView(): WebView? = if (content == Content.PAGE) web else null

    fun destroyPage() {
        web?.let { it.stopLoading(); removeView(it); it.destroy() }
        web = null
    }

    /** Lays the surface out by the current mode. */
    fun applyAspect() {
        if (content != Content.VIDEO) return
        val cw = width; val ch = height
        if (cw <= 0 || ch <= 0) { post { applyAspect() }; return }
        val (nw, nh) = AspectMode.targetSize(aspect, cw, ch, videoW, videoH)
        surface.layoutParams = LayoutParams(nw, nh, Gravity.CENTER)
    }

    fun setAspectMode(mode: AspectMode) { aspect = mode; applyAspect() }

    /** A pane that changed size (split switch) refits the video to the new pane at once. */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (content == Content.VIDEO && w > 0 && h > 0) applyAspect()
    }

    /** Where the video surface really sits after layout: left, top, right, bottom inside this pane. */
    fun surfaceBounds(): IntArray = intArrayOf(surface.left, surface.top, surface.right, surface.bottom)

    fun surfaceSize(): IntArray {
        val lp = surface.layoutParams
        return intArrayOf(lp?.width ?: -1, lp?.height ?: -1)
    }

    /** Test hook: pretend the decoder reported this video size. */
    /** Harness hook: no decoder runs in a render, so the test states the picture size the stream would report. */
    fun setVideoSizeForTest(w: Int, h: Int) { videoW = w; videoH = h; applyAspect() }

    private fun showStatus(text: String) {
        status.text = text
        status.visibility = VISIBLE
    }

    private fun showError(unsupported: Boolean) {
        errorText.text = context.getString(if (unsupported) R.string.bp_err_unsupported else R.string.bp_err_lost)
        errorPanel.visibility = VISIBLE
        retryButton.requestFocus()
    }

    private fun hideError() {
        errorPanel.visibility = GONE
    }

    /** Harness hooks: the failure state as the viewer sees it, and the one control that gets him out of it. */
    fun errorTextForTest(): String = if (errorPanel.visibility == VISIBLE) errorText.text.toString() else ""
    fun retryForTest() { retryButton.performClick() }
    fun errorVisibleForTest(): Boolean = errorPanel.visibility == VISIBLE

    override fun onDetachedFromWindow() {
        stopVideo()
        destroyPage()
        super.onDetachedFromWindow()
    }

}
