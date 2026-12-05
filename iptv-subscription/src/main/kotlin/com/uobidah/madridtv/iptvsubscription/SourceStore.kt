package com.uobidah.madridtv.iptvsubscription

/**
 * The saved sources, on the host's key-value storage, with the login sealed by the host's keystore.
 *
 * The record keeps what the screen needs to draw a row without touching the network: a label, the kind, the last
 * count, when it was last checked, and the address. The username is kept beside the sealed password because Xtream
 * needs both for every call, and a username alone is not a secret.
 */
class SourceStore(private val store: StorePort, private val secrets: SecretPort) {

    fun list(): List<SourceRecord> = ids().mapNotNull { load(it) }

    fun ids(): List<String> = store.get(KEY_IDS)?.split('\u0001')?.filter { it.isNotEmpty() } ?: emptyList()

    fun load(id: String): SourceRecord? {
        val raw = store.get(prefix(id) + "record") ?: return null
        val parts = raw.split('\u0001')
        if (parts.size < 5) return null
        return SourceRecord(
            id = id,
            label = parts[0],
            kind = if (parts[1] == SourceKind.XTREAM.name) SourceKind.XTREAM else SourceKind.PLAYLIST,
            channels = parts[2].toIntOrNull(),
            lastCheckedMs = parts[3].toLongOrNull()?.takeIf { it > 0 },
            address = parts[4]
        )
    }

    /** Saves a playlist source. The same address twice replaces the row instead of adding a second one. */
    fun savePlaylist(url: String, label: String, channels: Int?, nowMs: Long): SourceRecord {
        val id = SourceUrl.idOf(url)
        write(SourceRecord(id, label, SourceKind.PLAYLIST, channels, nowMs, url), login = null)
        return load(id)!!
    }

    /** Saves an Xtream login: the password is sealed before it touches storage, and the username rides beside it. */
    fun saveXtream(
        panel: SourceUrl.Panel,
        username: String,
        password: String,
        label: String,
        channels: Int?,
        nowMs: Long
    ): SourceRecord {
        val id = "xt-" + SourceUrl.idOf(panel.baseUrl + "|" + username).removePrefix("m3u-")
        write(SourceRecord(id, label, SourceKind.XTREAM, channels, nowMs, panel.baseUrl), Login(username, password))
        return load(id)!!
    }

    /** The login of a saved Xtream source, or null when the blob can no longer be opened. */
    fun login(id: String): Login? {
        val sealed = store.get(prefix(id) + "pass") ?: return null
        val user = store.get(prefix(id) + "user") ?: return null
        val plain = secrets.open(sealed) ?: return null
        return Login(user, plain)
    }

    fun remove(id: String) {
        for (suffix in SUFFIXES) store.put(prefix(id) + suffix, null)
        store.put(KEY_IDS, ids().filter { it != id }.joinToString("\u0001").ifEmpty { null })
    }

    /** The address a saved source is read from, for the kinds that are read as an address. */
    fun addressOf(id: String): String? = load(id)?.address

    data class Login(val username: String, val password: String)

    private fun write(record: SourceRecord, login: Login?) {
        val p = prefix(record.id)
        store.put(
            p + "record",
            listOf(
                record.label.replace('\u0001', ' '),
                record.kind.name,
                record.channels?.toString() ?: "",
                record.lastCheckedMs?.toString() ?: "",
                record.address
            ).joinToString("\u0001")
        )
        if (login != null) {
            store.put(p + "user", login.username)
            store.put(p + "pass", secrets.seal(login.password))
        }
        val all = ids()
        if (record.id !in all) store.put(KEY_IDS, (all + record.id).joinToString("\u0001"))
    }

    private fun prefix(id: String) = "src_" + id + "_"

    companion object {
        private const val KEY_IDS = "src_ids"
        private val SUFFIXES = listOf("record", "user", "pass")
    }
}
