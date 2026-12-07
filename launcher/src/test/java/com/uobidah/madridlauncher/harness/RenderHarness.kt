package com.uobidah.madridlauncher.harness

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue

/**
 * Shared rendering helpers for the headless harness.
 *
 * Every capture is forced to the TV's exact pixel size (1920x1080). The layout
 * underneath is the same dp canvas the box reports, so a PNG here is what the
 * screen shows, pixel for pixel.
 */
object RenderHarness {

    const val WIDTH = 1920
    const val HEIGHT = 1080

    fun capture(view: View): Bitmap = capture(view, WIDTH, HEIGHT)

    /** Same capture at any pixel size, for the phone renders. */
    fun capture(view: View, width: Int, height: Int): Bitmap {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    fun save(bitmap: Bitmap, name: String): File {
        val dir = File(System.getProperty("harness.screenshots") ?: "build/screenshots")
        dir.mkdirs()
        val file = File(dir, "$name.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    /** Fails the test when the screen is flat or essentially empty. */
    fun assertRendered(bitmap: Bitmap, label: String) {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val distinct = HashSet<Int>()
        var lit = 0
        for (pixel in pixels) {
            if (distinct.size < 128) distinct.add(pixel)
            if (pixel and 0x00FFFFFF != 0) lit++
        }
        val litRatio = lit.toDouble() / pixels.size
        assertTrue("$label: render is a flat colour (distinct=${distinct.size})", distinct.size > 12)
        assertTrue("$label: render is empty (lit=${"%.4f".format(litRatio)})", litRatio > 0.02)
    }
}
