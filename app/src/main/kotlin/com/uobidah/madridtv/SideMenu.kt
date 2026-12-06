package com.uobidah.madridtv

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.uobidah.madridtv.designkit.CardView
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Space
import com.uobidah.madridtv.designkit.Stage
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.designkit.dp

/**
 * The side menu. It opens over the home and never pushes it aside: the panel is an overlay, so the home keeps its full
 * size underneath. The same three-lines button, or BACK, closes it; nothing else opens or closes it.
 *
 * Only rows that reach a real destination are shown. A row that closes the menu and does nothing is the complaint this
 * screen already earned once, so a destination that has no screen yet has no row.
 *
 * The blur: API 31+ blurs the home with a RenderEffect. His TV is Android 11, where RenderEffect does not exist, so
 * there the home is captured, downscaled hard and drawn back upscaled under the panel, with the scrim on top. That is a
 * cheap approximation of a blur, chosen for a 1GB box, and [lastCaptureMs] records what the capture cost.
 */
class SideMenu(context: Context, private val host: Host) : FrameLayout(context) {

    interface Host {
        fun openHisn()
        fun openAllMatches()
        fun openQuran()
        fun openPlayer()
        /** The channels of his own subscription: the screen that plays what the player was missing. */
        fun openChannels()
        /** Where a subscription is added. Without a source the channel screen has nothing to list. */
        fun openIptv()
    }

    /** The panel, exposed so a harness can measure it. */
    val panel = LinearLayout(context)
    /**
     * The panel is drawn on the kit's design surface - 720 units tall and as wide as the window's aspect asks - and
     * scaled with it, which is the surface the home lays out on too, so the menu and the home behind it agree at every
     * window shape. In raw dp it was a narrow strip on his 1080p TV - 360dp of a 3990dp-wide window - which reads as no
     * panel at all behind the blur. It used to sit on a stage that kept 1280 units of width and took its height from
     * the aspect, which drew the panel a fifth larger than the home it opens over.
     */
    private val stage = MenuStage(context)
    private val design = FrameLayout(context)
    private val scrim = View(context)
    private val blurLayer = ImageView(context)
    private val rows = ArrayList<CardView>()

    /** The view the blur is applied to while the menu is open: the home, never the menu itself. */
    private var behind: View? = null

    var isOpen: Boolean = false
        private set

