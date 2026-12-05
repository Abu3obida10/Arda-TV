package com.uobidah.madridtv.radio

import com.uobidah.madridtv.designkit.Radius
import com.uobidah.madridtv.designkit.Space
import com.uobidah.madridtv.designkit.Stage

/** A rectangle on the 1280x720 design stage, in design units (1 unit = 1dp at 720p). */
data class Rect(val l: Float, val t: Float, val r: Float, val b: Float) {
    val w: Float get() = r - l
    val h: Float get() = b - t
    val cx: Float get() = (l + r) / 2f
    val cy: Float get() = (t + b) / 2f
}

enum class TextRole { TITLE, HINT, NAME, STATUS, DETAIL, FOOTER, BUTTON }

enum class Glyph { PLAY, PAUSE, STOP, RETRY, NONE }

/** Everything the screen draws, as data. The view is a renderer of this list and adds nothing of its own. */
sealed class Element {
    data class Label(val role: TextRole, val text: String, val rect: Rect) : Element()
    data class Row(
        val index: Int, val rect: Rect, val name: String, val subtitle: String,
        val playing: Boolean, val focused: Boolean
    ) : Element()
    data class Panel(val rect: Rect, val failed: Boolean) : Element()
    data class Button(
        val control: Control, val rect: Rect, val label: String, val glyph: Glyph, val focused: Boolean
    ) : Element()
    data class Spinner(val cx: Float, val cy: Float, val radius: Float, val angleDeg: Float) : Element()
    /** One chevron in the column's bottom margin: it answers "is there more below" and nothing else. */
    data class Cue(val cx: Float, val cy: Float, val halfW: Float, val halfH: Float) : Element()
}

/**
 * The screen's geometry and its drawing plan, with no Android in it: a test can prove what will be drawn, where,
 * and that the drawn controls are exactly the controls the controller handles, without a device.
 *
 * RTL: the list is the right-hand column because Arabic reads from the right; the now-playing panel takes the
 * rest of the width. Coordinates are absolute on the stage, the same way the other screens place content.
 */
object RadioLayout {
    const val W: Float = Stage.W_DP
    const val H: Float = Stage.H_DP
    const val MARGIN: Float = Space.SCREEN

    // Right-hand station column: the list is the screen, so it starts where the now-playing column ends.
    const val LIST_L: Float = 500f
    const val LIST_R: Float = W - MARGIN
    const val ROW_TOP: Float = 168f
    const val ROW_H: Float = 96f
    const val ROW_GAP: Float = 14f

    /**
     * How many rows the column shows at once: the space between the header and the footer holds four rows and the
     * gaps between them (4 x 96 + 3 x 14 = 426). A fifth row would run into the footer, and shrinking the rows to
     * fit one more is not an option because a row is sized from the ink of the longest name in it.
     */
    const val VISIBLE_ROWS: Int = 4
    const val VIEW_TOP: Float = ROW_TOP
    const val VIEW_BOTTOM: Float = ROW_TOP + VISIBLE_ROWS * ROW_H + (VISIBLE_ROWS - 1) * ROW_GAP

    /** The cue lives in the margin between the column and the footer, so it never touches a row. */
    const val CUE_CY: Float = 614f
    const val CUE_HALF_W: Float = 16f
    const val CUE_HALF_H: Float = 9f
    const val FOOTER_TOP: Float = 636f

    // Now-playing column: narrow, and it carries the station, its state and its kind. It is not a frame around
    // nothing, and the list takes the rest of the screen.
    const val PANEL_L: Float = MARGIN
    const val PANEL_R: Float = LIST_L - Space.XL
    const val PANEL_T: Float = 168f
    const val PANEL_B: Float = 604f

    const val BUTTON_TOP: Float = 430f
    const val BUTTON_H: Float = 104f

