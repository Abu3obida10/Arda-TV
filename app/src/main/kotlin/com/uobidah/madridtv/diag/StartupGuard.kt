package com.uobidah.madridtv.diag

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.PixelCopy
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

/**
 * A blank window must be impossible, and when it happens the window itself says why.
 *
 * Every startup step goes to a small file next to the app's other private files. Three seconds after the content view is
 * set, the real window pixels are sampled. A window of one flat colour, or a first bind that never landed, puts the step
 * log on top of everything and sends a fault report. Nothing here changes a design.
 */
object StartupGuard {
    private const val LOG = "startup.log"

    /** How many failures are kept: enough for the page's six rows and a little history behind them. */
    private const val KEEP_FAULTS = 50
    private val steps = ArrayList<String>()
    private val t0 = System.currentTimeMillis()

    @Volatile var firstDraw = false
    @Volatile var firstBind = false

    /**
     * Records one startup step. Called from the boot path and from the draw listener, so it is not allowed to throw:
     * a logger that fails is a missing line, never a dead app.
     */
    @Synchronized
    fun step(a: Activity?, name: String) {
        runCatching {
            val line = "+" + (System.currentTimeMillis() - t0) + "ms " + name
            steps.add(line)
            Log.i("ArdaTV", "startup $line")
            if (a != null) runCatching { File(a.applicationContext.filesDir, LOG).appendText(line + "\n", Charsets.UTF_8) }
        }
    }

    @Synchronized
    fun tail(): String = steps.takeLast(40).joinToString("\n") + "\nfirstDraw=" + firstDraw + " firstBind=" + firstBind

    /** One recorded failure, kept for the diagnostics page. [tag] is the step name the failure happened in. */
    class Fault(val atEpochMs: Long, val tag: String, val message: String)

    private val faults = ArrayList<Fault>()

    /** The failures recorded this session, oldest first. A page that shows them is showing what really happened. */
    @Synchronized
    fun faults(): List<Fault> = faults.toList()

    /** Reports a caught failure with the step log; never throws. */
    fun fault(a: Activity, name: String, e: Throwable?) {
        step(a, "FAULT " + name + (e?.let { ": " + it.javaClass.name + ": " + (it.message ?: "") } ?: ""))
        synchronized(this) {
            faults.add(Fault(System.currentTimeMillis(), name, (e?.javaClass?.simpleName ?: "") + (e?.message?.let { ": " + it } ?: "")))
            if (faults.size > KEEP_FAULTS) faults.removeAt(0)
        }
        runCatching { Beat.fault(a, name, e, tail()) }
    }

    /**
     * A crash, recorded from the uncaught handler while the process is still alive. It goes to the FRONT of the list: the
     * page he opens after a restart has to show the crash that caused the restart, not a clean list that makes us believe
     * nothing happened. Written by [CrashGuard], which flushes before it hands the process back to Android.
     */
    @Synchronized
    fun recordCrash(name: String, detail: String) {
        faults.add(0, Fault(System.currentTimeMillis(), "CRASH " + name, detail))
        while (faults.size > KEEP_FAULTS) faults.removeAt(faults.size - 1)
    }

    private fun isFlat(a: Activity, done: (Boolean?) -> Unit) {
        try {
            val w = a.window.decorView.width
            val h = a.window.decorView.height
            if (w < 16 || h < 16) { done(true); return }
            // PixelCopy fills a destination that matches the window exactly; a smaller bitmap throws IllegalArgumentException.
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
            PixelCopy.request(a.window, bmp, { res ->
                if (res != PixelCopy.SUCCESS) { done(null); return@request }
                val seen = HashSet<Int>()
                for (y in 0 until bmp.height step 16) for (x in 0 until bmp.width step 16) {
                    val p = bmp.getPixel(x, y)
                    seen.add(((Color.red(p) shr 3) shl 10) or ((Color.green(p) shr 3) shl 5) or (Color.blue(p) shr 3))
                }
                done(seen.size <= 3)
            }, Handler(Looper.getMainLooper()))
        } catch (e: Throwable) {
            step(a, "pixel sample unavailable: " + e.javaClass.simpleName)
            done(null)
        }
    }

    /**
     * One diagnostic line in a corner. The guard reports, it never hides: it cannot know whether the window it is
     * looking at holds a working screen or a blank one, so it never paints over content. The log file carries the rest.
     */
    private fun overlay(a: Activity, wrap: FrameLayout) {
        runCatching {
            val tv = TextView(a).apply {
                text = "Arda TV: " + (steps.lastOrNull() ?: "startup")
                setTextColor(Color.WHITE)
                typeface = Typeface.MONOSPACE
                textSize = 10f
                setPadding(16, 8, 16, 8)
                setBackgroundColor(Color.parseColor("#B3000000"))
                textDirection = View.TEXT_DIRECTION_LTR
            }
            wrap.addView(tv, FrameLayout.LayoutParams(-2, -2, android.view.Gravity.BOTTOM or android.view.Gravity.START))
            tv.bringToFront()
        }
    }

    /**
     * Call right after setContentView.
     *
     * Everything here is diagnostic, so nothing here is allowed to take the app down: a guard that crashes the app it
     * was watching is worse than no guard. Each step below that can throw is wrapped, and a failure is recorded as a
     * fault and then stepped over.
     */
    fun watch(a: Activity, wrap: FrameLayout) {
        runCatching { watchOrThrow(a, wrap) }.onFailure { fault(a, "watch", it) }
    }

    private fun watchOrThrow(a: Activity, wrap: FrameLayout) {
        val observer = wrap.viewTreeObserver
        val listener = object : ViewTreeObserver.OnDrawListener {
            override fun onDraw() {
                if (firstDraw) return
                firstDraw = true
                step(a, "first draw")
                // Its one job is done. Left on the observer it is called on every frame for the life of the window, doing
                // nothing, and it holds the activity it was made for behind it. The platform refuses
                // removeOnDrawListener from inside onDraw itself ("Cannot call removeOnDrawListener inside of onDraw"),
                // so the removal goes on the next pass of the view's queue.
                //
                // The observer captured when this was registered can already be dead by then: a setContentView between
                // the first draw and this pass detaches the hierarchy the observer belonged to, and on Android 17
                // removeOnDrawListener on a detached observer throws "This ViewTreeObserver is not alive" on the main
                // thread - the app draws its first frame and then closes. The listener has already done the one thing it
                // exists for, so a removal that cannot happen is a no-op and not a failure, and it must never be able to
                // take the process down.
                wrap.post {
                    runCatching {
                        val live = wrap.viewTreeObserver
                        if (live.isAlive) live.removeOnDrawListener(this)
                    }
                }
            }
        }
        runCatching { observer.addOnDrawListener(listener) }.onFailure { fault(a, "addOnDrawListener", it) }
        Handler(Looper.getMainLooper()).postDelayed({
            // The check runs three seconds after the window is up, on whatever state the app is in by then. It reads the
            // window, and a window that is gone is a fact to record, not an exception to die of.
            runCatching {
                if (a.isFinishing) return@postDelayed
                isFlat(a) { flat ->
                    runCatching {
                        step(a, "check flat=$flat firstBind=$firstBind")
                        if (flat == true || !firstBind) {
                            fault(a, if (flat == true) "flat-window" else "no-first-bind", null)
                            overlay(a, wrap)
                        }
                    }.onFailure { fault(a, "flat-check", it) }
                }
            }.onFailure { fault(a, "flat-check", it) }
        }, 3000)
    }
}
