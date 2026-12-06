package com.uobidah.madridtv.screenhome

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.dp

/**
 * How much of the card's own fill the crest wash may tint. Capped, so the gradient and the top hairline stay the card's
 * surface whatever colour the crest is: at full strength it was a colour block, not a lit card.
 */
private const val WASH_ALPHA = 0.12f


/**
 * One favourite club's card, as he specified it himself: the channel and the commentator as one block at the far left,
 * the two clubs facing each other with each side's scorers under its own crest, and the live minute centred between
 * them. Each club is bounded to its own column, so a long scorer list can never reach the centre minute or the other
 * club: what does not fit becomes a "+n" line and [hiddenScorers] reports the count.
 *
 * Every gap here is measured on drawn ink, never on a layout box: the Kufi advance is narrower than its ink, so a gap
 * taken from the advance closes on screen and the next element lands on the text.
 */
class MatchCardView(context: Context) : FrameLayout(context) {
    /** Scorers that did not fit and are counted in a "+n" line, so the screen can report the number. */
    var hiddenScorers = 0
        private set

    init {
        layoutDirection = LAYOUT_DIRECTION_LTR
        HV.clip(this)
    }

    private var W = DEFAULT_W
    private var H = DEFAULT_H
    /** The crest size this card actually drew, so a check can prove the token reached the card it is measuring. */
    internal var crestSizeDrawn = 0f

    /** The widths the bottom strip actually drew, and the room it had, so a check can prove the three fields fit. */
    internal var footerDrawn: MutableList<Float> = ArrayList()
    internal var footerRoom = 0f
        private set

    /**
     * The card's parts scale with the height the layout hands it, so a tall card fills itself instead of ending in a dead
     * field: a card that is mostly empty is the thing he calls فاضي. 246 is the shipped height, so 1 at the shipped size.
     */
    private val s: Float get() = (H / DEFAULT_H).coerceIn(0.9f, 1.45f)

    /** The club-name size in stage units. Cover B is the poster: the names are the design, so they are drawn far larger. */
    private val nameUnits: Float get() = if (CoverStyle.style == "poster") 30f else 19f

    /** [w] and [h] are the card's size in design-surface units. 246 high is the shipped size; other aspects hand it more or less room. */
    // What the last bind drew, so a live tick that changed nothing on this card can be skipped instead of tearing every
    // view down and measuring the type again. A live read lands every three seconds while a match is on.
    private var boundCard: CardModel? = null
    private var boundSkin: HomeSkin? = null
    private var boundClubCrest: Drawable? = null
    private var boundOppCrest: Drawable? = null
    private var boundW = 0f
    private var boundH = 0f

    /**
     * Binds only when something this card draws actually changed: the same model, the same skin, the same two crests and
     * the same box draw the same card. A tick that only moved the clock then costs nothing, which is the whole point of
     * the fast lane - the numbers move, the page does not stutter.
     */
    fun bindIfChanged(card: CardModel, skin: HomeSkin, clubCrest: Drawable?, oppCrest: Drawable?, w: Float, h: Float): Boolean {
        if (boundCard == card && boundSkin == skin && boundClubCrest === clubCrest && boundOppCrest === oppCrest &&
            boundW == w && boundH == h
        ) return false
        bind(card, skin, clubCrest, oppCrest, w, h)
        return true
    }

