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
 */
internal class AmRenderers(private val ctx: Context, host: AmPieces.Host, crests: AmCrests?) {
    private val p = AmPieces(ctx, host, crests)
    private var narrow = false
    private var today = ""

    fun render(layout: AmLayout, rows: List<AmRow>, widthDp: Int, today: String): View {
        narrow = widthDp < 600
        this.today = today
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            tag = "layout:" + layout.name
            setPadding(dp(ctx, 10), 0, dp(ctx, 10), dp(ctx, 12))
        }
        when (layout) {
            AmLayout.GRID -> grid(root, rows, if (widthDp >= 700) 2 else 1)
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

    // ---- grid: two columns on a TV, one on a phone ----

    private fun grid(root: LinearLayout, rows: List<AmRow>, columns: Int) {
        for (chunk in rows.chunked(columns)) {
            val line = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            for (r in chunk) line.addView(gridCard(r), cell(1f))
            repeat(columns - chunk.size) { line.addView(View(ctx), cell(1f)) }
            root.addView(line, full())
        }
    }

    private fun gridCard(r: AmRow): View {
        val box = column()
        if (narrow) {
            topLine(r)?.let { box.addView(it, fixed(ViewGroup.LayoutParams.MATCH_PARENT, LINE_DP)) }
            box.addView(centreLine(r, badge = false), fixed(ViewGroup.LayoutParams.MATCH_PARENT, NAME1_DP))
            box.addView(p.teamBox(r, true, Type.BODY, 1, NAME1_DP, scoreInward = false, scoreSp = Type.BODY_L), fixed(ViewGroup.LayoutParams.MATCH_PARENT, NAME1_DP))
            box.addView(p.teamBox(r, false, Type.BODY, 1, NAME1_DP, scoreInward = false, scoreSp = Type.BODY_L), fixed(ViewGroup.LayoutParams.MATCH_PARENT, NAME1_DP))
        } else {
            topLine(r)?.let { box.addView(it, fixed(ViewGroup.LayoutParams.MATCH_PARENT, LINE_DP)) }
            box.addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(p.teamBox(r, true, Type.BODY, 2, NAME2_DP, scoreInward = true), cell(1f))
                addView(p.centre(r), fixed(CENTRE_DP, CENTRE_H_DP))
                addView(p.teamBox(r, false, Type.BODY, 2, NAME2_DP, scoreInward = true), cell(1f))
            }, fixed(ViewGroup.LayoutParams.MATCH_PARENT, NAME2_DP))
        }
        p.broadcast(r)?.let { box.addView(it, fixed(ViewGroup.LayoutParams.MATCH_PARENT, LINE_DP)) }
        return p.shell(r, box, padV = 10)
    }

    // ---- list: one column, two lines per match ----

    private fun listRow(r: AmRow): View {
        val box = column()
        if (narrow) {
            box.addView(centreLine(r, badge = true), fixed(ViewGroup.LayoutParams.MATCH_PARENT, NAME1_DP))
            box.addView(p.teamBox(r, true, Type.BODY, 1, NAME1_DP, scoreInward = false, scoreSp = Type.BODY_L), fixed(ViewGroup.LayoutParams.MATCH_PARENT, NAME1_DP))
            box.addView(p.teamBox(r, false, Type.BODY, 1, NAME1_DP, scoreInward = false, scoreSp = Type.BODY_L), fixed(ViewGroup.LayoutParams.MATCH_PARENT, NAME1_DP))
            p.competition(r)?.let { box.addView(it, fixed(ViewGroup.LayoutParams.MATCH_PARENT, LINE_DP)) }
            p.broadcast(r)?.let { box.addView(it, fixed(ViewGroup.LayoutParams.MATCH_PARENT, LINE_DP)) }
        } else {
            box.addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                p.dayBadge(r, today)?.let { addView(it, fixed(ViewGroup.LayoutParams.WRAP_CONTENT, LINE_DP)) }
                addView(p.teamBox(r, true, Type.BODY, 1, NAME1_DP, scoreInward = true, scoreSp = Type.BODY_L), cell(1f))
                addView(p.kickoff(r, Type.BODY_L).apply { gravity = Gravity.CENTER }, fixed(CENTRE_DP, NAME1_DP))
                addView(p.teamBox(r, false, Type.BODY, 1, NAME1_DP, scoreInward = true, scoreSp = Type.BODY_L), cell(1f))
            }, fixed(ViewGroup.LayoutParams.MATCH_PARENT, NAME1_DP))
        }
        if (!narrow) box.addView(secondLine(r, withPhase = true), fixed(ViewGroup.LayoutParams.MATCH_PARENT, LINE_DP))
        return p.shell(r, box, padV = 8)
    }

    /**
     * Competition at the start, the live phase when the teams line has no room for it, the broadcast at the far edge.
     * Both halves are weighted: the broadcast is itself a weighted row, and a weighted row measured at wrap content
     * takes the whole line and pushes its neighbour off the card.
     */
    private fun secondLine(r: AmRow, withPhase: Boolean): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val comp = p.competition(r)
        val phase = if (withPhase) p.phase(r) else null
        val bc = p.broadcast(r)
        if (comp != null) addView(comp, LinearLayout.LayoutParams(0, dp(ctx, LINE_DP), if (bc == null) 1f else 0.5f))
        if (phase != null) addView(phase, fixed(ViewGroup.LayoutParams.WRAP_CONTENT, LINE_DP, GAP_DP))
        if (bc != null) addView(bc, LinearLayout.LayoutParams(0, dp(ctx, LINE_DP), if (comp == null) 1f else 0.5f).apply {
            if (comp != null) marginStart = dp(ctx, GAP_DP)
        })
    }

    // ---- compact: one line per match ----

    private fun compactRow(r: AmRow): View {
        val box = column()
        if (narrow) {
            box.addView(centreLine(r, badge = true), fixed(ViewGroup.LayoutParams.MATCH_PARENT, NAME1_DP))
            box.addView(p.teamBox(r, true, Type.BODY, 1, NAME1_DP, scoreInward = false, scoreSp = Type.BODY_L, starSize = 32), fixed(ViewGroup.LayoutParams.MATCH_PARENT, NAME1_DP))
            box.addView(p.teamBox(r, false, Type.BODY, 1, NAME1_DP, scoreInward = false, scoreSp = Type.BODY_L, starSize = 32), fixed(ViewGroup.LayoutParams.MATCH_PARENT, NAME1_DP))
        } else {
            box.addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(p.teamBox(r, true, Type.BODY, 1, NAME1_DP, scoreInward = true, scoreSp = Type.BODY_L, starSize = 32), cell(1f))
                addView(p.centre(r), fixed(CENTRE_DP, CENTRE_H_DP))
                addView(p.teamBox(r, false, Type.BODY, 1, NAME1_DP, scoreInward = true, scoreSp = Type.BODY_L, starSize = 32), cell(1f))
                p.broadcast(r)?.let { addView(it, fixed(CHANNEL_DP, LINE_DP, GAP_DP)) }
                p.dayBadge(r, today)?.let { addView(it, fixed(ViewGroup.LayoutParams.WRAP_CONTENT, LINE_DP, GAP_DP)) }
            }, fixed(ViewGroup.LayoutParams.MATCH_PARENT, CENTRE_H_DP))
        }
        return p.shell(r, box, padV = 6)
    }

    // ---- shared pieces ----

    /** Competition at the start of the card, the day badge beside it. Null when the card has neither. */
    private fun topLine(r: AmRow): View? {
        val comp = p.competition(r)
        val badge = p.dayBadge(r, today)
        if (comp == null && badge == null) return null
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            if (comp != null) addView(comp, LinearLayout.LayoutParams(0, dp(ctx, LINE_DP), 1f))
            if (badge != null) addView(badge, fixed(ViewGroup.LayoutParams.WRAP_CONTENT, LINE_DP, GAP_DP))
        }
    }

    /** Kickoff and the phase side by side, with the day badge in front of them when [badge] is set. */
    private fun centreLine(r: AmRow, badge: Boolean): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        if (badge) p.dayBadge(r, today)?.let { addView(it, fixed(ViewGroup.LayoutParams.WRAP_CONTENT, LINE_DP)) }
        addView(p.kickoff(r, Type.BODY_L).apply { gravity = Gravity.CENTER }, fixed(KICKOFF_DP, NAME1_DP, if (badge) GAP_DP else 0))
        p.phase(r)?.let { addView(it, fixed(ViewGroup.LayoutParams.WRAP_CONTENT, LINE_DP, GAP_DP)) }
    }

    private companion object {
        const val GAP_DP = 8
        const val CENTRE_DP = 96
        const val CHANNEL_DP = 220
        const val KICKOFF_DP = 88
    }
}
