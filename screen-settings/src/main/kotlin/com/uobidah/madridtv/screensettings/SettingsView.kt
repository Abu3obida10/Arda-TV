package com.uobidah.madridtv.screensettings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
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
import kotlin.math.ceil

private const val STATE_ON = "مفعّل"
private const val STATE_OFF = "متوقف"
private const val BRAND = "Madrid TV"
private const val BRAND_SUB = "ULTIMATE LAUNCHER"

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
    private val backdrop = Backdrop(context)
    private val liveSwitch: (SettingKey, Boolean) -> Unit = { _, _ -> post { refreshRows() } }
    private val liveChoice: (ChoiceKey, ChoiceValue) -> Unit = { k, _ -> post { onChoice(k) } }

    val currentSection: SectionId get() = nav.section
    val zone: Zone get() = nav.zone

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        build()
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
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        column.addView(header(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        column.addView(hairline(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1.coerceAtLeast(dp(1))))
        val body = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val railW = if (sw >= 900f) dp(312) else dp(170)
        body.addView(rail(), LinearLayout.LayoutParams(railW, LinearLayout.LayoutParams.MATCH_PARENT)) // first child sits at the right in RTL
        body.addView(hairlineV(), LinearLayout.LayoutParams(maxOf(1, dp(1)), LinearLayout.LayoutParams.MATCH_PARENT))
        body.addView(page(), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        column.addView(body, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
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
        val value = text(settings.choice(k).labelAr, labelSp, scheme.accent, true, 2).also { it.tag = "value" }
        ctl.addView(chevron(scheme.muted)); ctl.addView(value, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) })
        val row = rowShell(k.labelAr, k.descAr, ctl)
        row.tag = k
        row.setOnClickListener { settings.setChoice(k, k.next(settings.choice(k))) }
        return row
    }

    private fun openRow(dest: Destination): View {
        val row = rowShell(dest.labelAr, dest.descAr, chevron(scheme.muted))
        row.tag = dest
        row.setOnClickListener { onOpen(dest) }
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

    /** Host calls this on BACK. Always consumes: content goes to the rail, the rail leaves. */
    fun handleBack(): Boolean {
        when (val r = nav.back()) {
            is BackResult.Stayed -> restoreFocus()
            is BackResult.Left -> onLeave(r.to)
        }
        return true
    }

    fun openSection(id: SectionId) { select(id, nav.zone == Zone.CONTENT, slide = true) }
}
