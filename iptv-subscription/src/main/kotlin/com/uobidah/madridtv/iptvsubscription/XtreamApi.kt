package com.uobidah.madridtv.iptvsubscription

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.IptvChannel
import com.uobidah.madridtv.contracts.IptvKind

/**
 * The login answer of an Xtream panel, as panels actually print it: a number where a string is documented, a string
 * where a number is documented, "null" spelled out where a field is missing. Every absent field stays null, so the
 * screen says it does not know rather than showing a zero or a 1970 date.
 *
 * A refused login and an expired account are not failures here: the panel answered, and that answer is data. Only a
 * transport or parse problem is a [DataResult.Failure].
 */
data class XtreamAccount(
    val status: String?,
    val expDateMs: Long?,
    val isTrial: Boolean?,
    val maxConnections: Int?,
    val activeConnections: Int?,
    val formats: List<String>
) {
    /** True only when the panel said so. A panel that answers without a status has confirmed nothing. */
    val active: Boolean get() = status?.equals("Active", true) == true
    /** True only when the panel printed a date that has already passed. */
    fun expiredAt(nowMs: Long): Boolean = expDateMs != null && expDateMs > 0 && expDateMs < nowMs
}

data class XtreamCategory(val id: String, val name: String)

/** One entry of a panel list: a live channel, a film, or a series. Its address is built from the panel, not stored. */
data class XtreamEntry(
    val streamId: String,
    val name: String,
    val categoryId: String?,
    val logoUrl: String?,
    val directSource: String?,
    val extension: String?,
    val kind: IptvKind
)

/** The panel's JSON, read into the shapes this module needs. No network, no Android, no exceptions. */
object XtreamApi {

    fun account(body: String): DataResult<XtreamAccount> {
        val root = Json.parse(body) ?: return parseFail("the panel did not answer with JSON")
        val info = root.obj()?.fields?.get("user_info") ?: return parseFail("no user_info in the answer")
        if (info !is JsonValue.Obj) return parseFail("user_info is not an object")
        val formats = info.fields["allowed_output_formats"].arr().mapNotNull { (it as? JsonValue.Str)?.value?.lowercase() }
        return DataResult.Ok(
            XtreamAccount(
                status = info.text("status"),
                expDateMs = info.long("exp_date")?.let { if (it <= 0) null else it * 1000 },
                isTrial = info.bool("is_trial"),
                maxConnections = info.int("max_connections"),
                activeConnections = info.int("active_cons"),
                formats = formats
            )
        )
    }

    fun categories(body: String): DataResult<List<XtreamCategory>> {
        val root = Json.parse(body) ?: return parseFail("the panel did not answer with JSON")
        if (root !is JsonValue.Arr) return parseFail("categories are not a list")
        return DataResult.Ok(
            root.items.mapNotNull { it.obj() }.mapNotNull { c ->
                val id = c.text("category_id")
                val name = c.text("category_name")
                if (id != null && name != null) XtreamCategory(id, name) else null
            }
        )
    }

    fun liveStreams(body: String): DataResult<List<XtreamEntry>> = entries(body, IptvKind.LIVE)

    fun movies(body: String): DataResult<List<XtreamEntry>> = entries(body, IptvKind.MOVIE)

    fun series(body: String): DataResult<List<XtreamEntry>> = entries(body, IptvKind.SERIES)

    private fun entries(body: String, kind: IptvKind): DataResult<List<XtreamEntry>> {
        val root = Json.parse(body) ?: return parseFail("the panel did not answer with JSON")
        if (root !is JsonValue.Arr) return parseFail("the list is not a list")
        val out = ArrayList<XtreamEntry>(root.items.size)
        for (item in root.items) {
            val o = item.obj() ?: continue
            val id = o.text("stream_id") ?: o.text("series_id") ?: continue
            val name = o.text("name") ?: continue
            out += XtreamEntry(
                streamId = id,
                name = name,
                categoryId = o.text("category_id"),
                logoUrl = httpOrNull(o.text("stream_icon") ?: o.text("cover")),
                directSource = httpOrNull(o.text("direct_source")),
                extension = o.text("container_extension"),
                kind = kind
            )
        }
        return DataResult.Ok(out)
    }

    /**
     * Panel entries as playable channels. The panel's own direct_source wins when it printed one, because that is the
     * address it wants used; otherwise the address is built from the login the way the panel documents it.
     */
    fun toChannels(
        entries: List<XtreamEntry>,
        panel: SourceUrl.Panel,
        username: String,
        password: String,
        groupOf: (String?) -> String? = { it }
    ): List<IptvChannel> = entries.map { e ->
        val folder = when (e.kind) {
            IptvKind.LIVE -> "live"
            IptvKind.MOVIE -> "movie"
            IptvKind.SERIES -> "series"
        }
        val ext = when (e.kind) {
            IptvKind.LIVE -> "m3u8"
            IptvKind.MOVIE, IptvKind.SERIES -> e.extension ?: "mp4"
        }
        IptvChannel(
            name = e.name,
            streamUrl = e.directSource ?: SourceUrl.stream(panel, username, password, folder, e.streamId, ext),
            tvgId = null,
            logoUrl = e.logoUrl,
            group = groupOf(e.categoryId),
            kind = e.kind
        )
    }

    private fun parseFail(why: String): DataResult.Failure<Nothing> =
        DataResult.Failure(FailureReason.PARSE_ERROR, why)

    private fun httpOrNull(s: String?): String? =
        s?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
}
