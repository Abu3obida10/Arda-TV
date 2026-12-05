package com.uobidah.madridtv.screenhome

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import com.uobidah.madridtv.designkit.dp

/**
 * One favourite club's card on the home's design surface. The club is on the right and its opponent on the left.
 * The score is two views placed left to right as opponent, dash, club, so no bidi pass can swap them. A crest is drawn
 * only when the host has one: a missing crest leaves its place empty (no monogram, no placeholder).
 * Every height below comes from measuring the text. Nothing sizes a box from a glyph height.
 */
class MatchCardView(context: Context) : FrameLayout(context) {
    /** Scorers that did not fit and are summed in a "+n" line, so the screen can report the number. */
    var hiddenScorers = 0
        private set

    init {
        layoutDirection = LAYOUT_DIRECTION_LTR
        HV.clip(this)
    }

    private var W = DEFAULT_W
    private var H = DEFAULT_H

    /** [w] and [h] are the card's size in design-surface units. 246 high is the shipped size; other aspects hand it more or less room. */
    fun bind(card: CardModel, skin: HomeSkin, clubCrest: Drawable?, oppCrest: Drawable?, w: Float = DEFAULT_W, h: Float = DEFAULT_H) {
        W = w; H = h
        removeAllViews()
        hiddenScorers = 0
        val c = context
        background = cover(skin, clubCrest, oppCrest)
        contentDescription = listOfNotNull(card.clubName, card.oppName).joinToString(" - ")
        HV.focusable(this, skin, 18f)

        // Top row: competition on the right, day badge on the left.
        val compW = (W - 2 * PAD) * 0.72f
        val comp = HV.text(c, card.competition.orEmpty(), 11f, skin.accentSoft, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL)
        if (card.competition != null) HV.put(this, comp, W - PAD - compW, 8f, compW, null)
        card.pill?.let { pill ->
            val live = card.state == CardState.LIVE
            val v = HV.text(c, pill, 10f, if (live) skin.onLive else skin.onBadge, bold = true)
            val padH = c.dp(7f)
            v.setPadding(padH, 0, padH, 0)
            v.background = HV.round(if (live) skin.live else skin.badge, 10f, c)
            val pw = maxOf(c.dp(50f), HV.widthOf(v, c.dp(150f)))
            val hh = maxOf(c.dp(20f), HV.heightAt(v, pw))
            addView(v, LayoutParams(pw, hh).apply { leftMargin = c.dp(PAD); topMargin = c.dp(8f); gravity = Gravity.LEFT or Gravity.TOP })
        }

        // Crests: 52-unit circles, centred 44 units from each end. Missing crest: nothing.
        // A card with no scorers has room to spare: its crest block sits lower so the card is not left with a void.
        val crestTop = if (card.clubScorers.isEmpty() && card.oppScorers.isEmpty()) 54f else 38f
        crest(clubCrest, W - 44f - 26f, crestTop)
        crest(oppCrest, 44f - 26f, crestTop)

        // Centre: score, or kickoff time, or the not-yet word.
        centre(card, skin, crestTop + 26f)

        // Names: 13-unit bold, anchored to the card edges, two lines allowed. The block is as tall as the measured text.
        val nameW = (W - 2 * PAD) / 2f - 6f
        val clubName = HV.text(c, card.clubName, 13f, skin.ink, bold = true, gravity = Gravity.RIGHT or Gravity.TOP, lines = 2, floorSp = 11f)
        // An opponent the feed does not name draws no name: the left slot stays empty rather than carrying a word the
        // feed never said. A name is not a place for a placeholder.
        val oppName = card.oppName?.let { HV.text(c, it, 13f, skin.ink, bold = true, gravity = Gravity.LEFT or Gravity.TOP, lines = 2, floorSp = 11f) }
        val nameTop = crestTop + 52f + 4f
        val nh = maxOf(HV.heightAt(clubName, c.dp(nameW)), oppName?.let { HV.heightAt(it, c.dp(nameW)) } ?: 0)
        val nhDp = nh / c.resources.displayMetrics.density
        HV.put(this, clubName, W - PAD - nameW, nameTop, nameW, nhDp)
        oppName?.let { HV.put(this, it, PAD, nameTop, nameW, nhDp) }

        // Divider and footer rows, laid from the bottom up, each as tall as its text. A row exists only when the feed
        // gives its value: an absent channel, commentator or ground draws no row at all, because a row reading a word we
        // invented says the feed answered when it did not.
        val comm = card.commentator?.let { row(HomeText.COMMENTATOR_LABEL, it, 10f, skin) }
        val chan = card.channel?.let { row(HomeText.CHANNEL_LABEL, it, 10.5f, skin) }
        val venue = card.venue?.let { row(HomeText.VENUE_LABEL, it, 10f, skin) }
        val d = c.resources.displayMetrics.density
        val rowH = listOfNotNull(comm, chan, venue).maxOfOrNull { it.second }?.div(d) ?: 0f
        var y = H - 6f - rowH
        val commTop = if (comm != null) y.also { y -= rowH + 2f } else null
        val chanTop = if (chan != null) y.also { y -= rowH + 2f } else null
        val venueTop = if (venue != null) y else null
        val dividerY = (venueTop ?: chanTop ?: commTop)?.minus(8f)
        dividerY?.let {
            val line = View(c).apply { setBackgroundColor(HV.withAlpha(skin.accent, 0.4f)) }
            addView(line, LayoutParams((W - 2 * PAD).let { c.dp(it) }, maxOf(1, c.dp(1f))).apply { leftMargin = c.dp(PAD); topMargin = c.dp(it); gravity = Gravity.LEFT or Gravity.TOP })
        }
        comm?.let { placeRow(it.first, commTop!!, rowH) }
        chan?.let { placeRow(it.first, chanTop!!, rowH) }
        venue?.let { placeRow(it.first, venueTop!!, rowH) }

        // Scorers under the names, one per line. What does not fit becomes a "+n" line.
        val scorerTop = nameTop + nhDp + 2f
        val free = (dividerY ?: (H - 6f)) - 4f - scorerTop
        scorers(card.clubScorers, skin, true, scorerTop, free, nameW)
        scorers(card.oppScorers, skin, false, scorerTop, free, nameW)
    }

