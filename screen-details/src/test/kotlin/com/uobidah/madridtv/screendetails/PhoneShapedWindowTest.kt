package com.uobidah.madridtv.screendetails

import android.app.Application
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.Side
import com.uobidah.madridtv.designkit.Type
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A window that is wide in pixels and cramped in design units: 1080x2336 at 420dpi, the shape of the phone the audit
 * caught.
 *
 * The wide/narrow branch used to compare pixels - pageW >= 960 - so this window took the wide header on a page 411 units
 * across. There the two crests and the score block take 691 of the 866px row, each club name gets a 45px cell for text
 * that needs 247px at 34sp, and the shrink bottoms out at the kit's 16sp floor still wider than the cell. Nothing in the
 * suite ever laid the page out on a window like this, which is why it went unnoticed.
 *
 * The branch is a room fact now, measured in design units. These two tests are that window.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PhoneShapedWindowTest {

    private class Discs : DetailsImages {
        private fun disc(color: Int): Drawable {
            val b = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
            Canvas(b).drawColor(color)
            return BitmapDrawable(null, b)
        }
        override fun crest(side: Side, header: HeaderUi): Drawable? =
            disc(if (side == Side.HOME) 0xFF3D6FE0.toInt() else 0xFFA8C0FA.toInt())
        override fun playerPhoto(playerId: String?, playerName: String, imageUrl: String): Drawable? = null
    }

    private val home = "إيفرتون"

    private fun walk(v: View, out: MutableList<View> = ArrayList()): List<View> {
        out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), out)
        return out
    }

    /**
     * Whether this view is drawn: it and every ancestor is VISIBLE. [View.isShown] cannot answer that here, because the
     * page is never attached to a window in this harness and an unattached root is never shown.
     */
    private fun drawn(v: View): Boolean {
        var c: View? = v
        while (c != null) {
            if (c.visibility != View.VISIBLE) return false
            c = c.parent as? View
        }
        return true
    }

    /** The page laid out the way the audit lays it out: a real window, both crests loaded, a finished 1-2. */
    private fun page(): DetailsView {
        RuntimeEnvironment.setQualifiers("w411dp-h890dp-420dpi")
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        ctx.applicationInfo.flags = ctx.applicationInfo.flags or ApplicationInfo.FLAG_SUPPORTS_RTL
        val v = DetailsView(ctx)
        v.bind(
            DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)), DataResult.Ok(Fixtures.fullDetails())),
            Discs()
        )
        repeat(2) {
            v.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2336, View.MeasureSpec.EXACTLY)
            )
            v.layout(0, 0, 1080, 2336)
        }
        return v
    }

    @Test
    fun aPhoneShapedWindowTakesTheNarrowHeader() {
        val v = page()
        val d = v.resources.displayMetrics.density
        // The header card, not the pinned strip: the strip draws the same names at the same size in either branch.
        val card = walk(v).firstOrNull { it.tag == "headerCard" }
        assertNotNull("the header card is not on the page", card)
        val inside = walk(card!!)
        // A crest is sized off the club-name line height - nameSp * LINE * 1.7 - and a picture is not shrunk to fit the
        // way text is, so the crest is the branch's own size on the page: TITLE in the narrow header, HEADLINE in the
        // wide one, which is 75.1 units of crest against 57.5.
        val narrowCrest = Type.TITLE * Type.LINE * 1.7f * d
        val wideCrest = Type.HEADLINE * Type.LINE * 1.7f * d
        val crests = inside.filterIsInstance<android.widget.ImageView>().filter { drawn(it) }
        assertEquals("the header card does not carry both crests", 2, crests.size)
        for (c in crests) {
            assertTrue(
                "the wide header was taken on a 411-unit window: a crest is " + c.width + "px, the wide branch's " +
                    "size is " + wideCrest.toInt() + "px and the narrow branch's is " + narrowCrest.toInt() + "px",
                Math.abs(c.width - narrowCrest) <= 2f
            )
        }
        // The narrow header draws the names at TITLE and the wide one at HEADLINE.
        val name = inside.filterIsInstance<TextView>().firstOrNull { it.text.toString() == home }
        assertNotNull("the home club name is not in the header card", name)
        assertTrue(
            "the wide header was taken on a 411-unit window: the name is drawn at " + (name!!.textSize / d) + "sp, and " +
                "the wide branch draws it at " + Type.HEADLINE + "sp",
            name.textSize <= Type.TITLE * d + 0.5f
        )
    }

    @Test
    fun theClubNameStaysOnOneLine() {
        val v = page()
        // The wide header gives each name a 45px cell for text that needs 247px, so the name is drawn four lines deep at
        // the 16sp floor. One line is what the narrow header can do with the room it has, and it is what a club name is.
        val card = walk(v).firstOrNull { it.tag == "headerCard" }
        assertNotNull("the header card is not on the page", card)
        val name = walk(card!!).filterIsInstance<TextView>().firstOrNull { it.text.toString() == home }
        assertNotNull("the home club name is not in the header card", name)
        val lay = name!!.layout
        assertNotNull("the home club name was never laid out", lay)
        assertEquals("the club name is drawn " + lay!!.lineCount + " lines deep on a 411-unit window", 1, lay.lineCount)
    }

    @Test
    fun noTextIsWiderThanItsBox() {
        val v = page()
        val problems = ArrayList<String>()
        for (t in walk(v).filterIsInstance<TextView>()) {
            // The pinned strip is built but GONE until the header scrolls away, and a GONE view has no box.
            if (!drawn(t) || t.text.isEmpty()) continue
            val lay = t.layout ?: continue
            val avail = t.width - t.paddingLeft - t.paddingRight
            for (i in 0 until lay.lineCount) {
                val lineW = lay.getLineRight(i) - lay.getLineLeft(i)
                if (lineW > avail + 1) problems.add("'" + t.text + "' line " + i + " is " + lineW.toInt() + " in a box of " + avail)
            }
        }
        assertTrue("text runs outside its box on a phone-shaped window:\n" + problems.joinToString("\n"), problems.isEmpty())
    }
}
