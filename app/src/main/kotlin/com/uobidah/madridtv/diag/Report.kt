package com.uobidah.madridtv.diag

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * The boot beat and fault reports the control worker accepts: POST /report, JSON, no key.
 * kind is [A-Za-z0-9_-] up to 20, device is [A-Za-z0-9_.-] up to 40 (a hash, never the raw id), events non-empty.
 * No personal data: version, model, density, Android level and the startup step log only.
 */
object Report {
    const val ENDPOINT = "https://madrid-control.mostafahassan1582000.workers.dev/report"
    private val KIND = Regex("^[A-Za-z0-9_-]{1,20}$")
    private val DEVICE = Regex("^[A-Za-z0-9_.-]{1,40}$")

    fun deviceId(androidId: String?): String {
        val raw = androidId?.takeIf { it.isNotBlank() } ?: "unknown"
        val d = MessageDigest.getInstance("SHA-256").digest(("madridtv|" + raw).toByteArray(Charsets.UTF_8))
        return d.take(8).joinToString("") { "%02x".format(it) }
    }

    /** Null when the request would be dropped by the server, so a bad payload is never sent. */
    fun body(kind: String, device: String, events: List<Map<String, Any?>>): String? {
        if (!KIND.matches(kind) || !DEVICE.matches(device) || events.isEmpty()) return null
        val arr = JSONArray()
        events.take(100).forEach { e -> arr.put(JSONObject().also { o -> e.forEach { (k, v) -> o.put(k, v ?: JSONObject.NULL) } }) }
        return JSONObject().put("kind", kind).put("device", device).put("events", arr).toString()
    }

    /** True only for the server's own success, {"ok":true} without "ignored". */
    fun accepted(response: String): Boolean = runCatching {
        val o = JSONObject(response)
        o.optBoolean("ok", false) && !o.has("ignored")
    }.getOrDefault(false)
}
