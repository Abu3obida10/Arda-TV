package com.uobidah.madridtv

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.KeyEvent
import android.view.View
import com.uobidah.madridtv.contracts.LeagueTable
import com.uobidah.madridtv.designkit.Kufi
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Radius
import com.uobidah.madridtv.designkit.Space
import com.uobidah.madridtv.designkit.Type

/**
 * The standings screen: the league tables match_table.json publishes, one league at a time.
 *
 * Drawn on the kit's surface, so every measurement here is a design unit and is turned into pixels by [u]. LEFT and RIGHT
 * walk the leagues, UP and DOWN walk the rows and scroll the table, BACK leaves. The table is drawn from the row the focus
 * is on, so a league with more rows than fit still reaches its last club.
 */
class StandingsView(
    context: Context,
    tables: List<LeagueTable>,
    /** The club's crest as pixels, by the ysscores team id the table publishes. Null while it is not cached: no crest. */
    private val crest: (String?) -> android.graphics.Bitmap? = { null }
) : View(context) {

    /** Set by the host: BACK on the table leaves the screen. */
    var onExit: (() -> Unit)? = null

    /** The tables worth drawing: a table with no rows is not a table. */
    private val leagues: List<LeagueTable> = tables.filter { it.rows.isNotEmpty() }

    private var league = 0
    private var row = 0
    private var top = 0

    private val d = resources.displayMetrics.density
    private fun u(v: Float): Float = v * d
    private val face: Typeface = Kufi.medium(context)
    private val faceBold: Typeface = Kufi.bold(context)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textAlign = Paint.Align.RIGHT }
    private val rect = RectF()

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        setBackgroundColor(Palette.bgDeep)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width / d
        val h = height / d
        val margin = Space.XL
        val headY = margin
        paint.color = Palette.gold300
        text.textSize = u(Type.TITLE)
        text.typeface = faceBold
        canvas.drawText("الترتيب", w - margin, headY + Type.TITLE, text)

        if (leagues.isEmpty()) {
            text.textSize = u(Type.BODY)
            text.typeface = face
            paint.color = Palette.textMuted
            canvas.drawText("لا يوجد جدول منشور", w - margin, headY + Type.TITLE + Space.XXL, text)
            return
        }

        val table = leagues[league.coerceIn(0, leagues.size - 1)]
        // The league line, and the source's own flag when it could not read the table completely.
        text.textSize = u(Type.LABEL)
        text.typeface = face
        paint.color = Palette.textMuted
        val flag = if (table.complete) "" else "  ·  جدول غير مكتمل"
        canvas.drawText(table.nameLatin + flag, w - margin, headY + Type.TITLE + Space.L, text)
        // Which league of how many: LEFT and RIGHT move between them.
        canvas.drawText("${league + 1}/${leagues.size}", margin, headY + Type.TITLE + Space.L, text)

        val rowH = Space.XXL + Space.S
        val headTop = headY + Type.TITLE + Space.XXL + Space.S
        val colY = headTop + Space.L
        val cols = listOf("ل", "ف", "ت", "خ", "نقاط")
        text.textSize = u(Type.CAPTION)
        paint.color = Palette.textMuted
        var x = margin + Space.XXXL
        for (c in cols) { canvas.drawText(c, x, colY, text); x += Space.XXXL }
        text.textAlign = Paint.Align.LEFT
        canvas.drawText("الفريق", w - margin - Space.L, colY, text)
        text.textAlign = Paint.Align.RIGHT

        paint.color = Palette.stroke
        canvas.drawRect(margin, colY + Space.S, w - margin, colY + Space.S + u(1f), paint)

        val firstY = colY + Space.XL + Space.S
        val fits = (((h - firstY - margin) / rowH).toInt()).coerceAtLeast(1)
        if (row < top) top = row
        if (row >= top + fits) top = row - fits + 1
        val visible = table.rows.drop(top).take(fits)
        var y = firstY
        for ((i, r) in visible.withIndex()) {
            val index = top + i
            if (index == row) {
                rect.set(margin - Space.S, y - Space.XS, w - margin + Space.S, y + rowH - Space.M)
                paint.color = Palette.card
                canvas.drawRoundRect(rect, u(Radius.CHIP), u(Radius.CHIP), paint)
            }
            val base = y + Type.BODY
            text.textSize = u(Type.BODY)
            text.typeface = if (index == row) faceBold else face
            paint.color = if (index == row) Palette.gold300 else Palette.textPrimary
            text.textAlign = Paint.Align.RIGHT
            canvas.drawText(r.rank.toString(), w - margin - Space.L, base, text)
            text.textAlign = Paint.Align.LEFT
            val nameX = w - margin - Space.XXXL - Space.XL
            // A club name is drawn at the row's size only if it fits the room between the crest and the rank column. A
            // long Arabic name used to run straight over the played/won/drawn/lost numbers, which is unreadable in both
            // directions: the name shrinks to the caption size first, and only a name still too long is cut with an
            // ellipsis rather than drawn over the table.
            val nameRoom = (w - margin - Space.L) - nameX
            var nameSize = Type.BODY
            text.textSize = u(nameSize)
            var nameW = text.measureText(r.nameAr)
            while (nameW > nameRoom && nameSize > Type.CAPTION) {
                nameSize -= 1f
                text.textSize = u(nameSize)
                nameW = text.measureText(r.nameAr)
            }
            val shown = if (nameW > nameRoom) {
                // Cut from the end until the name and its ellipsis fit the room. Done on the paint itself rather than
                // through TextUtils, which wants a TextPaint and this view draws with a plain one.
                var cut = r.nameAr
                while (cut.isNotEmpty() && text.measureText("$cut…") > nameRoom) cut = cut.dropLast(1)
                "$cut…"
            } else r.nameAr
            canvas.drawText(shown, nameX, base, text)
            // The crest sits to the left of the name, the same size as a line of the row. No crest, no gap: the name
            // keeps its place and the row is not drawn short.
            val bmp = crest(r.teamId)
            if (bmp != null) {
                val size = Space.XXL
                val cx = nameX - Space.XXXL - Space.S - size
                rect.set(cx, y + (rowH - size) / 2f - Space.XS, cx + size, y + (rowH + size) / 2f - Space.XS)
                paint.isFilterBitmap = true
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawBitmap(bmp, null, rect, paint)
            }
            var cx = margin + Space.XXXL
            text.textAlign = Paint.Align.RIGHT
            paint.color = if (index == row) Palette.textPrimary else Palette.textMuted
            for (n in listOf(r.won + r.drawn + r.lost, r.won, r.drawn, r.lost, r.points)) {
                canvas.drawText(n.toString(), cx, base, text); cx += Space.XXXL
            }
            y += rowH
        }
        if (table.rows.size > fits) {
            paint.color = Palette.textMuted
            text.textSize = u(Type.CAPTION)
            text.typeface = face
            canvas.drawText("${row + 1}/${table.rows.size}", w - margin, h - margin, text)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val table = leagues.getOrNull(league) ?: return false
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_DOWN -> if (row < table.rows.size - 1) { row++; invalidate(); return true }
            KeyEvent.KEYCODE_DPAD_UP -> if (row > 0) { row--; invalidate(); return true }
            KeyEvent.KEYCODE_DPAD_LEFT -> if (league < leagues.size - 1) { league++; row = 0; top = 0; invalidate(); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (league > 0) { league--; row = 0; top = 0; invalidate(); return true }
            KeyEvent.KEYCODE_BACK -> { onExit?.invoke(); return true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
