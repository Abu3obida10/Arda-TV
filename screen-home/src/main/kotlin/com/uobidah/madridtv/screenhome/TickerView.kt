package com.uobidah.madridtv.screenhome

import android.animation.Keyframe
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.uobidah.madridtv.designkit.dp

/**
 * The news band: one line of text that scrolls, a red tag on the right, no source named anywhere.
 * An empty list draws the empty band and nothing else. A line that fits stands still; a longer one scrolls
 * from the right edge toward the left at a steady speed while the view is on screen.
 */
class TickerView(context: Context) : FrameLayout(context) {
    private val track = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; layoutDirection = LAYOUT_DIRECTION_RTL }
    private val viewport = FrameLayout(context).apply { clipChildren = true; clipToPadding = true }
    private var anim: ValueAnimator? = null
    private var plan: BandPlan? = null
    private var overflow = 0
    /** The عاجل tag, kept so a test can prove the band's line ends clear of it instead of under it. */
    private var tagView: View? = null
    /** What the band is showing now, so its scroll position can be recognised again after a rebind or a new view. */
    private var signature: String? = null

    init { layoutDirection = LAYOUT_DIRECTION_LTR; HV.clip(this) }

    fun bind(entries: List<TickerEntry>, skin: HomeSkin, wDp: Float = 1218f, stale: Boolean = false, ageMs: Long? = null) {
        val W = wDp
        stop()
        removeAllViews(); viewport.removeAllViews(); track.removeAllViews()
        val c = context
        background = HV.round(HV.withAlpha(skin.card, 0.85f), 14f, c, HV.withAlpha(skin.cardStroke, 0.5f))
        if (entries.isEmpty()) return
        val tagW = 64f
        val tag = HV.text(c, HomeText.TICKER_URGENT, 11f, skin.onLive, bold = true)
        tag.background = HV.round(skin.live, 10f, c)
        HV.put(this, tag, W - 8f - tagW, 8f, tagW, H - 16f)
        tagView = tag
        // A strip that has not refreshed in its own interval says how old it is, in the band, before the urgent tag: old
        // headlines with no age are worse than an empty band, and the reading is written here with ASCII digits.
        val noteW = 150f
        // The line ends a clear gap short of the tag: at 8 units the first headline's cut edge sat right against the
        // badge and read as the badge eating the words.
        val vpW = if (stale) W - 8f - tagW - TAG_GAP - 12f - noteW - 8f else W - 8f - tagW - TAG_GAP - 12f
        if (stale) {
            val note = HV.text(c, HomeText.STALE + " " + agoText(ageMs), 11f, skin.inkSoft, false)
            HV.put(this, note, 12f + vpW + 8f, 0f, noteW, H)
        }
        HV.put(this, viewport, 12f, 0f, vpW, H)
        // A child wider than its parent is only cut at the parent's box when a clip rect says so.
        viewport.clipBounds = android.graphics.Rect(0, 0, c.dp(vpW), c.dp(H))
        entries.forEachIndexed { i, e ->
            if (i > 0) track.addView(dot(skin), LinearLayout.LayoutParams(c.dp(6f), c.dp(6f)).apply { marginStart = c.dp(14f); marginEnd = c.dp(14f) })
            when (e) {
                is TickerEntry.Headline -> track.addView(t(e.title, skin.ink, true))
                is TickerEntry.Match -> {
                    e.league?.let { track.addView(t(it, skin.accentSoft, false), gap()) }
                    track.addView(t(e.home, skin.ink, true), gap())
                    if (e.homeScore != null && e.awayScore != null) {
                        track.addView(t(e.homeScore.toString(), if (e.live) skin.liveText else skin.accentSoft, true, display = true), gap(6f))
                        track.addView(t("-", skin.inkSoft, false), gap(6f))
                        track.addView(t(e.awayScore.toString(), if (e.live) skin.liveText else skin.accentSoft, true, display = true), gap(6f))
                    } else track.addView(t("-", skin.inkSoft, false), gap())
                    track.addView(t(e.away, skin.ink, true), gap())
                    track.addView(t(e.status, if (e.live) skin.liveText else skin.inkSoft, false), gap(10f))
                }
            }
        }
        track.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED), View.MeasureSpec.makeMeasureSpec(c.dp(H), View.MeasureSpec.EXACTLY))
        val tw = track.measuredWidth
        val vw = c.dp(vpW)
        overflow = (tw - vw).coerceAtLeast(0)
        // The line starts at the right edge (reading start). If it fits it stays there.
        viewport.addView(track, LayoutParams(tw, c.dp(H), Gravity.RIGHT or Gravity.TOP).apply { })
        track.layoutDirection = LAYOUT_DIRECTION_RTL
        signature = signatureOf(entries)
        if (overflow > 0) track.translationX = TickerState.take(signature!!).coerceIn(0f, overflow.toFloat())
        // A line longer than the band has to end somewhere, and a hard clip slices whichever letter sits at the edge.
        // Its ends dissolve into the band instead: 26dp that no glyph is ever drawn in, then a 26dp fade of the band's
        // own colour. A line that fits draws neither, so its first glyph is never dimmed.
        if (overflow > 0) {
            val band = over(skin.card, 0.85f, skin.bgBottom)
            HV.put(this, cap(c, band), 12f, 6f, CLEAR, H - 12f)
            HV.put(this, fade(c, band, opaqueFirst = true), 12f + CLEAR, 6f, FADE, H - 12f)
            HV.put(this, fade(c, band, opaqueFirst = false), 12f + vpW - CLEAR - FADE, 6f, FADE, H - 12f)
            HV.put(this, cap(c, band), 12f + vpW - CLEAR, 6f, CLEAR, H - 12f)
        }
        // Built here, not in onAttachedToWindow, so the cycle exists before the view is in a window and a test can drive it.
        arm(overflow.toFloat())
    }

    private fun cap(c: Context, band: Int): View = View(c).apply { setBackgroundColor(band) }

    private fun fade(c: Context, band: Int, opaqueFirst: Boolean): View {
        val colors = if (opaqueFirst) intArrayOf(band, HV.withAlpha(band, 0f)) else intArrayOf(HV.withAlpha(band, 0f), band)
        return View(c).apply {
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, colors)
        }
    }

    /** [fg] painted at alpha [fa] over an opaque [bg]. */
    private fun over(fg: Int, fa: Float, bg: Int): Int {
        fun ch(sh: Int) = (((fg shr sh) and 0xFF) * fa + ((bg shr sh) and 0xFF) * (1f - fa)).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun gap(dp: Float = 8f) = LinearLayout.LayoutParams(-2, -2).apply { marginStart = context.dp(dp) }

    private fun t(s: String, color: Int, bold: Boolean, display: Boolean = false) =
        HV.text(context, s, 12f, color, bold = bold, gravity = Gravity.CENTER, display = display, floorSp = 9f)

    /** The age as a person reads it, written here rather than by a locale: minutes under an hour, hours above it. */
    private fun agoText(ms: Long?): String {
        val minutes = ((ms ?: 0L) / 60_000L).coerceAtLeast(0L)
        return if (minutes < 60L) minutes.toString() + " " + HomeText.MINUTE_WORD
        else (minutes / 60L).toString() + " " + HomeText.HOUR_WORD
    }

    private fun dot(skin: HomeSkin): View = View(context).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(skin.accent) } }

    /** The position the band is scrolled to, and a way to set it, so a test can prove a rebind keeps its place. */
    internal fun positionForTest(): Float = track.translationX
    internal fun seekForTest(px: Float) { track.translationX = px }
    /** The cycle the band built for its current line, and the animation itself, so a test can drive the clock by hand. */
    internal fun planForTest(): BandPlan? = plan
    internal fun animationForTest(): ValueAnimator? = anim
    internal fun tagForTest(): View? = tagView
    /** How far the line has to travel to be read to its end: zero when it fits the band. */
    internal fun overflowForTest(): Float = overflow.toFloat()
    internal fun viewportForTest(): View = viewport

    /** True when the line is longer than the band and so scrolls. */
    val scrolls: Boolean get() = overflow > 0

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (overflow <= 0) return
        // A view detached and attached again lost its animation with the window: build the cycle again rather than leave
        // a band that never moves.
        if (anim == null) arm(overflow.toFloat())
        runBand()
    }

    /** Starts the cycle where the strip had left it: a return to the home must not send him to the start of the line. */
    private fun runBand() {
        val a = anim ?: return
        val p = plan ?: return
        if (a.isStarted) return
        a.start()
        val from = TickerState.take(signature.orEmpty())
        if (from > 0f) a.currentPlayTime = p.resumeAt(from, overflow.toFloat()).coerceIn(0L, p.totalMs)
    }

    /**
     * One cycle of the band: hold the start, scroll at 60 dp a second, hold the end, then start again. The holds are what
     * lets the first headline be read from its beginning - without them the line is already moving when the band appears,
     * so the start of the first headline is only ever seen cut off at the band's edge, beside the عاجل tag.
     */
    internal class BandPlan(val holdMs: Long, val scrollMs: Long) {
        val totalMs: Long get() = holdMs * 2 + scrollMs
        /** Where the scroll begins and ends in the cycle, as the fractions the keyframes are set at. */
        val scrollFrom: Float get() = holdMs.toFloat() / totalMs
        val scrollTo: Float get() = (holdMs + scrollMs).toFloat() / totalMs
        /** The play position that puts the line back where it had got to, [from] units into the scroll. */
        fun resumeAt(from: Float, dist: Float): Long = holdMs + (from / dist * scrollMs).toLong()
    }

    /** Builds the cycle for [dist] units of overflow. Built on bind; started when the view is attached. */
    private fun arm(dist: Float) {
        anim?.cancel(); anim = null; plan = null
        if (dist <= 0f) return
        val p = BandPlan(HOLD_MS, (dist / (60f * context.resources.displayMetrics.density) * 1000f).toLong().coerceAtLeast(1000L))
        plan = p
        val frames = PropertyValuesHolder.ofKeyframe(
            "band",
            Keyframe.ofFloat(0f, 0f),
            Keyframe.ofFloat(p.scrollFrom, 0f),
            Keyframe.ofFloat(p.scrollTo, dist),
            Keyframe.ofFloat(1f, dist)
        )
        anim = ValueAnimator().apply {
            setValues(frames)
            duration = p.totalMs
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            addUpdateListener { track.translationX = it.animatedValue as Float }
        }
        // A rebind on a view that is already in the window has no attach to start it.
        if (isAttachedToWindow) runBand()
    }

    override fun onDetachedFromWindow() { stop(); super.onDetachedFromWindow() }

    private fun stop() {
        // Save before the animation goes: a rebind and a detached view both come through here.
        signature?.let { sig -> if (overflow > 0) TickerState.save(sig, track.translationX) }
        anim?.cancel(); anim = null
    }

    /** What the band is showing, in one string: the same band keeps its place, a new one starts at the beginning. */
    private fun signatureOf(entries: List<TickerEntry>): String = entries.joinToString("\u0001") { e ->
        when (e) {
            is TickerEntry.Headline -> "H" + e.title
            is TickerEntry.Match -> "M" + e.home + "|" + e.away + "|" + e.status + "|" + e.homeScore + "|" + e.awayScore
        }
    }

    companion object {
        const val H = 50f
        /** How long the line holds at the start and at the end of each cycle: long enough to read the first words. */
        const val HOLD_MS = 1600L
        /** The gap between the line's clipping edge and the عاجل tag. */
        const val TAG_GAP = 14f
        /** The width at each end of the line that no glyph is ever drawn in, so no letter is ever sliced. */
        const val CLEAR = 26f
        /** The dissolve after [CLEAR], in the band's own colour. */
        const val FADE = 26f
    }
}

/**
 * Where the band had scrolled to, kept for the process rather than for a view instance. The router builds a new home on
 * every return to HOME, so a position held by the view would be lost each time he came back from another screen.
 */
object TickerState {
    private var signature: String? = null
    private var offset: Float = 0f

    @Synchronized fun save(sig: String, px: Float) { signature = sig; offset = px.coerceAtLeast(0f) }

    /** The saved position when the same band is coming back, 0 when it is a different one. */
    @Synchronized fun take(sig: String): Float = if (sig == signature) offset else 0f
}
