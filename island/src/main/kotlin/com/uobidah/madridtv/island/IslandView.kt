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
import com.uobidah.madridtv.designkit.CardArt
import com.uobidah.madridtv.designkit.Digits
import com.uobidah.madridtv.designkit.Gradients
import com.uobidah.madridtv.designkit.IconArt
import com.uobidah.madridtv.designkit.Icons
import com.uobidah.madridtv.designkit.Kufi
import com.uobidah.madridtv.designkit.Palette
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

    /** The rung the view chose, for tests and for the host to see what is on screen. */
    var shownRung: Int = -1
        private set

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        clipChildren = false
    }

    fun bind(s: IslandState?) { state = s; render() }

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
        removeAllViews()
        val s = state ?: return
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
}
