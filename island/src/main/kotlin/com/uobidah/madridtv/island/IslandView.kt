package com.uobidah.madridtv.island

import android.content.Context
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.uobidah.madridtv.designkit.CardArt
import com.uobidah.madridtv.designkit.Digits
import com.uobidah.madridtv.designkit.Gradients
import com.uobidah.madridtv.designkit.IconArt
import com.uobidah.madridtv.designkit.Icons
import com.uobidah.madridtv.designkit.Kufi
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Radius
import com.uobidah.madridtv.designkit.Space
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.dp

/**
 * The island: one capsule centred on the top edge, exactly [IslandGeometry.bodyUnits] tall, +6 units on focus, with a gold
 * hairline under it. It takes the first rung of the face ladder that fits [maxWidthPx], so text is whole or the rung
 * is leaner: no wrap, no ellipsis, no cut. Colours come from the theme slots by role.
 */
class IslandView(context: Context, val size: IslandSize = IslandSize.DEFAULT) : FrameLayout(context) {
    var maxWidthPx: Int = 0
        set(v) { if (field != v) { field = v; render() } }

    var focusedState: Boolean = false
        set(v) { if (field != v) { field = v; render() } }

    /**
     * The host's way to an installed app's icon: the island itself never touches the package manager, so a harness can
     * hand in a stub. Null, or a null answer, draws the fallback glyph in the same circle.
     */
    var appIcons: ((String?) -> Drawable?)? = null
        set(v) { field = v; render() }

    private var state: IslandState? = null

    /**
     * The two things a playing second changes on the card: the clock and the fill. Held so a tick paints them in place
     * instead of rebuilding the card, which would take the press off whichever button he is standing on.
     */
    private var cardTimesView: TextView? = null
    private var cardFillView: View? = null
    private var cardFillRoomPx: Int = 0

    /** The rung the view chose, for tests and for the host to see what is on screen. */
    var shownRung: Int = -1
        private set

    /** True while the audio pill is drawn as the expanded card rather than the strip. */
    var cardShown: Boolean = false
        private set

