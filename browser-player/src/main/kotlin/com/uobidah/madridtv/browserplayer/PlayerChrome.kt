package com.uobidah.madridtv.browserplayer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.util.TypedValue
import android.widget.TextView
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.designkit.dp

/**
 * The approved control surface, built to the designer's pictures at 1559 and 1280.
 *
 * Numbers below are measured off those renders at 2560x1183 (1559dp) and divided by 1.642:
 *   play disc 60dp at 40dp from the right edge, 70dp from the bottom; the two 10-second discs 44dp;
 *   left cluster icons 25dp on a 49dp pitch starting 41dp in; seek track from 190dp to 961dp, 5dp thick;
 *   time 11sp at 24dp; title 32sp with an 11sp meta line under it; live pill 21dp high.
 *
 * Layout, right to left: the title block with its live pill, the seek row under it, then the control row: four
 * controls on the left and the transport on the right with play at the far right where his eye lands first.
 */
internal class PlayerChrome(context: Context, private val act: Actions) : FrameLayout(context) {

    interface Actions {
        fun onPlayPause()
        fun onSkipBack()
        fun onSkipForward()
        fun onRewind()
        fun onForward()
        fun onSeekTo(positionMs: Long)
        fun onSubtitles()
        fun onOptions()
        fun onSplit()
        fun onDisplay()
        fun onAspect()
        fun onMute()
        fun onClose()
        fun onSwap()
    }

    private val d = resources.displayMetrics.density
    private fun dp(v: Float) = (v * d).toInt()

