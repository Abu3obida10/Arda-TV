package com.uobidah.madridtv.matchnotifications.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View

/**
 * Colours, faces and the two bitmaps the card can draw. Everything here is optional by design: a crest or a photo
 * that is not supplied draws nothing at all, never a placeholder.
 */
class CardPaint(
    val backgroundTop: Int = Color.parseColor("#12215E"),
    val backgroundBottom: Int = Color.parseColor("#1B2F7C"),
    val gold: Int = Color.parseColor("#F0C860"),
    val paper: Int = Color.parseColor("#F2F5FF"),
    val muted: Int = Color.parseColor("#9FB0DA"),
    val dividerAlpha: Int = 56,
    val scoreFace: Typeface = Typeface.DEFAULT_BOLD,
    val minuteFace: Typeface = Typeface.DEFAULT_BOLD,
    val clubsFace: Typeface = Typeface.DEFAULT,
    val nameFace: Typeface = Typeface.DEFAULT_BOLD,
    val tagFace: Typeface = Typeface.DEFAULT_BOLD,
    val crests: Map<CrestSide, Bitmap> = emptyMap(),
    /** The already-loaded image for a scorer's goal, or null when none is loaded, missing or failed. */
    val photoFor: (com.uobidah.madridtv.contracts.Goal) -> Bitmap? = { null },
    val photoDisc: Int = Color.argb(26, 255, 255, 255)
) {
    fun faceFor(role: PlacedText.Role): Typeface = when (role) {
        PlacedText.Role.SCORE -> scoreFace
        PlacedText.Role.MINUTE -> minuteFace
        PlacedText.Role.CLUBS -> clubsFace
        PlacedText.Role.NAME -> nameFace
        PlacedText.Role.TAG -> tagFace
    }
}

/**
 * Draws one [CardFrame] exactly where the layout put it. The view owns no geometry of its own: every position comes
 * from [CardLayout], so the 720 and 1080 cards cannot drift apart.
 */
class MomentCardView(context: Context) : View(context), TextMetrics {
    private var frame: CardFrame? = null
    private var cardPaint = CardPaint()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glyphs = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val clip = Path()

    fun bind(frame: CardFrame, paint: CardPaint = cardPaint) {
        this.frame = frame
        this.cardPaint = paint
        requestLayout()
        invalidate()
    }

    override fun width(text: String, size: Float, role: PlacedText.Role): Float {
        glyphs.textSize = size
        glyphs.typeface = cardPaint.faceFor(role)
        return glyphs.measureText(text)
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val f = frame
        if (f == null) super.onMeasure(widthSpec, heightSpec) else setMeasuredDimension(f.width.toInt(), f.height.toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val f = frame ?: return
        box.set(f.stroke / 2f, f.stroke / 2f, f.width - f.stroke / 2f, f.height - f.stroke / 2f)
        fill.style = Paint.Style.FILL
        fill.shader = LinearGradient(
            0f, 0f, f.width, f.height, cardPaint.backgroundTop, cardPaint.backgroundBottom, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(box, f.radius, f.radius, fill)
        fill.shader = null

        fill.color = cardPaint.gold
        canvas.drawRoundRect(
            RectF(f.accent.x, f.accent.y, f.accent.x + f.accent.w, f.accent.y + f.accent.h),
            f.accent.radius, f.accent.radius, fill
        )

        line.style = Paint.Style.STROKE
        line.strokeWidth = f.stroke
        line.color = cardPaint.gold
        canvas.drawRoundRect(box, f.radius, f.radius, line)

        f.divider?.let {
            line.strokeWidth = f.stroke
            line.color = cardPaint.gold
            line.alpha = cardPaint.dividerAlpha
            canvas.drawLine(it.x1, it.y, it.x2, it.y, line)
            line.alpha = 255
        }

        for (crest in f.crests) {
            val bitmap = cardPaint.crests[crest.side] ?: continue
            box.set(crest.cx - crest.r, crest.cy - crest.r, crest.cx + crest.r, crest.cy + crest.r)
            canvas.drawBitmap(bitmap, null, box, fill)
        }

        drawText(canvas, f.score, cardPaint.gold)
        f.minute?.let { drawText(canvas, it, cardPaint.paper) }
        drawText(canvas, f.clubs, cardPaint.muted)

        for (person in f.people) {
            person.photo?.let { photo ->
                val bitmap = person.goal?.let { cardPaint.photoFor(it) }
                if (bitmap != null) {
                    clip.reset()
                    clip.addCircle(photo.cx, photo.cy, photo.r, Path.Direction.CW)
                    box.set(photo.cx - photo.r, photo.cy - photo.r, photo.cx + photo.r, photo.cy + photo.r)
                    canvas.save()
                    canvas.clipPath(clip)
                    canvas.drawBitmap(bitmap, null, box, fill)
                    canvas.restore()
                } else {
                    fill.color = cardPaint.photoDisc
                    canvas.drawCircle(photo.cx, photo.cy, photo.r, fill)
                }
            }
            person.name?.let { drawText(canvas, it, cardPaint.paper) }
            person.tag?.let { drawText(canvas, it, cardPaint.gold) }
        }
        f.more?.let { drawText(canvas, it, cardPaint.muted) }
    }

    private fun drawText(canvas: Canvas, placed: PlacedText, color: Int) {
        glyphs.color = color
        glyphs.textSize = placed.size
        glyphs.typeface = cardPaint.faceFor(placed.role)
        glyphs.textAlign = when (placed.align) {
            PlacedText.Align.RIGHT -> Paint.Align.RIGHT
            PlacedText.Align.LEFT -> Paint.Align.LEFT
        }
        val f = frame ?: return
        // A string that still does not fit its box after the layout's own shrink stops at the card's edge, never outside it.
        canvas.save()
        canvas.clipRect(0f, 0f, f.width, f.height)
        canvas.drawText(placed.text, placed.x, placed.y - glyphs.ascent(), glyphs)
        canvas.restore()
    }
}
