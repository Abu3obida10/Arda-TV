package com.uobidah.madridtv.iptvsubscription

/**
 * Credentials never sit in the clear on the device. The host seals a small blob with its keystore; the module only
 * ever holds the sealed form, so a dump of the settings file yields nothing readable.
 */
interface SecretPort {
    /** The sealed form of [plain], safe to write to disk. */
    fun seal(plain: String): String
    /** The plain form, or null when the blob was written by another key and can no longer be opened. */
    fun open(sealed: String): String?
}

/** The one key-value storage this module needs. The host backs it with SharedPreferences or a file. */
interface StorePort {
    fun get(key: String): String?
    fun put(key: String, value: String?)
}

/**
 * One saved source, as the list shows it. [channels] is null when the source has never been counted, so the screen
 * can say "غير معروف" instead of a zero it invented.
 */
data class SourceRecord(
    val id: String,
    val label: String,
    val kind: SourceKind,
    val channels: Int?,
    val lastCheckedMs: Long?,
    /** The address, or for an Xtream login the panel's base address. Never includes the password. */
    val address: String
)

enum class SourceKind { PLAYLIST, XTREAM }

/** What the module needs from the shell. Everything here is supplied by the app; nothing is opened by the module. */
interface IptvHost {
    val http: HttpPort
    val secrets: SecretPort
    val store: StorePort
    /** Runs the network and parsing work. */
    fun io(task: Runnable)
    /** Runs the one call that touches views. */
    fun main(task: Runnable)
    /** The clock, injected so a test can decide what "expired" means. */
    fun nowMs(): Long
}
