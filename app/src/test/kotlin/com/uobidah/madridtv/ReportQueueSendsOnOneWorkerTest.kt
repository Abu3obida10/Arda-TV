package com.uobidah.madridtv

import com.uobidah.madridtv.diag.ReportQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.CopyOnWriteArrayList

/**
 * A report is sent off the frame, and a burst of them is the normal case: a crash loop or an hour offline queues one per
 * fault. This used to start a thread per send - six faults, six threads, all flushing the same file - on a television
 * that stays on for days.
 *
 * Written as the thing that would go red: a burst runs on one worker and every body still reaches the server, with
 * nothing left behind in the queue file.
 */
class ReportQueueSendsOnOneWorkerTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun aBurstOfSendsRunsOnOneWorkerAndEveryBodyIsDelivered() {
        val dir = tmp.newFolder("queue")
        val posted = CopyOnWriteArrayList<String>()
        val threads = CopyOnWriteArrayList<Long>()
        val q = ReportQueue(dir) { body ->
            threads.add(Thread.currentThread().id)
            Thread.sleep(15)
            posted.add(body)
            """{"ok":true}"""
        }

        repeat(6) { q.sendAsync("""{"kind":"fault","n":$it}""") }

        val deadline = System.currentTimeMillis() + 5_000
        while (posted.size < 6 && System.currentTimeMillis() < deadline) Thread.sleep(10)

        assertEquals("bodies were lost: one queued flush must serve them all", 6, posted.size)
        assertEquals("each send started its own thread", 1, threads.toSet().size)
        assertTrue("a delivered body was left in the queue file", q.pending().isEmpty())
    }
}