    fun bind(card: CardModel, skin: HomeSkin, clubCrest: Drawable?, oppCrest: Drawable?, w: Float = DEFAULT_W, h: Float = DEFAULT_H) {
        boundCard = card
        boundSkin = skin
        boundClubCrest = clubCrest
        boundOppCrest = oppCrest
        boundW = w
        boundH = h
        W = w; H = h
        removeAllViews()
        hiddenScorers = 0
        val c = context
        val dens = c.resources.displayMetrics.density
        background = cover(skin, clubCrest, oppCrest)
        // The pale line along the top edge, inset past the corners: a lit surface rather than a flat rectangle.
        HV.put(this, View(context).apply { background = HV.round(HV.withAlpha(skin.hairline, 0.55f), 0.5f, context) }, 14f, 0f, W - 28f, 1f)
        contentDescription = listOfNotNull(card.clubName, card.oppName).joinToString(" - ")
        HV.focusable(this, skin, 18f)
        // A cold start binds a model whose clubs are not known yet: three empty boxes read as a broken screen, so a card
        // with no club and no fixture draws the shape of what is coming and says so. A held place for a club that has no
        // fixture carries its club name, so this never hides the real "no fixture" state.
        if (card.state == CardState.NONE && card.clubName.isBlank()) {
            skeleton(skin)
            return
        }

        // Top row, as the approved card has it: competition on the right, the state badge on the left.
        card.competition?.let { comp ->
            val compW = (W - 2 * PAD) * 0.6f
            val v = HV.text(c, comp, 11f, skin.accentSoft, gravity = Gravity.RIGHT or Gravity.TOP)
            HV.put(this, v, W - PAD - compW, 8f, compW, HV.heightAt(v, c.dp(compW)) / dens)
        }
        card.pill?.let { pill ->
            val live = card.state == CardState.LIVE
            // The pill as both approved pictures draw it: an Arabic paragraph, so the state word sits at its right end
            // and the number that state owns at its left, with the dot between them. The live pill adds its red status
            // dot past the word, at the pill's right edge, and a red rim round a red wash of its own; the other states
            // take the plain pale wash.
            // The row itself is left-to-right so the text comes first and the status dot follows it at the right edge;
            // the text inside keeps its own right-to-left paragraph, so مباشر sits at the text's right, next to the dot,
            // and the minute at the far left. That is his launcher's order: 51' مباشر ●.
            val row = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_LTR
            }
            row.setPadding(c.dp(9f), 0, c.dp(9f), 0)
            // The pill's time is Latin: the corrected target draws this chip in Latin because Arabic-Indic ٥ and ٠ are
            // the same small ring at this size, and because the score in the middle of the same card is Latin too. The
            // rule the pictures follow is that the chip matches the card it sits on, and the bar matches the bar.
            val tv = HV.text(c, pill, 11f, if (live) skin.onLivePill else skin.ink, bold = true, gravity = Gravity.CENTER)
            row.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            if (live) {
                val dot = View(c).apply { background = HV.round(skin.livePill, 3f, c) }
                row.addView(dot, LinearLayout.LayoutParams(c.dp(6f), c.dp(6f)).apply { marginStart = c.dp(5f) })
            }
            row.background = if (live) HV.round(HV.withAlpha(skin.livePill, 0.18f), 12f, c, skin.livePill)
            else HV.round(HV.withAlpha(Color.WHITE, 0.13f), 12f, c)
            val pw = maxOf(c.dp(50f), HV.widthOf(row, c.dp(190f)))
            val hh = maxOf(c.dp(22f), HV.heightAt(row, pw))
            addView(row, LayoutParams(pw, hh).apply { leftMargin = c.dp(PAD); topMargin = c.dp(8f); gravity = Gravity.LEFT or Gravity.TOP })
        }