    /** One scrim under the controls so the row is legible over a bright pitch. */
    private val scrim = View(context).apply {
        background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(
            BrowserTheme.scrimStrong, BrowserTheme.scrim, android.graphics.Color.TRANSPARENT
        ))
    }

    val titleView = TextView(context).apply {
        BrowserTheme.styleText(this, Type.TITLE)
        setTextColor(Palette.textPrimary)
        typeface = com.uobidah.madridtv.designkit.Kufi.bold(context)
        textSize = 32f
        maxLines = 1
        gravity = Gravity.CENTER_VERTICAL
    }
    val metaView = TextView(context).apply {
        BrowserTheme.styleText(this, Type.CAPTION)
        setTextColor(Palette.textSecondary)
        maxLines = 1
    }
    private val livePill = TextView(context).apply {
        BrowserTheme.styleText(this, Type.CAPTION)
        setTextColor(Palette.textPrimary)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            setColor(Palette.live)
            cornerRadius = dp(11f).toFloat()
        }
        val p = dp(9f)
        setPadding(p * 2, p / 2, p * 2, p / 2)
        visibility = GONE
    }
    private val titleRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutDirection = LAYOUT_DIRECTION_LTR // children added reversed: the pill sits at the left end
        gravity = Gravity.CENTER_VERTICAL
    }
    private val titleBlock = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.END
        addView(titleRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        titleRow.addView(titleView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        addView(metaView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4f) })
    }

    val timeView = TextView(context).apply {
        BrowserTheme.styleText(this, Type.CAPTION)
        setTextColor(Palette.textPrimary)
        maxLines = 1
        gravity = Gravity.CENTER_VERTICAL
        textDirection = TEXT_DIRECTION_LTR
    }
    val seek = SeekLine(context) { ms -> act.onSeekTo(ms) }
    private val seekRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutDirection = LAYOUT_DIRECTION_LTR
        gravity = Gravity.CENTER_VERTICAL
        addView(timeView, LinearLayout.LayoutParams(dp(120f), LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(46f) })
        addView(seek, LinearLayout.LayoutParams(0, dp(48f), 1f))
    }

    /** Shown only while the seek track holds the focus, in the designer's words. */
    private val hint = TextView(context).apply {
        BrowserTheme.styleText(this, Type.CAPTION)
        setTextColor(Palette.textSecondary)
        text = context.getString(R.string.bp_seek_hint)
        layoutDirection = LAYOUT_DIRECTION_RTL
        gravity = Gravity.END
        visibility = GONE
    }

    val aspectButton = chip(R.drawable.bp_ic_aspect, R.string.bp_aspect_fill, BrowserTheme.ChipShape.PLAIN) { act.onAspect() }
    private val volumeButton = chip(R.drawable.bp_ic_volume, R.string.bp_mute, BrowserTheme.ChipShape.PLAIN) { act.onMute() }
    val displayButton = chip(R.drawable.bp_ic_full, R.string.bp_display_full, BrowserTheme.ChipShape.PLAIN) { act.onDisplay() }
    val optionsButton = chip(R.drawable.bp_ic_options, R.string.bp_options, BrowserTheme.ChipShape.PLAIN) { act.onOptions() }
    // Hidden from the bar but kept as stops: the design has no close, subtitles or split control, and the features
    // they reach live on BACK and in the panel. They stay GONE so nothing is silently lost.
    val closeButton = chip(R.drawable.bp_ic_close, R.string.bp_close, BrowserTheme.ChipShape.CIRCLE) { act.onClose() }.apply { visibility = GONE }
    val subtitlesButton = chip(R.drawable.bp_ic_subtitles, R.string.bp_subtitles, BrowserTheme.ChipShape.PILL) { act.onSubtitles() }.apply { visibility = GONE }
    val splitButton = chip(R.drawable.bp_ic_split, R.string.bp_split_halves, BrowserTheme.ChipShape.PLAIN) { act.onSplit() }.apply { visibility = GONE }
    // Swap is a split-only control: in one pane there is nothing to swap, so it is not drawn.
    val swapButton = chip(R.drawable.bp_ic_swap, R.string.bp_swap_panes, BrowserTheme.ChipShape.PLAIN) { act.onSwap() }.apply { visibility = GONE }

    val skipBackButton = chip(R.drawable.bp_ic_prev, R.string.bp_prev_stream, BrowserTheme.ChipShape.PLAIN) { act.onSkipBack() }
    val skipForwardButton = chip(R.drawable.bp_ic_next, R.string.bp_next_stream, BrowserTheme.ChipShape.PLAIN) { act.onSkipForward() }
    private fun ten(label: Int, click: () -> Unit) = Button(context).apply {
        text = "10"
        contentDescription = context.getString(label)
        isFocusable = true
        setTextColor(Palette.textPrimary)
        typeface = com.uobidah.madridtv.designkit.Kufi.medium(context)
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, com.uobidah.madridtv.designkit.Type.MIN)
        setBackground(BrowserTheme.rowBackground(context))
        setOnClickListener { click() }
        setOnFocusChangeListener { v, focused ->
            if (focused) remembered = v
            val s = if (focused) 1.06f else 1f
            v.animate().scaleX(s).scaleY(s).setDuration(120).start()
        }
    }
    val back10Button = ten(R.string.bp_skip_back) { act.onRewind() }
    val forward10Button = ten(R.string.bp_skip_forward) { act.onForward() }
    val playButton = chip(R.drawable.bp_ic_play, R.string.bp_play_pause, BrowserTheme.ChipShape.CIRCLE, primary = true) { act.onPlayPause() }

    private val leftCluster = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutDirection = LAYOUT_DIRECTION_LTR
        gravity = Gravity.CENTER_VERTICAL
        for (b in listOf(aspectButton, volumeButton, displayButton, optionsButton, swapButton))
            addView(b, LinearLayout.LayoutParams(dp(40f), dp(40f)).apply { marginEnd = dp(14f) })
    }
    private val rightCluster = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutDirection = LAYOUT_DIRECTION_LTR
        gravity = Gravity.CENTER_VERTICAL
        addView(skipBackButton, LinearLayout.LayoutParams(dp(34f), dp(34f)).apply { marginEnd = dp(18f) })
        addView(skipForwardButton, LinearLayout.LayoutParams(dp(34f), dp(34f)).apply { marginEnd = dp(18f) })
        addView(back10Button, LinearLayout.LayoutParams(dp(44f), dp(44f)).apply { marginEnd = dp(14f) })
        addView(forward10Button, LinearLayout.LayoutParams(dp(44f), dp(44f)).apply { marginEnd = dp(20f) })
        addView(playButton, LinearLayout.LayoutParams(dp(60f), dp(60f)))
    }
    private val controlRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutDirection = LAYOUT_DIRECTION_LTR
        gravity = Gravity.CENTER_VERTICAL
        addView(leftCluster, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(rightCluster, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private val groups: List<List<View>> = listOf(
        listOf(titleView),
        listOf(seek),
        listOf(aspectButton, volumeButton, displayButton, optionsButton, swapButton),
        listOf(skipBackButton, skipForwardButton, back10Button, forward10Button, playButton),
    )
    /** The frame's scale, as a multiplier on the design's dp numbers. */
    private var k = 1f

    /** Text sizes as they were styled, so a second pass multiplies the base rather than the last result. */
    private val baseType = ArrayList<Pair<TextView, Float>>()

    private var remembered: View? = null

    private var baseMeta: String? = null
    private var paneLabel: String? = null
    /** Its own element at the bar's left end, used only when the meta line has no room for the pane label. */
    val paneLabelView = TextView(context).apply {
        layoutDirection = LAYOUT_DIRECTION_RTL
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        BrowserTheme.styleText(this, Type.LABEL, Palette.textSecondary)
        visibility = GONE
    }

    init {
        visibility = GONE
        addView(scrim, LayoutParams(LayoutParams.MATCH_PARENT, dp(330f), Gravity.BOTTOM))
        addView(titleBlock, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.BOTTOM))
        addView(hint, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        addView(seekRow, LayoutParams(LayoutParams.MATCH_PARENT, dp(48f), Gravity.BOTTOM))
        addView(controlRow, LayoutParams(LayoutParams.MATCH_PARENT, dp(60f), Gravity.BOTTOM))
        addView(paneLabelView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.BOTTOM))
        listOf(titleView, metaView, timeView, hint, livePill, paneLabelView).forEach { rememberType(it) }
        applyGeometry()
        seek.onFocusChangeListener = View.OnFocusChangeListener { v, f ->
            hint.visibility = if (f) VISIBLE else GONE
            if (f) remembered = v
        }
    }

    private fun chip(icon: Int, label: Int, shape: BrowserTheme.ChipShape, primary: Boolean = false, click: () -> Unit) = Button(context).apply {
        setText("")
        contentDescription = context.getString(label)
        isFocusable = true
        setOnClickListener { click() }
        if (primary) BrowserTheme.stylePrimary(this, icon) else BrowserTheme.styleChipShape(this, icon, shape)
        setOnFocusChangeListener { v, focused ->
            if (focused) remembered = v
            val s = if (focused) 1.06f else 1f
            v.animate().scaleX(s).scaleY(s).setDuration(120).start()
        }
    }

    fun focusPath(): List<View> = groups.flatten().filter { it.visibility == VISIBLE && it.isFocusable }

    fun clusterOf(v: View): Int = groups.indexOfFirst { it.contains(v) }

    /** The frame y of the chrome's top edge, so a panel can sit above it without guessing. 0 until laid out. */
    fun contentTop(): Int = seekRow.top

    /** True while the seek line holds the focus, which keeps the chrome on screen. */
    fun seekHasFocus(): Boolean = seek.hasFocus()

    /** The seek line's height is part of the geometry pass, not a value chosen when it was built. */
    private fun SeekLine.setChildHeight(height: Int) {
        (layoutParams as? LinearLayout.LayoutParams)?.let { it.height = height; layoutParams = it }
    }

    fun focusTarget(): View? {
        val path = focusPath()
        if (path.isEmpty()) return null
        val last = remembered
        if (last != null && path.contains(last)) return last
        if (last != null) groups.firstOrNull { it.contains(last) }?.firstOrNull { path.contains(it) }?.let { return it }
        return path.firstOrNull { it === playButton } ?: path.first()
    }

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        super.onSizeChanged(w, h, oldW, oldH)
        // One scale for the whole player, taken from the frame rather than from dp.
        FrameScale.update(h, resources.displayMetrics.density)
        k = FrameScale.factor
        applyGeometry()
        // The pane label's home depends on how wide the frame is, so a size change decides it again.
        applyMeta()
    }

    private fun rememberType(v: TextView) {
        baseType += v to v.textSize
    }

    private fun px(value: Float): Int = (context.dp(value) * k).toInt()

    /**
     * Every measurement in one place, applied from the size the chrome was actually given. The numbers are the
     * designer's, taken from a 2560x1183 render, and the factor is the frame height against that render's height, so
     * the chrome is the same picture on a 720-tall panel and on a 1183-tall one. Base values are kept, so repeated
     * passes never compound.
     */
    private fun applyGeometry() {
        scrim.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, px(330f), Gravity.BOTTOM)
        titleBlock.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.BOTTOM).apply {
            marginEnd = px(40f); bottomMargin = px(150f)
        }
        hint.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
            marginStart = px(190f); marginEnd = px(40f); bottomMargin = px(132f)
        }
        paneLabelView.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.BOTTOM).apply {
            marginStart = px(41f); bottomMargin = px(150f)
        }
        seekRow.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, px(48f), Gravity.BOTTOM).apply {
            marginStart = px(24f); marginEnd = px(24f); bottomMargin = px(100f)
        }
        controlRow.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, px(60f), Gravity.BOTTOM).apply {
            marginStart = px(41f); marginEnd = px(40f); bottomMargin = px(40f)
        }
        seek.setChildHeight(px(48f))
        // The buttons are part of the same picture, so their sizes and gaps are in the same pass.
        for (b in listOf(aspectButton, volumeButton, displayButton, optionsButton, swapButton))
            b.layoutParams = LinearLayout.LayoutParams(px(40f), px(40f)).apply { marginEnd = px(14f) }
        skipBackButton.layoutParams = LinearLayout.LayoutParams(px(34f), px(34f)).apply { marginEnd = px(18f) }
        skipForwardButton.layoutParams = LinearLayout.LayoutParams(px(34f), px(34f)).apply { marginEnd = px(18f) }
        back10Button.layoutParams = LinearLayout.LayoutParams(px(44f), px(44f)).apply { marginEnd = px(14f) }
        forward10Button.layoutParams = LinearLayout.LayoutParams(px(44f), px(44f)).apply { marginEnd = px(20f) }
        playButton.layoutParams = LinearLayout.LayoutParams(px(60f), px(60f))
        for ((view, base) in baseType) view.setTextSize(TypedValue.COMPLEX_UNIT_PX, base * k)
    }

    fun restoreFocus(): View? {
        val target = focusTarget() ?: return null
        if (target !== remembered) target.requestFocus()
        return target
    }

    fun logicalControls(): List<View> = groups.flatten()

    fun buttons(): List<Button> = logicalControls().filterIsInstance<Button>()

    fun setTitle(text: String?) {
        titleView.text = text ?: ""
        titleView.visibility = if (text.isNullOrBlank()) GONE else VISIBLE
    }

    fun setMeta(text: String?) {
        baseMeta = text
        applyMeta()
    }

    /** The pane the controls are on. Appended to the meta when it fits, drawn as its own element when it does not. */
    fun setPaneLabel(text: String?) {
        paneLabel = text
        applyMeta()
    }

    fun setSwapVisible(on: Boolean) { swapButton.visibility = if (on) VISIBLE else GONE }

    /**
     * The competition name is what he reads to know which match he is watching, so it is never the thing that gets
     * truncated: the pane label moves to its own element instead, at the bar's left end.
     */
    private fun applyMeta() {
        val base = baseMeta ?: ""
        val label = paneLabel
        if (label.isNullOrBlank()) {
            metaView.text = base
            metaView.visibility = if (base.isBlank()) GONE else VISIBLE
            paneLabelView.visibility = GONE
            return
        }
        val joined = if (base.isBlank()) label else base + " \u00b7 " + label
        // Before layout there is no width to measure against, so the label stays on the meta line and the size
        // change pass decides again.
        val room = if (width <= 0) Int.MAX_VALUE else (width - px(80f)).coerceAtLeast(0)
        metaView.maxWidth = if (room == Int.MAX_VALUE) Int.MAX_VALUE else room
        if (metaView.paint.measureText(joined) <= room) {
            metaView.text = joined
            metaView.visibility = VISIBLE
            paneLabelView.visibility = GONE
        } else {
            metaView.text = base
            metaView.visibility = if (base.isBlank()) GONE else VISIBLE
            paneLabelView.text = label
            paneLabelView.visibility = VISIBLE
        }
    }

    /** Harness hook: an unattached tree cannot take focus, so a render asks for the ring to be drawn. */
    internal fun showFocusForTest(v: View) {
        (v.background as? android.graphics.drawable.StateListDrawable)
            ?.setState(intArrayOf(android.R.attr.state_focused))
        v.scaleX = 1.06f
        v.scaleY = 1.06f
    }

    /** The live pill carries the minute when the stream says it; a film shows no pill at all. */
    fun setLive(live: Boolean, minute: String?) {
        if (!live) { livePill.visibility = GONE; return }
        livePill.text = context.getString(R.string.bp_live) + (minute?.let { " · $it" } ?: "")
        livePill.visibility = VISIBLE
        if (livePill.parent == null) {
            titleRow.addView(livePill, 0, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(14f) })
        }
    }

    fun setState(state: PlaybackState) {
        playButton.setCompoundDrawablesRelativeWithIntrinsicBounds(
            if (state.playing) R.drawable.bp_ic_pause else R.drawable.bp_ic_play, 0, 0, 0
        )
        val seekable = !state.live && state.durationMs > 0
        seek.visibility = if (seekable) VISIBLE else GONE
        back10Button.visibility = if (seekable) VISIBLE else GONE
        forward10Button.visibility = if (seekable) VISIBLE else GONE
        timeView.visibility = if (seekable) VISIBLE else GONE
        timeView.text = when {
            state.durationMs > 0 -> clock(state.positionMs) + " / " + clock(state.durationMs)
            else -> ""
        }
        if (seekable) seek.setProgress(state.positionMs, state.durationMs)
        setLive(state.live, null)
    }

    fun setSplit(mode: SplitMode) {
        splitButton.contentDescription = context.getString(
            if (mode == SplitMode.FULL) R.string.bp_split_to_halves else R.string.bp_split_to_full
        )
    }

    fun setDisplay(d: PlayerDisplay) {
        displayButton.setCompoundDrawablesRelativeWithIntrinsicBounds(
            when (d) {
                PlayerDisplay.FULL -> R.drawable.bp_ic_window
                PlayerDisplay.WINDOW -> R.drawable.bp_ic_tile
                PlayerDisplay.TILE -> R.drawable.bp_ic_full
            }, 0, 0, 0
        )
        displayButton.contentDescription = context.getString(
            when (d) {
                PlayerDisplay.FULL -> R.string.bp_to_window
                PlayerDisplay.WINDOW -> R.string.bp_to_tile
                PlayerDisplay.TILE -> R.string.bp_to_full
            }
        )
    }

    fun setAspectLabel(mode: AspectMode) { aspectButton.contentDescription = context.getString(aspectName(mode)) }

    fun setMuted(muted: Boolean) {
        volumeButton.setCompoundDrawablesRelativeWithIntrinsicBounds(
            if (muted) R.drawable.bp_ic_volume_off else R.drawable.bp_ic_volume, 0, 0, 0
        )
    }

    fun clock(ms: Long): String {
        val total = (ms.coerceAtLeast(0) / 1000).toInt()
        val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%d:%02d", m, s)
    }

    companion object {
        /** The name the viewer reads over the picture: plain Arabic, no menu prefix. */
        fun aspectName(mode: AspectMode): Int = when (mode) {
            AspectMode.FILL -> R.string.bp_mode_fill
            AspectMode.FIT -> R.string.bp_mode_fit
            else -> R.string.bp_mode_stretch
        }
    }
}

