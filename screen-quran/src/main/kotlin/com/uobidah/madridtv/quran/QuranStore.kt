package com.uobidah.madridtv.quran

import android.content.Context

/** Last choices and pins, so the screen opens where the user left it. Pins are "s:<surah>" and "r:<reciter id>". */
interface QuranStore {
    var reciterId: Int
    var moshafId: Int
    var surah: Int
    var pins: Set<String>
    /** Where the mushaf reader was left: the surah and the page of it, so reading resumes instead of restarting. */
    var mushafSurah: Int
    var mushafPage: Int
}

class PrefsQuranStore(context: Context) : QuranStore {
    private val sp = context.applicationContext.getSharedPreferences("quran", Context.MODE_PRIVATE)
    override var reciterId: Int get() = sp.getInt("reciter", 0); set(v) { sp.edit().putInt("reciter", v).commit() }
    override var moshafId: Int get() = sp.getInt("moshaf", 0); set(v) { sp.edit().putInt("moshaf", v).commit() }
    override var surah: Int get() = sp.getInt("surah", 0); set(v) { sp.edit().putInt("surah", v).commit() }
    override var pins: Set<String> get() = sp.getStringSet("pins", emptySet())!!.toSet(); set(v) { sp.edit().putStringSet("pins", v.toSet()).commit() }
    override var mushafSurah: Int get() = sp.getInt("mushafSurah", 0); set(v) { sp.edit().putInt("mushafSurah", v).commit() }
    override var mushafPage: Int get() = sp.getInt("mushafPage", 0); set(v) { sp.edit().putInt("mushafPage", v).commit() }
}

class MemoryQuranStore : QuranStore {
    override var reciterId = 0
    override var moshafId = 0
    override var surah = 0
    override var pins: Set<String> = emptySet()
    override var mushafSurah = 0
    override var mushafPage = 0
}
