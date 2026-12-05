package com.uobidah.madridtv.screensettings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.uobidah.madridtv.designkit.FocusFrame
import com.uobidah.madridtv.designkit.IconArt
import com.uobidah.madridtv.designkit.Icons
import com.uobidah.madridtv.designkit.Radius
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.Type
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import kotlin.math.ceil

private const val STATE_ON = "مفعّل"
private const val STATE_OFF = "متوقف"
private const val IN_MS = 160L
// The panel opens out of the row he pressed and folds back into it: a small scale from that point, not a slide.
private const val GROW_FROM = 0.90f
// The dim leads: the scrim is at its full value inside the first third of the transition, and the panel does not start to
// grow or become legible until it is. Two screens readable on top of each other is worse than either one alone.
private const val DIM_MS = 45L
private const val PANEL_FROM_ALPHA = 0.12f
private const val SHRINK_TO = 0.94f
private const val OUT_MS = 120L
private const val BRAND = "Madrid TV"
private const val BRAND_SUB = "ULTIMATE LAUNCHER"

/** Tag prefix of one theme thumbnail, so a test can name the swatch of a theme without knowing its position. */
private const val SWATCH_TAG = "swatch:"

/** Full-bleed background: scheme gradient with a faint diagonal line pattern. Pure canvas, no bitmap. */
internal class Backdrop(context: Context) : View(context) {
    var scheme: Scheme = Schemes.of("royal")
        set(v) { field = v; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        paint.shader = android.graphics.LinearGradient(0f, 0f, w, h, scheme.bgRaise, scheme.bg, android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        paint.color = (scheme.line and 0x00FFFFFF) or 0x40000000
        paint.strokeWidth = 1f * d
        val step = 72f * d
        var x = -h
        while (x < w) { c.drawLine(x, h, x + h, 0f, paint); x += step }
    }
}

/** The switch: a lit gradient track with a hairline edge and a knob with its own edge and highlight, drawn in canvas. */
internal class SwitchPill(context: Context) : View(context) {
    var on: Boolean = false
        set(v) { field = v; invalidate() }
    var scheme: Scheme = Schemes.of("royal")
        set(v) { field = v; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density
    private val rect = android.graphics.RectF()

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((62 * d).toInt(), (32 * d).toInt())

    private fun lift(c: Int, f: Float): Int = android.graphics.Color.argb(
        android.graphics.Color.alpha(c),
        (android.graphics.Color.red(c) + (255 - android.graphics.Color.red(c)) * f).toInt(),
        (android.graphics.Color.green(c) + (255 - android.graphics.Color.green(c)) * f).toInt(),
        (android.graphics.Color.blue(c) + (255 - android.graphics.Color.blue(c)) * f).toInt()
    )

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val r = h / 2f
        // Track: a lit gradient with a hairline edge, so it reads as a physical control instead of a bare oval.
        paint.style = Paint.Style.FILL
        paint.shader = android.graphics.LinearGradient(
            0f, 0f, w, h,
            if (on) scheme.accent else scheme.cardStrong,
            if (on) lift(scheme.accent, 0.35f) else scheme.card,
            android.graphics.Shader.TileMode.CLAMP
        )
        rect.set(0f, 0f, w, h)
        c.drawRoundRect(rect, r, r, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f * d
        paint.color = if (on) lift(scheme.accent, 0.45f) else scheme.line
        c.drawRoundRect(rect, r, r, paint)
        if (on) {
            paint.strokeWidth = 1f * d
            paint.color = 0x33000000
            rect.set(3f * d, 3f * d, w - 3f * d, h - 3f * d)
            c.drawRoundRect(rect, r - 3f * d, r - 3f * d, paint)
        }
        // Knob: a disc with its own edge and a highlight arc on the lit side.
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val cx = if (rtl != on) h / 2f else w - h / 2f
        val kr = h / 2f - 4f * d
        paint.style = Paint.Style.FILL
        paint.color = if (on) scheme.onAccent else scheme.muted
        c.drawCircle(cx, h / 2f, kr, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f * d
        paint.color = 0x40000000
        c.drawCircle(cx, h / 2f, kr, paint)
        paint.strokeWidth = 1.5f * d
        paint.color = 0x59FFFFFF
        rect.set(cx - kr + 2f * d, h / 2f - kr + 2f * d, cx + kr - 2f * d, h / 2f + kr - 2f * d)
        c.drawArc(rect, 195f, 150f, false, paint)
    }
}

/**
 * The settings screen. A section chosen on the rail draws in place; a row that opens a page raises it as a panel over the
 * settings, and BACK walks up one level per press: the panel, then the content to the rail, then out.
 */
class SettingsView(
    context: Context,
    private val settings: Settings,
    private val onOpen: (Destination) -> Unit,
    private val onLeave: (LeaveTo) -> Unit,
    start: SectionId = SectionId.values().first(),
    // The pages the host can actually back with data. A destination left out of this set gets no row at all, so a row can
    // never open an empty page. The default is every destination, which is the screen as it was.
    private val openable: Set<Destination> = Destination.values().toSet()
) : FrameLayout(context) {

    private val nav = SettingsNav(settings, start)
    private val d = resources.displayMetrics.density
    private val sw = resources.displayMetrics.widthPixels / d
    private var scale = FontScale.of(settings.choice(ChoiceKey.FONT_SIZE).id)
    private var scheme = Schemes.of(settings.choice(ChoiceKey.COLOR_SCHEME).id)
    private var rowIndexToFocus = 0

    private val basePad = HashMap<TextView, IntArray>()
    private val railItems = HashMap<SectionId, View>()
    private val rows = ArrayList<View>()
    private var pageView: View? = null
    private val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    // The panel layer: the page over the settings, the settings dimmed behind it. Kept as a field so a rebuild (a theme
    // change with a panel open) re-adds the same layer instead of dropping the page he is reading.
    private val panelLayer = FrameLayout(context)
    private val panelScrim = View(context)
    private val panelBox = FrameLayout(context)
    private var panel: View? = null
    private var panelFull = false
    private var openedFrom: View? = null
    private val backdrop = Backdrop(context)
    private val liveSwitch: (SettingKey, Boolean) -> Unit = { _, _ -> post { refreshRows() } }
    private val liveChoice: (ChoiceKey, ChoiceValue) -> Unit = { k, _ -> post { onChoice(k) } }

    val currentSection: SectionId get() = nav.section
    val zone: Zone get() = nav.zone

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        initPanel()
        build()
    }

    private fun initPanel() {
        panelLayer.visibility = GONE
        // A press on the dimmed edge stays on the panel layer and never reaches a row behind it. The layer is not a focus
        // stop itself: the D-pad belongs to the page it carries.
        panelLayer.isClickable = true
        panelLayer.isFocusable = false
        panelLayer.descendantFocusability = FOCUS_AFTER_DESCENDANTS
        panelScrim.isFocusable = false
        panelScrim.isClickable = true
        panelScrim.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        panelLayer.addView(panelScrim, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        panelBox.clipToOutline = true
        panelLayer.addView(panelBox, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); settings.addListener(liveSwitch); settings.addChoiceListener(liveChoice) }
    override fun onDetachedFromWindow() { settings.removeListener(liveSwitch); settings.removeChoiceListener(liveChoice); super.onDetachedFromWindow() }

    private fun sp(base: Float) = maxOf(Type.MIN, base * scale)
    private fun dp(v: Float) = (v * d).toInt()
    private fun dp(v: Int) = (v * d).toInt()
    private val labelSp get() = sp(if (sw >= 900f) Type.BODY_L else Type.BODY)
    private val descSp get() = sp(if (sw >= 900f) Type.LABEL else Type.CAPTION)
    private val railSp get() = sp(Type.CAPTION)

    /** Fixed size text that wraps instead of shrinking. */
    private fun text(s: String, size: Float, color: Int, bold: Boolean = false, lines: Int = 4): TextView =
        Txt.make(context, s, size, color, bold, maxLines = lines).also {
            Txt.fit(it, size)
            FontFaces.typeface(context, settings.choice(ChoiceKey.FONT_FAMILY).id, bold)?.let { f -> it.typeface = f }
            inkSafe(it)
        }

    /**
     * A bundled face paints outside the box Android lays its line out in: at 1280x720 the Almarai title ran 2px past the
     * bottom, a Tajawal rail label 1px past the top, and a bold IBM Plex value 4px past the end of its own advance. A
     * TextView clips at its box, so the box grows by exactly this string's overhang and nothing else moves. The padding a
     * view started with is kept, so a text change recomputes the overhang instead of stacking another one on top.
     */
    private fun inkSafe(t: TextView) {
        val base = basePad.getOrPut(t) { intArrayOf(t.paddingLeft, t.paddingTop, t.paddingRight, t.paddingBottom) }
        val s = t.text?.toString().orEmpty()
        if (s.isEmpty()) return
        val ink = Rect()
        t.paint.getTextBounds(s, 0, s.length, ink)
        val fm = t.paint.fontMetrics
        val advance = t.paint.measureText(s)
        val start = ceil((ink.right - advance).coerceAtLeast(0f)).toInt() // ink past the run's start edge, which is its right edge in RTL
        val end = ceil((-ink.left).toFloat().coerceAtLeast(0f)).toInt()
        val above = ceil((fm.ascent - ink.top).coerceAtLeast(0f)).toInt()
        val below = ceil((ink.bottom - fm.descent).coerceAtLeast(0f)).toInt()
        t.setPadding(base[0] + end, base[1] + above, base[2] + start, base[3] + below)
    }

    private fun build() {
        removeAllViews(); railItems.clear(); rows.clear(); basePad.clear()
        scheme = Schemes.of(settings.choice(ChoiceKey.COLOR_SCHEME).id)
        backdrop.scheme = scheme
        addView(backdrop, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        column.removeAllViews()
        column.descendantFocusability = if (panel != null) FOCUS_BLOCK_DESCENDANTS else FOCUS_BEFORE_DESCENDANTS
        column.addView(header(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        column.addView(hairline(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1.coerceAtLeast(dp(1))))
        val body = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val railW = if (sw >= 900f) dp(312) else dp(170)
        body.addView(rail(), LinearLayout.LayoutParams(railW, LinearLayout.LayoutParams.MATCH_PARENT)) // first child sits at the right in RTL
        body.addView(hairlineV(), LinearLayout.LayoutParams(maxOf(1, dp(1)), LinearLayout.LayoutParams.MATCH_PARENT))
        body.addView(page(), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        column.addView(body, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        stylePanel()
        addView(panelLayer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        wireDpad()
        post { restoreFocus() }
    }

    private fun hairline() = View(context).apply { setBackgroundColor(scheme.accent and 0x00FFFFFF or 0x66000000) }
    private fun hairlineV() = View(context).apply { setBackgroundColor(scheme.line) }

    private fun header(): View {
        val pad = if (sw >= 900f) dp(40) else dp(16)
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(pad, dp(12), pad, dp(12)) }
        val titles = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(Txt.make(context, "الإعدادات", sp(if (sw >= 900f) Type.HEADLINE else Type.TITLE), scheme.accent, bold = true, maxLines = 1).also { Txt.fit(it, sp(if (sw >= 900f) Type.HEADLINE else Type.TITLE)); FontFaces.typeface(context, settings.choice(ChoiceKey.FONT_FAMILY).id, true)?.let { tf -> it.typeface = tf }; it.letterSpacing = 0f; it.setPadding(dp(6), dp(2), dp(6), dp(2)); inkSafe(it) })
        titles.addView(text(subtitle(), descSp, scheme.muted))
        row.addView(titles, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val brand = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; layoutDirection = LAYOUT_DIRECTION_LTR }
        brand.addView(Txt.display(context, BRAND, sp(Type.TITLE), scheme.accent, maxLines = 1).also { Txt.fit(it, sp(Type.TITLE)); it.letterSpacing = 0f; it.setPadding(dp(6), dp(2), dp(6), dp(2)); it.layoutDirection = LAYOUT_DIRECTION_LTR; it.textDirection = TEXT_DIRECTION_LTR })
        brand.addView(text(BRAND_SUB, Type.MIN, scheme.muted, lines = 1).also { it.letterSpacing = 0.25f; it.layoutDirection = LAYOUT_DIRECTION_LTR; it.textDirection = TEXT_DIRECTION_LTR })
        row.addView(brand, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        return row
    }

    private fun subtitle(): String = nav.section.titleAr + " \u2014 " + Board.section(nav.section).parts.joinToString("\u060C ") { it.titleAr }

    private fun rail(): View {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(6), dp(8), dp(6)) }
        SectionId.values().forEach { id ->
            val active = id == nav.section
            val item = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                isFocusable = true; isClickable = true; minimumHeight = dp(48)
                setPadding(dp(14), dp(5), dp(14), dp(5))
                contentDescription = id.titleAr
                background = GradientDrawable().apply { cornerRadius = dp(Radius.CARD_S).toFloat(); setColor(if (active) scheme.accent else scheme.card) }
                setOnClickListener { select(id, true, slide = true) }
                setOnFocusChangeListener { _, has -> if (has) { nav.zone = Zone.RAIL; if (id != nav.section) select(id, false) } }
            }
            val fg = if (active) scheme.onAccent else scheme.text
            item.addView(icon(railIcon(id), fg))
            item.addView(text(id.titleAr, railSp, fg, active), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10) })
            if (active) item.addView(chevron(fg))
            railItems[id] = item
            col.addView(frame(item), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        return ScrollView(context).apply { isFillViewport = true; addView(col) }
    }

    private fun railIcon(id: SectionId) = when (id) {
        SectionId.LOOK -> Icons.Icon.STAR
        SectionId.HOME -> Icons.Icon.HOME
        SectionId.MATCHES -> Icons.Icon.FOOTBALL
        SectionId.PRAYER -> Icons.Icon.PRAYER
        SectionId.STREAM -> Icons.Icon.RADIO
        SectionId.ISLAND -> Icons.Icon.VOLUME
        SectionId.SYSTEM -> Icons.Icon.SETTINGS
        SectionId.ABOUT -> Icons.Icon.REFRESH
    }

    private fun icon(i: Icons.Icon, tint: Int): ImageView = ImageView(context).apply {
        setImageDrawable(IconArt.drawable(context, i, tint))
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
    }

    private fun chevron(tint: Int) = icon(Icons.Icon.CHEVRON, tint)

    private fun frame(inner: View): FocusFrame = FocusFrame(context).apply {
        cornerDp = Radius.CARD_S; ringColor = scheme.accent; glowColor = scheme.accent; separationColor = scheme.bg
        addView(inner, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun select(id: SectionId, focusContent: Boolean, slide: Boolean = false) {
        nav.select(id)
        if (focusContent) nav.zone = Zone.CONTENT
        rowIndexToFocus = 0
        build()
        if (slide) pageView?.let { p ->
            p.translationX = dp(26).toFloat()
            p.alpha = 0.55f
            p.animate().translationX(0f).alpha(1f).setDuration(140)
                .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        }
    }

    private fun page(): View {
        val sec = Board.section(nav.section)
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(12)) }
        sec.parts.forEach { part ->
            val drawable = part.entries.filter { it !is Entry.Open || it.destination in openable }
            if (drawable.isEmpty()) return@forEach // a part whose only rows the host did not offer is not drawn at all
            if (sec.parts.size > 1) col.addView(text(part.titleAr, descSp, scheme.accent, true, 2), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12); marginStart = dp(12); marginEnd = dp(12) })
            drawable.forEach { e ->
                val r = when (e) { is Entry.Switch -> switchRow(e.key); is Entry.Choose -> choiceRow(e.key); is Entry.Open -> openRow(e.destination) }
                rows.add(r)
                col.addView(frame(r), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
            }
        }
        return ScrollView(context).apply { isFillViewport = true; addView(col); pageView = this }
    }

    private fun hairlineH() = View(context).apply { setBackgroundColor(scheme.line) }

    /** Row: label and description at the right, control at the far left. Focused: solid accent across the whole row with dark text. */
    private fun rowShell(label: String, desc: String, control: View): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            isFocusable = true; isClickable = true; minimumHeight = dp(60)
            setPadding(dp(18), dp(8), dp(18), dp(8))
            contentDescription = label
        }
        val cell = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val t1 = text(label, labelSp, scheme.text, true)
        cell.addView(t1)
        val t2 = if (desc.isEmpty()) null else text(desc, descSp, scheme.muted)
        if (t2 != null) cell.addView(t2)
        row.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(control, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(16) })
        // One drawable per row, eased between the card and the gold fill, so a fast D-pad pass never stacks animations.
        val bg = GradientDrawable().apply {
            setColor(scheme.card)
            cornerRadius = dp(Radius.CARD_S).toFloat()
            setStroke(maxOf(1, dp(1)), scheme.line)
        }
        row.background = bg
        var ease: android.animation.ValueAnimator? = null
        row.setOnFocusChangeListener { _, has ->
            if (has) nav.zone = Zone.CONTENT
            ease?.cancel()
            bg.setStroke(maxOf(1, dp(1)), if (has) scheme.accent else scheme.line)
            ease = android.animation.ValueAnimator.ofArgb(if (has) scheme.card else scheme.accent, if (has) scheme.accent else scheme.card).apply {
                duration = 130
                addUpdateListener { bg.setColor(it.animatedValue as Int) }
                start()
            }
            t1.setTextColor(if (has) scheme.onAccent else scheme.text)
            t2?.setTextColor(if (has) scheme.onAccent else scheme.muted)
            row.findViewWithTag<TextView>("value")?.setTextColor(if (has) scheme.onAccent else scheme.accent)
            row.findViewWithTag<TextView>("state")?.setTextColor(if (has) scheme.onAccent else scheme.muted)
        }
        return row
    }

    private fun switchRow(k: SettingKey): View {
        val ctl = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val pill = SwitchPill(context).also { it.scheme = scheme }
        val state = text("", descSp, scheme.muted, lines = 1).also { it.tag = "state" }
        val wide = Math.ceil(maxOf(state.paint.measureText(STATE_ON), state.paint.measureText(STATE_OFF)).toDouble()).toInt() + dp(8)
        state.minWidth = wide
        ctl.addView(pill); ctl.addView(state, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(10) })
        val row = rowShell(k.labelAr, k.descAr, ctl)
        row.tag = k
        paintSwitch(k, pill, state)
        row.setOnClickListener { settings.toggle(k); paintSwitch(k, pill, state) }
        return row
    }

