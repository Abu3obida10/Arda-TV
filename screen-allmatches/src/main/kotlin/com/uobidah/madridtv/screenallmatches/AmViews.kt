package com.uobidah.madridtv.screenallmatches

import android.content.Context
import android.graphics.drawable.GradientDrawable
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
import com.uobidah.madridtv.designkit.Space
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
/**
 * The same string with Latin digits written in Arabic-Indic. Only for the strings this screen must draw that way: the
 * kit's Txt converts every string it makes, so those strings are set after the kit builds the view.
 */
internal fun arabicDigits(s: String): String = buildString(s.length) {
    for (ch in s) append(if (ch in '0'..'9') ('\u0660' + (ch - '0')) else ch)
}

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

    /**
     * The card's one pill: the day and the kickoff time, or the live word and the minute, or the finished word.
     *
     * The kit's Txt writes every string it makes in Latin digits, and this pill needs Arabic-Indic, so the string is
     * set on the kit's own view after the kit has built it: same Kufi face, same size floor, no conversion on this
     * path. The kit is untouched and nothing global flips.
     *
     * The pill is RTL like the rest of the card, so its children are added in logical order and land right to left on
     * the screen: the dot at the right edge, the state word to its left, the minute at the left end. The day and the
     * kickoff sit the same way, day at the right edge and time at the left. The dot is the state, the word names it,
     * the number is the value, and the dot is drawn only while a match is live.
     */
    /** True while the schedule is drawing: a finished match then carries its day, because the tab lists several days in one run. */
    var datedFinished = false

    fun pill(r: AmRow, today: String): View? {
        val live = r.phase == AmPhase.LIVE
        val finished = r.phase == AmPhase.FINISHED
        val day = if (live || finished) null else dayText(r.date, today)
        val number = when {
            // Latin, like the score on the same line and the scorer minutes under it: a match minute is a count, and
            // the same quantity takes the same form wherever it appears. The kickoff keeps Arabic-Indic because it is a
            // wall-clock time with a م/ص suffix, read once rather than glanced at mid-match.
            // The feed publishes the minute with its own prime, so a second one is never added: 75' stays 75'.
            live -> r.minuteText?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { if (it.endsWith("'") || it.endsWith("\u2032")) it else it + "'" }
            finished -> if (datedFinished) dayText(r.date, today) else null
            else -> r.timeText?.let { arabicDigits(it) } ?: absent()
        }
        val word = when {
            live -> ctx.getString(R.string.am_live)
            finished -> ctx.getString(R.string.am_finished)
            else -> day
        }
        // A live match with a stale minute still says it is live: the state is the word, the minute is the value.
        if (word == null && number == null) return null
        val wordTag = if (live || finished) "phase" else "badge"
        val wordColor = when {
            live -> AmTheme.live
            finished -> AmTheme.muted
            else -> AmTheme.secondary
        }
        val numberColor = when {
            live -> AmTheme.live
            finished -> AmTheme.muted
            else -> if (r.timeText == null) AmTheme.muted else AmTheme.gold
        }
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            tag = "pill"
            setPadding(dp(ctx, Space.XS), 0, dp(ctx, Space.XS), 0)
            background = AmTheme.solid(ctx, Palette.cardStrong, Radius.PILL)
            if (live) addView(View(ctx).apply {
                tag = "dot"
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(AmTheme.live)
                }
            }, lp(dp(ctx, 8), dp(ctx, 8)).apply { marginEnd = dp(ctx, Space.XS) })
            if (word != null) addView(chip(word, wordColor, wordTag, bold = true),
                lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(ctx, LINE_DP)).apply { if (number != null) marginEnd = dp(ctx, Space.XS) })
            // His reference has no separator between the live word and the minute; the day and the kickoff keep one.
            if (word != null && number != null && !live) addView(chip("\u00B7", AmTheme.muted, "sep", bold = false),
                lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(ctx, LINE_DP)))
            if (number != null) addView(chip(number, numberColor, if (finished) "finishedDay" else "kickoff", bold = true),
                lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(ctx, LINE_DP)))
        }
    }

    /** Kit Kufi text whose string is set after the kit builds the view, so this screen's digits survive. */
    private fun chip(text: CharSequence, color: Int, tagName: String, bold: Boolean): TextView =
        AmTheme.label(ctx, text, Type.CAPTION, color, bold).apply {
            this.text = text.toString()
            tag = tagName
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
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

    /**
     * The host's crest, or nothing drawn: no placeholder shape, so an unknown club never looks like a real one. The slot
     * is always in the tree for a club that has a slug, hidden while no crest is known, so that a crest that arrives
     * later is put in place by [AllMatchesScreen.refreshCrests] and never needs the screen to be rebuilt.
     */
    private fun crest(slug: String?, size: Int): View? {
        if (slug == null) return null
        val d = crests?.crest(slug)
        return ImageView(ctx).apply {
            tag = "crest:$slug"
            setImageDrawable(d)
            visibility = if (d == null) View.GONE else View.VISIBLE
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = lp(dp(ctx, size), dp(ctx, size)).apply { marginStart = dp(ctx, 4); marginEnd = dp(ctx, 4) }
        }
    }

    /**
     * One team: star, crest, name and ITS OWN score as separate views. The score of a side is never joined to the
     * other side's. With [scoreInward] the score sits on the side facing the middle of the row (wide layouts);
     * otherwise it closes the row.
     */
    fun teamBox(r: AmRow, home: Boolean, nameSp: Float, nameLines: Int, height: Int, scoreInward: Boolean, starSize: Int = STAR_DP, scoreSp: Float = Type.TITLE, capDp: Int = 0): LinearLayout {
        val name = if (home) r.homeName else r.awayName
        val slug = if (home) r.homeSlug else r.awaySlug
        val fav = if (home) r.homeFavourite else r.awayFavourite
        val score = if (home) r.scoreHome else r.scoreAway
        val side = if (home) "home" else "away"
        val nameView = (if (name == null) AmTheme.fit(ctx, absent(), Type.CAPTION, AmTheme.muted, bold = false, lines = nameLines)
            else AmTheme.fitName(ctx, name, nameSp, AmTheme.text, nameLines)).apply {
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
            // The row is as tall as the layout asks for; the name line grows past that only when it needs a second line.
            minimumHeight = dp(ctx, height)
            gravity = Gravity.CENTER_VERTICAL
            // Reading order is right to left. Home first: the score of the home side is the LAST child, next to the centre.
            // Away: the score is the FIRST child, also next to the centre.
            val parts = if (scoreInward) {
                if (home) listOf(star, crest, nameView, scoreView) else listOf(scoreView, nameView, crest, star)
            } else listOf(star, crest, nameView, scoreView)
            for (p in parts) if (p != null) {
                // The name gets the width its side actually has, measured by the renderer, so it can never run past the
                // card edge; it takes the height it needs, one line for most clubs and two for a long one.
                if (p === nameView) addView(p, if (capDp > 0) lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    else lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                else if (p === scoreView) addView(p, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                else addView(p)
            }
        }
    }

    /** The pill centred in the column between the two clubs. */
    fun centre(r: AmRow, today: String): View? = pill(r, today)?.let { v ->
        LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            tag = "centre"
            addView(v, lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(ctx, LINE_DP)))
        }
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
            addView(if (first != null) channelLine(first) else AmTheme.fit(ctx, text, Type.CAPTION, AmTheme.muted), lp(0, dp(ctx, LINE_DP), 1f))
            if (first != null && r.broadcastUncertain) addView(AmTheme.fit(ctx, ctx.getString(R.string.am_unconfirmed), Type.CAPTION, AmTheme.gold, bold = true).apply { tag = "unconfirmed" },
                lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(ctx, LINE_DP)).apply { marginStart = dp(ctx, 8) })
            val more = r.broadcastLines.size - 1
            if (more > 0) addView(AmTheme.fit(ctx, "\u200E+$more", Type.CAPTION, AmTheme.gold, bold = true).apply { tag = "more" },
                lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(ctx, LINE_DP)).apply { marginStart = dp(ctx, 8) })
        }
    }

    /**
     * The channel and its commentator as one line that never cuts a person's name. When the whole line does not fit it
     * gives up the channel's quality tag first (HD, SD, FHD, 4K), then the channel's trailing words down to its first
     * two, and only then the commentator, which leaves the channel alone. The channel is the part he can guess; the
     * commentator is the part he is looking for. A channel too long even alone loses trailing whole words; a name is never cut.
     */
    private fun channelLine(line: String): TextView {
        val at = line.indexOf(" - ")
        val channel = if (at < 0) line else line.substring(0, at)
        val person = if (at < 0) null else line.substring(at + 3)
        val tags = setOf("HD", "SD", "FHD", "UHD", "4K")
        val words = channel.split(' ').filter { it.isNotEmpty() }
        val plain = words.filter { it.uppercase() !in tags }.ifEmpty { words }
        val candidates = ArrayList<String>()
        fun add(c: String) { if (c !in candidates) candidates += c }
        if (person == null) {
            add(channel); add(plain.joinToString(" "))
        } else {
            add(line)
            add(plain.joinToString(" ") + " - " + person)
            for (n in plain.size - 1 downTo 2) add(plain.take(n).joinToString(" ") + " - " + person)
            add(channel)
        }
        // Last resort, channel alone and still too wide: whole words of the channel only, never a cut word or a person.
        for (n in plain.size - 1 downTo 1) add(plain.take(n).joinToString(" "))
        return AmTheme.fitting(ctx, candidates, Type.CAPTION, AmTheme.secondary, Gravity.START or Gravity.CENTER_VERTICAL).apply {
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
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
                   starSize: Int = STAR_DP, scoreSp: Float = Type.TITLE, capDp: Int = 0): LinearLayout {
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            tag = if (home) "column:home" else "column:away"
        }
        col.addView(teamBox(r, home, nameSp, nameLines, height, scoreInward, starSize, scoreSp, capDp),
            lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val side = if (home) "home" else "away"
        val gravity = if (home) Gravity.RIGHT else Gravity.LEFT
        val named = sideScorers(if (home) r.homeScorers else r.awayScorers, side, gravity)
        // A side that scored with nobody named says how many it scored instead of showing an empty slot.
        val line = named ?: unnamedLine(if (home) r.homeUnnamed else r.awayUnnamed, side, gravity)
        line?.let { col.addView(it, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, LINE_DP))) }
        return col
    }

    /**
     * The goals a side scored whose scorer the feed did not name: the count, with the minutes it published when it
     * published any, and the count alone when it did not. The minutes drop before the count does, because the count is
     * the fact and the minutes are the detail.
     */
    private fun unnamedLine(u: AmUnnamed?, side: String, gravity: Int): TextView? {
        if (u == null) return null
        val count = AmCount.goals(ctx, u.count)
        val full = if (u.minutes.isEmpty()) count else count + " " + u.minutes.joinToString("\u060C ") { "$it'" }
        return AmTheme.fitting(ctx, if (full == count) listOf(count) else listOf(full, count),
            Type.CAPTION, AmTheme.secondary, gravity).apply { tag = "scorers:$side" }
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
        fun line(n: Int, marks: Boolean, minutes: Boolean, count: Boolean = true): String {
            val shown = list.take(n).joinToString("\u060C ") { s ->
                val mark = if (marks && s.own) " ($own)" else ""
                s.name + if (minutes) " " + s.minute + "'" + mark else ""
            }
            val rest = list.size - n
            return shown + if (count && rest > 0) " +$rest" else ""
        }
        val candidates = ArrayList<String>()
        for (minutes in listOf(true, false)) for (marks in listOf(true, false)) for (n in list.size downTo 1) {
            candidates += line(n, marks, minutes)
            // The same names without the trailing count. A whole name is worth more than the number of the ones left out,
            // so on a narrow half the count is the first thing dropped, not the last: a side with ordinary Egyptian
            // Premier League names must still draw one of them whole rather than a bare number.
            if (n < list.size) candidates += line(n, marks, minutes, count = false)
        }
        // One whole name on its own, each scorer in the feed's order. The ladder above only ever offers the first scorer
        // as a single name, so one long first name would force the count even when a shorter name from the same side
        // fits: at 1920x1080 a column is about 125dp, a long name measures 167dp and an ordinary one about 96dp.
        if (list.size > 1) for (s in list) candidates += s.name
        // The count alone, in words. "+3" with no unit reads as a stray glyph at three metres.
        candidates += AmCount.goals(ctx, list.size)
        return AmTheme.fitting(ctx, candidates, Type.CAPTION, AmTheme.secondary, gravity).apply { tag = "scorers:$side" }
    }

    private companion object { const val PROGRESS_DP = 4 }

    /** The card as one focusable, pressable surface. */
    fun shell(r: AmRow, content: LinearLayout, padV: Int = 8): View = content.apply {
        tag = "card:${r.matchKey}"
        isFocusable = true
        isClickable = true
        setPadding(dp(ctx, 12), dp(ctx, padV), dp(ctx, 12), dp(ctx, padV))
        // The card keeps the kit's calm card fill, not the strong one: he settled that on a side-by-side at 10:17.
        background = AmTheme.focusable(ctx, { AmTheme.cardBackground(ctx) })
        setOnClickListener { h.open(r.matchKey) }
        // A live match says how far through it is without being read: a gold bar along the bottom of its card.
        progress(r)?.let { addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, PROGRESS_DP))
            .apply { topMargin = dp(ctx, 6) }) }
    }

    /**
     * How far through the match the clock says it is: gold for the part played, the card's own fill for the rest, drawn
     * inside the card so nothing can clip it. The minute is the only source. A minute that cannot be read draws no bar
     * at all rather than a made-up position, and ninety minutes is the regulation length, so 90' and past it read full.
     */
    private fun progress(r: AmRow): View? {
        if (r.phase != AmPhase.LIVE) return null
        val minute = r.minuteText?.filter { it.isDigit() }?.toIntOrNull() ?: return null
        val played = (minute.toFloat() / 90f).coerceIn(0f, 1f)
        if (played <= 0f) return null
        fun bar(tagName: String, color: Int) = View(ctx).apply {
            tag = tagName
            background = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE; cornerRadius = dp(ctx, 2).toFloat(); setColor(color) }
        }
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            tag = "progress"
            addView(bar("progressPlayed", AmTheme.gold), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, played))
            addView(bar("progressRest", Palette.cardStrong), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f - played))
        }
    }
}
