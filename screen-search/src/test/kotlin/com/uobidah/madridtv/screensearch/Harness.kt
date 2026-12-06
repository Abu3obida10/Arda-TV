package com.uobidah.madridtv.screensearch

import android.app.Application
import android.graphics.Rect
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.MatchCard
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows

/**
 * One screen, measured and laid out at a real size, shared by the press tests and the ink audit.
 *
 * The two sizes that matter are the design surface at 16:9 (1280x720) and his TV's window (1559x720), which is what a
 * 2560x1183 window gives a screen that keeps 720 units of height. Both are rendered at density 1, where one design unit
 * is one pixel, so the picture is exactly the surface the screen laid out on.
 */
object Harness {

    class Device(val name: String, val qualifiers: String, val wPx: Int, val hPx: Int)

    val tv = Device("tv1280x720", "w1280dp-h720dp-land-mdpi", 1280, 720)
    val wide = Device("tv1559x720", "w1559dp-h720dp-land-mdpi", 1559, 720)
    val devices = listOf(tv, wide)

    class Recorder : SearchScreen.Listener {
        var match: MatchCard? = null
        var app: SearchApp? = null
        var setting: String? = null
        var exits = 0

        override fun onOpenMatch(card: MatchCard) { match = card }
        override fun onOpenApp(app: SearchApp) { this.app = app }
        override fun onOpenSetting(key: String) { setting = key }
        override fun onExit() { exits++ }
    }

    fun screen(
        d: Device,
        data: SearchData = Samples.data(),
        listener: Recorder = Recorder(),
        initialQuery: String = "",
        bind: Boolean = true
    ): SearchScreen {
        RuntimeEnvironment.setQualifiers("+" + d.qualifiers)
        RuntimeEnvironment.setFontScale(1f)
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val s = SearchScreen(ctx, listener, initialQuery, memory = null, clock = { Samples.now })
        if (bind) s.bind(data) else s.loading()
        settle(s, d)
        allowFocus(s)
        settle(s, d)
        // A rebuild queued by the first layout makes new views, and those start out unfocusable in touch mode.
        allowFocus(s)
        s.takeFocus()
        idle()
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

    /**
     * What the framework does after a press: the screen asked for a layout, so it is measured and laid out again at the
     * size it already has. Without a window of its own, nothing else would do it.
     */
    fun relayout(s: View) {
        if (s.width <= 0 || s.height <= 0) return
        settle(s, Device("current", "", s.width, s.height))
    }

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
        // Visibility only: an unattached tree is never "shown", and a harness tree is never attached.
        walk(root) { if (it is TextView && it.visibility == View.VISIBLE && it.width > 0 && it.text.isNotEmpty()) out += it.text.toString() }
        return out
    }

    /** A view's box in screen pixels, scroll included, so ink and position can be compared across containers. */
    fun absRect(v: View, root: View): Rect {
        var x = 0
        var y = 0
        var p: View? = v
        while (p != null && p !== root) {
            x += p.left - p.scrollX + p.translationX.toInt()
            y += p.top - p.scrollY + p.translationY.toInt()
            p = p.parent as? View
        }
        x -= root.scrollX
        y -= root.scrollY
        return Rect(x, y, x + v.width, y + v.height)
    }

    /** The part of [v] that can actually be drawn: its box intersected with every ancestor's box. */
    fun clipRect(v: View, root: View): Rect {
        val r = absRect(v, root)
        var p: View? = v.parent as? View
        while (p != null) {
            r.intersect(absRect(p, root))
            p = p.parent as? View
        }
        return r
    }

    /** The nearest row or panel around [v]: every one of them is tagged, so text can be judged against its own box. */
    fun boxOf(v: View, root: View): View? {
        var p: View? = v.parent as? View
        while (p != null && p !== root) {
            val t = p.tag as? String
            if (t != null && (t.startsWith("result:") || t.startsWith("chip:") || t.startsWith("tab:") ||
                    t.startsWith("key:") || t == "preview" || t == "keyboard" || t == "back")
            ) return p
            p = p.parent as? View
        }
        return null
    }

    /** Robolectric runs in touch mode, where only a touch-focusable view may take focus; a TV is never in touch mode. */
    fun allowFocus(root: View) = walk(root) { if (it.isFocusable) it.isFocusableInTouchMode = true }

    /** The view that holds the D-pad focus right now, so a test can say where the remote is. */
    fun focused(root: View): View? {
        // isFocused, not hasFocus: every ancestor of the focused view "has focus" too, and the walk meets them first.
        var found: View? = null
        walk(root) { if (found == null && it.isFocused()) found = it }
        return found
    }
}
