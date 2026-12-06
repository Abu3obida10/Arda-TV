package com.uobidah.madridtv.iptvsubscription

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The subscription screen: one box to paste into, the Xtream fields beside it, one check, one save, and the sources
 * already saved.
 *
 * A television has no text field, so a field is filled by [TvKeyboard] under the form, or by a paste from the
 * clipboard or the phone. The keyboard sits below the form, never over the field being typed into, and it is driven
 * by the four arrows and OK alone.
 *
 * Plain Views with the brand's colours held in [Chrome], because the design-kit module is not in this tree yet. When
 * it lands, [Chrome] and the three small view classes are the only places that change.
 */
class IptvScreen internal constructor(context: Context) : FrameLayout(context) {

    /** BACK at the root of the screen. */
    var onClose: (() -> Unit)? = null
    /** A saved source was chosen: the host opens its channels. */
    var onOpenSource: ((String) -> Unit)? = null
    /** The host's QR pairing, when it has one. The screen calls [paste] with what the phone sends. */
    var pairing: PairingPort? = null

    private var controller: SubscriptionController? = null
    private var stage: Stage = Stage.Idle

    private val title = text(24f, Chrome.amber, bold = true).apply { text = Text.TITLE }
    private val subtitle = text(16f, Chrome.muted).apply { text = Text.SUBTITLE }
    private val pasteBox = FieldBox(context, Text.FIELD_LINK, secret = false)
    private val hostBox = FieldBox(context, Text.FIELD_HOST, secret = false)
    private val userBox = FieldBox(context, Text.FIELD_USER, secret = false)
    private val passBox = FieldBox(context, Text.FIELD_PASS, secret = true)
    private val checkButton = Button(context, Text.BTN_CHECK, primary = false)
    private val saveButton = Button(context, Text.BTN_SAVE)
    private val status = text(16f, Chrome.text)
    private val sampleRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutDirection = LAYOUT_DIRECTION_LOCALE
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
    }
    private val cleartextNote = text(16f, Chrome.warn).apply { visibility = View.GONE }
    private val savedTitle = text(16f, Chrome.muted)
    private val savedRows = LinearLayout(context)
    private val hint = text(16f, Chrome.muted).apply { gravity = Gravity.CENTER_VERTICAL or Gravity.END }
    private val keyboard = TvKeyboard(context)
    private val savedCard = LinearLayout(context)
    private var active: FieldBox? = null

    init {
        layoutDirection = LAYOUT_DIRECTION_LOCALE
        setBackgroundColor(Chrome.bg)
        val pad = u(40f)
        setPadding(pad, u(24f), pad, u(16f))

        val head = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_LOCALE
            addView(title, LayoutParams(-1, -2))
            addView(subtitle, LayoutParams(-1, -2))
        }
        val form = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_LOCALE
            background = card(Chrome.panel, 18f)
            setPadding(u(20f), u(14f), u(20f), u(14f))
            addView(pasteBox, LayoutParams(-1, u(76f)))
            // The credential row says its own direction instead of inheriting one: the app is pinned LTR at the root,
            // and this form is Arabic and read from the right, so the server address is the field at the right edge.
            // The add order above is the order he fills them in, right to left.
            addView(
                rowOf(hostBox, userBox, passBox).apply { layoutDirection = LAYOUT_DIRECTION_RTL },
                LayoutParams(-1, u(68f)).apply { topMargin = u(12f) }
            )
            addView(rowOf(checkButton, saveButton), LayoutParams(-1, u(52f)).apply { topMargin = u(14f) })
        }
        val statusBlock = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_LOCALE
            addView(status, LayoutParams(-1, -2))
            addView(sampleRow, LayoutParams(-1, -2))
            addView(cleartextNote, LayoutParams(-1, -2))
        }
        savedRows.orientation = LinearLayout.VERTICAL
        savedRows.layoutDirection = LAYOUT_DIRECTION_LOCALE
        savedCard.apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_LOCALE
            background = card(Chrome.panel, 18f)
            setPadding(u(20f), u(12f), u(20f), u(12f))
            addView(savedTitle, LinearLayout.LayoutParams(-1, -2))
            addView(savedRows, LinearLayout.LayoutParams(-1, -2).apply { topMargin = u(6f) })
        }
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_LOCALE
            addView(head, LayoutParams(-1, -2))
            addView(form, LayoutParams(-1, -2).apply { topMargin = u(14f) })
            addView(statusBlock, LayoutParams(-1, -2).apply { topMargin = u(10f) })
            addView(savedCard, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = u(14f) })
            addView(keyboard, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = u(10f) })
            addView(hint, LayoutParams(-1, -2))
        }
        addView(column, LayoutParams(-1, -1))

        checkButton.setOnClickListener { checkFromForm() }
        saveButton.setOnClickListener { controller?.save() }
        for (field in listOf(pasteBox, hostBox, userBox, passBox)) {
            field.onActivate = { openKeyboard(it) }
            field.onSubmit = { controller?.paste(it) }
        }
        keyboard.onKey = { action -> onKey(action) }
        render(Stage.Idle)
    }

    internal fun attach(c: SubscriptionController) { controller = c }

    fun start() { hideKeyboard(); render(Stage.Idle) }

    fun stop() { }

    /** Text from anywhere: the clipboard, the phone's QR pairing, or a test. */
    fun paste(text: String) { pasteBox.setValue(text); controller?.paste(text) }

    /** The URL field, for a test that types the way the remote does. */
    internal fun pasteBoxForTest(): FieldBox = pasteBox

    /** The stage on screen, for the host and for tests. */
    internal fun currentStage(): Stage = stage

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            if (keyboard.visibility == View.VISIBLE) { hideKeyboard(); return true }
            onClose?.invoke(); return true
        }
        return super.dispatchKeyEvent(event)
    }

    // ---- keyboard ----

    /** Opens the keyboard on a field. The saved list steps aside so the keyboard never covers the field being typed. */
    internal fun openKeyboard(field: FieldBox) {
        active = field
        savedCard.visibility = View.GONE
        keyboard.visibility = View.VISIBLE
        keyboard.focusFirstLetter()
    }

    fun hideKeyboard() {
        keyboard.visibility = View.GONE
        savedCard.visibility = View.VISIBLE
        active = null
    }

    fun keyboardVisible(): Boolean = keyboard.visibility == View.VISIBLE

    /** The key press path, so a test and the host press keys the way the remote does. */
    internal fun press(action: Key.Action) = keyboard.press(action)

    /** The script the keyboard is showing, for the host and for tests. */
    internal fun keyboardScriptForTest(): TvKeyboard.Script = keyboard.script()

    private fun onKey(action: Key.Action) {
        val field = active ?: return
        when (action) {
            is Key.Action.Char -> field.append(action.text)
            Key.Action.Space -> field.append(" ")
            Key.Action.Backspace -> field.backspace()
            Key.Action.Clear -> field.clear()
            Key.Action.Done -> {
                hideKeyboard()
                if (field === pasteBox && field.value.isNotBlank()) controller?.paste(field.value)
                else checkFromForm()
            }
            else -> Unit
        }
        showCleartextNote()
    }

    private fun checkFromForm() {
        hideKeyboard()
        val typed = pasteBox.value
        if (typed.isNotBlank()) { controller?.paste(typed); return }
        controller?.checkPanel(hostBox.value, userBox.value, passBox.value)
    }

    /** An unencrypted address is said in one line before it is saved, never discovered afterwards. */
    private fun showCleartextNote() {
        val address = pasteBox.value.ifBlank { hostBox.value }
        val line = Cleartext.warning(address)
        cleartextNote.text = line ?: ""
        cleartextNote.visibility = if (line == null) View.GONE else View.VISIBLE
    }

    // ---- stages ----

    /** One stage in, one screen out. Every branch says something; none leaves a spinner or an empty line. */
    internal fun render(next: Stage) {
        stage = next
        saveButton.isEnabled = next is Stage.PlaylistReady || next is Stage.PanelReady
        saveButton.alpha = if (saveButton.isEnabled) 1f else 0.45f
        when (next) {
            is Stage.Idle -> { status.text = ""; setSample(emptyList()) }
            is Stage.Understood -> {
                val what = when (val d = next.detected) {
                    is Detected.Playlist -> "قائمة M3U"
                    is Detected.Xtream -> if (d.user == null) "سيرفر Xtream: أدخل اسم المستخدم وكلمة المرور" else "حساب Xtream"
                    is Detected.Unknown -> "لم يُفهم النص"
                }
                status.text = what
                setSample(emptyList())
            }
            is Stage.Checking -> { status.text = Text.CHECKING; setSample(emptyList()) }
            is Stage.PlaylistReady -> {
                status.text = Text.playlistReady(next.summary)
                setSample(next.summary.sample)
            }
            is Stage.PanelReady -> {
                status.text = Text.accountReady(next.account, System.currentTimeMillis())
                setSample(next.catalog.channels.take(5).map { it.name })
                if (!next.catalog.complete) {
                    val missing = next.catalog.notes.joinToString("،") { it.section }
                    status.text = status.text.toString() + " · أقسام لم تُقرأ: " + missing
                }
            }
            is Stage.Failed -> { status.text = Text.reason(next.reason); setSample(emptyList()) }
            is Stage.Saved -> { status.text = Text.SAVED + " · " + next.record.label; setSample(emptyList()) }
        }
        showCleartextNote()
        hint.text = Text.HINT
        renderSaved()
    }

    /** The channel names as chips, in the same right-to-left order as everything else, never a line hanging left. */
    private fun setSample(names: List<String>) {
        sampleRow.removeAllViews()
        sampleRow.visibility = if (names.isEmpty()) View.GONE else View.VISIBLE
        // Added in reading order and spaced from the start, so the first channel is the first one he reads whichever
        // direction the configuration resolves to.
        for (n in names.take(5)) {
            val chip = TextView(context).apply {
                text = n
                textSize = IptvUnits.sp(resources, 16f)
                setTextColor(Chrome.text)
                gravity = Gravity.CENTER
                layoutDirection = LAYOUT_DIRECTION_LOCALE
                setPadding(u(12f), u(4f), u(12f), u(4f))
                // Two lines and a height that grows with them: a fixed 26-unit box cut the second line of a long channel
                // name in half, and the name is the one thing the chip is for.
                maxLines = 2
                background = GradientDrawable().apply {
                    setColor(Chrome.key)
                    cornerRadius = u(999f).toFloat()
                    setStroke(u(1f), Chrome.stroke)
                }
            }
            sampleRow.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { marginStart = u(6f) })
        }
    }

    /** The saved list grows to fill the screen only when there is something in it; empty, it is one honest line. */
    private fun renderSaved() {
        savedRows.removeAllViews()
        val list = controller?.sources() ?: emptyList()
        val lp = savedCard.layoutParams as LinearLayout.LayoutParams
        if (list.isEmpty()) {
            savedTitle.text = Text.EMPTY
            val body = text(16f, Chrome.muted).apply { text = Text.EMPTY_BODY }
            savedRows.addView(body, LinearLayout.LayoutParams(-1, -2))
            lp.height = LinearLayout.LayoutParams.WRAP_CONTENT
            lp.weight = 0f
        } else {
            savedTitle.text = "المصادر المحفوظة (${list.size})"
            for (record in list) {
                val row = SavedRow(context, record.id, record.label, Text.sourceRow(record))
                row.setOnClickListener { onOpenSource?.invoke(record.id) }
                savedRows.addView(row, LinearLayout.LayoutParams(-1, u(64f)).apply { topMargin = u(6f) })
            }
            lp.height = 0
            lp.weight = 1f
        }
        savedCard.layoutParams = lp
    }

    // ---- the chrome, in one place, so swapping in the design-kit touches nothing else ----

    private fun text(sizeSp: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        textSize = IptvUnits.sp(resources, sizeSp)
        setTextColor(color)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        layoutDirection = LAYOUT_DIRECTION_LOCALE
    }

    private fun rowOf(vararg views: View) = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutDirection = LAYOUT_DIRECTION_LOCALE
        gravity = Gravity.CENTER_VERTICAL
        for (v in views) addView(v, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = u(8f) })
    }

    private fun card(color: Int, radiusDp: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = u(radiusDp).toFloat()
        setStroke(u(1f), Chrome.stroke)
    }

    private fun u(v: Float): Int = IptvUnits.px(resources, v)
}

