package com.uobidah.madridtv.screensearch

import android.content.Context

/**
 * What the search remembers between visits: the words he searched for, most recent first. Kept on the device only, in
 * this module's own preferences, so the next visit starts from where he left off and the keyboard does not have to be
 * typed from the first letter again.
 */
interface SearchMemory {
    fun recents(): List<String>
    fun remember(query: String)
}

/** The device's copy. One line per query, newest first, at most [SearchController.RECENTS_MAX]. */
class PrefsSearchMemory(context: Context) : SearchMemory {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun recents(): List<String> = prefs.getString(KEY, "").orEmpty().split(SEP).filter { it.isNotBlank() }

    override fun remember(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val list = (listOf(q) + recents().filter { it != q }).take(SearchController.RECENTS_MAX)
        prefs.edit().putString(KEY, list.joinToString(SEP)).apply()
    }

    private companion object {
        const val FILE = "arda_search"
        const val KEY = "recents"
        const val SEP = "\n"
    }
}