    /** The row open() asks for focus, exposed so a harness can check the target by identity (the harness grants no window focus). */
    internal var focusTarget: View? = null
        private set

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        visibility = GONE
        blurLayer.visibility = GONE
        blurLayer.scaleType = ImageView.ScaleType.FIT_XY
        blurLayer.isFocusable = false
        addView(blurLayer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        scrim.setBackgroundColor(0x33000000)
        scrim.isFocusable = false
        addView(scrim, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        panel.orientation = LinearLayout.VERTICAL
        panel.layoutDirection = LAYOUT_DIRECTION_RTL
        panel.setBackgroundColor(Palette.bgRaise)
        panel.setPadding(context.dp(Space.L), context.dp(Space.XL), context.dp(Space.L), context.dp(Space.L))
        design.layoutDirection = LAYOUT_DIRECTION_RTL
        design.addView(panel, LayoutParams(context.dp(PANEL_DP), LayoutParams.MATCH_PARENT, Gravity.START))
        stage.setContent(design)
        addView(stage, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        panel.addView(Txt.make(context, TITLE, Type.TITLE, Palette.textPrimary, bold = true))
        panel.addView(space(Space.L))

        item("dk_ic_adhkar", ADHKAR) { host.openHisn() }
        // The Quran screen is wired and reachable, so its row is drawn. The icon name is one the designer has yet to
        // add: the row draws without an icon rather than with the wrong one, and picks it up when the drawable lands.
        item("dk_ic_quran", Dest.QURAN.titleAr) { host.openQuran() }
        // Every match, the whole schedule. The row exists because the screen behind it does: a row is drawn only when
        // it reaches a registered destination.
        item("dk_ic_football", Dest.ALL_MATCHES.titleAr) { host.openAllMatches() }
        // The player has a screen now, so the row exists and reaches it.
        item("dk_ic_tv_live", Dest.PLAYER.titleAr) { host.openPlayer() }
        // His channels, searched and played. The row exists because the screen behind it does: without a saved
        // subscription it says so and takes him to the screen that adds one.
        item("dk_ic_tv_live", Dest.CHANNELS.titleAr) { host.openChannels() }
        // The subscription screen is registered, so its row is drawn.
        item("dk_ic_tv_live", Dest.IPTV.titleAr) { host.openIptv() }

        // Settings sits at the very bottom of the menu, away from the content items. It has no screen on this head yet,
        // so the row is not drawn: a row that opens a placeholder is the failure he keeps reporting.
        panel.addView(View(context), LinearLayout.LayoutParams(1, 0, 1f))
    }

    private fun space(dp: Float): View = View(context).apply { layoutParams = LinearLayout.LayoutParams(1, context.dp(dp)) }

    private fun item(icon: String, label: String, onClick: () -> Unit) {
        val card = CardView(context, focusableCard = true)
        card.artRest()
        // The pill takes the height its own content needs, with 56dp as the floor: a fixed height is what cut the letters.
        card.minimumHeight = context.dp(56f)
        card.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = context.dp(Space.S)
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
        }
        val id = context.resources.getIdentifier(icon, "drawable", context.packageName)
        if (id != 0) {
            val iv = ImageView(context)
            iv.setImageDrawable(context.getDrawable(id)?.mutate()?.also { it.setTint(Palette.accent200) })
            iv.scaleType = ImageView.ScaleType.FIT_CENTER
            iv.isFocusable = false
            row.addView(iv, LinearLayout.LayoutParams(context.dp(26f), context.dp(26f)).apply { marginEnd = context.dp(Space.M) })
        }
        val text = Txt.make(context, label, Type.BODY_L, Palette.textPrimary, bold = true)
        // The menu draws on the 1280x720 design surface, so its type is set in surface pixels and not in sp: sp grows with
        // the device's font scale, the pill does not, and the letters end up cut at the baseline. The home has been
        // pixel-sized since 61f8ec83 for the same reason.
        (text as com.uobidah.madridtv.designkit.ArdaText).sizePx(context.dp(Type.BODY_L).toFloat())
        text.isFocusable = false
        row.addView(text)
        row.isFocusable = false
        card.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        card.setOnClickListener { onClick() }
        card.setOnFocusChangeListener { _, focused -> if (focused) card.artFocused() else card.artRest() }
        panel.addView(card)
        rows.add(card)
    }

    fun toggle(behind: View) {
        if (isOpen) close() else open(behind)
    }

    fun open(behind: View) {
        this.behind = behind
        applyBlur(behind, true)
        visibility = VISIBLE
        bringToFront()
        isOpen = true
        // The first real row, by identity. The panel's first children are the title and a spacer, and neither can take
        // focus, so asking for child 1 left the D-pad on the home underneath.
        focusTarget = rows.firstOrNull()
        focusTarget?.requestFocus()
        // The press arrives (the scrim and the blur draw) but the panel does not, twice on his TV. One line in the fault
        // log at the moment of opening says which it is: no panel laid out, a panel at zero size, a panel off the surface,
        // or a panel drawn underneath something opaque (the parent's child order, z and alpha are in the line).
        post {
            val dm = resources.displayMetrics
            val par = parent as? android.view.ViewGroup
            val order = StringBuilder()
            if (par != null) {
                for (i in 0 until par.childCount) {
                    val c = par.getChildAt(i)
                    order.append(i).append(':').append(c.javaClass.simpleName).append(if (c === this) "(menu)" else "")
                        .append(" vis=").append(c.visibility).append(" a=").append(c.alpha).append(" z=").append(c.z)
                        .append(" | ")
                }
            }
            val kids = StringBuilder()
            for (i in 0 until childCount) kids.append(i).append(':').append(getChildAt(i).javaClass.simpleName).append(' ')
            val line = "menu open: self " + width + "x" + height + " vis=" + visibility + " alpha=" + alpha + " z=" + z +
                " elev=" + elevation + ", stage " + stage.width + "x" + stage.height + ", design " + design.width + "x" +
                design.height + " scale " + design.scaleX + " shift " + design.translationX + "," + design.translationY +
                ", panel " + panel.width + "x" + panel.height + " at " + panel.left + "," + panel.top + " vis=" +
                panel.visibility + " alpha=" + panel.alpha + " z=" + panel.z + " elev=" + panel.elevation +
                ", density " + dm.density + ", panelDp " + PANEL_DP + ", menu children [" + kids + "], parent children [" +
                order + "]"
            android.util.Log.i("ArdaMenu", line)
            com.uobidah.madridtv.diag.StartupGuard.step(context as? android.app.Activity, line)
        }
    }

    fun close() {
        behind?.let { applyBlur(it, false) }
        visibility = GONE
        isOpen = false
        behind?.requestFocus()
    }

    /** The home stays exactly where it is; it is blurred, not moved, and the menu draws on top of it. */
    private fun applyBlur(v: View, on: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            v.setRenderEffect(if (on) RenderEffect.createBlurEffect(18f, 18f, Shader.TileMode.CLAMP) else null)
            return
        }
        if (!on) {
            blurLayer.setImageDrawable(null)
            blurLayer.visibility = GONE
            return
        }
        val t0 = System.nanoTime()
        val shot = captureDownscaled(v)
        lastCaptureMs = (System.nanoTime() - t0) / 1_000_000
        if (shot != null) {
            blurLayer.setImageBitmap(shot)
            blurLayer.visibility = VISIBLE
        }
    }