/** A field the remote can focus: a short caption above, and the value under it. A password shows dots, never text. */
internal class FieldBox(context: Context, private val label: String, private val secret: Boolean) : FrameLayout(context) {
    var onSubmit: ((String) -> Unit)? = null
    var onActivate: ((FieldBox) -> Unit)? = null
    var value: String = ""
        private set
    private val caption = TextView(context).apply {
        text = label
        textSize = IptvUnits.sp(resources, 16f)
        setTextColor(Chrome.muted)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        layoutDirection = LAYOUT_DIRECTION_LOCALE
    }
    private val text = TextView(context).apply {
        textSize = IptvUnits.sp(resources, 16f)
        setTextColor(Chrome.text)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        layoutDirection = LAYOUT_DIRECTION_LOCALE
    }

    init {
        isFocusable = true
        isClickable = true
        background = GradientDrawable().apply {
            setColor(Chrome.field)
            cornerRadius = 12f * resources.displayMetrics.density
            setStroke((1.5f * resources.displayMetrics.density).toInt(), Chrome.stroke)
        }
        setPadding(u(14f), u(8f), u(14f), u(8f))
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_LOCALE
            addView(caption, LinearLayout.LayoutParams(-1, -2))
            addView(text, LinearLayout.LayoutParams(-1, -2))
        }
        addView(column, LayoutParams(-1, -1))
        refresh()
        setOnFocusChangeListener { _, has ->
            (background as GradientDrawable).setStroke(
                ((if (has) 2.5f else 1.5f) * resources.displayMetrics.density).toInt(),
                if (has) Chrome.amber else Chrome.stroke
            )
        }
        setOnClickListener { onActivate?.invoke(this) }
    }

    fun setValue(v: String) { value = v; refresh() }
    fun append(s: String) { value += s; refresh() }
    fun backspace() { if (value.isNotEmpty()) { value = value.dropLast(1); refresh() } }
    fun clear() { value = ""; refresh() }

    /** Written again once the field is in a window: a caption that does not paint is worse than no caption. */
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        caption.text = label
        refresh()
    }

    private fun refresh() {
        text.text = when {
            value.isEmpty() -> EMPTY_VALUE
            secret -> "\u2022".repeat(value.length.coerceAtMost(16))
            else -> value
        }
        text.setTextColor(if (value.isEmpty()) Chrome.faint else Chrome.text)
    }

    private fun u(v: Float) = IptvUnits.px(resources, v)

    companion object { const val EMPTY_VALUE = "لم يُدخل بعد" }
}

