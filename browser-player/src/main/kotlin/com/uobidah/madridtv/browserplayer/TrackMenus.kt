package com.uobidah.madridtv.browserplayer

/** One choice a stream offers: a subtitle track, an audio track or a video quality. [id] is opaque to the UI. */
data class TrackOption(val id: String, val label: String)

/**
 * One row of a track menu. A row with no [id] cannot be chosen: [off] is the "no subtitles" switch and [note] is the
 * honest answer when the stream carries nothing to choose from. A player that offers a choice the stream does not have
 * is the same lie as a button that does nothing.
 */
data class MenuRow(
    val id: String?,
    val label: String,
    val selected: Boolean = false,
    val note: Boolean = false,
    val off: Boolean = false,
    /** The value the row shows on its far end: the track now chosen, the speed, the source. Null draws none. */
    val value: String? = null,
    /** This row opens a list of choices instead of picking one itself. */
    val opens: Boolean = false,
) {
    val pickable: Boolean get() = id != null || off
}

/** The three track menus as pure rows. Every label is supplied by the caller, so nothing here needs Android. */
object TrackMenus {
    fun subtitleRows(tracks: List<TrackOption>, selected: String?, offLabel: String, noneLabel: String): List<MenuRow> =
        if (tracks.isEmpty()) listOf(MenuRow(null, noneLabel, note = true))
        else listOf(MenuRow(null, offLabel, selected = selected == null, off = true)) +
            tracks.map { MenuRow(it.id, it.label, selected = it.id == selected) }

    fun audioRows(tracks: List<TrackOption>, selected: String?, noneLabel: String): List<MenuRow> =
        if (tracks.isEmpty()) listOf(MenuRow(null, noneLabel, note = true))
        else tracks.map { MenuRow(it.id, it.label, selected = it.id == selected) }

    /** Quality is only a choice when the stream carries more than one; one variant is a fact, not a menu. */
    fun qualityRows(tracks: List<TrackOption>, selected: String?, autoLabel: String, noneLabel: String): List<MenuRow> =
        if (tracks.size < 2) listOf(MenuRow(null, noneLabel, note = true))
        else listOf(MenuRow(null, autoLabel, selected = selected == null, off = true)) +
            tracks.map { MenuRow(it.id, it.label, selected = it.id == selected) }
}
