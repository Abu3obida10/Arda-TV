package com.uobidah.madridtv.browserplayer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Type

/**
 * A list of choices over the picture: the stream's audio tracks, its subtitle tracks, its qualities, the streams the
 * app can open. Every row either picks something or says why there is nothing to pick, so opening it is never a press
 * that does nothing.
 *
 * Two marks, as the design draws them: the row holding the current value carries a white hairline, and the row that
 * has focus carries a gold one. With nothing focused the panel shows white only. The panel is drawn over the chrome,
 * which stays visible behind it, and it is sized from the frame rather than from dp so it is the same shape on a
 * 720-tall panel and on a 1183-tall one.
 */
internal class OptionsPanel(context: Context) : FrameLayout(context) {

    data class Section(val title: String, val rows: List<MenuRow>)

    private val column = LinearLayout(context)
    private var pick: ((MenuRow) -> Unit)? = null
    private var closed: (() -> Unit)? = null
    private val rowViews = ArrayList<TextView>()
    private val headerViews = ArrayList<TextView>()

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        visibility = GONE
        isClickable = true
        column.orientation = LinearLayout.VERTICAL
        column.layoutDirection = LAYOUT_DIRECTION_RTL
        column.background = GradientDrawable().apply {
            setColor(BrowserTheme.panelBg)
            cornerRadius = context.fdp(24f).toFloat()
            setStroke(context.fdp(2f), Palette.strokeHi)
        }
        // The approved card, in the frame's own units: 617x365 at x65, y560..925 of a 2560x1183 frame.
        addView(column, LayoutParams(1, 1, Gravity.LEFT or Gravity.BOTTOM))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // The approved card's numbers, carried into this frame: no dp, no derived pitch.
        val fw = MeasureSpec.getSize(widthMeasureSpec)
        val fh = MeasureSpec.getSize(heightMeasureSpec)
        if (fw > 0 && fh > 0) {
            val lp = column.layoutParams as LayoutParams
            lp.width = (fw * CARD_W / FRAME_W).toInt()
            lp.height = (fh * CARD_H / FRAME_H).toInt()
            lp.leftMargin = (fw * CARD_X / FRAME_W).toInt()
            // Anchored to the chrome's own top edge when it is known: no frame size or overscan can put the card
            // on top of the time readout, because the card is placed against the thing it must clear.
            val anchored = anchorTop
            lp.bottomMargin = if (anchored > 0) fh - (anchored - gapPx) else fh - ((CARD_Y + CARD_H) * fh / FRAME_H).toInt()
            column.layoutParams = lp
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    val isOpen: Boolean get() = visibility == VISIBLE

    /** Harness hook: the card's box inside the frame, so a test can check that it clears the chrome. */
    internal fun cardBoxForTest(): IntArray = intArrayOf(column.left, column.top, column.right, column.bottom)

    private var anchorTop = 0
    private var gapPx = 0

    /** Places the card's bottom edge a fixed gap above the chrome's top edge. */
    fun anchorAboveChrome(topPx: Int, gap: Int) {
        if (topPx == anchorTop && gap == gapPx) return
        anchorTop = topPx
        gapPx = gap
        requestLayout()
    }

    private var rootSections: List<Section>? = null
    private var submenuFor: ((String) -> List<Section>)? = null
    private var atRoot = true

    /** A flat list: every row picks something, and back closes the panel. */
    fun open(sections: List<Section>, onPick: (MenuRow) -> Unit, onClose: () -> Unit) {
        rootSections = null
        submenuFor = null
        atRoot = true
        pick = onPick
        closed = onClose
        render(sections)
    }

    /**
     * The settings panel: rows that show their current value and open a list of choices. It opens on the first row, so
     * a press of the settings glyph lands on the audio row the way the design draws it.
     */
    fun openRoot(
        sections: List<Section>,
        submenuFor: (String) -> List<Section>,
        onPick: (MenuRow) -> Unit,
        onClose: () -> Unit,
    ) {
        rootSections = sections
        this.submenuFor = submenuFor
        atRoot = true
        pick = onPick
        closed = onClose
        render(sections)
    }

    /** True when the panel took the back press: it closed a submenu, or it closed itself. */
    fun back(): Boolean {
        if (!isOpen) return false
        val root = rootSections
        if (root != null && !atRoot) { atRoot = true; render(root); return true }
        val c = closed
        close()
        c?.invoke()
        return true
    }

    private fun render(sections: List<Section>) {
        column.removeAllViews()
        rowViews.clear()
        headerViews.clear()
        column.setPadding(context.fdp(16f), context.fdp(10f), context.fdp(16f), context.fdp(10f))
        for ((index, section) in sections.withIndex()) {
            if (index > 0) column.addView(View(context), LinearLayout.LayoutParams(1, context.fdp(14f)))
            column.addView(header(section.title), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, HEADER_WEIGHT))
            for (row in section.rows) {
                val v = rowView(row)
                column.addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, ROW_WEIGHT))
                rowViews += (v as MenuRowView).labelView
            }
        }
        visibility = VISIBLE
        (rowViews.firstOrNull { it.isFocusable } ?: rowViews.firstOrNull())?.requestFocus()
    }

    fun close() {
        visibility = GONE
        column.removeAllViews()
        rowViews.clear()
        headerViews.clear()
        pick = null
        closed = null
    }

    /** What a harness can read back: the rows drawn, in order. */
    fun rowsNow(): List<TextView> = rowViews.toList()

    /** Presses the row labelled [label] the way the remote's OK would. False when no such row can be pressed. */
    internal fun clickRow(label: String): Boolean {
        for (i in 0 until column.childCount) {
            val c = column.getChildAt(i)
            if (c is MenuRowView && c.labelView.text.toString() == label && c.isFocusable) return c.performClick()
        }
        return false
    }

    fun headersNow(): List<TextView> = headerViews.toList()

    /** Harness hook: draws a row the way the remote's focus draws it, so a render can prove the gold box. */
    internal fun focusRowForTest(index: Int) {
        val rows = (0 until column.childCount).mapNotNull { column.getChildAt(it) as? MenuRowView }
        rows.forEach { it.forced = false; it.background = null; it.invalidate() }
        val row = rows.getOrNull(index) ?: return
        row.forced = true
        row.background = BrowserTheme.rowBackground(context)
        row.invalidate()
    }

    private fun header(text: String): TextView = TextView(context).apply {
        BrowserTheme.styleText(this, Type.LABEL, Palette.gold300)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, designSp(10f))
        this.text = text
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        layoutDirection = LAYOUT_DIRECTION_RTL
        setPadding(0, context.fdp(4f), 0, context.fdp(4f))
        isFocusable = false
        headerViews += this
    }

    private fun rowView(row: MenuRow): View = MenuRowView(row)

    /** A row with the two marks: a white hairline when it holds the current value, a gold one while it has focus. */
    private inner class MenuRowView(val row: MenuRow) : FrameLayout(context) {

        val labelView = TextView(context).apply {
            text = row.label
            layoutDirection = LAYOUT_DIRECTION_RTL
            // Absolute gravity: the label hugs the right edge and the value the left, whatever direction resolves.
            gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
            BrowserTheme.styleText(
                this, Type.BODY,
                when {
                    row.note -> Palette.textMuted
                    row.selected -> Palette.gold200
                    else -> Palette.textPrimary
                }
            )
            setTextSize(TypedValue.COMPLEX_UNIT_SP, designSp(11f))
        }
        private val valueView = TextView(context).apply {
            text = row.value ?: ""
            visibility = if (row.value.isNullOrBlank()) GONE else VISIBLE
            layoutDirection = LAYOUT_DIRECTION_RTL
            gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL
            BrowserTheme.styleText(this, Type.BODY, Palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, designSp(11f))
        }
        private val hair = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = context.fdp(1.5f).toFloat().coerceAtLeast(1f)
        }

        init {
            layoutDirection = LAYOUT_DIRECTION_RTL
            setPadding(context.fdp(12f), 0, context.fdp(12f), 0)
            // Absolute sides rather than a direction-dependent order: the label is on the right and the value on the
            // left on the television and in a harness render that never resolves RTL, so the picture cannot lie.
            addView(labelView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.RIGHT or Gravity.CENTER_VERTICAL))
            addView(valueView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.LEFT or Gravity.CENTER_VERTICAL))
            setWillNotDraw(false)
            if (row.pickable || row.opens) {
                isFocusable = true
                isClickable = true
                // Flat until it has focus: the design draws one gold outline on the focused row and hairlines elsewhere.
                background = null
                setOnClickListener {
                    val sub = submenuFor
                    if (row.opens && sub != null && row.id != null) {
                        atRoot = false
                        render(sub(row.id))
                    } else {
                        pick?.invoke(row)
                        close()
                        closed?.invoke()
                    }
                }
                setOnFocusChangeListener { v, has ->
                    v.background = if (has) BrowserTheme.rowBackground(context) else null
                    v.animate().scaleX(if (has) 1.01f else 1f).scaleY(if (has) 1.01f else 1f).setDuration(120).start()
                    v.invalidate()
                }
            }
        }

        /** A harness cannot give an unattached tree focus, so a render can force the focused look for a picture. */
        var forced = false

        fun isFocusedNow(): Boolean = hasFocus() || forced

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            // The gold box is the focus mark and it replaces the hairline; the hairline marks a current value only.
            if (isFocusedNow()) return
            val color = if (row.selected) Palette.textPrimary else return
            hair.color = color
            val y = height - hair.strokeWidth / 2f
            canvas.drawLine(paddingLeft.toFloat(), y, (width - paddingRight).toFloat(), y, hair)
        }
    }

    companion object {
        /** A quarter of the frame, the size the parent approved after the three-metre measurement. */
        /** The approved card, in the frame's units: 617x365 at x65, y560 of a 2560x1183 frame. */
        const val FRAME_W = 2560f
        const val FRAME_H = 1183f
        const val CARD_X = 65f
        const val CARD_Y = 560f
        const val CARD_W = 617f
        const val CARD_H = 365f
        /** The header band takes the top of the card and the five rows share the rest evenly, as the picture has them. */
        const val HEADER_WEIGHT = 0.16f
        const val ROW_WEIGHT = 0.168f
    }
}
