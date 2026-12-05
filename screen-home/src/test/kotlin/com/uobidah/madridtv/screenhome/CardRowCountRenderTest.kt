package com.uobidah.madridtv.screenhome

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * The row at one, two and three cards on his 1558 surface, in one picture.
 *
 * A home with one match on it used to leave two thirds of the top band empty, and the dead-space scan could not see it
 * because it measures inside the card. This frame measures the row: how much of the band the cards cover at each count.
 * Harness render, not a device.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1558dp-h720dp-mdpi-notouch")
class CardRowCountRenderTest : HomeRenderBase() {
    override val pxW = 1558
    override val pxH = 720

    private fun crestOf(name: String): Drawable? = runCatching {
        val bytes = javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes() }
        BitmapDrawable(ctx.resources, BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
    }.getOrNull()

    @Test fun oneTwoAndThreeCardsAtHisWidth() {
        val out = File(System.getProperty("home.out") ?: "build/home-shots").apply { mkdirs() }
        val d = ctx.resources.displayMetrics.density
        val rm = crestOf("crest_rm.png")
        val rs = crestOf("crest_rs.png")
        val lookup: (CrestKeys) -> Drawable? = { keys ->
            when (keys.slug) { "real-madrid" -> rm; "real-sociedad" -> rs; else -> null }
        }
        val frames = ArrayList<Bitmap>()
        for (n in listOf(1, 2, 3)) {
            val v = HomeScreenView(ctx)
            v.bind(model.copy(cards = model.cards.take(n)), HomeSkins.of(HomeStyle.ROYAL), lookup)
            val bmp = HomeAudit.render(v, 1558, 720)
            FileOutputStream(File(out, "row_${n}_card_1558.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val span = 1558f - 62f
            val used = v.cardViews.sumOf { (it.width / d).toDouble() }.toFloat()
            val cw = v.cardViews.first().width / d
            println("ROWCOUNT n=$n cardW=" + cw.toInt() + " rowUsed=" + used.toInt() + " of " + span.toInt() + " fill=" + "%.2f".format(used / span))
            frames.add(bmp)
        }
        // One picture, three rows, labelled: the thing he looks at is the band, not the card.
        val labelH = 22
        val sheet = Bitmap.createBitmap(1558, (720 + labelH) * frames.size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.BLACK)
        val paint = Paint().apply { color = Color.WHITE; textSize = 15f; isAntiAlias = true }
        frames.forEachIndexed { i, f ->
            val label = when (i) { 0 -> "one card"; 1 -> "two cards"; else -> "three cards" }
            canvas.drawText(label, 24f, (i * (720 + labelH) + 16).toFloat(), paint)
            canvas.drawBitmap(f, 0f, (i * (720 + labelH) + labelH).toFloat(), null)
        }
        FileOutputStream(File(out, "row_counts_1558.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
