package com.uobidah.madridtv.screenprayer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.uobidah.madridtv.dataprayerweather.PrayerAlertBinder
import com.uobidah.madridtv.dataprayerweather.PrayerAudioCatalog
import com.uobidah.madridtv.dataprayerweather.PrayerSettings
import com.uobidah.madridtv.designkit.CardShape
import com.uobidah.madridtv.designkit.CardView
import com.uobidah.madridtv.designkit.Gradients
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Radius
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.designkit.dp
import kotlin.math.ceil

/**
 * The prayer alert settings: the lead time before the adhan, the adhan of each prayer, and the iqama after it.
 *
 * Every control writes through [PrayerAlertBinder], which stores the value and re-registers the host's alarms in the
 * same call, so a row can never show a value that nothing schedules. Each row prints the time its value produces, so
 * the stored number is checked against a clock on the screen instead of being trusted.
 */
class PrayerSettingsPanel(
    context: Context,
    private val binder: PrayerAlertBinder,
    private val input: PrayerScreenInput,
    private val onChange: (PrayerSettings) -> Unit = {},
) : FrameLayout(context) {

    /** A phone in portrait has no room for a label and two keys on one line, so the keys go under the label there. */
    private val narrow = context.resources.configuration.screenWidthDp < 600
    private val controls = LinkedHashMap<String, View>()
    private var focusedTag: String? = null
    private val basePad = HashMap<TextView, IntArray>()
    private val labelSp = if (narrow) Type.MIN else Type.LABEL
    // Eight rows now share the same 720dp stage, so the padding that used to be generous is what keeps the last row
    // from being squeezed: every row still clears the 48dp focus minimum and every line still fits its own box.
    private val rowPadV = 2
    private val rowGap = if (narrow) 1 else 2

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        build()
    }

    private fun state(): PrayerSettingsState = PrayerSettingsModel.build(input.copy(settings = binder.settings()), binder.plan())

    /** The first control, for the host to focus when the panel opens. */
    fun firstTarget(): View? = controls.values.firstOrNull()

    /** A press that stores the value and re-registers the alarms, then redraws the row it changed. */
    private fun apply(next: PrayerSettings) {
        binder.change(next)
        onChange(binder.settings())
        build()
        post { (focusedTag?.let { controls[it] } ?: firstTarget())?.requestFocus() }
    }

    private fun build() {
        removeAllViews()
        controls.clear()
        val s = state()
        val card = CardView(context).apply { art(CardShape.PANEL, Gradients.card); setPadding(dp(12f), dp(if (narrow) 4f else 6f), dp(12f), dp(if (narrow) 4f else 6f)) }
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        column.addView(header(s), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        s.rows.forEach { row ->
            val v = when (row.kind) {
                SettingKind.SWITCH -> switchRow(row)
                SettingKind.MINUTES -> minutesRow(row)
                SettingKind.CHOICE -> choiceRow(row)
            }
            column.addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(rowGap.toFloat()) })
        }
        card.addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun header(s: PrayerSettingsState): View {
        val head = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6f), dp(2f), dp(6f), dp(4f)) }
        head.addView(text("إعدادات التنبيه", Type.BODY_L, Palette.gold300, bold = true, lines = 2))
        val next = s.nextAr
        head.addView(text(
            if (next == null) PrayerSettingsModel.NEXT_LABEL + " " + PrayerSettingsModel.ABSENT
            else PrayerSettingsModel.NEXT_LABEL + " " + next,
            Type.CAPTION, Palette.textSecondary, lines = 2,
        ))
        return head
    }

    /** Label and its consequence at the right, the control at the far left. The whole row is the control for a switch. */
    private fun shell(row: SettingRow, control: View, focusableRow: Boolean, stacked: Boolean = false, controlWidth: Int? = null): LinearLayout {
        val r = LinearLayout(context).apply {
            orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = if (stacked) Gravity.START else Gravity.CENTER_VERTICAL
            minimumHeight = dp(56f)
            setPadding(dp(14f), dp(rowPadV.toFloat()), dp(14f), dp(rowPadV.toFloat()))
            isFocusable = focusableRow
            isClickable = focusableRow
            contentDescription = row.labelAr
        }
        val cell = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val label = text(row.labelAr, labelSp, Palette.textPrimary, bold = true, lines = 2)
        cell.addView(label)
        val detail = row.detailAr?.let { text(it, Type.CAPTION, Palette.textMuted, lines = 2) }
        if (detail != null) cell.addView(detail)
        if (stacked) {
            r.addView(cell, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            r.addView(control, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4f) })
        } else {
            r.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val w = controlWidth ?: LinearLayout.LayoutParams.WRAP_CONTENT
            r.addView(control, LinearLayout.LayoutParams(w, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = if (controlWidth == 0) 0 else dp(12f) })
        }
        val bg = GradientDrawable().apply {
            cornerRadius = dp(Radius.CARD_S).toFloat()
            setColor(Palette.card)
            setStroke(maxOf(1, dp(1f)), Palette.stroke)
        }
        r.background = bg
        if (focusableRow) {
            r.setOnFocusChangeListener { _, has ->
                bg.setColor(if (has) Palette.accent500 else Palette.card)
                bg.setStroke(maxOf(1, dp(1f)), if (has) Palette.gold400 else Palette.stroke)
                label.setTextColor(if (has) Palette.textOnAccent else Palette.textPrimary)
                detail?.setTextColor(if (has) Palette.textOnAccent else Palette.textMuted)
                control.findViewWithTag<TextView>("value")?.setTextColor(if (has) Palette.textOnAccent else Palette.gold300)
                if (has) focusedTag = row.id
            }
        }
        return r
    }

    private fun switchRow(row: SettingRow): View {
        val control = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val pill = PrayerSwitch(context).apply { on = row.on }
        val value = text(row.valueAr, Type.CAPTION, Palette.textMuted, lines = 1).also { it.tag = "value" }
        value.minWidth = ceil(maxOf(value.paint.measureText(PrayerSettingsModel.ON), value.paint.measureText(PrayerSettingsModel.OFF)).toDouble()).toInt() + dp(8f)
        control.addView(pill)
        control.addView(value, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(10f) })
        val r = shell(row, control, focusableRow = true)
        r.tag = row.id
        controls[row.id] = r
        r.setOnClickListener {
            val p = com.uobidah.madridtv.dataprayerweather.Prayer.values().first { PrayerSettingsModel.adhanRowId(it) == row.id }
            apply(binder.settings().withAdhan(p, !binder.settings().adhanOn(p)))
        }
        return r
    }

    private fun minutesRow(row: SettingRow): View {
        val control = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val minus = StepperButton(context, plus = false).also { it.tag = row.id + ".minus"; it.contentDescription = "أنقص " + row.labelAr }
        val plus = StepperButton(context, plus = true).also { it.tag = row.id + ".plus"; it.contentDescription = "زد " + row.labelAr }
        // The number lives on the row's own line with the clock it produces, so the two keys need only their own width.
        control.addView(minus, LinearLayout.LayoutParams(dp(48f), dp(48f)))
        control.addView(plus, LinearLayout.LayoutParams(dp(48f), dp(48f)).apply { marginStart = dp(8f) })
        val r = shell(row, control, focusableRow = false, stacked = narrow)
        r.tag = row.id
        controls[row.id + ".minus"] = minus
        controls[row.id + ".plus"] = plus
        minus.onFocusChangeListener = focusListener(row.id + ".minus", minus)
        plus.onFocusChangeListener = focusListener(row.id + ".plus", plus)
        minus.setOnClickListener { apply(minutes(row, up = false)) }
        plus.setOnClickListener { apply(minutes(row, up = true)) }
        return r
    }

    /**
     * The recording row: the whole row is the control, and one press moves to the next bundled adhan. The name and the
     * licence share the row's own detail line, the way every other row prints its consequence, so nothing here is a
     * second value slot that could outgrow its box.
     */
    private fun choiceRow(row: SettingRow): View {
        // A zero-size stand-in: the row itself is the control, and the label and its detail own the whole width.
        val control = View(context)
        val r = shell(row, control, focusableRow = true, controlWidth = 0)
        r.tag = row.id
        controls[row.id] = r
        r.setOnClickListener {
            apply(binder.settings().copy(adhanVoice = PrayerAudioCatalog.next(binder.settings().adhanVoice).id))
        }
        return r
    }

    private fun minutes(row: SettingRow, up: Boolean): PrayerSettings {
        val s = binder.settings()
        val next = PrayerSettings.step(row.minutes, up, PrayerSettings.maxFor(row.id))
        return when (row.id) {
            PrayerSettingsModel.LEAD -> s.copy(leadMinutes = next)
            else -> s.copy(iqamaMinutes = next)
        }
    }

    private fun focusListener(tag: String, v: View) = View.OnFocusChangeListener { _, has ->
        val bg = v.background
        if (bg is GradientDrawable) {
            bg.setColor(if (has) Palette.gold400 else Palette.accent700)
            bg.setStroke(maxOf(1, dp(1f)), if (has) Palette.gold200 else Palette.stroke)
        }
        if (has) focusedTag = tag
    }

    private fun text(s: String, sp: Float, color: Int, bold: Boolean = false, lines: Int = 1): TextView =
        Txt.make(context, s, sp, color, bold, maxLines = lines).also { Txt.fit(it, sp); inkSafe(it) }

    /** A bundled face paints a pixel or two past the box Android lays its line out in, and a TextView clips there. */
    private fun inkSafe(t: TextView) {
        val base = basePad.getOrPut(t) { intArrayOf(t.paddingLeft, t.paddingTop, t.paddingRight, t.paddingBottom) }
        val s = t.text?.toString().orEmpty()
        if (s.isEmpty()) return
        val ink = Rect()
        t.paint.getTextBounds(s, 0, s.length, ink)
        val fm = t.paint.fontMetrics
        val advance = t.paint.measureText(s)
        val start = ceil((ink.right - advance).coerceAtLeast(0f)).toInt()
        val end = ceil((-ink.left).toFloat().coerceAtLeast(0f)).toInt()
        val above = ceil((fm.ascent - ink.top).coerceAtLeast(0f)).toInt()
        val below = ceil((ink.bottom - fm.descent).coerceAtLeast(0f)).toInt()
        t.setPadding(base[0] + end, base[1] + above, base[2] + start, base[3] + below)
    }
}

