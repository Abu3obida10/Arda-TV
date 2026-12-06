package com.uobidah.madridtv.diag

import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Sends reports off the main thread with short timeouts. A body that fails is kept in a small file and retried at the next launch;
 * the first frame never waits on the network.
 */
class ReportQueue(private val dir: File, private val post: (String) -> String? = ::httpPost) {
    private val file = File(dir, "report-queue.txt")
    private val max = 20

    /**
     * One worker for every send, made on the first one. This used to start a thread per send: a burst - a crash loop, a
     * box that is offline for an hour - started a thread each, all of them flushing the same file, and a television that
     * stays on for days collected them. One worker, one flush at a time, and a send that lands while a flush is queued
     * only adds its body to the file.
     */
    private val sender by lazy {
        java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread(r, "report-send").apply { isDaemon = true }
        }
    }
    private val scheduled = java.util.concurrent.atomic.AtomicBoolean(false)

    @Synchronized
    fun enqueue(body: String) {
        dir.mkdirs()
        val lines = pending().toMutableList().apply { add(body.replace("\n", " ")) }.takeLast(max)
        file.writeText(lines.joinToString("\n"), Charsets.UTF_8)
    }

    @Synchronized
    fun pending(): List<String> = if (file.isFile) file.readLines(Charsets.UTF_8).filter { it.isNotBlank() } else emptyList()

    /** Tries every queued body in order; keeps the ones the server did not accept. Returns how many were accepted. */
    @Synchronized
    fun flush(): Int {
        val left = ArrayList<String>()
        var ok = 0
        for (b in pending()) {
            val r = runCatching { post(b) }.getOrNull()
            if (r != null && Report.accepted(r)) ok++ else left.add(b)
        }
        if (left.isEmpty()) file.delete() else file.writeText(left.joinToString("\n"), Charsets.UTF_8)
        return ok
    }

    fun sendAsync(body: String) {
        enqueue(body)
        // One queued flush serves every body that arrived before it; the body is already on disk either way, so a send
        // that is skipped here is not a body lost, it is a body the next flush sends.
        if (!scheduled.compareAndSet(false, true)) return
        runCatching {
            sender.execute {
                scheduled.set(false)
                runCatching { flush() }
            }
        }.onFailure { scheduled.set(false) }
    }

    companion object {
        fun httpPost(body: String): String? {
            val c = URL(Report.ENDPOINT).openConnection() as HttpURLConnection
            return try {
                c.connectTimeout = 4000
                c.readTimeout = 4000
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                if (c.responseCode == 200) c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) } else null
            } finally {
                c.disconnect()
            }
        }
    }
}