    /**
     * 565 at the downscaled size, drawn straight into it: the cheapest honest approximation of a blur on a 1GB box.
     *
     * This used to allocate a full-size window bitmap (1920x1080 in 565 is four megabytes), draw the home into it and
     * then scale it down, so the peak was the full frame plus the copy - for an image that is then drawn at an eighth of
     * its size and never seen again. The scale is applied to the canvas instead, so the only allocation is the small one
     * the blur layer actually shows, and the draw is the same draw.
     */
    internal fun captureDownscaled(v: View): Bitmap? {
        val w = v.width
        val h = v.height
        if (w <= 0 || h <= 0) return null
        return try {
            val small = Bitmap.createBitmap(maxOf(1, w / DOWNSCALE), maxOf(1, h / DOWNSCALE), Bitmap.Config.RGB_565)
            v.draw(Canvas(small).apply { scale(1f / DOWNSCALE, 1f / DOWNSCALE) })
            small
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    companion object {
        /** Milliseconds the API 30 capture path took the last time the menu opened. */
        var lastCaptureMs: Long = -1L
            private set

        private const val PANEL_DP = 360f
        private const val DOWNSCALE = 8
        private const val TITLE = "\u0627\u0644\u0642\u0627\u0626\u0645\u0629"
        private const val ADHKAR = "\u0627\u0644\u0623\u0630\u0643\u0627\u0631"
        private const val SETTINGS = "\u0627\u0644\u0625\u0639\u062f\u0627\u062f\u0627\u062a"
    }
}

/**
 * The panel's stage: the kit's design surface as [Stage] documents it - 720 units of height and as wide as the window's
 * aspect asks - so the menu draws at the same scale as the home behind it.
 *
 * It is not [com.uobidah.madridtv.designkit.TvStage], which keeps 1280 units of width and takes its height from the
 * aspect. The home is calibrated against that one (it derives its own 1557x720 surface from the height it is handed and
 * the two scales multiply back to design size), so the home's path is left exactly as it is. The menu had no such
 * compensation: on it the width rule drew the panel and its type a fifth larger than the home it opens over - 2.0 px
 * per unit against the home's 1.6438 - which is the defect this stage exists to end.
 */
internal class MenuStage(context: Context) : FrameLayout(context) {
    private var content: View? = null

    init { layoutDirection = LAYOUT_DIRECTION_RTL; clipChildren = false }

    fun setContent(v: View) {
        content?.let { removeView(it) }
        content = v
        addView(v, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    /** Scale that makes the surface's height the window's height. The width follows from the window's aspect. */
    fun scaleFor(h: Int, density: Float): Float =
        if (h <= 0 || density <= 0f) 1f else h / (Stage.H_DP * density)

    /** The surface's width in design units for a window of [w] x [h]: the window's aspect, never a fixed 1280. */
    fun surfaceWidth(w: Int, h: Int, density: Float): Float =
        if (w <= 0 || h <= 0 || density <= 0f) Stage.W_DP
        else Math.round((w / (scaleFor(h, density) * density)) * 2f) / 2f

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        val h = MeasureSpec.getSize(hSpec)
        setMeasuredDimension(w, h)
        val c = content ?: return
        val d = resources.displayMetrics.density
        c.measure(
            // Rounded, not truncated: a drawer whose surface is one pixel short of the window stops short of the edge.
            MeasureSpec.makeMeasureSpec(Math.round(surfaceWidth(w, h, d) * d), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec((Stage.H_DP * d).toInt(), MeasureSpec.EXACTLY)
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val c = content ?: return
        val w = r - l
        val h = b - t
        val d = resources.displayMetrics.density
        val sw = Math.round(surfaceWidth(w, h, d) * d)
        val sh = (Stage.H_DP * d).toInt()
        val s = scaleFor(h, d)
        c.layout(0, 0, sw, sh)
        c.pivotX = 0f; c.pivotY = 0f
        c.scaleX = s; c.scaleY = s
        c.translationX = 0f; c.translationY = 0f
    }
}