    /**
     * What the card's buttons ask for. The island owns no playback state and no module: the host that feeds
     * [PlaybackSnapshot] implements this and does the work, and the next snapshot is what changes the card. A host that
     * has wired nothing keeps the default, so a press is a no-op instead of a crash or a control that lies.
     */
    var commands: IslandCommands = IslandCommands.NONE

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        clipChildren = false
        // The card is a press target of its own: OK on the island is the play/pause toggle, the same press the card's
        // body takes, so a remote that never leaves the island can still pause the sound.
        setOnClickListener { commands.togglePlayback() }
        // Focus is the host's to give, and what the island draws follows it: the card exists while the press is on the
        // island or on one of its two buttons, and the strip comes back the moment focus leaves for the home.
        setOnFocusChangeListener { _, _ -> syncFocus() }
    }

    /**
     * True while the press is anywhere on the island, itself or one of the card's buttons. Reading [hasFocus] instead of
     * the view's own flag is what keeps the card open when the D-pad moves from the card onto فتح or إيقاف.
     */
    private fun syncFocus() { focusedState = hasFocus() }

    /** A child that can take the press: any move of the press on it re-reads where it is, so the card follows the D-pad. */
    private fun watchFocus(v: View) { v.setOnFocusChangeListener { _, _ -> syncFocus() } }

    /**
     * Binds a state. A state that differs only by the clock is painted over the card that is already there, because a
     * rebuild would take the press off the button he is standing on once a second while a stream plays.
     */
    fun bind(s: IslandState?) {
        val prev = state
        state = s
        if (s is IslandState.Audio && prev is IslandState.Audio && sameAudio(prev, s)) {
            if (cardShown) { paintCard(s); return }
            // The strip draws no clock, so a second that moved only the clock changes nothing on screen.
            if (!focusedState) return
        }
        render()
    }

    /** The card's own facts, the ones a rebuild must follow. The clock is not one of them: it is painted in place. */
    private fun sameAudio(a: IslandState.Audio, b: IslandState.Audio): Boolean =
        a.title == b.title && a.subtitle == b.subtitle && a.playing == b.playing &&
            a.totalMs == b.totalMs && a.sourcePackage == b.sourcePackage && a.live == b.live

    /** Draws what is on screen again, for a host that changed something the view reads at draw time, such as the theme. */
    fun repaint() { render() }

    private fun role(r: Role): Int = when (r) {
        Role.PRIMARY -> Palette.textPrimary
        Role.SECONDARY -> Palette.textSecondary
        Role.MUTED -> Palette.textMuted
        Role.GOLD -> Palette.gold400
        Role.LIVE -> Palette.liveText
    }

    private val d get() = resources.displayMetrics.density
    /** Pixels in one design unit: the window is 1280 units wide, whatever its pixels and density. */
    private val unitPx get() = IslandGeometry.unitPx(resources.displayMetrics.widthPixels, d)
    private fun u(v: Float) = v * unitPx
    /** A size in units as the sp value the text helpers want, so a unit stays a unit at any density. */
    private fun sp(v: Float) = v * unitPx / d
    private fun bodyPx() = u(IslandGeometry.bodyUnits(size, focusedState).toFloat()).toInt()
    private fun iconPx() = (bodyPx() * 0.6f).toInt()
    private fun padPx() = u(Space.M).toInt()
    private fun gapPx() = u(Space.S).toInt()

    private fun measure(p: Piece): Int = when (p) {
        is Piece.Icon -> iconPx()
        is Piece.AppIcon -> iconPx()
        is Piece.Dot -> (bodyPx() * 0.3f).toInt()
        is Piece.Score -> measure(Piece.Text(p.home.toString(), p.role, true)) + measure(Piece.Text("-", p.role, true)) + measure(Piece.Text(p.away.toString(), p.role, true)) + (2 * u(Space.XS)).toInt()
        is Piece.Text -> {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = if (p.bold) Kufi.bold(context) else Kufi.medium(context)
                textSize = sp(size.textUnits) * d * resources.configuration.fontScale
            }
            Math.ceil(paint.measureText(Digits.toLatin(p.text)).toDouble()).toInt() + 2
        }
    }

    private fun width(row: List<Piece>) = row.sumOf { measure(it) } + gapPx() * (row.size - 1) + padPx() * 2

    private fun render() {
        val hadFocus = hasFocus()
        draw()
        // A rebuild inside a focused island keeps the press on the island itself rather than dropping it on the floor.
        if (hadFocus && !hasFocus()) requestFocus()
    }

    private fun draw() {
        removeAllViews()
        cardShown = false
        cardTimesView = null
        cardFillView = null
        cardFillRoomPx = 0
        val s = state ?: return
        // N5: the audio pill opens into the card on focus. Nothing else grows into a card, and an unfocused audio pill is
        // the strip it always was, so the island only changes shape once the host has handed it the press.
        if (s is IslandState.Audio && focusedState) { renderCard(s); return }
        val ladder = Face.ladder(s, focusedState)
        val room = if (maxWidthPx > 0) maxWidthPx else Int.MAX_VALUE
        var idx = ladder.indexOfFirst { width(it) <= room }
        if (idx < 0) idx = ladder.lastIndex
        shownRung = idx
        val row = ladder[idx]

        val pill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padPx(), 0, padPx(), 0)
            background = CardArt.capsule(context, Gradients.island, sp(IslandGeometry.bodyUnits(size, focusedState).toFloat()), Palette.stroke)
        }
        row.forEachIndexed { i, p ->
            val v = viewFor(p)
            val flexible = p is Piece.Text || p is Piece.Score
            val lp = LinearLayout.LayoutParams(if (flexible) LinearLayout.LayoutParams.WRAP_CONTENT else measure(p), if (flexible) LinearLayout.LayoutParams.WRAP_CONTENT else measure(p))
            if (i > 0) lp.marginStart = gapPx()
            lp.gravity = Gravity.CENTER_VERTICAL
            pill.addView(v, lp)
        }
        val hair = View(context).apply {
            // rounded ends, so the hairline follows the capsule instead of reading as a shelf under it
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Palette.gold400)
                cornerRadius = u(IslandGeometry.HAIRLINE_UNITS.toFloat()) / 2f
            }
            alpha = if (focusedState) 1f else 0.35f
        }
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; layoutDirection = LAYOUT_DIRECTION_RTL }
        col.addView(pill, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, bodyPx()))
        col.addView(hair, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, u(IslandGeometry.HAIRLINE_UNITS.toFloat()).toInt()).apply {
            marginStart = bodyPx() / 4; marginEnd = bodyPx() / 4
        })
        addView(col, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = u(IslandGeometry.TOP_MARGIN_UNITS.toFloat()).toInt()
        })
    }

    /**
     * The expanded card: the app's own circle, the title over the subtitle, the elapsed and total in one LTR run, a
     * progress track that fills from the right, and the two buttons his render shows, فتح (the full player) and إيقاف
     * (stop). A press on the card itself is the play/pause toggle.
     *
     * Focus is the host's to give: the island never asks for it, so the card only exists while the host has already
     * handed the island the press, and the launcher's focus order is exactly what it was before this card existed. The
     * two buttons are focusable, so a host that hands the island focus gets D-pad targets inside the card and nothing
     * to tab through when it does not.
     */
    private fun renderCard(s: IslandState.Audio) {
        val card = Face.card(s)
        cardShown = true
        shownRung = -1
        val room = if (maxWidthPx > 0) maxWidthPx else Int.MAX_VALUE
        val cardW = minOf(room, u(CARD_MAX_UNITS).toInt())

        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            setPadding(padPx(), padPx(), padPx(), padPx())
            background = CardArt.fill(context, Gradients.island, Radius.CARD, Palette.stroke)
            tag = CARD_TAG
            isClickable = true
            setOnClickListener { commands.togglePlayback() }
        }

        // The head: the same circle the strip leads with, so the app that is playing is the same fact in both shapes.
        val head = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mark = if (card.sourcePackage != null) Piece.AppIcon(card.sourcePackage) else Piece.Icon(if (card.playing) "volume" else "pause", Role.GOLD)
        head.addView(viewFor(mark), LinearLayout.LayoutParams(iconPx(), iconPx()))
        val words = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; layoutDirection = LAYOUT_DIRECTION_RTL }
        words.addView(Txt.make(context, card.title, sp(size.textUnits), Palette.textPrimary, true, 1, Gravity.CENTER_VERTICAL or Gravity.START))
        card.subtitle?.let {
            words.addView(Txt.make(context, it, sp(size.textUnits * 0.75f), Palette.textSecondary, false, 1, Gravity.CENTER_VERTICAL or Gravity.START))
        }
        head.addView(words, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = gapPx() })
        box.addView(head, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        card.times?.let { t ->
            box.addView(Txt.make(context, t, sp(size.textUnits * 0.75f), Palette.liveText, false, 1, Gravity.CENTER_VERTICAL or Gravity.START).also { tv ->
                tv.textDirection = View.TEXT_DIRECTION_LTR
                cardTimesView = tv
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = gapPx() })
        }

        // The track fills from the right, the same direction the player bars fill in an RTL screen. A live stream has no
        // position, so it gets no track at all rather than one that never moves.
        if (!card.live) {
            val fillPx = ((cardW - 2 * padPx()) * card.progress).toInt().coerceAtLeast(if (card.progress > 0f) u(2f).toInt() else 0)
            val fill = View(context).apply { background = CardArt.solid(context, Palette.gold400) }
            val track = FrameLayout(context).apply {
                layoutDirection = LAYOUT_DIRECTION_RTL
                background = CardArt.solid(context, Palette.stroke)
                addView(fill, FrameLayout.LayoutParams(fillPx, FrameLayout.LayoutParams.MATCH_PARENT))
            }
            cardFillView = fill
            cardFillRoomPx = cardW - 2 * padPx()
            box.addView(track, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, u(4f).toInt().coerceAtLeast(2)).apply { topMargin = gapPx() })
        }

        val buttons = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
        }
        buttons.addView(cardChip(CARD_OPEN_LABEL, CARD_OPEN_TAG) { commands.openPlayer() })
        buttons.addView(cardChip(CARD_STOP_LABEL, CARD_STOP_TAG) { commands.stopPlayback() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = gapPx() })
        box.addView(buttons, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = gapPx() })

        addView(box, LayoutParams(cardW, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = u(IslandGeometry.TOP_MARGIN_UNITS.toFloat()).toInt()
        })
    }

    /**
     * One card button: a labelled chip in the theme's own colours, tagged so a test can press it by name. The label is
     * [Palette.liveText], the gold step that clears the text floor on this theme's own surfaces, so the chips stay
     * readable under the light theme too; the stroke is the theme's gold400.
     */
    private fun cardChip(label: String, tag: String, onPress: () -> Unit): View =
        Txt.make(context, label, sp(size.textUnits * 0.8f), Palette.liveText, true, 1, Gravity.CENTER).apply {
            this.tag = tag
            setPadding(gapPx(), u(Space.XS).toInt(), gapPx(), u(Space.XS).toInt())
            background = CardArt.solid(context, Palette.cardStrong, Radius.CHIP, Palette.gold400)
            isFocusable = true
            isClickable = true
            setOnClickListener { onPress() }
            watchFocus(this)
        }

    /**
     * The card, repainted with a later second of the same sound: the clock text and the fill, nothing else. No view is
     * created or removed, so the press stays exactly where it was.
     */
    private fun paintCard(s: IslandState.Audio) {
        val card = Face.card(s)
        cardTimesView?.let { tv -> card.times?.let { if (tv.text.toString() != it) tv.text = it } }
        val fill = cardFillView ?: return
        val lp = fill.layoutParams as? FrameLayout.LayoutParams ?: return
        val w = (cardFillRoomPx * card.progress).toInt().coerceAtLeast(if (card.progress > 0f) u(2f).toInt() else 0)
        if (lp.width != w) { lp.width = w; fill.layoutParams = lp }
    }

    private fun viewFor(p: Piece): View = when (p) {
        is Piece.Text -> Txt.make(context, p.text, sp(size.textUnits), role(p.role), p.bold, 1, Gravity.CENTER_VERTICAL or Gravity.START).also {
            if (p.ltr) it.textDirection = View.TEXT_DIRECTION_LTR
        }
        is Piece.Icon -> ImageView(context).apply {
            Icons.CANONICAL.firstOrNull { it.id == p.icon }?.let { ic ->
                setImageDrawable(IconArt.drawable(context, ic, role(p.role), iconPx() / d))
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        is Piece.AppIcon -> CircleIconView(context).apply {
            ringColor = Palette.gold400
            fallback = IconArt.drawable(context, Icons.Icon.VOLUME, Palette.gold400, iconPx() / d)
            icon = appIcons?.invoke(p.pkg)
        }
        is Piece.Score -> LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            // laid out in row order, right to left: home, dash, away. Each number is its own view.
            for ((i, t) in listOf(p.home.toString(), "-", p.away.toString()).withIndex()) {
                val tv = Txt.make(context, t, sp(size.textUnits), role(p.role), true, 1, Gravity.CENTER)
                addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    if (i > 0) marginStart = u(Space.XS).toInt()
                })
            }
        }
        is Piece.Dot -> View(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(role(p.role)) }
        }
    }

    companion object {
        /** Tags a test (or the host) uses to find the card and its two buttons without guessing at child indices. */
        const val CARD_TAG = "card"
        const val CARD_OPEN_TAG = "card.open"
        const val CARD_STOP_TAG = "card.stop"

        /** The card's labels, in Arabic, the same words the render puts on the two buttons. */
        const val CARD_OPEN_LABEL = "فتح"
        const val CARD_STOP_LABEL = "إيقاف"

        /** The card's widest size in design units: it never spans the stage, whatever room the host gives it. */
        const val CARD_MAX_UNITS = 560f
    }
}