internal class SeekLine(context: Context, private val onSeekTo: (Long) -> Unit) : View(context) {

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Palette.stroke }
    private val played = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Palette.focus }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Palette.gold200 }
    private val rect = RectF()
    private var positionMs = 0L
    private var durationMs = 0L

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        // A View with no onMeasure answers AT_MOST with the whole height it was offered, which is how the seek row
        // grew to the height of the frame and pushed the title block and the track out of place.
        val w = if (MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED) context.dp(220f) else MeasureSpec.getSize(widthSpec)
        setMeasuredDimension(w, context.dp(48f))
    }

    init {
        isFocusable = true
        isClickable = true
        minimumWidth = context.dp(220f)
        minimumHeight = context.dp(48f)
        contentDescription = context.getString(R.string.bp_seek)
        setOnKeyListener { _, code, event ->
            if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            when (code) {
                KeyEvent.KEYCODE_DPAD_RIGHT -> { onSeekTo(positionMs + SKIP_MS); true }
                KeyEvent.KEYCODE_DPAD_LEFT -> { onSeekTo(positionMs - SKIP_MS); true }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { onSeekTo(positionMs); true }
                else -> false
            }
        }
    }

    fun setProgress(position: Long, duration: Long) {
        positionMs = position.coerceAtLeast(0)
        durationMs = duration.coerceAtLeast(0)
        invalidate()
    }

    fun fraction(): Float = if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val mid = h / 2f
        val inset = context.dp(12f) * FrameScale.factor
        val thick = context.dp(6f) * FrameScale.factor
        val l = inset
        val r = width - inset
        rect.set(l, mid - thick / 2, r, mid + thick / 2)
        canvas.drawRoundRect(rect, thick / 2, thick / 2, track)
        val f = fraction()
        if (f > 0f) {
            rect.set(l, mid - thick / 2, l + (r - l) * f, mid + thick / 2)
            canvas.drawRoundRect(rect, thick / 2, thick / 2, played)
        }
        // The dot sits at the end of the gold whether or not the line has focus: the design draws it always.
        val cx = l + (r - l) * f
        canvas.drawCircle(cx, mid, context.dp(9f).toFloat(), knob)
    }

    private companion object {
        const val SKIP_MS = 10_000L
    }
}
