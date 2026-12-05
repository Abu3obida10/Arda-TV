package com.uobidah.madridtv.screenallmatches

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.uobidah.madridtv.designkit.CardArt
import com.uobidah.madridtv.designkit.Gradients
import com.uobidah.madridtv.designkit.IconSize
import com.uobidah.madridtv.designkit.Icons
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Radius
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.screenallmatches.AmTheme.dp

/**
 * Fixed cell heights, measured from the kit's own line boxes, never guessed: one line at the 16sp floor needs 32dp,
 * one line at 20sp needs 40dp, one line at 22sp needs 44dp. A cell is never shorter than the text it holds, so a
 * line cannot be clipped by its own box.
 */
internal const val LINE_DP = 32

/** One line of a 20sp team name, and two of them. */
internal const val NAME1_DP = 44
internal const val NAME2_DP = 80

/** Kickoff over the phase: 34dp of display face plus one caption line. */
internal const val CENTRE_H_DP = 68
internal const val STAR_DP = 40

/**
 * Pieces shared by the three directions. Every piece that carries data is tagged so a test can find it:
 * "name:home", "name:away", "score:home", "score:away", "star:home:KEY", "star:away:KEY", "card:KEY".
 */
internal class AmPieces(private val ctx: Context, private val h: Host, private val crests: AmCrests?) {
    interface Host {
        fun open(matchKey: String)
        fun toggleFavourite(slug: String)
    }

    fun absent(): String = ctx.getString(R.string.am_absent)

    private fun lp(w: Int, hh: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, hh, weight)

    /** "اليوم", "بكرة", "أمس", "أول أمس", otherwise day/month. */
    fun dayText(date: String, today: String): String? {
        if (date.isEmpty()) return null
        return when (AmController.offset(date, today)) {
            0 -> ctx.getString(R.string.am_tab_today)
            1 -> ctx.getString(R.string.am_tab_tomorrow)
            -1 -> ctx.getString(R.string.am_tab_yesterday)
            -2 -> ctx.getString(R.string.am_tab_two_days_ago)
            null -> null
            else -> runCatching { java.time.LocalDate.parse(date) }.getOrNull()?.let { "${it.dayOfMonth}/${it.monthValue}" }
        }
    }

