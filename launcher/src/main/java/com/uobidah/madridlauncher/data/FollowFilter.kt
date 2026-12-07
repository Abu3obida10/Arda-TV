package com.uobidah.madridlauncher.data

import org.json.JSONObject

/**
 * The centre's own statement about the follow filter.
 *
 * Since the filter moved server-side the file carries a stamp describing it, and
 * every row carries `followed`. Silence is not a "no": if the stamp is missing,
 * carries a schema this build does not know, or no row is flagged at all, the app
 * must say so on screen instead of drawing every match in the file as if nothing
 * were hidden. A list that shows everything and does not say why is worse than a
 * sentence that says the filter could not be read.
 */
object FollowFilter {

    /** The stamp shape this build understands. */
    const val SCHEMA = "follow-filter/1"

    /** What the last parsed centre said. Null when the file carried no stamp. */
    var schema: String? = null
        private set
    var rows: Int = 0
        private set
    var followed: Int = 0
        private set
    var notFollowed: Int = 0
        private set

    fun reset() {
        schema = null
        rows = 0
        followed = 0
        notFollowed = 0
    }

    /** Read the stamp, if the file carries one. Never throws on a shape it does not know. */
    fun read(root: JSONObject) {
        reset()
        val stamp = root.optJSONObject("follow_filter") ?: return
        schema = stamp.optString("schema").takeIf { it.isNotBlank() && it != "null" }
        val counts = stamp.optJSONObject("counts")
        if (counts != null) {
            rows = counts.optInt("rows", 0)
            followed = counts.optInt("followed", 0)
            notFollowed = counts.optInt("not_followed", 0)
        }
    }

    /**
     * Why the list cannot be trusted to be filtered, in the words the screen
     * shows. Null when everything the app needs is present and understood.
     */
    fun problem(flaggedRows: Int): String? = when {
        schema == null -> "المركز مش بيبعت ستامب الفلتر"
        schema != SCHEMA -> "ستامب الفلتر بنسخة مش معروفة: $schema"
        flaggedRows == 0 -> "مفيش أي صف شايل علم المتابعة"
        followed <= 0 -> "ستامب الفلتر بيقول صفر متابَع"
        else -> null
    }
}
