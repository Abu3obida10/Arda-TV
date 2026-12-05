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
import com.uobidah.madridtv.dataprayerweather.Prayer
import com.uobidah.madridtv.dataprayerweather.PrayerAlertBinder
import com.uobidah.madridtv.dataprayerweather.PrayerClock
import com.uobidah.madridtv.dataprayerweather.PrayerMinuteSlot
import com.uobidah.madridtv.dataprayerweather.PrayerSettings
import com.uobidah.madridtv.dataprayerweather.PrayerSound
import com.uobidah.madridtv.dataprayerweather.PrayerSoundCatalog
import com.uobidah.madridtv.dataprayerweather.PrayerSoundSlot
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
 * The prayer alert settings: the lead time before the adhan, the adhan of each prayer, the iqama after it, and the
 * sounds those three alerts play. The sounds have a page of their own, because each of the three slots carries a
 * default every prayer follows and, when he wants one prayer different, that prayer's own file.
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
    /** The same player the adhan alarm uses, so a preview is the real path and not a second one. */
    private val player: AdhanPlayer = AdhanAudio,
) : FrameLayout(context) {

    /** Which page the panel is showing: the settings, or the sounds those settings play. */
    private enum class Page { SETTINGS, SOUNDS }

    private var page = Page.SETTINGS
    /** The level the sounds page edits: null is the default every prayer follows, otherwise one prayer. */
    private var level: Prayer? = null
    /** The slot whose picker is open, or null. */
    private var openSlot: PrayerSoundSlot? = null
    /** What the preview is doing right now: null, "playing", or the failure word. Never a claim without a sound. */
    private var previewState: String? = null
    /** The slot the preview belongs to, so only that row says it is sounding. */
    private var previewSlot: PrayerSoundSlot? = null

    /** A phone in portrait has no room for a label and two keys on one line, so the keys go under the label there. */
    private val narrow = context.resources.configuration.screenWidthDp < 600
    private val controls = LinkedHashMap<String, View>()
    private var focusedTag: String? = null
    private val basePad = HashMap<TextView, IntArray>()
    /**
     * A stage as tall as the kit's own 720dp gets the larger reading: he sits three metres from the screen, and the
     * card should fill most of the window instead of floating in it. Nothing grows so far that a line clips: the
     * audit at his size is what decides.
     */
    private val roomy = !narrow && context.resources.configuration.screenHeightDp >= 700
    private val labelSp = when {
        narrow -> Type.MIN
        roomy -> Type.BODY
        else -> Type.LABEL
    }
    private val detailSp = if (roomy) Type.LABEL else Type.CAPTION
    // Every row still clears the 48dp focus minimum and every line still fits its own box.
    /** The stage width in pixels, from the configuration, so a text box can be sized before the panel is measured. */
    private val stageWidthPx = (context.resources.configuration.screenWidthDp * context.resources.displayMetrics.density).toInt()
    // A phone's rows are already tall enough for a 48dp key; the vertical padding there is height the last row needs.
    private val rowPadV = if (narrow) 0 else if (roomy) 14 else 2
    private val rowGap = if (narrow) 1 else if (roomy) 3 else 2

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        // When the recording ends on its own the row must stop saying it is playing.
        player.onStateChanged = { post { build() } }
        build()
    }

    private fun state(): PrayerSettingsState = PrayerSettingsModel.build(input.copy(settings = binder.settings()), binder.plan())

    /** The first control, for the host to focus when the panel opens: the level it is editing, then the first key. */
    fun firstTarget(): View? =
        (if (page == Page.SOUNDS) controls[PrayerSoundModel.levelKey(level)] else null) ?: controls.values.firstOrNull()

    /** Opens the sounds page at the default level: the host and the tests both come in through here. */
    fun showSounds(prayer: Prayer? = null) {
        page = Page.SOUNDS
        level = prayer
        openSlot = null
        previewState = null
        previewSlot = null
        build()
    }

    /** Back to the settings page. */
    fun showSettings() {
        page = Page.SETTINGS
        openSlot = null
        previewState = null
        previewSlot = null
        build()
    }

    /** Opens the picker of one slot, or closes it with null. */
    fun openPicker(slot: PrayerSoundSlot?) {
        openSlot = slot
        build()
    }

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
        val card = CardView(context).apply { art(CardShape.PANEL, Gradients.card); setPadding(dp(12f), dp(if (narrow) 2f else 6f), dp(12f), dp(if (narrow) 2f else 6f)) }
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        if (page == Page.SOUNDS) {
            val sounds = PrayerSoundModel.build(
                binder.settings(), level, openSlot, player.playing(),
                iqamaSound = input.iqamaSound,
                clockOf = { p, kind ->
                    binder.lastPlan.firstOrNull { it.prayer == p && it.kind == kind }?.let { PrayerClock.clock(it.at, binder.zone) }
                },
            )
            column.addView(soundsHeader(sounds), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addLevels(column)
            val pick = sounds.picker
            // The picker takes the place of the row it belongs to, and every row it does not cover is drawn exactly as
            // it was and stays in the focus order. Holding the rest of the page blank made an open picker read as an
            // empty screen with a strip at the bottom, which is not a page he can tell is the same page. Because the
            // picker sits in the column where the pressed row was, the only row it covers is that one, so the card
            // keeps the frame it had and nothing above or below it goes dark.
            val picker = pickerRow(sounds)
            addMinuteRows(column, sounds)
            addSoundRows(column, sounds, replaceSlot = pick?.slot, replacement = picker)
        } else {
            val s = state()
            column.addView(header(s), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addRows(column, s.rows)
        }
        card.addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        // The card sits in the middle of whatever stage it is given: a 2560 by 1183 window is taller than the rows
        // need at one density and exactly as tall at the other, and neither should look like a panel that fell short.
        addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_VERTICAL })
    }

    /**
     * The rows in order. On a wide stage the five adhan switches sit two to a line, because a 2560 by 1183 window at
     * the denser of its two possible densities is only 591dp tall and eight stacked rows would not fit. Nothing is
     * dropped and the order is unchanged: the switches keep their row-major order across the two columns.
     */
    private fun addRows(column: LinearLayout, rows: List<SettingRow>) {
        fun add(v: View) = addTo(column, v)
        var i = 0
        while (i < rows.size) {
            val row = rows[i]
            if (row.kind == SettingKind.SWITCH && !narrow) {
                var j = i
                while (j < rows.size && rows[j].kind == SettingKind.SWITCH) j++
                // Three then two: the last two share the full width between them, so no cell is ever an empty frame.
                rows.subList(i, j).chunked(3).forEach { group ->
                    val line = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                    // A line short of three keeps the card width of a full line and centres itself. A pair stretched
                    // across the whole band is the same size as nothing else on the screen and its own middle sits
                    // empty between a switch and a label; the same card size in both lines, with equal margins, reads
                    // as a decision. The spacers carry the weight the missing cards would have had, so the pair is
                    // centred in the band at exactly one third of it, as the line above is.
                    val side = (3 - group.size) / 2f
                    if (side > 0f) line.addView(View(context), LinearLayout.LayoutParams(0, 1, side))
                    group.forEachIndexed { at, r ->
                        line.addView(
                            switchRow(r),
                            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                .apply { if (at > 0) marginStart = dp(4f) },
                        )
                    }
                    if (side > 0f) line.addView(View(context), LinearLayout.LayoutParams(0, 1, side))
                    add(line)
                }
                i = j
            } else {
                add(
                    when (row.kind) {
                        SettingKind.SWITCH -> switchRow(row)
                        SettingKind.MINUTES -> minutesRow(row)
                        SettingKind.NAV -> navRow(row)
                    }
                )
                i++
            }
        }
    }

    private fun header(s: PrayerSettingsState): View {
        // Both lines are sized to their own text and placed at the start of the card. The position then comes from the
        // layout direction alone: it does not depend on the paragraph direction a text layout resolves, which is the
        // one thing a harness can get wrong and a device get right.
        val head = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
            setPadding(dp(6f), dp(2f), dp(6f), dp(4f))
        }
        val title = text("إعدادات التنبيه", if (roomy) Type.TITLE else Type.BODY_L, Palette.gold300, bold = true, lines = 2)
        head.addView(title, hug(title, (stageWidthPx * 0.8f).toInt()))
        // On a phone in portrait the next-prayer line costs a row's worth of height and the panel needs it more.
        val next = s.nextAr
        if (!narrow) {
            val line = text(
                if (next == null) PrayerSettingsModel.NEXT_LABEL + " " + PrayerSettingsModel.ABSENT
                else PrayerSettingsModel.NEXT_LABEL + " " + next,
                Type.CAPTION, Palette.textSecondary, lines = 2,
            )
            head.addView(line, hug(line, (stageWidthPx * 0.8f).toInt()))
        }
        return head
    }

    /** Label and its consequence at the right, the control at the far left. The whole row is the control for a switch. */
    private fun shell(
        row: SettingRow,
        control: View,
        focusableRow: Boolean,
        stacked: Boolean = false,
        controlWidth: Int? = null,
        hugMaxPx: Int = (stageWidthPx * 0.8f).toInt(),
    ): LinearLayout {
        val r = LinearLayout(context).apply {
            orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = if (stacked) Gravity.START else Gravity.CENTER_VERTICAL
            minimumHeight = dp(56f)
            setPadding(dp(14f), dp(rowPadV.toFloat()), dp(14f), dp(rowPadV.toFloat()))
            isFocusable = focusableRow
            isClickable = focusableRow
            contentDescription = row.labelAr
        }
        val cell = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.START }
        val label = text(row.labelAr, labelSp, Palette.textPrimary, bold = true, lines = 2)
        val detail = row.detailAr?.let { text(it, detailSp, Palette.textMuted, lines = 2) }
        if (stacked) {
            // A stacked row gives the text the whole width, so the text is sized to it. A box hugging its own text can
            // measure wider than the row it stands in, and then the words run out of the row instead of wrapping.
            cell.addView(label, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            if (detail != null) cell.addView(detail, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        } else {
            cell.addView(label, hug(label, hugMaxPx))
            if (detail != null) cell.addView(detail, hug(detail, hugMaxPx))
        }
        if (stacked) {
            r.addView(cell, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            r.addView(control, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(if (narrow) 2f else 4f) })
        } else {
            r.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            // A zero-size stand-in must be zero on both axes: an unconstrained plain View fills whatever height the
            // row offers, which would stretch the row it is standing in.
            val w = controlWidth ?: LinearLayout.LayoutParams.WRAP_CONTENT
            val h = if (controlWidth == 0) 0 else LinearLayout.LayoutParams.WRAP_CONTENT
            r.addView(control, LinearLayout.LayoutParams(w, h).apply { marginStart = if (controlWidth == 0) 0 else dp(12f) })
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

    private fun switchRow(raw: SettingRow): View {
        // A phone in portrait cannot hold eight rows and five published clocks at once; the clocks are on the prayer
        // screen behind this panel, so there the switch rows carry only their own state. The TV keeps both lines.
        val row = if (narrow) raw.copy(detailAr = null) else raw
        val control = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val pill = PrayerSwitch(context).apply { on = row.on }
        val value = text(row.valueAr, Type.CAPTION, Palette.textMuted, lines = 1).also { it.tag = "value" }
        value.minWidth = ceil(maxOf(value.paint.measureText(PrayerSettingsModel.ON), value.paint.measureText(PrayerSettingsModel.OFF)).toDouble()).toInt() + dp(8f)
        value.gravity = Gravity.CENTER
        control.addView(pill)
        control.addView(value, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(10f) })
        val r = shell(row, control, focusableRow = true, hugMaxPx = (stageWidthPx * if (narrow) 0.8f else 0.30f).toInt())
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

    private fun addTo(column: LinearLayout, v: View) {
        column.addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(rowGap.toFloat()) })
    }

    /** The row that opens the sounds page. Its detail says whether every prayer is still on the defaults. */
    private fun navRow(row: SettingRow): View {
        val key = chip(PrayerSoundModel.CHANGE, PrayerSoundModel.NAV_KEY, selected = false, sounding = false)
        key.contentDescription = PrayerSettingsModel.SOUNDS_LABEL
        key.setOnClickListener { showSounds() }
        // The key keeps the full 48dp target even though the row is not itself a focus stop.
        val control = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        control.addView(key, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48f)))
        // A phone in portrait keeps the state word and drops the rest of the sentence: the sounds page prints it all.
        val shown = if (narrow) row.copy(detailAr = row.valueAr) else row
        val r = shell(shown, control, focusableRow = false, hugMaxPx = (stageWidthPx * if (narrow) 0.5f else 0.8f).toInt())
        r.tag = row.id
        return r
    }

    /** The sounds page header: the title, what the level means, and the way back to the settings. */
    private fun soundsHeader(s: SoundPageState): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6f), dp(2f), dp(6f), dp(4f))
        }
        val cell = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.START }
        // The back key takes its own width out of the header, so a box sized to the whole stage would leave the cell.
        val hugMax = stageWidthPx - dp(140f)
        val title = text(s.titleAr, if (roomy) Type.TITLE else Type.BODY_L, Palette.gold300, bold = true, lines = 2)
        cell.addView(title, hug(title, hugMax))
        // On a phone the title already names the level and the lit chip shows which one, so the line under it is the
        // state alone: the full sentence there costs the page a row it does not have.
        // On a phone a prayer's page keeps only the title and the way back: every row under it already says whether it
        // follows the default or is his own, and the line costs the page a row it does not have.
        if (!narrow || s.minutes.isEmpty()) {
            val sub = text(if (narrow) s.levelDetailAr else s.levelAr + PrayerSettingsModel.SEP + s.levelDetailAr, Type.CAPTION, Palette.textSecondary, lines = 2)
            cell.addView(sub, hug(sub, hugMax))
        }
        row.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val back = chip(PrayerSoundModel.BACK_TO_SETTINGS, PrayerSoundModel.SETTINGS_KEY, selected = false, sounding = false)
        back.contentDescription = "رجوع إلى الإعدادات"
        back.setOnClickListener { showSettings() }
        row.addView(back, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48f)).apply { marginStart = dp(12f) })
        return row
    }

    /**
     * The level keys: the default every prayer follows, then the five prayers. The one being edited carries the lit
     * state, so the page always answers "whose sounds am I looking at" without a line of explanation.
     */
    private fun addLevels(column: LinearLayout) {
        val chips = PrayerSoundModel.levels().map { p ->
            val selected = p == level
            val key = chip(p?.let { PrayerSettingsModel.NAMES.getValue(it) } ?: PrayerSoundModel.DEFAULT_CHIP,
                PrayerSoundModel.levelKey(p), selected = selected, sounding = false)
            key.contentDescription = PrayerSoundModel.levelAr(p)
            key.setOnClickListener { level = p; openSlot = null; previewState = null; previewSlot = null; build(); post { controls[PrayerSoundModel.levelKey(p)]?.requestFocus() } }
            key
        }
        val perLine = if (narrow) 3 else chips.size
        chips.chunked(perLine).forEach { group ->
            val line = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.START }
            group.forEachIndexed { at, v ->
                line.addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48f)).apply { if (at > 0) marginStart = dp(6f) })
            }
            addTo(column, line)
        }
    }

    /**
     * The two minute rows, at a prayer's own level only: the alert before the adhan and the iqama after it, each with
     * the number in force, whether it is his own or the default he follows, and the clock it produces for this prayer.
     */
    private fun addMinuteRows(column: LinearLayout, s: SoundPageState) {
        s.minutes.forEach { m ->
            val control = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val minus = StepperButton(context, plus = false).also {
                it.tag = PrayerSoundModel.minuteKey(m.slot, PrayerSoundModel.MINUS)
                it.contentDescription = "أنقص " + m.labelAr
            }
            val plus = StepperButton(context, plus = true).also {
                it.tag = PrayerSoundModel.minuteKey(m.slot, PrayerSoundModel.PLUS)
                it.contentDescription = "زد " + m.labelAr
            }
            control.addView(minus, LinearLayout.LayoutParams(dp(48f), dp(48f)))
            control.addView(plus, LinearLayout.LayoutParams(dp(48f), dp(48f)).apply { marginStart = dp(8f) })
            if (m.own) {
                val back = chip(PrayerSoundModel.BACK, PrayerSoundModel.minuteKey(m.slot, PrayerSoundModel.BACK_KEY), selected = false, sounding = false)
                back.contentDescription = PrayerSoundModel.BACK + " " + m.labelAr
                back.setOnClickListener { apply(binder.settings().backToMinutesDefault(level!!, m.slot)) }
                control.addView(back, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48f)).apply { marginStart = dp(8f) })
            }
            minus.onFocusChangeListener = focusListener(PrayerSoundModel.minuteKey(m.slot, PrayerSoundModel.MINUS), minus)
            plus.onFocusChangeListener = focusListener(PrayerSoundModel.minuteKey(m.slot, PrayerSoundModel.PLUS), plus)
            minus.setOnClickListener { stepMinutes(m.slot, up = false) }
            plus.setOnClickListener { stepMinutes(m.slot, up = true) }
            // A phone stacks the keys under the text, and a second text line there costs more than the page has: the
            // clock rides the row's title and the detail keeps the number and whose it is.
            val title = if (narrow && m.clockAr != null) m.labelAr + PrayerSettingsModel.SEP + m.clockAr else m.labelAr
            val detail = if (narrow) m.valueAr + PrayerSettingsModel.SEP + m.stateAr else m.detailAr
            val row = SettingRow(
                PrayerSoundModel.minuteRowId(m.slot), title, detail,
                SettingKind.MINUTES, on = m.minutes != null, valueAr = m.valueAr, minutes = m.minutes,
            )
            val v = shell(row, control, focusableRow = false, stacked = narrow)
            v.tag = PrayerSoundModel.minuteRowId(m.slot)
            addTo(column, v)
        }
    }

    /** One step of a prayer's own minutes. The first step away from the default is what creates the override. */
    private fun stepMinutes(slot: PrayerMinuteSlot, up: Boolean) {
        val p = level ?: return
        val now = binder.settings()
        val max = if (slot == PrayerMinuteSlot.ALERT) PrayerSettings.LEAD_MAX else PrayerSettings.IQAMA_MAX
        apply(now.withMinutes(p, slot, PrayerSettings.step(now.minutesFor(p, slot), up, max)))
    }

    /** The three slots. Each says which file it plays and whether that file is the default or this prayer's own. */
    private fun addSoundRows(
        column: LinearLayout,
        s: SoundPageState,
        replaceSlot: PrayerSoundSlot? = null,
        replacement: View? = null,
    ) {
        s.rows.forEach { r ->
            if (replaceSlot != null && replacement != null && r.slot == replaceSlot) {
                addTo(column, replacement)
                return@forEach
            }
            val control = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val change = chip(PrayerSoundModel.CHANGE, PrayerSoundModel.changeKey(r.slot), selected = openSlot == r.slot, sounding = false)
            change.contentDescription = PrayerSoundModel.CHANGE + " " + r.labelAr
            change.setOnClickListener { openPicker(r.slot) }
            control.addView(change, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48f)))
            if (r.own) {
                val back = chip(PrayerSoundModel.BACK, PrayerSoundModel.backKey(r.slot), selected = false, sounding = false)
                back.contentDescription = PrayerSoundModel.BACK + " " + r.labelAr
                back.setOnClickListener { apply(binder.settings().backToDefault(level!!, r.slot)) }
                control.addView(back, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48f)).apply { marginStart = dp(6f) })
            }
            // A phone keeps the two facts the decision turns on, the file and whether it is his own; the licence is
            // printed on the picker line there, so it is still on the page. A slot that will not sound says so on the
            // wide row, where the detail has the lines for it; on a phone that fact is on the iqama row of the page
            // behind, which says it in the same words.
            val base = if (narrow) r.soundAr + PrayerSettingsModel.SEP + r.stateAr else r.detailAr
            val said = if (previewSlot == r.slot) previewState?.let { base + PrayerSettingsModel.SEP + it } ?: base else base
            val row = SettingRow(r.slot.id, r.labelAr, said, SettingKind.NAV, on = true, valueAr = r.soundAr)
            val v = shell(row, control, focusableRow = false, stacked = narrow)
            v.tag = PrayerSoundModel.rowId(r.slot)
            addTo(column, v)
        }
    }

    /** The open picker: one key per file this slot may play, plus a stop key only while a file is sounding. */
    private fun pickerRow(s: SoundPageState): View? {
        val p = s.picker ?: return null
        val control = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        p.options.forEach { sound ->
            val chosen = p.chosenId == sound.id
            val sounding = p.soundingId == sound.id
            val key = chip(sound.shortAr, PrayerSoundModel.pickKey(p.slot, sound.id), selected = chosen, sounding = sounding)
            key.contentDescription = if (sounding) "إيقاف " + sound.labelAr else sound.labelAr
            key.setOnClickListener {
                // Pressing the file that is already sounding stops it; any other press chooses it and plays it, so he
                // picks a sound by hearing it.
                if (player.playing() == sound.id) {
                    player.stop()
                    previewState = null
                    previewSlot = null
                    build()
                } else {
                    chooseSound(p.slot, sound)
                }
            }
            control.addView(key, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48f)).apply { marginStart = dp(6f) })
        }
        // The stop key exists only while a file is actually sounding: a key that does nothing is a dead control.
        if (!narrow && p.soundingId != null) {
            val stop = chip(PrayerSoundModel.STOP, "voice.stop", selected = false, sounding = false)
            stop.contentDescription = "إيقاف التجربة"
            stop.setOnClickListener {
                player.stop()
                previewState = null
                previewSlot = null
                build()
            }
            control.addView(stop, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48f)).apply { marginStart = dp(6f) })
        }
        // The done key is what returns to the rows, so closing the picker is never a guess.
        val done = chip(PrayerSoundModel.DONE, PrayerSoundModel.DONE_KEY, selected = false, sounding = false)
        done.contentDescription = "تم اختيار الصوت"
        done.setOnClickListener { openPicker(null) }
        control.addView(done, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48f)).apply { marginStart = dp(8f) })
        // The picker is the whole page while it is open, so its own line says which slot is being chosen for, which
        // file is in force now, where that file comes from, and what just happened to it. The licence is on this line
        // at every size: a bundled sound is never unlabelled wherever it can be chosen.
        val chosen = PrayerSoundCatalog.byId(p.chosenId)
        val said = listOfNotNull(
            p.slot.labelAr,
            // The lit chip above already names the file, and a phone line has room for the slot and the credit only.
            if (narrow) null else chosen?.labelAr,
            // The credit as the file's own page gives it: author, source and licence in one, so a BY-SA recording is
            // credited to the person who made it wherever it can be chosen. A phone has room for the author and the
            // licence, not for the site in between, and a credit that does not fit is a credit that is not there.
            chosen?.let { if (narrow) PrayerSoundModel.creditAr(it) else it.attribution },
            if (previewSlot == p.slot) previewState else null,
        ).joinToString(PrayerSettingsModel.SEP)
        val row = SettingRow(p.slot.id + ".pick", PrayerSoundModel.CHOOSE, said, SettingKind.NAV, on = true, valueAr = "")
        val v = shell(row, control, focusableRow = false, stacked = narrow)
        v.tag = p.slot.id + ".pick"
        return v
    }

    /** A key: a chip drawn by the kit, lit when it is the one chosen, filled while its sound is the one playing. */
    private fun chip(label: String, tag: String, selected: Boolean, sounding: Boolean): TextView {
        // The key carries its own state: lit while it sounds, gold-edged while it is the one he chose, plain otherwise.
        val ink = when {
            sounding -> Palette.textOnAccent
            selected -> Palette.gold300
            else -> Palette.gold200
        }
        val t = text(label, if (roomy) Type.BODY else Type.CAPTION, ink, bold = sounding || selected, lines = 1)
        t.gravity = Gravity.CENTER
        t.tag = tag
        t.isFocusable = true
        t.isClickable = true
        t.minWidth = dp(84f)
        // A bundled face paints a little past its advance, and a key is sized to its own text: without this the ink of a
        // word like الافتراضي leaves the chip. The audit fails a chip whose ink is outside its box.
        t.setPadding(t.paddingLeft + dp(10f), t.paddingTop, t.paddingRight + dp(10f), t.paddingBottom)
        val bg = GradientDrawable().apply {
            cornerRadius = dp(Radius.CHIP).toFloat()
            setColor(if (sounding) Palette.accent500 else Palette.accent700)
            setStroke(if (selected || sounding) maxOf(2, dp(2f)) else maxOf(1, dp(1f)), if (selected || sounding) Palette.gold300 else Palette.stroke)
        }
        t.background = bg
        t.setOnFocusChangeListener { _, has ->
            bg.setColor(if (has) Palette.gold400 else if (sounding) Palette.accent500 else Palette.accent700)
            bg.setStroke(maxOf(2, dp(2f)), if (has) Palette.gold200 else if (selected || sounding) Palette.gold300 else Palette.stroke)
            t.setTextColor(if (has || sounding) Palette.textOnAccent else if (selected) Palette.gold300 else Palette.gold200)
            if (has) focusedTag = tag
        }
        controls[tag] = t
        return t
    }

    /**
     * Choose and play in one press. The choice is stored either way; the word on the row follows what happened. At a
     * prayer's own level, choosing the file the default already plays puts that prayer back on the default instead of
     * storing an override that would read "خاص" while playing the same sound.
     */
    private fun chooseSound(slot: PrayerSoundSlot, sound: PrayerSound) {
        val now = binder.settings()
        val next = if (level != null && sound.id == now.defaultSound(slot)) now.backToDefault(level!!, slot)
        else now.withSound(level, slot, sound.id)
        binder.change(next)
        onChange(binder.settings())
        val ok = player.play(context, sound.id)
        previewState = if (ok) PrayerSoundModel.PLAYING else PrayerSoundModel.FAILED
        previewSlot = slot
        build()
        post { (focusedTag?.let { controls[it] } ?: firstTarget())?.requestFocus() }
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

    /**
     * A box sized to the string it holds. Where a line of text sits on its row then comes from the layout direction
     * alone, instead of from an alignment inside a wider box: a harness resolves every paragraph left to right and
     * draws such a box from its left edge, which is the one thing it gets wrong and the device gets right. The box is
     * widened for the ink a bundled face paints past the advance, and a string too long for [maxPx] is left to wrap.
     */
    private fun hug(t: TextView, maxPx: Int): LinearLayout.LayoutParams {
        val advance = t.paint.measureText(t.text?.toString().orEmpty())
        val w = ceil(advance * 1.08f).toInt() + t.compoundPaddingLeft + t.compoundPaddingRight + dp(2f)
        return if (w <= maxPx) LinearLayout.LayoutParams(w, LinearLayout.LayoutParams.WRAP_CONTENT)
        else LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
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
