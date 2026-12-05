package com.uobidah.madridtv.datafeed

/** One Telegram row kept out of the strip, with the reason. Logged like the dedup merges. [text] is the stored text, whole. */
data class StripDrop(val sourceId: String, val text: String, val reason: DropReason)

enum class DropReason { MATCH_HEADER, MATCH_MARKER, SCORE_LINE, FRAGMENT }

/**
 * Which Telegram posts may fill the strip (owner decision 2026-12-04 22:29): a whole sentence of news, never a minute marker, a half, a score line,
 * or a match header. Articles from the three feeds are not filtered here.
 * Calibrated by eye on 47 posts from one match night (2026-12-04 20:07Z): this is a heuristic. It will drop some real news and keep some commentary.
 * Every drop is logged ([NewsStrip.lastDrops]) so the ones it got wrong can be found.
 * The word-count floor (5) is my judgement, not measured.
 */
object StripFilter {
    const val MIN_WORDS = 5
    private val header = Regex("\\[[^\\]]*(\u062F\u0648\u0631\u064A|\u0643\u0623\u0633|\u0627\u0644\u062C\u0648\u0644\u0629|\u0628\u0637\u0648\u0644\u0629)[^\\]]*\\]")
    private val marker = Regex("\u062F\u0642\u064A\u0642[\u0647\u0629]\\s*\\d+|\u0627\u0644\u0634\u0648\u0637|\u0628\u062F\u0627?\u064A[\u0647\u0629] (\u0627\u0644)?\u0645[\u064F]?\u0628?\u0627\u0631[\u0627\u0647\u0629]|\u0646\u0647\u0627\u064A\u0629 (\u0627\u0644)?\u0645[\u064F]?\u0628?\u0627\u0631\u0627\u0629|\u0628\u062F\u0621 \u0645\u0628\u0627\u0631\u0627\u0629|\u0628\u062F\u0627\u064A\u0629 \u0627\u0644\u0645\u0628\u0627\u0631\u0627\u0629|\u0646\u0647\u0627\u064A\u0629 \u0627\u0644\u0645\u0628\u0627\u0631\u0627\u0629|\u0628\u062F\u0627\u064A\u0629 \u0627\u0644\u0645\u064F\u0628\u0627\u0631\u0627\u0629|\u0646\u0647\u0627\u064A\u0629 \u0627\u0644\u0645\u064F\u0628\u0627\u0631\u0627\u0629|\u0628\u062F\u0627\u064A\u0647 \u0645\u0628\u0627\u0631\u0627\u0647|\u0628\u062F\u064A\u0647 \u0645\u0628\u0627\u0631\u0627\u0647")
    private val score = Regex("(?<!\\d)\\d{1,2}\\s*[x\u00D7\u2013\\-\u0640]\\s*\\d{1,2}(?!\\d)")

    /** null when the post may fill the strip. */
    fun reasonToDrop(raw: String): DropReason? {
        val shown = StripText.newsLine(raw, MIN_WORDS)?.text
        if (header.containsMatchIn(raw)) return DropReason.MATCH_HEADER
        if (marker.containsMatchIn(raw)) return DropReason.MATCH_MARKER
        if (score.containsMatchIn(raw)) return DropReason.SCORE_LINE
        if (shown == null) return DropReason.FRAGMENT
        return null
    }
}
