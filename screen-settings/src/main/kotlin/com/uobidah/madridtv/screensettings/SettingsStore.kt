package com.uobidah.madridtv.screensettings

import android.content.Context

/** Persistent boolean storage. The only mutable state of this module lives behind this interface. */
interface SettingsStore {
    /** Null when the key was never written. */
    fun read(id: String): Boolean?
    fun write(id: String, value: Boolean)
    fun readText(id: String): String?
    fun writeText(id: String, value: String)
}

class MemoryStore : SettingsStore {
    private val map = HashMap<String, Boolean>()
    private val text = HashMap<String, String>()
    @Synchronized override fun readText(id: String): String? = text[id]
    @Synchronized override fun writeText(id: String, value: String) { text[id] = value }
    @Synchronized override fun read(id: String): Boolean? = map[id]
    @Synchronized override fun write(id: String, value: Boolean) { map[id] = value }
}

class PrefsStore(context: Context, name: String = "madrid_settings_v3") : SettingsStore {
    private val prefs = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
    override fun read(id: String): Boolean? = if (prefs.contains(id)) prefs.getBoolean(id, false) else null
    override fun write(id: String, value: Boolean) { prefs.edit().putBoolean(id, value).apply() }
    override fun readText(id: String): String? = prefs.getString(id, null)
    override fun writeText(id: String, value: String) { prefs.edit().putString(id, value).apply() }
}

/** What other modules call: `settings[SettingKey.ISLAND_ENABLED]`. A key never written answers with its declared default. */
class Settings(private val store: SettingsStore) {
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<(SettingKey, Boolean) -> Unit>()
    private val choiceListeners = java.util.concurrent.CopyOnWriteArrayList<(ChoiceKey, ChoiceValue) -> Unit>()

    operator fun get(key: SettingKey): Boolean = store.read(key.id) ?: key.default

    operator fun set(key: SettingKey, value: Boolean) {
        if (store.read(key.id) == value) return
        store.write(key.id, value)
        listeners.forEach { it(key, value) }
    }

    /** The current value of a multi-value setting. Unwritten or unknown stored text answers the key's default. */
    fun choice(key: ChoiceKey): ChoiceValue = key.byId(store.readText(key.id))

    fun setChoice(key: ChoiceKey, value: ChoiceValue) {
        require(value in key.values) { "${value.id} is not a value of ${key.name}" }
        if (choice(key) == value) return
        store.writeText(key.id, value.id)
        choiceListeners.forEach { it(key, value) }
    }

    fun addChoiceListener(l: (ChoiceKey, ChoiceValue) -> Unit) { choiceListeners.add(l) }
    fun removeChoiceListener(l: (ChoiceKey, ChoiceValue) -> Unit) { choiceListeners.remove(l) }

    fun toggle(key: SettingKey): Boolean { val v = !this[key]; this[key] = v; return v }

    fun addListener(l: (SettingKey, Boolean) -> Unit) { listeners.add(l) }
    fun removeListener(l: (SettingKey, Boolean) -> Unit) { listeners.remove(l) }
}
