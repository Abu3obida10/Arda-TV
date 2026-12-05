package com.uobidah.madridtv.scorers

/**
 * The one-key preference the layout choice lives in. The app supplies the store (its own preference file), so this
 * module never touches Android storage, and the settings row writes the same key through the same store.
 */
interface ScPrefStore {
    fun readString(key: String): String?
    fun writeString(key: String, value: String)
}

object ScorersPrefs {

    /** The stored key. Once shipped it must never change, or an install loses its choice. */
    const val KEY = "sc_theme"

    /** The one place the default is set: the screen and the settings row both read this. */
    val DEFAULT: ScDesign = ScDesign.CARDS

    val options: List<ScDesign> = listOf(ScDesign.PODIUM, ScDesign.CARDS, ScDesign.BARS)

    /** The stored choice, or [DEFAULT] when nothing usable is stored. An unknown id is never guessed at. */
    fun read(store: ScPrefStore): ScDesign = normalize(store.readString(KEY))

    fun write(store: ScPrefStore, design: ScDesign) = store.writeString(KEY, design.id)

    /** A usable design for [id], or the default. */
    fun normalize(id: String?): ScDesign = options.firstOrNull { it.id == id } ?: DEFAULT
}
