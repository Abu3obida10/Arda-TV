package com.uobidah.madridtv.browserplayer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Harness renders of the player on a 1920x1080 panel (hdpi). Robolectric drawings, not photos of a TV.
 * Robolectric does not clip a SurfaceView, so each live pane's video rectangle is painted from its real laid-out
 * bounds with an inscribed oval: a bent ratio shows as an ellipse, a crop as a cut oval.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-hdpi")
class Render1080Test {
    private fun force(v: View) { v.forceLayout(); if (v is ViewGroup) for (i in 0 until v.childCount) force(v.getChildAt(i)) }

    private fun layout(v: View) {
        force(v)
        v.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1920, 1080)
    }

    private fun shot(split: SplitMode, mode: AspectMode) {
        val v = BrowserPlayerView(RuntimeEnvironment.getApplication(), FakeHost()) { FakeEngine() }
        v.setSplit(split); v.setAspect(mode); layout(v)
        for (i in 0 until v.paneCount()) {
            v.requestFocus()
            v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, if (i == 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT))
            v.openStream("https://x.test/live$i.m3u8")
            v.paneAt(i)!!.setVideoSizeForTest(1440, 1080)
        }
        v.requestFocus(); v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT))
        layout(v)
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        v.draw(c)
        val fill = Paint().apply { style = Paint.Style.FILL }
        for (i in 0 until v.paneCount()) {
            val p = v.paneAt(i)!!
            val b = p.surfaceBounds()
            c.save()
            c.clipRect(p.left + 6, p.top + 6, p.right - 6, p.bottom - 6)
            val l = (p.left + b[0]).toFloat(); val t = (p.top + b[1]).toFloat()
            val r = (p.left + b[2]).toFloat(); val bt = (p.top + b[3]).toFloat()
            fill.color = if (i == 0) 0xFF123C8C.toInt() else 0xFF7A1F2B.toInt()
            c.drawRect(l, t, r, bt, fill)
            fill.color = 0xFFFFFFFF.toInt()
            c.drawOval(l + (r - l) * 0.12f, t + (bt - t) * 0.12f, r - (r - l) * 0.12f, bt - (bt - t) * 0.12f, fill)
            c.restore()
        }
        // the control bar is drawn over the panes by the view; redraw it on top of the painted rectangles
        val bar = v.controlBar()
        c.save(); c.translate(bar.left.toFloat(), bar.top.toFloat()); bar.draw(c); c.restore()
        val dir = File(System.getProperty("render.dir") ?: "build/renders").apply { mkdirs() }
        File(dir, "bp_${split.name.lowercase()}_${mode.name.lowercase()}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals(1920, bmp.width)
    }

    @Test fun renderEverySizeAndSplit() {
        for (s in SplitMode.entries) for (m in AspectMode.entries) shot(s, m)
    }
}
