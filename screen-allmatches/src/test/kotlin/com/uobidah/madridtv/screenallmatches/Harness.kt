package com.uobidah.madridtv.screenallmatches

import android.app.Application
import android.graphics.Rect
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.MatchDay
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows

/** One screen, measured and laid out at a real device size, shared by the press tests and the ink audit. */
object Harness {
    class Device(val name: String, val qualifiers: String, val wPx: Int, val hPx: Int, val dpW: Int)

    val tv = Device("tv1280x720", "w960dp-h540dp-land-tvdpi", 1280, 720, 960)
    /** His TV as it reports itself: 1920x1080 at 640dp across, density 3.0. Not the same screen as [tv]. */
    val tv640 = Device("tv1920x1080dp640", "w640dp-h360dp-land-xxhdpi", 1920, 1080, 640)
    /** His window as the details block was designed on it: 2560x1183, 1280dp across, density 2.0. */
    val tv2560 = Device("tv2560x1183", "w1280dp-h592dp-land-xhdpi", 2560, 1183, 1280)
    val phone = Device("phone1080x2336", "w360dp-h779dp-port-xxhdpi", 1080, 2336, 360)
    val devices = listOf(tv, tv640, phone)

    fun screen(
        d: Device,
        layout: AmLayout = AmLayout.GRID,
        result: DataResult<List<MatchDay>> = DataResult.Ok(Samples.days()),
        favourites: Set<String> = Samples.favourites,
        crests: AmCrests? = null
    ): AllMatchesScreen {
        RuntimeEnvironment.setQualifiers("+" + d.qualifiers)
        RuntimeEnvironment.setFontScale(1f)
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val s = AllMatchesScreen(ctx, Samples.cairo, clock = { Samples.nowMs }, crests = crests)
        s.bind(result, favourites, layout)
        settle(s, d)
        return s
    }

    fun settle(s: View, d: Device) {
        repeat(2) {
            s.measure(View.MeasureSpec.makeMeasureSpec(d.wPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(d.hPx, View.MeasureSpec.EXACTLY))
            s.layout(0, 0, d.wPx, d.hPx)
            idle()
        }
    }

    fun idle() = Shadows.shadowOf(Looper.getMainLooper()).idle()

    fun walk(v: View, f: (View) -> Unit) {
        f(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), f)
    }

    fun <T : View> byTag(root: View, tag: String): T? {
        var found: View? = null
        walk(root) { if (found == null && it.tag == tag) found = it }
        @Suppress("UNCHECKED_CAST")
        return found as T?
    }

    fun byPrefix(root: View, prefix: String): List<View> {
        val out = mutableListOf<View>()
        walk(root) { if ((it.tag as? String)?.startsWith(prefix) == true) out += it }
        return out
    }

    fun texts(root: View): List<String> {
        val out = mutableListOf<String>()
        walk(root) { if (it is TextView && it.visibility == View.VISIBLE) out += it.text.toString() }
        return out
    }

    /** A view's box in screen pixels, scroll included, so ink and position can be compared across containers. */
    fun absRect(v: View, root: View): Rect {
        var x = 0
        var y = 0
        var p: View? = v
        var own = true
        while (p != null && p !== root) {
            // A view's own scroll moves its children, not itself: only an ancestor's scroll shifts this box.
            x += p.left - (if (own) 0 else p.scrollX) + p.translationX.toInt()
            y += p.top - (if (own) 0 else p.scrollY) + p.translationY.toInt()
            own = false
            p = p.parent as? View
        }
        x -= root.scrollX
        y -= root.scrollY
        return Rect(x, y, x + v.width, y + v.height)
    }

    /**
     * The part of [v] that can actually be drawn: its box intersected with every ancestor's box, so a row scrolled
     * under the top edge is not judged as if it were on screen. An empty rect means nothing of it can be drawn.
     *
     * Rect.intersect leaves the rectangle alone when the two do not overlap, so the miss is caught here. Without this,
     * a row scrolled fully under the pinned bar still reports its own unclipped box, and the ink audit asks a cell
     * that cannot be drawn to show ink: on 2026-12-05 that reported a kickoff at y 24..68 as blank when it was simply
     * above the list's viewport, under the header.
     */
    fun clipRect(v: View, root: View): Rect {
        val r = absRect(v, root)
        var p: View? = v.parent as? View
        while (p != null) {
            if (!r.intersect(absRect(p, root))) return Rect()
            p = p.parent as? View
        }
        return r
    }

    /** The nearest card around [v], or null when the view is not inside a card. */
    fun cardOf(v: View, root: View): View? {
        var p: View? = v.parent as? View
        while (p != null && p !== root) {
            if ((p.tag as? String)?.startsWith("card:") == true) return p
            p = p.parent as? View
        }
        return null
    }

    /**
     * Robolectric runs in touch mode, where only a touch-focusable view may take focus; a TV is never in touch mode.
     * The harness lifts that rule for the focus tests instead of changing the screen for a device it does not run on.
     */
    fun allowFocus(root: View) = walk(root) { if (it.isFocusable) it.isFocusableInTouchMode = true }

    fun listener(
        onOpen: (String, com.uobidah.madridtv.contracts.MatchCard) -> Unit = { _, _ -> },
        onFav: (String) -> Unit = {},
        onLayout: (AmLayout) -> Unit = {},
        onExit: () -> Unit = {}
    ) = object : AllMatchesScreen.Listener {
        override fun onOpenMatch(matchKey: String, card: com.uobidah.madridtv.contracts.MatchCard) = onOpen(matchKey, card)
        override fun onToggleFavourite(slug: String) = onFav(slug)
        override fun onLayoutChosen(layout: AmLayout) = onLayout(layout)
        override fun onExit() = onExit()
    }
}
