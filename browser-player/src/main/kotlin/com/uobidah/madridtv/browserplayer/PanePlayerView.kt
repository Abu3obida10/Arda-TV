package com.uobidah.madridtv.browserplayer

import com.uobidah.madridtv.designkit.Type

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.SurfaceView
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.FrameLayout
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

    enum class Content { EMPTY, VIDEO, PAGE }

    var content: Content = Content.EMPTY
        private set

    private val surface = SurfaceView(context)
    private val placeholder = TextView(context).apply {
        BrowserTheme.styleText(this, Type.TITLE); gravity = Gravity.CENTER
        layoutDirection = LAYOUT_DIRECTION_RTL
    }
    private val spinner = ProgressBar(context)
    private val status = TextView(context).apply {
        BrowserTheme.styleText(this, Type.CAPTION); gravity = Gravity.CENTER
        setBackgroundColor(BrowserTheme.scrim)
        layoutDirection = LAYOUT_DIRECTION_RTL
        val p = (resources.displayMetrics.density * 6).toInt(); setPadding(p * 2, p, p * 2, p)
    }

    private var engine: PaneEngine? = null
    private var web: WebView? = null
    private var request: StreamRequest? = null
    private var videoW = 0
    private var videoH = 0
    private var aspect: AspectMode = AspectMode.FIT
    private var muted = false

    init {
        setBackgroundColor(android.graphics.Color.BLACK)
        isFocusable = false
        addView(surface, LayoutParams(-1, -1, Gravity.CENTER))
        addView(placeholder, LayoutParams(-2, -2, Gravity.CENTER))
        val sp = (resources.displayMetrics.density * 40).toInt()
        addView(spinner, LayoutParams(sp, sp, Gravity.CENTER))
        addView(status, LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        surface.visibility = GONE
        spinner.visibility = GONE
        status.visibility = GONE
        showEmpty()
    }

    /** Gold frame on the pane the D-pad controls, thin blue frame otherwise. */
    fun setActive(active: Boolean) {
        val d = (resources.displayMetrics.density * 3).toInt()
        background = GradientDrawable().apply {
            setColor(android.graphics.Color.BLACK)
            setStroke(if (active) d * 2 else d, if (active) BrowserTheme.accent else BrowserTheme.line)
        }
    }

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
                spinner.visibility = GONE
                showStatus(context.getString(if (unsupported) R.string.bp_unsupported else R.string.bp_failed))
            }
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
    }

    fun setMuted(m: Boolean) { muted = m; engine?.setMuted(m) }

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
    internal fun setVideoSizeForTest(w: Int, h: Int) { videoW = w; videoH = h; applyAspect() }

    private fun showStatus(text: String) {
        status.text = text
        status.visibility = VISIBLE
        status.postDelayed({ status.visibility = GONE }, 2500)
    }

    override fun onDetachedFromWindow() {
        stopVideo()
        destroyPage()
        super.onDetachedFromWindow()
    }

}
