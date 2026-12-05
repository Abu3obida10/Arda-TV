package com.uobidah.madridtv.iptvsubscription

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.IptvChannel

/**
 * What a playlist holds, as the screen shows it after a check: counts and a few names, not the whole list. [url] is
 * the address that was checked, so the screen never shows one list's numbers over another list's link.
 */
data class PlaylistSummary(
    val url: String,
    val name: String,
    val channels: Int,
    val groups: Int,
    val withLogo: Int,
    /** Up to five channel names in list order: the "this is your list" evidence. */
    val sample: List<String>,
    /** The file was longer than the cap; the count is a floor, and the screen says so. */
    val truncated: Boolean
)

/**
 * Reads a pasted playlist address once and says what is in it. Nothing is saved here: a list that fails its check is
 * never stored, so settings cannot end up holding a source that can only ever show an error.
 */
class PlaylistReader(private val http: HttpPort, private val maxBytes: Long = MAX_BYTES) {

    fun check(url: String): DataResult<PlaylistSummary> {
        val clean = when (val r = SourceUrl.playlist(url)) {
            is UrlResult.Ok -> r.value
            is UrlResult.Bad -> return DataResult.Failure(FailureReason.PARSE_ERROR, r.why)
        }
        return when (val res = read(clean)) {
            is DataResult.Failure -> DataResult.Failure(res.reason, res.detail, res.httpStatus)
            is DataResult.Ok -> DataResult.Ok(summarize(clean, res.value))
        }
    }

    /** The whole list, for a source that was already saved and is now being opened. */
    fun channels(url: String): DataResult<List<IptvChannel>> {
        val clean = when (val r = SourceUrl.playlist(url)) {
            is UrlResult.Ok -> r.value
            is UrlResult.Bad -> return DataResult.Failure(FailureReason.PARSE_ERROR, r.why)
        }
        return when (val res = read(clean)) {
            is DataResult.Failure -> DataResult.Failure(res.reason, res.detail, res.httpStatus)
            is DataResult.Ok -> DataResult.Ok(res.value.channels)
        }
    }

    private fun read(clean: String): DataResult<M3uList> {
        val answer = http.get(clean, ACCEPT, maxBytes)
            ?: return DataResult.Failure(FailureReason.OFFLINE, "no answer from the server")
        if (answer.status == 403 || answer.status == 429) {
            return DataResult.Failure(FailureReason.HTTP_ERROR, "the server refused this device", answer.status)
        }
        if (answer.status !in 200..299) {
            return DataResult.Failure(FailureReason.HTTP_ERROR, "HTTP ${answer.status}", answer.status)
        }
        if (answer.truncated) {
            return DataResult.Failure(FailureReason.PARSE_ERROR, "the list is larger than $maxBytes bytes")
        }
        if (!M3u.looksLikePlaylist(answer.body)) {
            return DataResult.Failure(FailureReason.PARSE_ERROR, "the answer is a web page, not a playlist")
        }
        val list = M3u.parse(answer.body)
        if (list.channels.isEmpty()) return DataResult.Failure(FailureReason.NO_DATA, "the list has no channels")
        return DataResult.Ok(list)
    }

    private fun summarize(url: String, list: M3uList) = PlaylistSummary(
        url = url,
        name = list.name ?: SourceUrl.label(url),
        channels = list.channels.size,
        groups = list.groups.size,
        withLogo = list.channels.count { !it.logoUrl.isNullOrBlank() },
        sample = list.channels.take(5).map { it.name },
        truncated = list.truncated
    )

    companion object {
        /** A list bigger than this cannot be parsed beside a player on a 1 GB box. */
        const val MAX_BYTES = 24L * 1024 * 1024
        const val ACCEPT = "audio/x-mpegurl, application/vnd.apple.mpegurl, text/plain, */*"
    }
}
