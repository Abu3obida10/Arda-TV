package com.uobidah.madridtv.screenhome

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.widget.FrameLayout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * One frame with the same card at both ends of the width range: 396 at 1280 and 489 at his 1558, carrying the real
 * crests the app draws, with the focus ring on the second card. Harness render, not a device.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1558dp-h720dp-mdpi-notouch")
class CardDepthRenderTest : HomeRenderBase() {
    override val pxW = 1558
    override val pxH = 720

    private fun crestOf(name: String): Drawable? = runCatching {
        val bytes = javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes() }
        BitmapDrawable(ctx.resources, BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
    }.getOrNull()

    @Test fun theSameCardAt396AndAt489InOneFrame() {
        val skin = HomeSkins.of(HomeStyle.ROYAL)
        val c = ctx
        val live = model.cards.first { it.state == CardState.LIVE }
        val rm = crestOf("crest_rm.png")
        val rs = crestOf("crest_rs.png")
        println("CARDCRESTS realMadrid=" + (rm != null) + " sociedad=" + (rs != null))
        val row = FrameLayout(c).apply { layoutDirection = FrameLayout.LAYOUT_DIRECTION_LTR }
        val d = c.resources.displayMetrics.density
        val a = MatchCardView(c).apply { bind(live, skin, rm, rs, 396f, 298f) }
        val b = MatchCardView(c).apply { bind(live, skin, rm, rs, 489f, 298f) }
        row.addView(a, FrameLayout.LayoutParams((396 * d).toInt(), (298 * d).toInt()).apply { gravity = Gravity.LEFT or Gravity.TOP })
        row.addView(b, FrameLayout.LayoutParams((489 * d).toInt(), (298 * d).toInt()).apply { leftMargin = (410 * d).toInt(); gravity = Gravity.LEFT or Gravity.TOP })
        // Attached, so the focus state is real rather than a property set on a detached view.
        val act = HomeAudit.attach(row, (920 * d).toInt(), (310 * d).toInt())
        b.requestFocus()
        println("CARDFOCUS focused=" + b.isFocused + " stateFocused=" + b.drawableState.contains(android.R.attr.state_focused))
        val bmp = HomeAudit.render(row, (920 * d).toInt(), (310 * d).toInt())
        val out = File(System.getProperty("home.out") ?: "build/home-shots").apply { mkdirs() }
        FileOutputStream(File(out, "card_depth_396_and_489.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("CARDPAIR 396x298 and 489x298 with real crests, focus on the second")
        // The dead-space number at each shape the audit cares about, from the same scan it uses.
        for (w in listOf(1280, 1558, 960)) {
            val home = HomeScreenView(c)
            home.bind(model, HomeSkins.of(HomeStyle.ROYAL)) { null }
            val bmp2 = HomeAudit.render(home, w, 720)
            val card = home.cardViews.first()
            val share = HomeAudit.deadSpaceShare(bmp2, HomeAudit.bounds(card))
            val cw = card.width / d
            val crest = 0.0
            println("DEADSPACE w=$w cardW=" + cw.toInt() + " share=" + "%.3f".format(share))
        }
        act.finish()
    }
}
