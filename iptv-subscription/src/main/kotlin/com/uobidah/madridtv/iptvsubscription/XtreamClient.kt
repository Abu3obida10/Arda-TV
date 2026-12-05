package com.uobidah.madridtv.iptvsubscription

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.IptvChannel

/** A section of the panel that could not be read, named so the screen can say which one is missing. */
data class CatalogNote(val section: String, val reason: FailureReason)

/** What the panel gave: the channels it listed, and the sections it did not. */
data class XtreamCatalog(val channels: List<IptvChannel>, val notes: List<CatalogNote>) {
    val complete: Boolean get() = notes.isEmpty()
}

/**
 * The panel client. Every call is one GET on [HttpPort]; nothing is cached here and nothing is stored, so the app
 * decides where a list lives and this class stays a pure translation of the panel's answers.
 */
class XtreamClient(private val http: HttpPort, private val maxBytes: Long = MAX_BYTES) {

    /** Reads the login answer. A refused login is an Ok account whose [XtreamAccount.active] is false. */
    fun login(panel: SourceUrl.Panel, username: String, password: String): DataResult<XtreamAccount> {
        val answer = get(SourceUrl.api(panel, username, password)) ?: return offline()
        return when (val r = XtreamApi.account(answer)) {
            is DataResult.Failure -> r
            is DataResult.Ok -> r
        }
    }

    /**
     * Everything the panel lists: live, films and series, with the panel's own category names as groups. A section
     * that fails is named in [XtreamCatalog.notes] and the rest is still returned, because half a catalogue he can
     * watch beats an error page; a panel that gives nothing at all is a failure.
     */
    fun catalog(panel: SourceUrl.Panel, username: String, password: String): DataResult<XtreamCatalog> {
        val notes = ArrayList<CatalogNote>()
        val channels = ArrayList<IptvChannel>()
        val sections = listOf(
            Triple("live", "get_live_categories", "get_live_streams"),
            Triple("movie", "get_vod_categories", "get_vod_streams"),
            Triple("series", "get_series_categories", "get_series")
        )
        for ((name, catAction, listAction) in sections) {
            val groups = readCategories(panel, username, password, catAction)
            if (groups is DataResult.Failure) notes += CatalogNote(name, groups.reason) else {
                val body = get(SourceUrl.api(panel, username, password, listAction)) ?: run {
                    notes += CatalogNote(name, FailureReason.OFFLINE); null
                }
                if (body != null && groups is DataResult.Ok) {
                    val entries = when (name) {
                        "live" -> XtreamApi.liveStreams(body)
                        "movie" -> XtreamApi.movies(body)
                        else -> XtreamApi.series(body)
                    }
                    when (entries) {
                        is DataResult.Failure -> notes += CatalogNote(name, entries.reason)
                        is DataResult.Ok -> channels += XtreamApi.toChannels(
                            entries.value, panel, username, password,
                            groupOf = { id -> id?.let { groups.value[it] } }
                        )
                    }
                }
            }
        }
        if (channels.isEmpty() && notes.size == sections.size) {
            return DataResult.Failure(notes.first().reason, "the panel listed nothing")
        }
        return DataResult.Ok(XtreamCatalog(channels, notes))
    }

    /** The category names of one section, or why that section could not be read. */
    private fun readCategories(
        panel: SourceUrl.Panel,
        username: String,
        password: String,
        action: String
    ): DataResult<Map<String, String>> {
        val body = get(SourceUrl.api(panel, username, password, action))
            ?: return DataResult.Failure(FailureReason.OFFLINE, "no answer from the panel")
        return when (val r = XtreamApi.categories(body)) {
            is DataResult.Failure -> DataResult.Failure(r.reason, r.detail, r.httpStatus)
            is DataResult.Ok -> DataResult.Ok(r.value.associate { it.id to it.name })
        }
    }

    /** One GET, with the transport failures folded into null so the callers above stay readable. */
    private fun get(url: String): String? {
        val a = http.get(url, ACCEPT, maxBytes) ?: return null
        if (a.status !in 200..299) return null
        if (a.truncated) return null
        return a.body
    }

    private fun offline(): DataResult.Failure<Nothing> = DataResult.Failure(FailureReason.OFFLINE, "no answer from the panel")

    companion object {
        const val MAX_BYTES = 24L * 1024 * 1024
        const val ACCEPT = "application/json, text/plain, */*"
    }
}
