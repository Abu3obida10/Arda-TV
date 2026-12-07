package com.uobidah.madridlauncher.data

/**
 * Reads a feed only when it holds still.
 *
 * The live worker serves from a GitHub mirror whose cache can hand back two
 * different versions of the same file within the same second, so a single read
 * is not evidence. Two consecutive reads must agree before the body is used;
 * after [MAX_READS] the last version seen is shown rather than an empty screen.
 */
object FeedReader {

    const val MAX_READS = 4

    fun <T> stable(fetch: () -> String?, parse: (String) -> T?): T? {
        var previous: String? = null
        var lastParsed: T? = null
        var reads = 0
        while (reads < MAX_READS) {
            val body = fetch()
            reads++
            if (body == null) continue
            lastParsed = parse(body)
            if (body == previous) return lastParsed
            previous = body
        }
        return lastParsed
    }
}