/** The switch: a lit track with a hairline and a knob with its own edge, drawn in canvas. No glyph, no image. */
internal class PrayerSwitch(context: Context) : View(context) {
    var on: Boolean = false
        set(v) { field = v; invalidate() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density
    private val rect = android.graphics.RectF()

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((58 * d).toInt(), (30 * d).toInt())

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val r = h / 2f
        paint.style = Paint.Style.FILL
        paint.color = if (on) Palette.accent500 else Palette.cardStrong
        rect.set(0f, 0f, w, h)
        c.drawRoundRect(rect, r, r, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f * d
        paint.color = if (on) Palette.gold400 else Palette.stroke
        c.drawRoundRect(rect, r, r, paint)
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val cx = if (rtl != on) h / 2f else w - h / 2f
        paint.style = Paint.Style.FILL
        paint.color = if (on) Palette.gold300 else Palette.textMuted
        c.drawCircle(cx, h / 2f, h / 2f - 4f * d, paint)
    }
}

/** A stepper key: a hairline square with one bar (less) or two (more) drawn as lines, so it is a vector and not a character. */
internal class StepperButton(context: Context, private val plus: Boolean) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density
    private val rect = android.graphics.RectF()

    init {
        isFocusable = true
        isClickable = true
        background = GradientDrawable().apply {
            cornerRadius = dp(Radius.CHIP).toFloat()
            setColor(Palette.accent700)
            setStroke(maxOf(1, dp(1f)), Palette.stroke)
        }
    }

    override fun onMeasure(w: Int, h: Int) {
        val side = (48 * d).toInt()
        setMeasuredDimension(resolveSize(side, w), resolveSize(side, h))
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val bar = 2f * d
        val arm = 7f * d
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = bar
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = if (isFocused) Palette.textOnAccent else Palette.gold200
        c.drawLine(w / 2f - arm, h / 2f, w / 2f + arm, h / 2f, paint)
        if (plus) c.drawLine(w / 2f, h / 2f - arm, w / 2f, h / 2f + arm, paint)
    }
}
