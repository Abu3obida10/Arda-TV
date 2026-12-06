package com.uobidah.madridtv.screendetails

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Space
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.designkit.dp

/**
 * The league table, drawn as rows of fixed type.
 *
 * Two rules decide the shape of this block, and both come from what he complains about:
 *
 * 1. The type never shrinks to fit. A twenty-row table squeezed until it fits is unreadable at three metres, so the
 *    block grows instead: the page scrolls, the table does not compress. The only thing that changes with the window is
 *    the width the club name is given, never its size.
 * 2. A club name is never clipped. The name column takes every pixel the value cells leave, and the value cells are
 *    sized from the widest reading the file publishes, so the column that has to hold «بريستون نورث إيند» is the
 *    column that gets the room. A name that does not fit is a defect, and the test measures it rather than looking.
 *
 * The two clubs of the match are marked in the page's gold, and nothing else is: a table where every row is emphasised
 * has no emphasis at all.
 */
object LeagueTableBlock {

    const val TITLE = "ترتيب الدوري"

    /** The column headings, in the order the file publishes them. No لعب column: the feed does not carry a played count. */
    val HEADINGS = listOf("الفريق", "فاز", "تعادل", "خسر", "له", "عليه", "النقاط")

    /** The widest value a cell can hold: a three-digit count. Measured once, so every value column is one width. */
    private val VALUE_SAMPLES = listOf("999", "20", "0")

    /** The crest square, in dp. Small enough that the name column keeps its room, big enough to be a crest at 3m. */
    private const val CREST_DP = 18f

    /**
     * [crest] is the page's image loader, passed in rather than reached for: this block owns no cache and no network,
     * and the caller already has both. It is asked for the club's published crest and may answer null, in which case
     * the row draws its name in the room the crest would have used, so a missing crest never clips a name.
     */
    fun build(context: Context, ui: LeagueTableUi, crest: ((String) -> Drawable?)? = null): LinearLayout {
        val block = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
        val cell = valueCellPx(context)
        block.addView(row(context, headings(context, cell), cell, header = true), matchWidth())
        for (r in ui.rows) {
            block.addView(row(context, cells(context, r, cell, crest), cell, highlight = r.isMatchSide), matchWidth())
        }
        return block
    }

    /** The square a crest is drawn in. Named so the test measures the same number the block uses. */
    fun crestPx(context: Context): Int = context.dp(CREST_DP)

    private fun matchWidth() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    private fun headings(context: Context, cell: Int): List<View> = HEADINGS.mapIndexed { i, h ->
        if (i == 0) nameCell(context, h, muted = true) else fixedCell(context, h, cell, Type.CAPTION, Palette.textMuted)
    }

    private fun cells(context: Context, r: LeagueRowUi, cell: Int, crest: ((String) -> Drawable?)?): List<View> {
        val colour = if (r.isMatchSide) Palette.gold400 else Palette.textPrimary
        return listOf(
            nameRow(context, r, crest),
            fixedCell(context, r.won?.toString() ?: "", cell, Type.LABEL, colour),
            fixedCell(context, r.drawn?.toString() ?: "", cell, Type.LABEL, colour),
            fixedCell(context, r.lost?.toString() ?: "", cell, Type.LABEL, colour),
            fixedCell(context, r.goalsFor?.toString() ?: "", cell, Type.LABEL, colour),
            fixedCell(context, r.goalsAgainst?.toString() ?: "", cell, Type.LABEL, colour),
            fixedCell(context, r.points?.toString() ?: "", cell, Type.LABEL, colour)
        )
    }

    private fun row(context: Context, cells: List<View>, cell: Int, header: Boolean = false, highlight: Boolean = false): LinearLayout {
        val l = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, context.dp(if (header) Space.XS else Space.S), 0, context.dp(if (header) Space.XS else Space.S))
            if (highlight) setBackgroundColor(Palette.cardStrong)
        }
        cells.forEachIndexed { i, v ->
            if (i == 0) l.addView(v, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            else l.addView(v, LinearLayout.LayoutParams(cell, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        return l
    }

    /**
     * A club row's name cell: the crest in its square, then the rank and the name on one line. The name takes every
     * pixel the crest and the value columns leave, and a crest the loader cannot produce gives its square back to the
     * name rather than leaving a hole.
     */
    private fun nameRow(context: Context, r: LeagueRowUi, crest: ((String) -> Drawable?)?): View {
        val wrap = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
        }
        val drawable = r.crest?.let { url -> crest?.invoke(url) }
        if (drawable != null) {
            val size = crestPx(context)
            val iv = ImageView(context).apply {
                setImageDrawable(drawable)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            wrap.addView(iv, LinearLayout.LayoutParams(size, size).apply { marginEnd = context.dp(Space.XS) })
        }
        wrap.addView(
            nameCell(context, listOfNotNull(r.rank?.toString(), r.name).joinToString("  "), muted = false, highlight = r.isMatchSide),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        return wrap
    }

    /** The name cell: one line, the whole width the value cells leave, never wrapped into a second line. */
    private fun nameCell(context: Context, text: String, muted: Boolean, highlight: Boolean = false): TextView =
        Txt.make(
            context, text, if (muted) Type.CAPTION else Type.LABEL,
            when {
                muted -> Palette.textMuted
                highlight -> Palette.gold400
                else -> Palette.textPrimary
            },
            bold = !muted, maxLines = 1, gravity = Gravity.START
        )

    /** A value cell: Latin digits, left-to-right, centred in its own fixed width so the column holds. */
    private fun fixedCell(context: Context, text: String, widthPx: Int, sp: Float, colour: Int): TextView =
        Txt.make(context, text, sp, colour, bold = false, maxLines = 1, gravity = Gravity.CENTER).apply {
            textDirection = View.TEXT_DIRECTION_LTR
            minWidth = widthPx
        }

    /** The value cell's width, measured from the widest reading rather than picked from a number someone liked. */
    fun valueCellPx(context: Context): Int {
        var widest = 0
        for (v in VALUE_SAMPLES) {
            val tv = Txt.make(context, v, Type.LABEL, Palette.textPrimary, bold = false)
            tv.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            widest = maxOf(widest, tv.measuredWidth)
        }
        return widest + context.dp(Space.L)
    }
}
