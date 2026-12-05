package com.uobidah.madridtv

import com.uobidah.madridtv.diag.Report
import com.uobidah.madridtv.diag.ReportQueue
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReportTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun deviceIdIsAHashTheServerAccepts() {
        val id = Report.deviceId("9774d56d682e549c")
        assertTrue(Regex("^[A-Za-z0-9_.-]{1,40}$").matches(id))
        assertFalse(id.contains("9774"))
        assertEquals(id, Report.deviceId("9774d56d682e549c"))
    }

    @Test fun bodyShapeMatchesTheWorkerContract() {
        val b = Report.body("boot", "abc123", listOf(mapOf("t" to "boot", "model" to "X")))
        assertNotNull(b)
        val o = JSONObject(b!!)
        assertEquals("boot", o.getString("kind"))
        assertEquals("abc123", o.getString("device"))
        assertEquals(1, o.getJSONArray("events").length())
    }

    @Test fun aPayloadTheServerWouldDropIsNeverBuilt() {
        assertNull(Report.body("boot", "abc", emptyList()))
        assertNull(Report.body("bad kind!", "abc", listOf(mapOf("t" to "x"))))
        assertNull(Report.body("boot", "has space", listOf(mapOf("t" to "x"))))
        assertNull(Report.body("k".repeat(21), "abc", listOf(mapOf("t" to "x"))))
    }

    @Test fun ignoredResponseIsNotAccepted() {
        assertTrue(Report.accepted("""{"ok":true}"""))
        assertFalse(Report.accepted("""{"ok":true,"ignored":1}"""))
        assertFalse(Report.accepted("not json"))
    }

    @Test fun failedSendIsKeptAndRetriedNextLaunch() {
        val dir = tmp.newFolder()
        val failing = ReportQueue(dir) { null }
        failing.enqueue("""{"kind":"boot"}""")
        assertEquals(0, failing.flush())
        assertEquals(1, failing.pending().size)
        val working = ReportQueue(dir) { """{"ok":true}""" }
        assertEquals(1, working.flush())
        assertTrue(working.pending().isEmpty())
    }
}
