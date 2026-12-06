package com.uobidah.madridtv.diag

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * A startup that throws must say why on the screen it died on, not close.
 *
 * The owner has no adb and no logcat: a window that opens and disappears is a report he cannot make. So a failure is
 * written to a file he can send, and the same text is drawn in place of the app - the stack trace, the startup steps it
 * got through, and the device facts that differ between a phone and a television. Nothing here changes a design or a
 * behaviour: it only decides what is on the glass when something has already gone wrong.
 */
object CrashCatcher {
    const val FILE = "crash.txt"

    /** How many lines of the trace the screen shows. The file keeps all of it. */
    private const val LINES_ON_SCREEN = 40

    /**
     * Called first thing in the activity, before any view exists. The handler covers the whole process, so a failure on
     * any thread is written to the file; the startup path itself is wrapped by the caller, which is what draws it.
     */
    fun install(a: Activity) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(a, report(thread.name, error)) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The text of one failure: the trace, how far startup got, and what the device says it is. */
    fun report(threadName: String, error: Throwable): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val device = buildString {
            append("device ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
            append(" | android ").append(Build.VERSION.RELEASE).append(" (sdk ").append(Build.VERSION.SDK_INT).append(")\n")
        }
        return buildString {
            append("thread ").append(threadName).append('\n')
            append(device)
            append('\n')
            append(trace)
            append("\n--- startup steps ---\n")
            append(runCatching { StartupGuard.tail() }.getOrDefault("(none)"))
            append('\n')
        }
    }

    /** Writes the report where the owner can reach it, and beside the app's own files as a second copy. */
    fun write(a: Activity, text: String) {
        runCatching {
            val external = a.getExternalFilesDir(null)
            if (external != null) File(external, FILE).writeText(text, Charsets.UTF_8)
            File(a.filesDir, FILE).writeText(text, Charsets.UTF_8)
        }
    }

    /**
     * Puts the failure on the glass. Called from the activity's own catch, so it is on the main thread and the window is
     * still alive: white on black, monospace, scrollable, with the file path under it so the owner knows what to send.
     */
    fun show(a: Activity, error: Throwable) {
        val text = report(Thread.currentThread().name, error)
        runCatching { write(a, text) }
        val body = text.lines().take(LINES_ON_SCREEN).joinToString("\n")
        val path = runCatching { File(a.getExternalFilesDir(null) ?: a.filesDir, FILE).absolutePath }.getOrDefault(FILE)
        val tv = TextView(a).apply {
            setTextIsSelectable(true)
            this.text = body + "\n\n" + path
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.BLACK)
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(24, 24, 24, 24)
            gravity = Gravity.START or Gravity.TOP
        }
        val scroll = ScrollView(a).apply {
            setBackgroundColor(Color.BLACK)
            isFillViewport = true
            addView(tv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }
        runCatching {
            a.setContentView(scroll, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
    }
}