        // Crests on their own sides, the club on the right and the opponent on the left, as the approved card shows.
        // Each half stops a gap short of the centre column, so a name box can never reach the score or its state word.
        val halfW = (W - 2 * PAD - CENTRE_W - 12f) / 2f
        val clubCx = W - PAD - halfW / 2f
        val oppCx = PAD + halfW / 2f
        // The band between the top row and the bottom strip is what the card's middle carries, so its height decides the
        // crest - not the card's width. Sized off the width, a wider card kept its 88-unit crest and turned the extra
        // width into an empty field: 38% dead space at his 489 against 0 at 1280. Capped by the half it sits in, so a
        // wide card can never push the crest into the middle column and eat the score.
        val stripTop = H - STRIP_H * s
        val bandTop = CREST_TOP * s
        val bandH = stripTop - bandTop
        // A: the crest absorbs the slack, so the block fills the band exactly and the only empty area left is the
        // margins beside each crest. Capped by the half it sits in, so at a narrow card the crest gives way rather
        // than the type or the middle column.
        val nameH0 = HV.heightAt(HV.text(c, card.clubName, nameUnits * s, skin.ink, bold = true, gravity = Gravity.CENTER_VERTICAL, lines = 2, floorSp = 11f * s), c.dp(halfW)) / dens
        // The three goal rows are reserved only when the card has goals to draw. An upcoming card draws none, and a
        // block centred against three rows it never fills leaves a void under its kickoff time - on the card that is
        // on screen most often, since the next match is what the screen is for. A card with goals keeps the same
        // three-row reserve as before, so the finished card's geometry does not move.
        val hasGoals = card.clubScorers.any { !it.cancelled } || card.oppScorers.any { !it.cancelled }
        val goalsH0 = if (hasGoals) 3f * 12f * s else 0f
        // The crest's share of the card's width, which is what the approved card had before it grew: at the shipped 396 it
        // drew 128.8, 32.5% of the card and 52% of its height, and he called that a third of the card and too big. It is
        // now a fifth, still capped by the band it sits in so a short card cannot push it into the name or the goals.
        // The band's slack goes to information, never to margin. الملعب and الحكم are what he asked the freed space to
        // carry, so a card whose band has room for one more line draws them under the scoreline at the kit's floor. A
        // card the feed gives neither keeps its space by letting the crest take it back, capped well under the third he
        // objected to: an information-poor card is not allowed to be an empty one.
        // The referee is drawn once, in the footer strip with the commentator and the channel: showing him here as well
        // put the same name on the card twice, which is what he filmed. The venue has no other home, so it stays.
        val meta = listOfNotNull(
            card.venue?.takeIf { it.isNotBlank() }?.let { HomeText.VENUE_LABEL + ": " + it }
        )
        val atShare = minOf(W * CREST_SHARE, bandH - (INK_GAP * 2f + nameH0 + goalsH0)).coerceAtLeast(bandH * 0.28f)
        val metaShown = meta.isNotEmpty() && bandH - (atShare + INK_GAP * 2f + nameH0 + goalsH0) >= META_LINE_H * s
        val crestSize = if (metaShown) atShare
            else minOf(W * CREST_FALLBACK_SHARE, bandH - (INK_GAP * 2f + nameH0 + goalsH0)).coerceAtLeast(bandH * 0.28f)
        crestSizeDrawn = crestSize
        // The block - crest, name, then the goals - is centred in the band rather than pinned to its top, so the space
        // the type does not use is split above and below instead of collecting under the goals.
        val blockH = crestSize + INK_GAP + nameH0 + INK_GAP + goalsH0
        val blockTop = bandTop + ((bandH - blockH) / 2f).coerceAtLeast(0f)
        // Cover C puts each crest on the card's own edge, as his الملعب render shows, where the club's name already ends
        // because it is aligned to that same edge. Every other cover keeps the crest centred over its club's column.
        val clubCrestCx = if (CoverStyle.style == "pitch") W - PAD - crestSize / 2f else clubCx
        val oppCrestCx = if (CoverStyle.style == "pitch") PAD + crestSize / 2f else oppCx
        crest(clubCrest, clubCrestCx - crestSize / 2f, blockTop, crestSize)
        crest(oppCrest, oppCrestCx - crestSize / 2f, blockTop, crestSize)

