package com.uobidah.madridtv

import com.uobidah.madridtv.diag.CrashGuard
import com.uobidah.madridtv.diag.StartupGuard
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * The point of the handler is the record, not the handler. A throw on a background thread must leave its class name, its
 * message and the top of its stack in startup.log, and the crash must be the first thing the diagnostics page reads after
 * the restart - otherwise a restart with no explanation is exactly what we get, which is what he has been reporting.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class CrashRecordTest {
    @Test
    fun aThrowOnABackgroundThreadIsOnDiskAfterwards() {
        val ctx = RuntimeEnvironment.getApplication()
        val dir = File(ctx.filesDir, "crash-test").apply { mkdirs() }
        val t = Thread { CrashGuard.record(dir, Thread.currentThread(), IllegalStateException("boom from the remote")) }
        t.start(); t.join(5000)
        val log = File(dir, "startup.log")
        assertTrue("nothing was written for the crash", log.isFile)
        val text = log.readText(Charsets.UTF_8)
        assertTrue("the exception class is not in the record: $text", text.contains("java.lang.IllegalStateException"))
        assertTrue("the message is not in the record: $text", text.contains("boom from the remote"))
        assertTrue("the stack is not in the record: $text", text.contains("at com.uobidah.madridtv"))
        val first = StartupGuard.faults().firstOrNull()
        assertTrue("the crash is not the first fault the diagnostics page reads: ${first?.tag}",
            first != null && first.tag.startsWith("CRASH"))
    }
}