internal class Button(context: Context, label: String, primary: Boolean = true) : FrameLayout(context) {
    private val text = TextView(context).apply {
        this.text = label
        textSize = IptvUnits.sp(resources, 16f)
        setTextColor(if (primary) Chrome.amberText else Chrome.amber)
        gravity = Gravity.CENTER
        layoutDirection = LAYOUT_DIRECTION_LOCALE
    }

    init {
        isFocusable = true
        isClickable = true
        // Gold means live in this kit, so only the button that commits carries it; the other one is an outline.
        background = GradientDrawable().apply {
            if (primary) setColor(Chrome.amber) else setColor(Chrome.key)
            cornerRadius = 999f
            if (!primary) setStroke((1f * resources.displayMetrics.density).toInt(), Chrome.amber)
        }
        addView(text, LayoutParams(-1, -1))
    }
}

/** One saved source: its name, what it holds, and that it opens. */
internal class SavedRow(context: Context, val id: String, label: String, body: String) : FrameLayout(context) {
    private val name = TextView(context).apply {
        text = label
        textSize = IptvUnits.sp(resources, 16f)
        setTextColor(Chrome.text)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        layoutDirection = LAYOUT_DIRECTION_LOCALE
        maxLines = 2
    }
    private val detail = TextView(context).apply {
        text = body
        textSize = IptvUnits.sp(resources, 16f)
        setTextColor(Chrome.muted)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        layoutDirection = LAYOUT_DIRECTION_LOCALE
        // One line, cut with a visible ellipsis: a long URL used to take the row's width and push the name into a wrap
        // the 52-unit row then clipped.
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
    }