        if (CoverStyle.style == "poster") {
            // Cover B: the ticket. The competition and the date sit on their own stub at the card's left edge, so the
            // big names own the middle and the facts that qualify them are on a piece of paper beside them.
            val tw = W * 0.24f
            val th = minOf(stripTop - bandTop - 10f, 78f).coerceAtLeast(34f)
            val box = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(context.dp(6f), context.dp(4f), context.dp(6f), context.dp(4f))
                background = HV.round(HV.withAlpha(skin.chip, 0.92f), 10f, context)
            }
            (card.competition ?: card.round)?.takeIf { it.isNotBlank() }?.let {
                box.addView(HV.text(context, it, 11f * s, skin.ink, bold = true, gravity = Gravity.CENTER, lines = 2, floorSp = 7f * s))
            }
            (card.dateText ?: card.kickoffText)?.takeIf { it.isNotBlank() }?.let {
                box.addView(HV.text(context, it, 9f * s, skin.inkSoft, gravity = Gravity.CENTER, lines = 1, floorSp = 7f * s))
            }
            HV.put(this, box, PAD, bandTop + ((stripTop - bandTop - th) / 2f).coerceAtLeast(0f), tw, th)
        }

        // The scoreline sits on the crests' own centre line, not at the top edge: it is the middle column of the band.
        centre(card, skin, W / 2f, blockTop + crestSize / 2f)

        // The band's own line, at the band's foot: the venue first, then the referee, one measured piece so it can never
        // run past the card's edges. Absent fields draw nothing and leave no gap, and the crest has already taken the
        // room back in that case.
        if (metaShown) {
            val mv = HV.text(c, meta.joinToString("  ·  "), META_TYPE, skin.inkSoft, false, gravity = Gravity.CENTER, lines = 1, floorSp = 11f)
            val mw = minOf(W - 2 * PAD, HV.widthOf(mv, c.dp(W - 2 * PAD)) / dens)
            HV.put(this, mv, W / 2f - mw / 2f, stripTop - META_LINE_H * s - 4f, mw, META_LINE_H * s)
        }

        // Under each crest, that club's name and then its own goals on its own side, inside its own half.
        val clubInk = if (CoverStyle.split) teamInk(clubCrest, skin.ink) else skin.ink
        val oppInk = if (CoverStyle.split) teamInk(oppCrest, skin.ink) else skin.ink
        val clubTop = side(card.clubName, clubCrest != null, blockTop, crestSize, clubCx, halfW, true, skin, clubInk)
        val oppTop = card.oppName?.let { side(it, oppCrest != null, blockTop, crestSize, oppCx, halfW, false, skin, oppInk) } ?: (blockTop + crestSize + INK_GAP)
        val room = (stripTop - 6f)
        scorers(card.clubScorers, card.clubScore, skin, clubCx, halfW, clubTop, room, true)
        scorers(card.oppScorers, card.oppScore, skin, oppCx, halfW, oppTop, room, false)

        // The bottom strip: the channel, the commentator and the referee along the card's bottom, at the far left. Three
        // fields where two used to be, so each takes an equal share of the strip and shrinks its own type inside that
        // share: a fixed pair of widths cannot promise a third field will not run off the card, and a clipped footer is
        // the defect he reports more than any other.
        val strip = View(c).apply { background = HV.round(HV.withAlpha(skin.bgBottom, 0.55f), 12f, c) }
        HV.put(this, strip, 0f, H - STRIP_H * s, W, STRIP_H * s)
        // The value is the information and the label is furniture: the names draw in the card's own accent, and
        // الحكم / المعلق / القناة recede to the muted ink, so the eye lands on who, not on the word. The accent comes from
        // the skin, not from the fixed gold: once a theme reaches the home, a hard-coded gold is ink on a colour it was
        // never measured against.
        val fields = listOfNotNull(
            card.channel?.let { Field(it, HomeText.CHANNEL_LABEL, skin.accent, false) },
            // An unnamed commentator is said, never left as a gap: the field keeps its place on the strip.
            Field(card.commentator ?: HomeText.COMMENTATOR_UNKNOWN, HomeText.COMMENTATOR_LABEL, skin.accent, false),
            card.referee?.let { Field(it, HomeText.REFEREE_LABEL, skin.accent, false) }
        )
        val inner = W - 2 * PAD
        // Each field takes the room its own text needs, not an equal third: a long commentator name no longer wraps
        // into the strip's edge while a short channel name leaves its share empty. When the three do not all fit at
        // natural width they shrink in proportion, so the longest still gets the most.
        val natural = fields.map { f ->
            val lt = f.label?.let { HV.text(c, it + ":", FOOTER_TYPE, skin.inkDim, false, lines = 1, floorSp = 11f) }
            val vt = HV.text(c, f.value, FOOTER_TYPE, f.ink, f.bold, lines = 1, floorSp = FOOTER_TYPE)
            val lw = lt?.let { HV.widthOf(it, c.dp(1500f)) / dens + 4f } ?: 0f
            lw + HV.widthOf(vt, c.dp(1500f)) / dens + 2f
        }
        val avail = inner - (fields.size - 1) * FIELD_GAP
        val need = natural.sum()
        val shares = if (fields.isEmpty()) emptyList() else if (need <= avail) natural.map { it + (avail - need) / fields.size }
            else natural.map { it * avail / need }
        footerRoom = inner; footerDrawn = ArrayList(fields.size * 2)
        var sx = PAD
        for ((fi, f) in fields.withIndex()) {
            val share = shares[fi]
            // The label follows the value, so it is the rightmost of the pair: in Arabic a labelled field reads label first.
            val lv = f.label?.let { HV.text(c, it + ":", FOOTER_TYPE, skin.inkDim, false, gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL, lines = 1, floorSp = 11f) }
            val lw = lv?.let { minOf(share * 0.46f, HV.widthOf(it, c.dp(share * 0.46f)) / dens) } ?: 0f
            val vw = (share - (if (lv != null) lw + 4f else 0f)).coerceAtLeast(1f)
            val v = HV.text(c, f.value, FOOTER_TYPE, f.ink, f.bold, gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL, lines = 1, floorSp = 11f)
            HV.put(this, v, sx, H - STRIP_H * s, vw, STRIP_H * s)
            if (lv != null) HV.put(this, lv, sx + vw + 4f, H - STRIP_H * s, lw, STRIP_H * s)
            footerDrawn.add(vw); if (lv != null) footerDrawn.add(lw)
            sx += share + FIELD_GAP
        }
    }

    /** One field of the card's bottom strip: a value, and the label that follows it when it has one. */
    private class Field(val value: String, val label: String?, val ink: Int, val bold: Boolean)

    /** A club's name under its own crest, inside its own half. Returns where that side's goals begin. */
    private fun side(name: String, hasCrest: Boolean, crestTop: Float, crestSize: Float, cx: Float, colW: Float, right: Boolean, skin: HomeSkin, ink: Int = skin.ink): Float {
        val c = context
        val dens = c.resources.displayMetrics.density
        val g = if (right) Gravity.RIGHT else Gravity.LEFT
        val nv = HV.text(c, name, nameUnits * s, ink, bold = true, gravity = g or Gravity.CENTER_VERTICAL, lines = 2, floorSp = 11f * s)
        val top = crestTop + (if (hasCrest) crestSize else 0f) + INK_GAP
        val nh = HV.heightAt(nv, c.dp(colW)) / dens
        HV.put(this, nv, cx - colW / 2f, top, colW, nh)
        return top + inkBottom(nv, c.dp(colW)) / dens + INK_GAP
    }

    /** The card's loading shape: a title bar, a second line, the crest's circle and the words that say it is loading. */
    private fun skeleton(skin: HomeSkin) {
        val c = context
        val wash = HV.round(HV.withAlpha(skin.inkSoft, 0.13f), 6f, c)
        val barW = (W - 2 * PAD) * 0.55f
        HV.put(this, View(c).apply { background = wash }, W - PAD - barW, 14f, barW, 12f)
        val bar2 = (W - 2 * PAD) * 0.34f
        HV.put(this, View(c).apply { background = wash }, W - PAD - bar2, 34f, bar2, 10f)
        val d = minOf(W, H) * 0.30f
        HV.put(this, View(c).apply { background = HV.round(HV.withAlpha(skin.inkSoft, 0.10f), 40f, c) }, (W - d) / 2f, H / 2f - d / 2f, d, d)
        val label = HV.text(c, "جارِ التحميل…", 11f, skin.inkSoft, gravity = Gravity.CENTER)
        val lh = HV.heightAt(label, c.dp(W - 2 * PAD)) / c.resources.displayMetrics.density
        HV.put(this, label, PAD, H - 24f - lh, W - 2 * PAD, lh)
        contentDescription = "جارِ التحميل"
    }

    /**
     * The card's two halves, each washed in its own club's colour and meeting on a diagonal that leans left going down,
     * as the approved card has it. Team colour is what makes the row read as football at a glance. No crests, no wash.
     */
    private fun cover(skin: HomeSkin, club: Drawable?, opp: Drawable?): Drawable {
        val r = context.dp(18f).toFloat()
        val base = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(skin.cardTop, skin.cardBottom)).apply { cornerRadius = r; setStroke(context.dp(1f), skin.cardStroke) }
        val cc = club?.let { HV.dominant(it) }?.let(::deep)
        val oc = opp?.let { HV.dominant(it) }?.let(::deep)
        if (cc == null && oc == null) return base
        return SplitWash(base, oc, cc, r)
    }

    /** Two filled halves meeting on a diagonal, clipped to the card's rounded corners. */
    private class SplitWash(
        private val base: Drawable,
        private val left: Int?,
        private val right: Int?,
        private val radius: Float
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()

        override fun draw(canvas: Canvas) {
            base.setBounds(bounds)
            base.draw(canvas)
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return
            val clip = Path().apply { addRoundRect(0f, 0f, w, h, radius, radius, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(clip)
            left?.let {
                paint.color = HV.withAlpha(it, WASH_ALPHA)
                path.reset()
                path.moveTo(0f, 0f); path.lineTo(w * SPLIT_TOP, 0f); path.lineTo(w * SPLIT_BOTTOM, h); path.lineTo(0f, h)
                path.close()
                canvas.drawPath(path, paint)
            }
            if (CoverStyle.style == "pitch") {
                // Cover C: the pitch, at a whisper. A halfway line and the centre circle are enough for the card to read
                // as football from across the room, and at 10% they never compete with the names.
                paint.color = HV.withAlpha(0xFFFFFFFF.toInt(), 0.10f)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.5f
                canvas.drawLine(w / 2f, 0f, w / 2f, h, paint)
                canvas.drawCircle(w / 2f, h / 2f, h * 0.24f, paint)
                paint.style = Paint.Style.FILL
            }
            right?.let {
                paint.color = HV.withAlpha(it, WASH_ALPHA)
                path.reset()
                path.moveTo(w * SPLIT_TOP, 0f); path.lineTo(w, 0f); path.lineTo(w, h); path.lineTo(w * SPLIT_BOTTOM, h)
                path.close()
                canvas.drawPath(path, paint)
            }
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("the surface is drawn opaque or not at all")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    /** A wash must never lighten the card under its text: the crest colour is darkened until no channel passes 80. */
    private fun deep(c: Int): Int {
        val m = maxOf(Color.red(c), Color.green(c), Color.blue(c)).coerceAtLeast(1)
        val k = if (m > WASH_CAP) WASH_CAP / m else 1f
        return Color.rgb((Color.red(c) * k).toInt(), (Color.green(c) * k).toInt(), (Color.blue(c) * k).toInt())
    }

    /**
     * Cover A: a club's own colour as ink. A crest's dominant colour is often a navy or a black stripe that would
     * vanish on the card, so it is lifted towards white until it clears a readable luminance; a club with no crest
     * keeps the neutral ink, which is the fixed colour his note asks for.
     */
    private fun teamInk(d: Drawable?, fallback: Int): Int {
        val c = d?.let { HV.dominant(it) } ?: return fallback
        var r = Color.red(c); var g = Color.green(c); var b = Color.blue(c)
        var i = 0
        while (i < 10 && (0.299 * r + 0.587 * g + 0.114 * b) < 130) {
            r = (r + (255 - r) * 0.32f).toInt()
            g = (g + (255 - g) * 0.32f).toInt()
            b = (b + (255 - b) * 0.32f).toInt()
            i++
        }
        return Color.rgb(r, g, b)
    }

    private fun crest(d: Drawable?, l: Float, t: Float, sizeDp: Float = W * CREST_SHARE) {
        d ?: return
        val disc = FrameLayout(context).apply { background = HV.round(Color.TRANSPARENT, sizeDp / 2f, context) }
        val img = ImageView(context).apply { setImageDrawable(d); scaleType = ImageView.ScaleType.FIT_CENTER }
        disc.addView(img, LayoutParams(-1, -1))
        HV.put(this, disc, l, t, sizeDp, sizeDp)
    }

    /** The score or the kickoff time on the centre line, with the state word under it. */
    private fun centre(card: CardModel, skin: HomeSkin, cx: Float, cy: Float) {
        val c = context
        val d = c.resources.displayMetrics.density
        val cxp = cx * d
        when {
            card.clubScore != null && card.oppScore != null -> {
                val o = HV.text(c, card.oppScore.toString(), 32f * s, skin.numberGold, display = true)
                val dash = HV.text(c, "-", 20f * s, skin.inkSoft, display = true)
                val k = HV.text(c, card.clubScore.toString(), 32f * s, skin.numberGold, display = true)
                val ws = listOf(o, dash, k).map { HV.widthOf(it, c.dp(80f)) }
                val hs = listOf(o, dash, k).mapIndexed { i, v -> HV.heightAt(v, ws[i]) }
                val gap = c.dp(6f)
                var x = (cxp - (ws.sum() + 2 * gap) / 2f)
                listOf(o, dash, k).forEachIndexed { i, v ->
                    addView(v, LayoutParams(ws[i], hs[i]).apply { leftMargin = x.toInt(); topMargin = (cy * d - hs[i] / 2f).toInt(); gravity = Gravity.LEFT or Gravity.TOP })
                    x += ws[i] + gap
                }
                // The state word belongs to the pill alone. Drawn here as well, «انتهت» appeared twice on one card -
                // once at the top left and once under the score - so this line speaks only for a card with no pill.
                if (card.pill == null) when (card.state) {
                    CardState.LIVE -> HomeText.LIVE
                    CardState.FINISHED -> HomeText.ENDED
                    else -> null
                }?.let { word ->
                    val wv = HV.text(c, word, 9.5f * s, if (card.state == CardState.LIVE) skin.liveText else skin.inkSoft, true, gravity = Gravity.CENTER)
                    val ww = c.dp(CENTRE_W)
                    val wh = HV.heightAt(wv, ww)
                    addView(wv, LayoutParams(ww, wh).apply { leftMargin = (cxp - ww / 2f).toInt(); topMargin = (cy * d + hs.max() / 2f + c.dp(2f)).toInt(); gravity = Gravity.LEFT or Gravity.TOP })
                }
            }
            card.kickoffText != null -> {
                val parts = card.kickoffText.split(" ")
                val time = HV.text(c, parts[0], 20f * s, skin.secondary, display = true)
                val mer = parts.getOrNull(1)?.let { HV.text(c, it, 9f * s, skin.accentSoft, bold = true) }
                val tw = HV.widthOf(time, c.dp(110f)); val th = HV.heightAt(time, tw)
                val mw = mer?.let { HV.widthOf(it, c.dp(30f)) } ?: 0
                val mh = mer?.let { HV.heightAt(it, mw) } ?: 0
                val total = tw + (if (mer != null) c.dp(3f) + mw else 0)
                if (CoverStyle.style == "pitch") {
                    // The centre mark: the kickoff time inside the circle, which is where his الملعب render puts it.
                    val r = maxOf(tw, th) / 2f + c.dp(7f)
                    val disc = View(c).apply { background = HV.round(HV.withAlpha(skin.bgBottom, 0.85f), r / d, c) }
                    addView(disc, LayoutParams((2 * r).toInt(), (2 * r).toInt()).apply {
                        leftMargin = (cxp - r).toInt()
                        topMargin = (cy * d - r).toInt()
                        gravity = Gravity.LEFT or Gravity.TOP
                    })
                }
                val x0 = (cxp - total / 2f).toInt()
                // Arabic reads right to left: the time comes first and its meridiem after it, so the meridiem sits to the
                // time's left. On the right it would read "م 6:00".
                mer?.let { addView(it, LayoutParams(mw, mh).apply { leftMargin = x0; topMargin = (cy * d + th / 2f - mh).toInt(); gravity = Gravity.LEFT or Gravity.TOP }) }
                addView(time, LayoutParams(tw, th).apply { leftMargin = x0 + (if (mer != null) mw + c.dp(3f) else 0); topMargin = (cy * d - th / 2f).toInt(); gravity = Gravity.LEFT or Gravity.TOP })
                card.dateText?.let {
                    val dt = HV.text(c, it, 9.5f * s, skin.inkSoft, floorSp = 8f)
                    val w = c.dp(CENTRE_W); val h = HV.heightAt(dt, w)
                    addView(dt, LayoutParams(w, h).apply { leftMargin = (cxp - w / 2f).toInt(); topMargin = (cy * d + th / 2f + c.dp(2f)).toInt(); gravity = Gravity.LEFT or Gravity.TOP })
                }
            }
            // No score and no kickoff time: the centre stays empty. A word here would be ours, not the feed's.
        }
    }

    /**
     * One side's scorers, under its own crest and inside its own column: the count that fits the room it has, then a
     * "+n" line for the rest. Bounded to [w] so it can never reach the centre minute or the other club.
     */
    private fun scorers(all: List<ScorerModel>, score: Int?, skin: HomeSkin, cx: Float, w: Float, top: Float, bottom: Float, right: Boolean) {
        // A goal the feed marks disallowed is not a goal: it is left out of the drawn list and out of every count here,
        // so a 2-1 card can never show three scorers. The published score already excludes it; the card must agree with
        // the number beside it.
        // A goal the feed carries without a name is still a goal, and the card has to account for every one the score
        // beside it counts: leaving it out made a 3-1 card show two scorers, which reads as a missing goal. It keeps its
        // row with the word هدف where the name would be, so nothing is invented and nothing is lost.
        val list = all.filterNot { it.cancelled }
        if (list.isEmpty()) {
            // A side that scored and whose goals carry no names says so in words: the feed case, not an edge case. An
            // empty half beside a score reads as a missing line.
            val n = score ?: 0
            if (n <= 0) return
            val word = when (n) {
                1 -> "هدف"
                2 -> "هدفان"
                in 3..10 -> "$n أهداف"
                else -> "$n هدفا"
            }
            val v = HV.text(context, word, 9.5f * s, skin.inkSoft, false, gravity = (if (right) Gravity.RIGHT else Gravity.LEFT) or Gravity.CENTER_VERTICAL)
            HV.put(this, v, cx - w / 2f, top, w, HV.heightAt(v, context.dp(w)) / context.resources.displayMetrics.density)
            return
        }
        val c = context
        val dens = c.resources.displayMetrics.density
        fun make(s: String, dim: Boolean, cancelled: Boolean = false, sp: Float): View = HV.text(
            c, s, sp, if (dim) skin.inkSoft else skin.ink,
            gravity = (if (right) Gravity.RIGHT else Gravity.LEFT) or Gravity.CENTER_VERTICAL
        ).also { if (cancelled) it.paintFlags = it.paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG }
        val avail = bottom - top
        // The goal line is the least load-bearing text in the card, so its type gives way first: it drops until three
        // lines fit with air around them. The crest and the name keep their size; they are what the card is read by.
        var sp = 9.5f * s
        val want = minOf(list.size, 3)
        while (sp > 6f && want * (HV.heightAt(make(goalLine(list[0]), false, false, sp), c.dp(w)) / dens) + (want - 1) > avail) sp -= 0.5f
        val lines = list.map { make(goalLine(it), false, false, sp) }
        val lh = (lines.maxOf { HV.heightAt(it, c.dp(w)) }) / dens
        val fit = (avail / lh).toInt().coerceAtLeast(0)
        val shown: List<View>
        if (list.size <= fit) shown = lines
        else {
            // The count is honest: what is drawn plus the number in the +n line is the real total, every time.
            val keep = (fit - 1).coerceAtLeast(0)
            hiddenScorers += list.size - keep
            shown = lines.take(keep) + make("+" + (list.size - keep), true, false, sp)
        }
        shown.forEachIndexed { i, v ->
            HV.put(this, v, cx - w / 2f, top + i * lh, w, lh)
        }
    }

    /**
     * Where a text's drawn ink ends, in px from the view's own top: the last line's glyph bounds, so the Kufi descenders
     * count. A gap between two blocks is measured from this, never from a box or a font size.
     */
    private fun inkBottom(tv: android.widget.TextView, wPx: Int): Float {
        tv.measure(View.MeasureSpec.makeMeasureSpec(wPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val l = tv.layout ?: return 0f
        val n = (l.lineCount - 1).coerceAtLeast(0)
        val r = android.graphics.Rect()
        tv.paint.getTextBounds(tv.text.toString(), l.getLineStart(n), l.getLineEnd(n), r)
        return (l.getLineBaseline(n) + r.bottom).toFloat()
    }

    companion object {
        const val DEFAULT_W = 396f
        const val DEFAULT_H = 246f
        const val PAD = 14f
        /** Where a crest starts: under the top row. */
        const val CREST_TOP = 34f
        /** The bottom strip that carries the channel and the commentator. */
        const val STRIP_H = 32f
        /**
         * The strip's type in design units, not scaled by the card: 16 is the kit's floor for anything a person reads,
         * and at his density (2559 wide, 1.625) a dp is 0.8125 of a unit, so the old 10 units drew at 12.3sp there.
         */
        const val FOOTER_TYPE = 16f
        /** The band's own line: the kit's floor, and the height it takes including its air. */
        const val META_TYPE = 16f
        const val META_LINE_H = 22f
        /**
         * The share the crest takes back when the band has no information to carry. Well under the third he objected to,
         * so a card the feed gives neither a venue nor a referee is dense rather than empty.
         */
        const val CREST_FALLBACK_SHARE = 0.26f
        /** The width the state word and the kickoff date are drawn in, on the centre line. */
        const val CENTRE_W = 76f
        /** Where the two halves meet, at the card's top and bottom: the edge leans left going down. */
        const val SPLIT_TOP = 0.42f
        const val SPLIT_BOTTOM = 0.28f
        /** The crest's share of the card's width, as the approved card has it. */
        const val CREST_SHARE = 0.18f
        /** How much of the card's middle band the crest may take: the rest is the name and the goals under it. */
        const val CREST_BAND_SHARE = 0.72f
        /** The wash never passes this on any channel: the text is the content and it wins over the diagonal. */
        const val WASH_CAP = 56f
        /** The design lane's gap between the Arabic name, the Latin under it and the crest, measured on drawn ink. */
        const val INK_GAP = 10f
        /** The gap between two fields of the bottom strip. */
        const val FIELD_GAP = 12f
        /** U+200E: the LTR isolation mark. One pair per run, so no RTL paragraph can reorder the minute. */
        private const val LRM = "\u200E"

        /**
         * One goal mark: the scorer, then the minute as the feed prints it. The minute and its apostrophe each travel in
         * their own LTR run, so "45+2'" reads left to right inside an Arabic paragraph and the apostrophe stays on its
         * right. A goal the feed gives no minute for draws the name alone: never an apostrophe on its own.
         */
        internal fun goalLine(s: ScorerModel): String {
            val m = s.minute.trim()
            val who = if (s.name.isBlank()) HomeText.GOAL else s.name
            return if (m.isEmpty()) who else who + "  " + LRM + m + LRM + LRM + "'" + LRM
        }
    }
}

/**
 * Which cover the home draws. A keeps the crests; C gives the crests' room to the names, so the club reads at a
 * distance and the card carries no picture it does not need. The setting stores it; the host sets it before a bind.
 */
object CoverStyle {
    /** "split" is cover A, his الانقسام: each club's text in its own crest's colour. "plain" is the neutral card. */
    @Volatile var style: String = "split"
    val split: Boolean get() = style == "split"
}