    /** Row [i]'s rect on the current page. The page scrolls by whole rows, so a row is either here or not drawn. */
    fun rowRect(i: Int, firstVisible: Int = 0): Rect {
        val t = ROW_TOP + (i - firstVisible) * (ROW_H + ROW_GAP)
        return Rect(LIST_L, t, LIST_R, t + ROW_H)
    }

    /** The station rows this page shows. Anything outside this range is not drawn at all, never half drawn. */
    fun drawnRows(c: RadioController): IntRange {
        val n = c.stations.size
        val first = c.firstVisible.coerceIn(0, maxOf(0, n - VISIBLE_ROWS))
        return first until minOf(n, first + VISIBLE_ROWS)
    }

    fun buttonRect(): Rect = Rect(PANEL_L + 20f, BUTTON_TOP, PANEL_R - 20f, BUTTON_TOP + BUTTON_H)

    fun titleRect(): Rect = Rect(LIST_L, 40f, LIST_R, 104f)
    fun hintRect(): Rect = Rect(LIST_L, 108f, LIST_R, 142f)
    fun nameRect(): Rect = Rect(PANEL_L + 20f, PANEL_T + 36f, PANEL_R - 20f, PANEL_T + 116f)
    fun statusRect(): Rect = Rect(PANEL_L + 20f, PANEL_T + 124f, PANEL_R - 20f, PANEL_T + 164f)
    fun detailRect(): Rect = Rect(PANEL_L + 20f, PANEL_T + 172f, PANEL_R - 20f, PANEL_T + 212f)
    /** What kind of stream is on: a live station or a recitation. Always drawn, so the column is never half empty. */
    fun kindRect(): Rect = Rect(PANEL_L + 20f, PANEL_T + 220f, PANEL_R - 20f, PANEL_T + 256f)
    /** Idle has no now-playing state to show, so the card says what to do and stops at the last line it holds. */
    fun idleHintRect(): Rect = Rect(PANEL_L + 20f, PANEL_T + 176f, PANEL_R - 20f, PANEL_T + 212f)

    /**
     * The card's own height follows what it holds. A card drawn full height around two short lines is a frame
     * around nothing, and the screen has no third to give away.
     */
    fun panelRect(c: RadioController): Rect =
        Rect(PANEL_L, PANEL_T, PANEL_R, PANEL_T + if (c.status == RadioStatus.IDLE) 240f else PANEL_B - PANEL_T)
    fun footerRect(): Rect = Rect(MARGIN, FOOTER_TOP, W - MARGIN, 684f)

    /** True when there is at least one station below the page on screen, which is exactly when the cue is drawn. */
    fun hasMoreBelow(c: RadioController): Boolean =
        c.firstVisible + VISIBLE_ROWS < c.stations.size

    /** The button's corner radius: a pill, so a 100dp-high target never looks like a card. */
    const val BUTTON_RADIUS: Float = Radius.PILL

    fun statusText(c: RadioController): String = when (c.status) {
        RadioStatus.IDLE -> "لم يتم اختيار إذاعة"
        RadioStatus.LOADING -> "جارٍ التحميل…"
        RadioStatus.PLAYING -> "يُشغَّل الآن"
        RadioStatus.PAUSED -> "متوقف مؤقتاً"
        RadioStatus.ERROR -> "تعذّر التشغيل"
    }

    /**
     * A failure the owner can act on. The decoder's raw code ("ERROR_CODE_IO_NETWORK_CONNECTION_FAILED") is a
     * diagnostic, not a sentence for a TV three metres away, so it never reaches the screen.
     */
    fun errorLine(raw: String?): String = when {
        raw == null -> "تعذّر التشغيل"
        raw.contains("NETWORK", true) || raw.contains("IO_", true) || raw.contains("TIMEOUT", true) ->
            "تأكد من اتصال الإنترنت ثم أعد المحاولة"
        else -> "تعذّر الوصول إلى البث، أعد المحاولة بعد قليل"
    }