    fun dayBadge(r: AmRow, today: String): View? {
        val t = dayText(r.date, today) ?: return null
        return AmTheme.fit(ctx, t, Type.CAPTION, AmTheme.secondary, bold = true).apply {
            tag = "badge"
            gravity = Gravity.CENTER
            setPadding(dp(ctx, 10), 0, dp(ctx, 10), 0)
            background = AmTheme.solid(ctx, Palette.cardStrong, Radius.CHIP)
            layoutParams = lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(ctx, LINE_DP))
        }
    }

    private fun star(slug: String, key: String, side: String, on: Boolean, size: Int): View {
        val img = AmTheme.icon(ctx, Icons.Icon.STAR, if (on) AmTheme.onGold else AmTheme.muted, IconSize.SM).apply {
            tag = "star:$side:$key"
            contentDescription = ctx.getString(if (on) R.string.am_fav_remove else R.string.am_fav_add)
            val pd = dp(ctx, 8)
            setPadding(pd, pd, pd, pd)
            isFocusable = true
            isClickable = true
            background = AmTheme.focusable(ctx, {
                android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(if (on) AmTheme.gold else 0)
                }
            })
            setOnClickListener { h.toggleFavourite(slug) }
        }
        return img.also { it.layoutParams = lp(dp(ctx, size), dp(ctx, size)) }
    }

    /** The host's crest, or nothing: no placeholder shape, so an unknown club never looks like a real one. */
    private fun crest(slug: String?, size: Int): View? {
        val d = (if (slug != null) crests?.crest(slug) else null) ?: return null
        return ImageView(ctx).apply {
            setImageDrawable(d)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = lp(dp(ctx, size), dp(ctx, size)).apply { marginStart = dp(ctx, 4); marginEnd = dp(ctx, 4) }
        }
    }

    /**
     * One team: star, crest, name and ITS OWN score as separate views. The score of a side is never joined to the
     * other side's. With [scoreInward] the score sits on the side facing the middle of the row (wide layouts);
     * otherwise it closes the row.
     */
    fun teamBox(r: AmRow, home: Boolean, nameSp: Float, nameLines: Int, height: Int, scoreInward: Boolean, starSize: Int = STAR_DP, scoreSp: Float = Type.TITLE): LinearLayout {
        val name = if (home) r.homeName else r.awayName
        val slug = if (home) r.homeSlug else r.awaySlug
        val fav = if (home) r.homeFavourite else r.awayFavourite
        val score = if (home) r.scoreHome else r.scoreAway
        val side = if (home) "home" else "away"
        val nameView = AmTheme.fit(ctx, name ?: absent(), if (name == null) Type.CAPTION else nameSp,
            if (name == null) AmTheme.muted else AmTheme.text, bold = name != null, lines = nameLines).apply {
            tag = "name:$side"
            setPadding(dp(ctx, 4), 0, dp(ctx, 4), 0)
        }
        val scoreView = score?.let {
            AmTheme.display(ctx, it.toString(), scoreSp, AmTheme.gold).apply {
                tag = "score:$side"
                setPadding(dp(ctx, 6), 0, dp(ctx, 6), 0)
            }
        }
        val star = if (name != null && slug != null) star(slug, r.matchKey, side, fav, starSize) else null
        val crest = if (name != null) crest(slug, 28) else null
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            // Reading order is right to left. Home first: the score of the home side is the LAST child, next to the centre.
            // Away: the score is the FIRST child, also next to the centre.
            val parts = if (scoreInward) {
                if (home) listOf(star, crest, nameView, scoreView) else listOf(scoreView, nameView, crest, star)
            } else listOf(star, crest, nameView, scoreView)
            for (p in parts) if (p != null) {
                if (p === nameView) addView(p, lp(0, dp(ctx, height), 1f))
                else if (p === scoreView) addView(p, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                else addView(p)
            }
        }
    }

    /** Kickoff, or the absent marker. */
    fun kickoff(r: AmRow, sp: Float): TextView =
        if (r.timeText != null) AmTheme.display(ctx, r.timeText, sp, AmTheme.gold).apply { tag = "kickoff" }
        else AmTheme.fit(ctx, absent(), Type.CAPTION, AmTheme.muted).apply { tag = "kickoff" }

    /** The live minute or the finished mark; nothing before kickoff. */
    fun phase(r: AmRow): TextView? {
        val (t, c) = when (r.phase) {
            AmPhase.LIVE -> (r.minuteText ?: ctx.getString(R.string.am_live)) to AmTheme.live
            AmPhase.FINISHED -> ctx.getString(R.string.am_finished) to AmTheme.muted
            AmPhase.NOT_STARTED, AmPhase.UNKNOWN -> return null
        }
        return AmTheme.fit(ctx, t, Type.CAPTION, c, bold = true).apply { tag = "phase"; gravity = Gravity.CENTER }
    }

    /** Kickoff over the phase, centred between the two teams. */
    fun centre(r: AmRow): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        tag = "centre"
        addView(kickoff(r, Type.BODY_L).apply { gravity = Gravity.CENTER }, lp(dp(ctx, 76), ViewGroup.LayoutParams.WRAP_CONTENT))
        phase(r)?.let { addView(it, lp(dp(ctx, 76), dp(ctx, LINE_DP))) }
    }

    /** First broadcast line (or the note), the uncertainty mark, and "+n" for the lines left out. Null when there is nothing to say. */
    fun broadcast(r: AmRow): LinearLayout? {
        val first = r.broadcastLines.firstOrNull()
        val note = when (r.note) {
            AmNote.NOT_ANNOUNCED -> ctx.getString(R.string.am_note_not_announced)
            AmNote.NO_BROADCAST_INFO -> ctx.getString(R.string.am_note_no_info)
            AmNote.NONE -> null
        }
        val text = first ?: note ?: return null
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            tag = "broadcast"
            addView(AmTheme.fit(ctx, text, Type.CAPTION, if (first != null) AmTheme.secondary else AmTheme.muted), lp(0, dp(ctx, LINE_DP), 1f))
            if (first != null && r.broadcastUncertain) addView(AmTheme.fit(ctx, ctx.getString(R.string.am_unconfirmed), Type.CAPTION, AmTheme.gold, bold = true).apply { tag = "unconfirmed" },
                lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(ctx, LINE_DP)).apply { marginStart = dp(ctx, 8) })
            val more = r.broadcastLines.size - 1
            if (more > 0) addView(AmTheme.fit(ctx, "\u200E+$more", Type.CAPTION, AmTheme.gold, bold = true).apply { tag = "more" },
                lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(ctx, LINE_DP)).apply { marginStart = dp(ctx, 8) })
        }
    }

    fun competition(r: AmRow): TextView? {
        val t = r.competition?.let { listOfNotNull(it, r.round).joinToString(" - ") } ?: return null
        return AmTheme.fit(ctx, t, Type.CAPTION, AmTheme.gold).apply { tag = "competition" }
    }

    /**
     * One club's column: its own line - star, crest, name, its own score - and, under it and on that same side, the
     * goals that club scored. A club with no goals gets no second line, and the goals of one club never cross the
     * centre to sit under the other club: that is the whole reason the two sides are separate views.
     */
    fun teamColumn(r: AmRow, home: Boolean, nameSp: Float, nameLines: Int, height: Int, scoreInward: Boolean,
                   starSize: Int = STAR_DP, scoreSp: Float = Type.TITLE): LinearLayout {
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            tag = if (home) "column:home" else "column:away"
        }
        col.addView(teamBox(r, home, nameSp, nameLines, height, scoreInward, starSize, scoreSp),
            lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, height)))
        sideScorers(if (home) r.homeScorers else r.awayScorers, if (home) "home" else "away",
            if (home) Gravity.RIGHT else Gravity.LEFT)?.let {
            col.addView(it, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, LINE_DP)))
        }
        return col
    }

    /**
     * One side's goals as the candidates [AmTheme.Fitting] chooses between, longest first: every goal with its minute,
     * then one fewer with the count of those left out, then the same without the minutes, down to the count alone. So a
     * narrow half shows as much as it can hold and always says how many it left out. An own goal carries the same two
     * words the details page uses, and that mark is the first thing a narrow row drops.
     */
    private fun sideScorers(list: List<AmScorer>, side: String, gravity: Int): TextView? {
        if (list.isEmpty()) return null
        val own = ctx.getString(R.string.am_own_goal)
        fun line(n: Int, marks: Boolean, minutes: Boolean): String {
            val shown = list.take(n).joinToString("\u060C ") { s ->
                val mark = if (marks && s.own) " ($own)" else ""
                s.name + if (minutes) " " + s.minute + "'" + mark else ""
            }
            val rest = list.size - n
            return shown + if (rest > 0) "  +$rest" else ""
        }
        val candidates = ArrayList<String>()
        for (minutes in listOf(true, false)) for (marks in listOf(true, false)) for (n in list.size downTo 1) candidates += line(n, marks, minutes)
        candidates += "+" + list.size
        return AmTheme.fitting(ctx, candidates, Type.CAPTION, AmTheme.secondary, gravity).apply { tag = "scorers:$side" }
    }

    /** The card as one focusable, pressable surface. */
    fun shell(r: AmRow, content: LinearLayout, padV: Int = 8): View = content.apply {
        tag = "card:${r.matchKey}"
        isFocusable = true
        isClickable = true
        setPadding(dp(ctx, 12), dp(ctx, padV), dp(ctx, 12), dp(ctx, padV))
        background = AmTheme.focusable(ctx, { CardArt.fill(ctx, Gradients.card, Radius.CARD_S) })
        setOnClickListener { h.open(r.matchKey) }
    }
}
