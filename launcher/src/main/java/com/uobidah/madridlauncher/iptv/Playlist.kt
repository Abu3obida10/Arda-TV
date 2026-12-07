package com.uobidah.madridlauncher.iptv

/**
 * What a playlist file turned out to be.
 *
 * The distinction matters to the screen: an M3U is a channel list, an HLS media
 * manifest is one stream, and an Xtream JSON catalog is neither until it carries
 * stream URLs.
 */
enum class PlaylistFormat {
    /** #EXTM3U with #EXTINF entries. The common case. */
    M3U,

    /** Plain lines of stream URLs, no #EXTINF at all. */
    BARE_URLS,

    /** A provider's JSON channel list. */
    XTREAM_JSON,

    /** An HLS media/master manifest: a single stream, not a list. */
    HLS_SINGLE,
}

/** One playable channel. */
data class Channel(
    val name: String,
    val url: String,
    val group: String,
    /** tvg-logo. Null when the entry has none: the row draws a neutral placeholder. */
    val logoUrl: String? = null,
    /** tvg-id, used for EPG matching. */
    val tvgId: String? = null,
    /** tvg-chno or the provider's channel number, as text. */
    val channelNo: String? = null,
    /** #EXTVLCOPT:http-user-agent / #KODIPROP stream_headers User-Agent. */
    val userAgent: String? = null,
    /** #EXTVLCOPT:http-referrer / #KODIPROP stream_headers Referer. */
    val referrer: String? = null,
    /** #EXTVLCOPT:http-origin / #KODIPROP stream_headers Origin. */
    val origin: String? = null,
)

/** A group-title bucket, in the order the provider wrote it. */
data class ChannelGroup(val name: String, val channels: List<Channel>)

/** A parsed playlist, grouped. */
data class Playlist(
    val format: PlaylistFormat,
    val groups: List<ChannelGroup>,
    /** Human-readable notes about what was tolerated, never fatal. */
    val warnings: List<String> = emptyList(),
) {
    val channels: List<Channel> get() = groups.flatMap { it.channels }
    val count: Int get() = channels.size
    fun group(name: String): ChannelGroup? = groups.firstOrNull { it.name == name }
}

/** Why a playlist could not be read. */
enum class ParseErrorKind {
    EMPTY,
    NOT_A_PLAYLIST,
    NO_CHANNELS,
    JSON_WITHOUT_URLS,
    MALFORMED_JSON,
    TOO_LARGE,
}

/**
 * A failure the screen can show. [detail] is the technical half, for the error
 * line under the message; [kind] picks the Arabic message.
 */
data class ParseFailure(val kind: ParseErrorKind, val detail: String = "") {
    fun message(): String = when (kind) {
        ParseErrorKind.EMPTY -> "الملف أو الرابط فاضي"
        ParseErrorKind.NOT_A_PLAYLIST ->
            "المحتوى ده مش قائمة قنوات — مفيش فيه روابط بث"
        ParseErrorKind.NO_CHANNELS ->
            "مفيش قناة واحدة فيها رابط بث في القائمة"
        ParseErrorKind.JSON_WITHOUT_URLS ->
            "ده كتالوج قنوات من غير روابط بث — استخدم رابط get.php من مزودك"
        ParseErrorKind.MALFORMED_JSON -> "الرد من السيرفر مش مفهوم"
        ParseErrorKind.TOO_LARGE -> "الملف أكبر من أي حد معقول — اتأكد إنه قائمة قنوات"
    }
}

sealed interface ParseResult {
    data class Success(val playlist: Playlist) : ParseResult
    data class Failure(val failure: ParseFailure) : ParseResult
}

/** The group a channel lands in when the provider gave none. */
const val UNGROUPED: String = "غير مصنف"

/** How much text a playlist may carry before it is refused. */
const val MAX_PLAYLIST_CHARS: Int = 96 * 1024 * 1024
