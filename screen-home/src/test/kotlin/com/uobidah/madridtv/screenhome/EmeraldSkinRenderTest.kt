package com.uobidah.madridtv.screenhome

import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * The emerald skin at both of his surfaces, drawn with the real crests, so the skin can be looked at rather than scored.
 *
 * A skin is picked by eye. The dead-space number says the depth token reached the card; it does not say the card is worth
 * looking at, so these frames exist to be seen. Harness render, not a device.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1558dp-h720dp-mdpi-notouch")
class EmeraldSkinRenderTest : HomeRenderBase() {
    override val pxW = 1558
    override val pxH = 720

    private fun crestOf(name: String): Drawable? = runCatching {
        val bytes = javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes() }
        BitmapDrawable(ctx.resources, BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
    }.getOrNull()

    @Test fun bothSkinsAtHisTwoSurfaces() {
        val out = File(System.getProperty("home.out") ?: "build/home-shots").apply { mkdirs() }
        val d = ctx.resources.displayMetrics.density
        val rm = crestOf("crest_rm.png")
        val rs = crestOf("crest_rs.png")
        val lookup: (CrestKeys) -> Drawable? = { keys ->
            when (keys.slug) { "real-madrid" -> rm; "real-sociedad" -> rs; else -> null }
        }
        for (style in listOf(HomeStyle.ROYAL, HomeStyle.EMERALD)) for (w in listOf(1559, 1280)) {
            val v = HomeScreenView(ctx)
            v.bind(model, HomeSkins.of(style), lookup)
            val bmp = HomeAudit.render(v, w, 720)
            FileOutputStream(File(out, "${style.name.lowercase()}_${w}.png")).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            // Every card, not only the first: the upcoming card is the one that used to carry a void under its block.
            v.cardViews.forEachIndexed { i, cv ->
                println("SKINCARD $style w=$w i=$i dead=" + "%.4f".format(HomeAudit.deadSpaceShare(bmp, HomeAudit.bounds(cv))))
            }
            val card = v.cardViews.first()
            val dead = HomeAudit.deadSpaceShare(bmp, HomeAudit.bounds(card))
            val bad = HomeAudit.clipping(v).filter { it.kind != "text-below-floor" && !it.where.contains("TickerView") }
            println("SKIN " + style + " w=$w cardW=" + (card.width / d).toInt() + "x" + (card.height / d).toInt() + " dead=" + "%.4f".format(dead) + " clip=" + bad.size)
            assertTrue("$style clips nothing at $w: " + bad.joinToString("\n"), bad.isEmpty())
            assertTrue("$style keeps its card depth at $w: " + dead, dead <= 0.10)
        }
    }
}