    private fun buttonLabel(c: RadioController): String = when (c.status) {
        RadioStatus.PLAYING -> "إيقاف مؤقت"
        RadioStatus.PAUSED -> "تشغيل"
        RadioStatus.LOADING -> "إلغاء"
        RadioStatus.ERROR -> "إعادة المحاولة"
        RadioStatus.IDLE -> ""
    }

    private fun buttonGlyph(c: RadioController): Glyph = when (c.status) {
        RadioStatus.PLAYING -> Glyph.PAUSE
        RadioStatus.PAUSED -> Glyph.PLAY
        // The spinner is the icon while a stream is opening: a stop square under it drew as one tangled mark.
        RadioStatus.LOADING -> Glyph.NONE
        RadioStatus.ERROR -> Glyph.RETRY
        RadioStatus.IDLE -> Glyph.PLAY
    }

    /** The whole frame for the current state. [angleDeg] drives the loading spinner; nothing else animates. */
    fun plan(c: RadioController, angleDeg: Float): List<Element> {
        val out = ArrayList<Element>(c.stations.size + 6)
        out.add(Element.Label(TextRole.TITLE, "الراديو", titleRect()))
        out.add(Element.Label(TextRole.HINT, "اختر إذاعة من القائمة", hintRect()))

        val cur = c.nowPlaying
        val first = c.firstVisible.coerceIn(0, maxOf(0, c.stations.size - VISIBLE_ROWS))
        for (i in drawnRows(c)) {
            val s = c.stations[i]
            out.add(
                Element.Row(
                    index = i, rect = rowRect(i, first), name = s.name, subtitle = s.subtitle,
                    playing = cur != null && cur.id == s.id && c.status != RadioStatus.ERROR,
                    focused = c.focus == Control.StationRow(i)
                )
            )
        }

        out.add(Element.Panel(panelRect(c), failed = c.status == RadioStatus.ERROR))
        out.add(Element.Label(TextRole.NAME, cur?.name ?: "", nameRect()))
        out.add(Element.Label(TextRole.STATUS, statusText(c), statusRect()))
        if (c.status == RadioStatus.IDLE) {
            out.add(Element.Label(TextRole.HINT, "اضغط OK على اسم إذاعة للبدء", idleHintRect()))
        } else {
            out.add(Element.Label(TextRole.HINT, cur?.subtitle ?: "", kindRect()))
        }
        if (c.status == RadioStatus.ERROR) {
            out.add(Element.Label(TextRole.DETAIL, errorLine(c.errorText), detailRect()))
        }

        for (ctl in c.controls()) {
            when (ctl) {
                is Control.StationRow -> Unit // the row itself is the control and is already drawn
                Control.PlayPause, Control.Retry -> out.add(
                    Element.Button(
                        control = ctl, rect = buttonRect(), label = buttonLabel(c),
                        glyph = buttonGlyph(c), focused = c.focus == ctl
                    )
                )
            }
        }

        if (c.status == RadioStatus.LOADING) {
            out.add(Element.Spinner(PANEL_L + 76f, BUTTON_TOP + BUTTON_H / 2f, 26f, angleDeg))
        }

        // A cue that lies in either direction is worse than no cue: it is drawn only while a row is below the page,
        // and it sits in the margin under the column so it never touches a row.
        if (hasMoreBelow(c)) out.add(Element.Cue((LIST_L + LIST_R) / 2f, CUE_CY, CUE_HALF_W, CUE_HALF_H))

        out.add(Element.Label(TextRole.FOOTER, "OK اختيار · رجوع للخروج", footerRect()))
        return out
    }

    /** The controls this plan actually draws. Equal to [RadioController.controls] by construction, and asserted. */
    fun drawnControls(plan: List<Element>): List<Control> {
        val out = ArrayList<Control>()
        for (e in plan) when (e) {
            is Element.Row -> out.add(Control.StationRow(e.index))
            is Element.Button -> out.add(e.control)
            else -> Unit
        }
        return out
    }
}
