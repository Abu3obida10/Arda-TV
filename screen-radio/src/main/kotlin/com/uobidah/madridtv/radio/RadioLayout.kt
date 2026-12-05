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

enum class Glyph { PLAY, PAUSE, STOP, RETRY }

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

    // Right-hand station column.
    const val LIST_L: Float = 830f
    const val LIST_R: Float = W - MARGIN
    const val ROW_TOP: Float = 168f
    const val ROW_H: Float = 96f
    const val ROW_GAP: Float = 14f

    // Now-playing panel.
    const val PANEL_L: Float = MARGIN
    const val PANEL_R: Float = LIST_L - Space.XXL
    const val PANEL_T: Float = 168f
    const val PANEL_B: Float = 604f

    const val BUTTON_TOP: Float = 430f
    const val BUTTON_H: Float = 104f

    fun rowRect(i: Int): Rect {
        val t = ROW_TOP + i * (ROW_H + ROW_GAP)
        return Rect(LIST_L, t, LIST_R, t + ROW_H)
    }

    fun buttonRect(): Rect = Rect(PANEL_L + 120f, BUTTON_TOP, PANEL_R - 120f, BUTTON_TOP + BUTTON_H)

    fun titleRect(): Rect = Rect(LIST_L, 40f, LIST_R, 104f)
    fun hintRect(): Rect = Rect(LIST_L, 108f, LIST_R, 142f)
    fun nameRect(): Rect = Rect(PANEL_L + 32f, PANEL_T + 44f, PANEL_R - 32f, PANEL_T + 108f)
    fun statusRect(): Rect = Rect(PANEL_L + 32f, PANEL_T + 124f, PANEL_R - 32f, PANEL_T + 164f)
    fun detailRect(): Rect = Rect(PANEL_L + 32f, PANEL_T + 172f, PANEL_R - 32f, PANEL_T + 212f)
    fun footerRect(): Rect = Rect(MARGIN, 636f, W - MARGIN, 684f)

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
        RadioStatus.LOADING -> Glyph.STOP
        RadioStatus.ERROR -> Glyph.RETRY
        RadioStatus.IDLE -> Glyph.PLAY
    }

    /** The whole frame for the current state. [angleDeg] drives the loading spinner; nothing else animates. */
    fun plan(c: RadioController, angleDeg: Float): List<Element> {
        val out = ArrayList<Element>(c.stations.size + 6)
        out.add(Element.Label(TextRole.TITLE, "الراديو", titleRect()))
        out.add(Element.Label(TextRole.HINT, "اختر إذاعة من القائمة", hintRect()))

        val cur = c.nowPlaying
        for (i in c.stations.indices) {
            val s = c.stations[i]
            out.add(
                Element.Row(
                    index = i, rect = rowRect(i), name = s.name, subtitle = s.subtitle,
                    playing = cur != null && cur.id == s.id && c.status != RadioStatus.ERROR,
                    focused = c.focus == Control.StationRow(i)
                )
            )
        }

        out.add(Element.Panel(Rect(PANEL_L, PANEL_T, PANEL_R, PANEL_B), failed = c.status == RadioStatus.ERROR))
        out.add(Element.Label(TextRole.NAME, cur?.name ?: "الراديو", nameRect()))
        out.add(Element.Label(TextRole.STATUS, statusText(c), statusRect()))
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
