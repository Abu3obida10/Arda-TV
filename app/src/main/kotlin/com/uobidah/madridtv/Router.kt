package com.uobidah.madridtv

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.diag.StartupGuard

/** Every place the launcher can show. Arabic titles are the ones on the design spec. */
enum class Dest(val titleAr: String) {
    HOME("\u0627\u0644\u0631\u0626\u064A\u0633\u064A\u0629"),
    ALL_MATCHES("\u0643\u0644 \u0627\u0644\u0645\u0628\u0627\u0631\u064A\u0627\u062A"),
    MATCH_DETAILS("\u062A\u0641\u0627\u0635\u064A\u0644 \u0627\u0644\u0645\u0628\u0627\u0631\u0627\u0629"),
    SETTINGS("\u0627\u0644\u0625\u0639\u062F\u0627\u062F\u0627\u062A"),
    HISN("\u062D\u0635\u0646 \u0627\u0644\u0645\u0633\u0644\u0645"),
    QURAN("\u0627\u0644\u0642\u0631\u0622\u0646 \u0627\u0644\u0643\u0631\u064A\u0645"),
    RADIO("\u0627\u0644\u0631\u0627\u062F\u064A\u0648"),
    MUSHAF("\u0627\u0644\u0645\u0635\u062D\u0641"),
    STANDINGS("\u0627\u0644\u062A\u0631\u062A\u064A\u0628")
}

/**
 * One back stack, one container. A destination is a factory and there is no placeholder: a destination with no
 * registered screen is refused loudly rather than served as a title-only screen. BACK pops; at the root it returns false.
 */
class Router(private val context: Context, private val container: FrameLayout) {
    private val factories = HashMap<Dest, (Router) -> View>()
    private val stack = ArrayList<Dest>()
    /** The one screen this router put in the container. The container also holds the side menu, which is not the router's to remove. */
    private var shown: View? = null

    val current: Dest? get() = stack.lastOrNull()
    val depth: Int get() = stack.size

    fun register(d: Dest, f: (Router) -> View) { factories[d] = f }

    fun isRegistered(d: Dest): Boolean = factories.containsKey(d)

    fun open(d: Dest) {
        show(d)
        stack.add(d)
    }

    /** true when it handled BACK, false when already at the root (the activity decides). */
    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.size - 1)
        show(stack.last())
        return true
    }

    private fun show(d: Dest) {
        val factory = factories[d] ?: throw IllegalStateException("destination $d has no registered screen")
        // A screen is built on the UI thread. One that takes seconds is a black window, so the slow ones are written to
        // the startup log with their own time: the next report then names the screen instead of guessing at it.
        val t0 = System.currentTimeMillis()
        val v = factory(this)
        val built = System.currentTimeMillis() - t0
        if (built > 120) StartupGuard.step(context as? android.app.Activity, "screen " + d + " built in " + built + "ms")
        // removeAllViews() here took the side menu out of the window with the old screen: the menu is added to this container
        // before the first destination is shown, so the first show() detached it for good and every later open() worked on a
        // view that was not on screen. Only the screen's own view is removed, and the new one goes underneath whatever else
        // the container holds (the menu), at index 0.
        shown?.let { container.removeView(it) }
        shown = v
        container.addView(v, 0, ViewGroup.LayoutParams(-1, -1))
        // Focus goes to the screen just added, after it is attached. Without this the D-pad has no target: the menu closed
        // by handing focus to the home, show() then removed that home, and a screen only reads UP, DOWN and OK while it
        // holds focus. The screen is on screen and dead. A screen that is itself focusable takes it; otherwise the first
        // focusable view inside it.
        if (!v.requestFocus()) firstFocusable(v)?.requestFocus()
    }

    private fun firstFocusable(v: View): View? {
        if (v.isFocusable && v.visibility == View.VISIBLE) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) firstFocusable(v.getChildAt(i))?.let { return it }
        return null
    }
}
