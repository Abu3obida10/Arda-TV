package com.uobidah.madridlauncher.data

import androidx.compose.runtime.mutableStateOf
import org.json.JSONObject

/**
 * Latin to Arabic player names, served as one small file that changes rarely.
 * It is read once at start and retried quietly if it fails; anything missing
 * from it stays exactly as the feed spells it. Nothing is translated here.
 */
object PlayerNames {
    private const val URL =
        "https://madrid-live.mostafahassan1582000.workers.dev/player_names_ar.json"

    private val state = mutableStateOf<Map<String, String>>(emptyMap())

    /** Tests only: serve this text instead of the network. */
    @Volatile
    var rawOverride: String? = null

    /** The Arabic spelling when the file has one, otherwise the feed's own name. */
    fun ar(name: String): String = state.value[name.trim()] ?: name

    fun install(raw: String) {
        val names = runCatching { JSONObject(raw).optJSONObject("names") }.getOrNull()
        if (names == null) {
            Diagnostics.failure(Diagnostics.PLAYER_NAMES, "not a names object")
            return
        }
        val out = HashMap<String, String>(names.length())
        val keys = names.keys()
        while (keys.hasNext()) {
            val latin = keys.next()
            val ar = names.optJSONObject(latin)?.optString("ar")?.trim()
            if (!ar.isNullOrEmpty()) out[latin.trim()] = ar
        }
        state.value = out
        Diagnostics.success(Diagnostics.PLAYER_NAMES, version = "names " + out.size, bytes = raw.length)
    }

    suspend fun loadOnce() {
        rawOverride?.let { install(it); return }
        repeat(3) { attempt ->
            val raw = download()
            if (raw != null) {
                install(raw)
                return
            }
            Diagnostics.failure(Diagnostics.PLAYER_NAMES, "fetch failed, attempt " + (attempt + 1))
            kotlinx.coroutines.delay(20_000L * (attempt + 1))
        }
    }

    private fun download(): String? = runCatching {
        val c = java.net.URL(URL).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 6_000
        c.readTimeout = 10_000
        try {
            if (c.responseCode !in 200..299) null
            else c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            c.disconnect()
        }
    }.getOrNull()
}
