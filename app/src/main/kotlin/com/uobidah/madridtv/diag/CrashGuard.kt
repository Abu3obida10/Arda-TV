package com.uobidah.madridtv.diag

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileOutputStream

/**
 * A restart with no record is a restart nobody can explain. Until now the app's diagnostics only saw failures it caught
 * itself: an uncaught throw - the kind most likely to close the app, and the kind a menu press can cause - died in logcat
 * where nothing on his television keeps it. This writes the crash to the same startup.log the diagnostics page reads, at
 * the front of the fault list, and only then lets the process die the way Android expects.
 */
object CrashGuard {
    private const val LOG = "startup.log"

    @Volatile private var installed = false

    /** Installs once. [previous] is the handler Android had, which is called after the record is on disk. */
    fun install(context: Context, previous: Thread.UncaughtExceptionHandler? = Thread.getDefaultUncaughtExceptionHandler()) {
        if (installed) return
        installed = true
        val dir = context.applicationContext.filesDir
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record(dir, thread, error) }
            if (previous != null) previous.uncaughtException(thread, error)
        }
    }

    /** Writes and flushes before returning: a record that is still in a buffer when the process dies is not a record. */
    internal fun record(dir: File, thread: Thread, error: Throwable) {
        val name = error.javaClass.name
        val detail = (error.message ?: "") + " in " + thread.name
        val top = error.stackTrace.take(6).joinToString("\n") { "    at " + it }
        val text = "CRASH " + name + ": " + detail + "\n" + top + "\n"
        Log.e("ArdaTV", "uncaught: " + name + ": " + detail)
        StartupGuard.recordCrash(name, detail + " | " + error.stackTrace.firstOrNull()?.toString().orEmpty())
        runCatching {
            dir.mkdirs()
            FileOutputStream(File(dir, LOG), true).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
                out.fd.sync()
            }
        }
    }
}
