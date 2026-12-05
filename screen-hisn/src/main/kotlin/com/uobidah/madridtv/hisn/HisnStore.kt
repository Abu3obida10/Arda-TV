package com.uobidah.madridtv.hisn

import android.content.Context
import android.content.SharedPreferences

/** Where pins and counters live. Pins are written at once; counters are written when a chapter closes. */
interface HisnStore {
    fun pins(): Set<String>
    fun setPins(p: Set<String>)
    /** Remaining counts by dhikr key. A key that is absent has not been started. */
    fun counters(): Map<String, Int>
    fun setCounters(c: Map<String, Int>)
}

class PrefsHisnStore(context: Context) : HisnStore {
    private val sp: SharedPreferences = context.applicationContext.getSharedPreferences("hisn", Context.MODE_PRIVATE)
    override fun pins(): Set<String> = sp.getStringSet("pins", emptySet())!!.toSet()
    override fun setPins(p: Set<String>) { sp.edit().putStringSet("pins", p.toSet()).commit() }
    override fun counters(): Map<String, Int> {
        val raw = sp.getString("counters", "") ?: ""
        if (raw.isEmpty()) return emptyMap()
        return raw.split(',').mapNotNull { kv ->
            val p = kv.split('=')
            if (p.size == 2) p[1].toIntOrNull()?.let { p[0] to it } else null
        }.toMap()
    }
    override fun setCounters(c: Map<String, Int>) {
        sp.edit().putString("counters", c.entries.joinToString(",") { "${it.key}=${it.value}" }).commit()
    }
}

class MemoryHisnStore : HisnStore {
    private var p: Set<String> = emptySet()
    private var c: Map<String, Int> = emptyMap()
    override fun pins() = p
    override fun setPins(p: Set<String>) { this.p = p.toSet() }
    override fun counters() = c
    override fun setCounters(c: Map<String, Int>) { this.c = c.toMap() }
}
