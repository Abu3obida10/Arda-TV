package com.uobidah.madridtv.screenallmatches

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.screenallmatches.AmTheme.dp

/**
 * The three directions. Each takes the same rows and builds a structurally different view tree: the grid puts two
 * cards on a line, the list gives each match two lines, the compact form gives it one. Every cell has a fixed height
 * taken from the text it holds, so a long name is shrunk or cut at a word instead of growing the row.
 *
 * All three draw the card in one shape: the two clubs facing each other, each club's goals under that club on that
 * club's own side, the live minute between the two clubs, and the channel and commentator together as one block at the
 * far edge, the least prominent thing on the card. The grid is the one form too narrow for all four on one line; there
 * the channel keeps a line of its own under the clubs, which is the same ranking read downwards.
 */
internal class AmRenderers(private val ctx: Context, host: AmPieces.Host, crests: AmCrests?) {
    private val p = AmPieces(ctx, host, crests)
    private var narrow = false
    private var widthDp = 0
    private var cols = 1
    private var today = ""

    fun render(layout: AmLayout, rows: List<AmRow>, widthDp: Int, today: String, dated: Boolean = false): View {
        narrow = widthDp < 600
        this.widthDp = widthDp
        this.today = today
        p.datedFinished = dated
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            tag = "layout:" + layout.name
            setPadding(dp(ctx, 10), 0, dp(ctx, 10), dp(ctx, 12))
        }
        when (layout) {
            AmLayout.GRID -> {
                cols = if (widthDp >= 700) 2 else 1
                grid(root, rows, cols)
            }
            AmLayout.LIST -> for (r in rows) root.addView(listRow(r), full())
            AmLayout.COMPACT -> for (r in rows) root.addView(compactRow(r), full())
        }
        return root
    }

    private fun full() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { topMargin = dp(ctx, GAP_DP) }

    private fun cell(weight: Float) = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight)
        .apply { marginStart = dp(ctx, GAP_DP); marginEnd = dp(ctx, GAP_DP) }

    /** A fixed box in dp; a negative size is MATCH_PARENT or WRAP_CONTENT and is passed through. */
    private fun fixed(w: Int, h: Int, marginStartDp: Int = 0) = LinearLayout.LayoutParams(
        if (w < 0) w else dp(ctx, w), if (h < 0) h else dp(ctx, h)
    ).apply { if (marginStartDp > 0) marginStart = dp(ctx, marginStartDp) }

    private fun column(): LinearLayout = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

    /** A full-width line that is as tall as what it holds: the club columns grow when a club has goals. */
    private fun grow() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    // ---- grid: two columns on a TV, one on a phone ----

    private fun grid(root: LinearLayout, rows: List<AmRow>, columns: Int) {
        for (chunk in rows.chunked(columns)) {
            val line = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            // Cards in one line are as tall as the tallest of them: a card that carries a scorer line must not sit short
            // beside one that does not, and the line must not come out ragged.
            // cell() keeps the gap between cards; only the height changes, so the line's cards are level.
            for (r in chunk) line.addView(gridCard(r), cell(1f).apply { height = ViewGroup.LayoutParams.MATCH_PARENT })
            repeat(columns - chunk.size) { line.addView(View(ctx), cell(1f)) }
            root.addView(line, full())
        }
    }

    private fun gridCard(r: AmRow): View {
        val box = column()
        if (narrow) {
            topLine(r)?.let { box.addView(it, fixed(ViewGroup.LayoutParams.MATCH_PARENT, LINE_DP)) }
            p.pill(r, today)?.let { box.addView(it, fixed(ViewGroup.LayoutParams.WRAP_CONTENT, LINE_DP)) }
            val gridCap = capFor((widthDp - 20 - GAP_DP) / cols, false)
            box.addView(p.teamColumn(r, true, Type.BODY, 2, NAME2_DP, scoreInward = false, scoreSp = Type.BODY_L, capDp = gridCap), grow())
            box.addView(p.teamColumn(r, false, Type.BODY, 2, NAME2_DP, scoreInward = false, scoreSp = Type.BODY_L, capDp = gridCap), grow())
        } else {
            topLine(r)?.let { box.addView(it, fixed(ViewGroup.LayoutParams.MATCH_PARENT, LINE_DP)) }
            box.addView(clubs(r, Type.BODY, 2, NAME2_DP, Type.TITLE, capFor((widthDp - 20 - GAP_DP) / 2, false)), grow())
        }
        // The channel is the least prominent thing on the card and the grid is the narrowest card there is: two club
        // columns, the minute between them and a channel block at the far edge need more than the 573px a half-width
        // card gives at 1280, so here the channel keeps its own line under the clubs. The list and the compact row are
        // full width and carry it at the far edge.
        p.broadcast(r)?.let { box.addView(it, fixed(ViewGroup.LayoutParams.MATCH_PARENT, LINE_DP)) }
        return p.shell(r, box, padV = 10)
    }

    /**
     * The two clubs facing each other with the minute between them, and each club's goals under that club. This is the
     * shape he asked for: two clubs, then under each of them its own scorers, and the live minute in the middle.
     */
    /**
     * The width a name may take on one side: half of what the two sides share after the middle and the channel, less the
     * star, the crest and the score that sit beside it. The row cannot work this out for itself - a weighted parent
     * measures a cell once at no width and once at its share - so the renderer, which knows the width it draws into,
     * hands the number down and the name can never run past the card edge.
     */
    private fun capFor(rowDp: Int, besideChannel: Boolean): Int {
        val clubsDp = if (besideChannel) rowDp - CHANNEL_DP - GAP_DP else rowDp
        val sideDp = (clubsDp - CENTRE_DP) / 2
        return (sideDp - SIDE_DP).coerceAtLeast(0)
    }

    private fun clubs(r: AmRow, nameSp: Float, nameLines: Int, nameHeight: Int, scoreSp: Float, capDp: Int = 0): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            tag = "clubs"
            addView(p.teamColumn(r, true, nameSp, nameLines, nameHeight, scoreInward = true, scoreSp = scoreSp, capDp = capDp), cell(1f))
            // The centre takes exactly the width of its pill and no more: a fixed slot there steals the width a long
            // two-line club name needs, and a name that wraps to three lines in a two-line box is clipped.
            p.centre(r, today)?.let {
                addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(ctx, CENTRE_H_DP)))
            }
            addView(p.teamColumn(r, false, nameSp, nameLines, nameHeight, scoreInward = true, scoreSp = scoreSp, capDp = capDp), cell(1f))
        }

    /**
     * Redraws one card's pill into the container that holds it. A minute that moved is the only thing on a card that
     * changes without the card changing, so it is refreshed in place: the card keeps its view, its focus and its place.
     */
    fun pillInto(container: android.view.ViewGroup, r: AmRow, today: String) {
        container.removeAllViews()
        p.pill(r, today)?.let {
            container.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(ctx, CENTRE_H_DP)))
        }
    }

    // ---- list: one column, two lines per match ----

    private fun listRow(r: AmRow): View {
        val box = column()
        if (narrow || capFor(widthDp - 20, true) < MIN_NAME_DP) {
            p.pill(r, today)?.let { box.addView(it, fixed(ViewGroup.LayoutParams.WRAP_CONTENT, LINE_DP)) }
            val stackedCap = capFor(widthDp - 20, false)
            box.addView(p.teamColumn(r, true, Type.BODY, 2, NAME2_DP, scoreInward = false, scoreSp = Type.BODY_L, capDp = stackedCap), grow())
            box.addView(p.teamColumn(r, false, Type.BODY, 2, NAME2_DP, scoreInward = false, scoreSp = Type.BODY_L, capDp = stackedCap), grow())
            p.competition(r)?.let { box.addView(it, fixed(ViewGroup.LayoutParams.MATCH_PARENT, LINE_DP)) }
            p.broadcast(r)?.let { box.addView(it, fixed(ViewGroup.LayoutParams.MATCH_PARENT, LINE_DP)) }
        } else {
            // Full width, so all four fit on the line: the two clubs with their own goals under them, the minute
            // between them, and the channel and commentator together at the far edge where they are reference only.
            val line = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                // No pill here: it sits in the centre between the two clubs, and a row that draws it at its start as
                // well states the same state and the same minute twice.
                addView(clubs(r, Type.BODY, 2, NAME2_DP, Type.BODY_L, capFor(widthDp - 20, true)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                p.broadcast(r)?.let { addView(it, fixed(CHANNEL_DP, LINE_DP, GAP_DP)) }
            }
            box.addView(line, grow())
            p.competition(r)?.let { box.addView(it, fixed(ViewGroup.LayoutParams.MATCH_PARENT, LINE_DP)) }
        }
        return p.shell(r, box, padV = 8)
    }

    // ---- compact: one line per match ----

    private fun compactRow(r: AmRow): View {
        val box = column()
        if (narrow || capFor(widthDp - 20, true) < MIN_NAME_DP) {
            p.pill(r, today)?.let { box.addView(it, fixed(ViewGroup.LayoutParams.WRAP_CONTENT, LINE_DP)) }
            val stackedCap = capFor(widthDp - 20, false)
            box.addView(p.teamColumn(r, true, Type.BODY, 2, NAME2_DP, scoreInward = false, scoreSp = Type.BODY_L, starSize = 32, capDp = stackedCap), grow())
            box.addView(p.teamColumn(r, false, Type.BODY, 2, NAME2_DP, scoreInward = false, scoreSp = Type.BODY_L, starSize = 32, capDp = stackedCap), grow())
            p.broadcast(r)?.let { box.addView(it, fixed(ViewGroup.LayoutParams.MATCH_PARENT, LINE_DP)) }
        } else {
            // The same four elements as the list row, on one line: this form is the densest and it still carries all
            // of them, because a form that drops a fact is not a denser form, it is a smaller one.
            val line = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                // No pill here, for the same reason as the list row: the centre between the clubs carries it.
                addView(clubs(r, Type.BODY, 2, NAME2_DP, Type.BODY_L, capFor(widthDp - 20, true)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                // Last child, so it lands on the far edge: in this layout's reading order that is the left side.
                p.broadcast(r)?.let { addView(it, fixed(CHANNEL_DP, LINE_DP, GAP_DP)) }
            }
            box.addView(line, grow())
        }
        return p.shell(r, box, padV = 6)
    }

    // ---- shared pieces ----

    /** Competition at the start of the card. The day travels in the card's pill, so it is not drawn twice. */
    private fun topLine(r: AmRow): View? {
        val comp = p.competition(r) ?: return null
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(comp, LinearLayout.LayoutParams(0, dp(ctx, LINE_DP), 1f))
        }
    }

    private companion object {
        const val GAP_DP = 8
        const val CHANNEL_DP = 220
        // What a side spends on everything that is not the name: the star with its margins, the crest with its margins,
        // the score with its padding and the name's own padding. And what the middle spends on its pill.
        const val SIDE_DP = 150
        const val CENTRE_DP = 96
        // Under this a name is not a name any more - it would be three lines at the kit floor - so the row gives the
        // channel its own line instead and the clubs get the width back.
        const val MIN_NAME_DP = 88
    }
}
