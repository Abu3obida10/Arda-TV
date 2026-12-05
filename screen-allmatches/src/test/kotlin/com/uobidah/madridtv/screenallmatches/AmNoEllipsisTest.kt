package com.uobidah.madridtv.screenallmatches

import android.view.View
import android.widget.TextView
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A club name and a person's name are never printed with an ellipsis. The stress day carries the long club names and
 * the long channel and commentator line, and every layout is drawn at 1280 and at 1559 wide.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AmNoEllipsisTest {
    private val tv1559 = Harness.Device("tv1559x720", "w1559dp-h720dp-mdpi-notouch", 1559, 720, 1559)

    private fun dotted(t: String) = t.contains("\u2026") || t.endsWith("...")

    @Test fun noClubNameAndNoCommentatorEndsInAnEllipsis() {
        for (d in listOf(Harness.tv, tv1559)) for (l in AmLayout.values()) {
            val s = Harness.screen(d, l)
            var names = 0
            Harness.walk(s) { v ->
                val tag = v.tag?.toString() ?: ""
                if (tag.startsWith("name:") && v is TextView) {
                    names++
                    assertTrue("${d.name}/${l.name}: club name carries an ellipsis: ${v.text}", !dotted(v.text.toString()))
                }
                if (tag == "broadcast" && v is android.view.ViewGroup) {
                    for (i in 0 until v.childCount) (v.getChildAt(i) as? TextView)?.let {
                        assertTrue("${d.name}/${l.name}: broadcast text carries an ellipsis: ${it.text}", !dotted(it.text.toString()))
                    }
                }
            }
            assertTrue("${d.name}/${l.name}: no club name was drawn", names > 0)
        }
    }
}