    private fun cover(skin: HomeSkin, club: Drawable?, opp: Drawable?): Drawable {
        val r = context.dp(18f).toFloat()
        val base = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(skin.chip, skin.card)).apply { cornerRadius = r; setStroke(context.dp(1f), HV.withAlpha(skin.cardStroke, 0.4f)) }
        val cc = club?.let { HV.dominant(it) }?.let(::deep)
        val oc = opp?.let { HV.dominant(it) }?.let(::deep)
        if (cc == null && oc == null) return base
        // Cover A: a wash from each side in that club's own crest colour, meeting in the middle.
        val left = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(HV.withAlpha(oc ?: Color.TRANSPARENT, 0.4f), Color.TRANSPARENT)).apply { cornerRadius = r }
        val right = GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT, intArrayOf(HV.withAlpha(cc ?: Color.TRANSPARENT, 0.4f), Color.TRANSPARENT)).apply { cornerRadius = r }
        return android.graphics.drawable.LayerDrawable(arrayOf(base, left, right))
    }

    /** A wash must never lighten the card under its text: the crest colour is darkened until no channel passes 80. */
    private fun deep(c: Int): Int {
        val m = maxOf(Color.red(c), Color.green(c), Color.blue(c)).coerceAtLeast(1)
        val k = if (m > 80) 80f / m else 1f
        return Color.rgb((Color.red(c) * k).toInt(), (Color.green(c) * k).toInt(), (Color.blue(c) * k).toInt())
    }

    private fun crest(d: Drawable?, l: Float, t: Float) {
        d ?: return
        val disc = FrameLayout(context).apply { background = HV.round(Color.TRANSPARENT, 26f, context) }
        val img = ImageView(context).apply { setImageDrawable(d); scaleType = ImageView.ScaleType.FIT_CENTER }
        disc.addView(img, LayoutParams(-1, -1))
        HV.put(this, disc, l, t, 52f, 52f)
    }

    private fun centre(card: CardModel, skin: HomeSkin, cy: Float) {
        val c = context
        val d = c.resources.displayMetrics.density
        val cx = W / 2f
        when {
            card.clubScore != null && card.oppScore != null -> {
                val o = HV.text(c, card.oppScore.toString(), 32f, skin.ink, display = true)
                val dash = HV.text(c, "-", 20f, skin.inkSoft, display = true)
                val k = HV.text(c, card.clubScore.toString(), 32f, skin.ink, display = true)
                val ws = listOf(o, dash, k).map { HV.widthOf(it, c.dp(80f)) }
                val hs = listOf(o, dash, k).mapIndexed { i, v -> HV.heightAt(v, ws[i]) }
                val gap = c.dp(6f)
                var x = (cx * d - (ws.sum() + 2 * gap) / 2f)
                listOf(o, dash, k).forEachIndexed { i, v ->
                    addView(v, LayoutParams(ws[i], hs[i]).apply { leftMargin = x.toInt(); topMargin = (cy * d - hs[i] / 2f).toInt(); gravity = Gravity.LEFT or Gravity.TOP })
                    x += ws[i] + gap
                }
            }
            card.kickoffText != null -> {
                val parts = card.kickoffText.split(" ")
                val time = HV.text(c, parts[0], 20f, skin.accentSoft, display = true)
                val mer = parts.getOrNull(1)?.let { HV.text(c, it, 9f, skin.accentSoft, bold = true) }
                val tw = HV.widthOf(time, c.dp(110f)); val th = HV.heightAt(time, tw)
                val mw = mer?.let { HV.widthOf(it, c.dp(30f)) } ?: 0
                val mh = mer?.let { HV.heightAt(it, mw) } ?: 0
                val total = tw + (if (mer != null) c.dp(3f) + mw else 0)
                val x0 = (cx * d - total / 2f).toInt()
                // Arabic reads right to left: the time comes first and its meridiem after it, so the meridiem sits to the
                // time's left. On the right it would read "م 6:00".
                mer?.let { addView(it, LayoutParams(mw, mh).apply { leftMargin = x0; topMargin = (cy * d + th / 2f - mh).toInt(); gravity = Gravity.LEFT or Gravity.TOP }) }
                addView(time, LayoutParams(tw, th).apply { leftMargin = x0 + (if (mer != null) mw + c.dp(3f) else 0); topMargin = (cy * d - th / 2f).toInt(); gravity = Gravity.LEFT or Gravity.TOP })
                card.dateText?.let {
                    val dt = HV.text(c, it, 10f, skin.inkSoft, floorSp = 8f)
                    val w = c.dp(130f); val h = HV.heightAt(dt, w)
                    addView(dt, LayoutParams(w, h).apply { leftMargin = (cx * d - w / 2f).toInt(); topMargin = (cy * d + th / 2f + c.dp(2f)).toInt(); gravity = Gravity.LEFT or Gravity.TOP })
                }
            }
            // No score and no kickoff time: the centre stays empty. A word here would be ours, not the feed's.
        }
    }

    /** The value takes most of the card's width and the label the rest, both taken from the card's own size. */
    private fun valW(): Float = (W - 2 * PAD) * 0.66f
    private fun labW(): Float = (W - 2 * PAD) - valW() - 6f

    private fun row(label: String, value: String, size: Float, skin: HomeSkin): Pair<Pair<View, View>, Int> {
        val c = context
        val v = HV.text(c, value, size, skin.ink, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL)
        val l = HV.text(c, label, 9f, skin.inkDim, gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL)
        val vh = HV.heightAt(v, c.dp(valW())); val lh = HV.heightAt(l, c.dp(labW()))
        return Pair(Pair(v, l), maxOf(vh, lh))
    }

    private fun placeRow(vl: Pair<View, View>, top: Float, h: Float) {
        HV.put(this, vl.first, W - PAD - valW(), top, valW(), h)
        HV.put(this, vl.second, PAD, top, labW(), h)
    }

    private fun scorers(list: List<ScorerModel>, skin: HomeSkin, club: Boolean, top: Float, free: Float, w: Float) {
        if (list.isEmpty()) return
        val c = context
        val d = c.resources.displayMetrics.density
        fun make(s: String, dim: Boolean, cancelled: Boolean = false): View = HV.text(
            c, s, 10f, if (dim) skin.inkSoft else skin.ink,
            gravity = (if (club) Gravity.RIGHT else Gravity.LEFT) or Gravity.CENTER_VERTICAL
        ).also { if (cancelled) it.paintFlags = it.paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG }
        val lines = list.map { make(it.name + "  " + it.minute + "'", it.cancelled, it.cancelled) }
        val lh = (lines.maxOf { HV.heightAt(it, c.dp(w)) }) / d
        val fit = (free / lh).toInt().coerceAtLeast(0)
        val shown: List<View>
        if (list.size <= fit) shown = lines
        else {
            val keep = (fit - 1).coerceAtLeast(0)
            hiddenScorers += list.size - keep
            shown = lines.take(keep) + make("+" + (list.size - keep), true)
        }
        shown.forEachIndexed { i, v ->
            HV.put(this, v, if (club) W - PAD - w else PAD, top + i * lh, w, lh)
        }
    }

    companion object {
        const val DEFAULT_W = 396f
        const val DEFAULT_H = 246f
        const val PAD = 14f
    }
}
