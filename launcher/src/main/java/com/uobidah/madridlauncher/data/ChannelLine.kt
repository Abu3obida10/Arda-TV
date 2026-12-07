package com.uobidah.madridlauncher.data

/**
 * What the channel slot says when there is no channel to name.
 *
 * A dash is a claim - "there is no broadcaster" - and it is usually wrong: most
 * of these are fixtures whose broadcaster has not been announced yet. The centre
 * now states which case it is, and each case gets its own sentence:
 *
 *   not_published_yet    the broadcaster has not been announced
 *   no_broadcaster_named nobody has named one (the only case that may read as
 *                        "nothing known")
 *   lookup_failed        we could not read it this time - never "there is none"
 *
 * A row with no state at all is treated as not announced, because that is the
 * common case and it is the honest reading of silence.
 */
fun channelLine(state: String?, channel: String?, satellite: String?, postponed: Boolean = false): String {
    if (postponed) return ""
    val parts = listOfNotNull(channel, satellite)
        .map { it.trim() }
        .filter { !isUnknownValue(it) }
    if (parts.isNotEmpty()) return parts.joinToString(" \u00B7 ")
    return when (state?.trim()?.lowercase()) {
        "lookup_failed" -> "تعذّر قراءة القناة"
        "no_broadcaster_named" -> "لم تعلن القناة بعد"
        else -> "لم يُعلن بعد"
    }
}