    init {
        isFocusable = true
        isClickable = true
        background = GradientDrawable().apply {
            setColor(Chrome.field)
            cornerRadius = 12f * resources.displayMetrics.density
            setStroke((1f * resources.displayMetrics.density).toInt(), Chrome.stroke)
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = LAYOUT_DIRECTION_LOCALE
            gravity = Gravity.CENTER_VERTICAL
            setPadding(u(16f), 0, u(16f), 0)
            addView(name, LinearLayout.LayoutParams(0, -1, 1f))
            addView(detail, LinearLayout.LayoutParams(0, -1, 0.6f).apply { marginStart = u(12f) })
        }
        addView(row, LayoutParams(-1, -1))
        setOnFocusChangeListener { _, has ->
            (background as GradientDrawable).setStroke(
                ((if (has) 2.5f else 1f) * resources.displayMetrics.density).toInt(),
                if (has) Chrome.amber else Chrome.stroke
            )
        }
    }

    private fun u(v: Float) = IptvUnits.px(resources, v)
}

/** The brand's colours, held here so the design-kit swap is one file. */
internal object Chrome {
    val bg = Color.parseColor("#0B1437")
    val panel = Color.parseColor("#16224A")
    val field = Color.parseColor("#0F1A3C")
    val key = Color.parseColor("#1D2A57")
    val stroke = Color.parseColor("#2B3A6B")
    val amber = Color.parseColor("#F5B32C")
    val amberText = Color.parseColor("#1A1200")
    val warn = Color.parseColor("#FFB4A2")
    val text = Color.parseColor("#FFFFFF")
    val muted = Color.parseColor("#9AA6C7")
    val faint = Color.parseColor("#5C6892")
}