    private fun paintSwitch(k: SettingKey, pill: SwitchPill, state: TextView) {
        val on = settings[k]
        pill.on = on
        state.text = if (on) STATE_ON else STATE_OFF
        inkSafe(state)
    }

    private fun choiceRow(k: ChoiceKey): View {
        val ctl = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        // The colour scheme is picked by looking at it: one thumbnail of the home each theme draws, beside the name.
        if (k == ChoiceKey.COLOR_SCHEME) ctl.addView(themeSwatches(k))
        val value = text(settings.choice(k).labelAr, labelSp, scheme.accent, true, 2).also { it.tag = "value" }
        ctl.addView(chevron(scheme.muted)); ctl.addView(value, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) })
        val row = rowShell(k.labelAr, k.descAr, ctl)
        row.tag = k
        row.setOnClickListener { settings.setChoice(k, k.next(settings.choice(k))) }
        return row
    }

    /**
     * Every theme as a thumbnail of its own home, in the row's own order. A press selects that theme through the same
     * store call the row press makes, so the screen's own choice listener rebuilds it and the two can never disagree.
     */
    private fun themeSwatches(k: ChoiceKey): View {
        val current = settings.choice(k).id
        val strip = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        k.values.forEach { v ->
            val swatch = ThemeSwatchView(context).apply {
                theme = Schemes.themeOf(v.id)
                selected = v.id == current
                tag = SWATCH_TAG + v.id
                contentDescription = v.labelAr
                setOnClickListener { settings.setChoice(k, v) }
            }
            strip.addView(swatch, LinearLayout.LayoutParams(dp(52), dp(30)).apply { marginStart = dp(6) })
        }
        return strip
    }

    private fun openRow(dest: Destination): View {
        val row = rowShell(dest.labelAr, dest.descAr, chevron(scheme.muted))
        row.tag = dest
        row.setOnClickListener { openedFrom = row; onOpen(dest) }
        return row
    }

    private fun refreshRows() {
        rows.forEach { r ->
            val k = r.tag as? SettingKey ?: return@forEach
            val pill = findPill(r); val state = r.findViewWithTag<TextView>("state")
            if (pill != null && state != null) paintSwitch(k, pill, state)
        }
    }

    private fun findPill(v: View): SwitchPill? = if (v is SwitchPill) v else if (v is ViewGroup) (0 until v.childCount).firstNotNullOfOrNull { findPill(v.getChildAt(it)) } else null

    /** A font size or colour change must show on this screen at once, so the whole screen rebuilds and focus returns to the same row. */
    private fun onChoice(k: ChoiceKey) {
        if (k == ChoiceKey.FONT_SIZE || k == ChoiceKey.COLOR_SCHEME || k == ChoiceKey.FONT_FAMILY) {
            rowIndexToFocus = rows.indexOfFirst { it.isFocused }.coerceAtLeast(0)
            nav.zone = Zone.CONTENT
            rebuildWithNewScale()
        } else {
            // Other choices only change the value text on their own row, and the new word can be wider than the old one.
            rows.firstOrNull { it.tag == k }?.findViewWithTag<TextView>("value")?.let { v -> v.text = settings.choice(k).labelAr; inkSafe(v) }
        }
    }

    private fun rebuildWithNewScale() {
        scale = FontScale.of(settings.choice(ChoiceKey.FONT_SIZE).id)
        build()
    }

    /** D-pad: left from a row goes into the rail's active item, right from the rail goes to the first row. Focus is always on something. */
    private fun wireDpad() {
        val activeRail = railItems[nav.section] ?: return
        if (activeRail.id == View.NO_ID) activeRail.id = View.generateViewId()
        rows.forEach { r -> if (r.id == View.NO_ID) r.id = View.generateViewId(); r.nextFocusRightId = activeRail.id }
        val first = rows.getOrNull(0)
        railItems.values.forEach { it.nextFocusLeftId = first?.id ?: View.NO_ID }
    }

    private fun restoreFocus() {
        when (nav.zone) {
            Zone.RAIL -> railItems[nav.section]?.requestFocus()
            Zone.CONTENT -> (rows.getOrNull(rowIndexToFocus) ?: rows.firstOrNull() ?: railItems[nav.section])?.requestFocus()
        }
    }

    /** True while a page is up over the settings. */
    val panelOpen: Boolean get() = panel != null

    /**
     * Raises [page] as a panel over the settings. The settings stay drawn underneath and dimmed, and the D-pad cannot reach
     * them while the panel is up, so the panel is the only thing a press can land on. The page arrives from the start edge
     * and leaves the same way: one view moving, no relayout, which is what keeps it smooth on the 1 GB box.
     */
    fun openPanel(page: View, from: View? = null, fullStage: Boolean = false) {
        closePanel(now = true)
        openedFrom = from ?: openedFrom
        panelFull = fullStage
        panel = page
        stylePanel()
        panelBox.removeAllViews()
        panelBox.addView(page, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        if (panelLayer.parent == null) addView(panelLayer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        panelLayer.visibility = VISIBLE
        column.descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        // It comes from the row he pressed, not from the screen edge: the pivot is that row's centre, mapped into the
        // panel's own box, so the panel opens out of the row rather than sliding in from off-screen.
        val from2 = openedFrom
        val m = panelBox.layoutParams as LayoutParams
        val centre = if (from2 != null && from2.width > 0) rowCentre(from2) else floatArrayOf(width / 2f, height / 2f)
        panelBox.pivotX = centre[0] - m.leftMargin
        panelBox.pivotY = centre[1] - m.topMargin
        panelBox.scaleX = GROW_FROM
        panelBox.scaleY = GROW_FROM
        panelBox.alpha = PANEL_FROM_ALPHA
        panelScrim.alpha = 0f
        // The scrim goes up first, on its own; the panel's growth starts once the background is already down.
        panelScrim.animate().alpha(1f).setDuration(DIM_MS).setInterpolator(DecelerateInterpolator()).start()
        panelBox.animate().scaleX(1f).scaleY(1f).alpha(1f)
            .setStartDelay(DIM_MS).setDuration(IN_MS - DIM_MS).setInterpolator(DecelerateInterpolator()).start()
        post { firstFocusable(page)?.requestFocus() }
    }

    /** Dismisses the panel. Returns true when there was one, which is one level of back. */
    fun closePanel(): Boolean = closePanel(now = false)

    private fun closePanel(now: Boolean): Boolean {
        if (panel == null) return false
        panel = null
        column.descendantFocusability = FOCUS_BEFORE_DESCENDANTS
        if (now) {
            panelBox.animate().cancel()
            panelScrim.animate().cancel()
            panelBox.removeAllViews()
            panelBox.scaleX = 1f
            panelBox.scaleY = 1f
            panelBox.alpha = 1f
            panelScrim.alpha = 1f
            panelLayer.visibility = GONE
        } else {
            // Out the same way round: the panel folds first, the background comes back last.
            panelBox.animate().scaleX(SHRINK_TO).scaleY(SHRINK_TO).alpha(PANEL_FROM_ALPHA).setDuration(OUT_MS).setInterpolator(AccelerateInterpolator())
                .withEndAction { if (panel == null) settle() }.start()
            panelScrim.animate().alpha(0f).setDuration(DIM_MS).setStartDelay(OUT_MS - DIM_MS).start()
        }
        val back = openedFrom
        openedFrom = null
        if (back != null) post { if (panel == null) back.requestFocus() }
        return true
    }

    private fun settle() {
        panelBox.removeAllViews()
        panelBox.scaleX = 1f
        panelBox.scaleY = 1f
        panelBox.alpha = 1f
        panelScrim.alpha = 1f
        panelLayer.visibility = GONE
    }

    /** Where a view's centre sits in this screen's own coordinates, walking up the tree it is drawn in. */
    private fun rowCentre(v: View): FloatArray {
        var x = 0f
        var y = 0f
        var c: View? = v
        while (c != null && c !== this) { x += c.left; y += c.top; c = c.parent as? View }
        return floatArrayOf(x + v.width / 2f, y + v.height / 2f)
    }

    private fun stylePanel() {
        val dim = (scheme.bg and 0x00FFFFFF) or -0x28000000
        if (panelFull) {
            // A page that was laid out and approved at the full stage gets the full stage: no inset, no hairline, no clip.
            // The settings are behind it rather than around it, and the dim still runs so the transition never shows two
            // readable screens on top of each other.
            (panelBox.layoutParams as LayoutParams).apply { setMargins(0, 0, 0, 0) }
            panelBox.setPadding(0, 0, 0, 0)
            panelBox.background = null
            panelBox.clipToOutline = false
            panelScrim.setBackgroundColor(dim)
            return
        }
        val wide = sw >= 900f
        (panelBox.layoutParams as LayoutParams).apply { setMargins(if (wide) dp(84) else dp(26), if (wide) dp(32) else dp(18), if (wide) dp(84) else dp(26), if (wide) dp(32) else dp(18)) }
        val edge = maxOf(1, dp(1))
        // The page is laid out inside the edge, so the hairline around the panel is not painted over by the page's own
        // backdrop: the panel's edge is the only thing that says where the screen behind it ends.
        panelBox.setPadding(edge, edge, edge, edge)
        panelBox.background = GradientDrawable().apply {
            cornerRadius = dp(Radius.CARD).toFloat()
            setColor(scheme.bg)
            setStroke(edge, (scheme.accent and 0x00FFFFFF) or 0x66000000)
        }
        // The screen he was on stays readable as a ghost behind the panel, not as a second set of controls: the dim is
        // heavy enough that nothing behind it competes with the page he opened.
        panelScrim.setBackgroundColor(dim)
    }

    private fun firstFocusable(v: View): View? = when {
        v is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { firstFocusable(v.getChildAt(it)) }
        v.isFocusable -> v
        else -> null
    }

    /**
     * The remote's back key dismisses the panel even when the host is not routing back presses to this view: one press, one
     * level, and nothing behind the panel ever sees it.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && panel != null) {
            if (event.action == KeyEvent.ACTION_UP) closePanel()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    /**
     * Host calls this on BACK. Always consumes, one level per press: an open panel goes first, then the content goes to the
     * rail, then the rail leaves.
     */
    fun handleBack(): Boolean {
        if (closePanel()) return true
        when (val r = nav.back()) {
            is BackResult.Stayed -> restoreFocus()
            is BackResult.Left -> onLeave(r.to)
        }
        return true
    }

    fun openSection(id: SectionId) { select(id, nav.zone == Zone.CONTENT, slide = true) }
}
