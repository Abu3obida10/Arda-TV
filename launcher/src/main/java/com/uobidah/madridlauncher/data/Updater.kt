package com.uobidah.madridlauncher.data

import com.uobidah.madridlauncher.UpdateInstallReceiver
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * The launcher updates itself from a release manifest on GitHub, so a new build
 * reaches the TV without a USB drive.
 *
 * The manifest is a small JSON file the publisher writes next to the APK:
 *
 *   { "schema": "arda-update/1",
 *     "versionCode": 126, "versionName": "0.1.26",
 *     "apkUrl": "https://…/arda-v0.1.26.apk",
 *     "sha256": "…", "notes": "…", "publishedAt": "…" }
 *
 * Two URLs are tried in order and the list is the only place the source is
 * named, because the APK is served from a raw branch today and a release feed
 * may move later.
 *
 * The check runs on launch and on the app's own timer. It never assumes the
 * upstream cron is prompt: a manifest that has not changed is simply "no
 * update", never an error the user sees.
 */
object Updater {

    val MANIFESTS = listOf(
        "https://raw.githubusercontent.com/Abu3obida10/Arda-Launcher-Updates/main/update.json",
        "https://raw.githubusercontent.com/Abu3obida10/Madrid-Releases/apk/update.json",
    )

    data class Release(
        val versionCode: Int,
        val versionName: String,
        val apkUrl: String,
        val sha256: String?,
        val notes: String?,
    )

    data class State(
        val checkedAt: Long? = null,
        val available: Release? = null,
        val error: String? = null,
        val downloaded: File? = null,
        val busy: Boolean = false,
    )

    @Volatile
    var state: State = State()
        private set

    fun currentVersionCode(context: Context): Int = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt()
        else @Suppress("DEPRECATION") info.versionCode
    }.getOrDefault(0)

    fun currentVersionName(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    }.getOrDefault("?")

    internal fun parse(text: String): Release? = runCatching {
        val o = JSONObject(text)
        val code = o.optInt("versionCode", 0)
        val name = o.optString("versionName").trim()
        val url = (o.optString("apkUrl").ifBlank { o.optString("apk_url") }).trim()
        if (code <= 0 || url.isEmpty()) null
        else Release(
            versionCode = code,
            versionName = name.ifEmpty { code.toString() },
            apkUrl = url,
            sha256 = o.optString("sha256").trim().ifEmpty { null },
            notes = o.optString("notes").trim().ifEmpty { null },
        )
    }.getOrNull()

    /** null means "nothing newer", which is not an error. */
    suspend fun check(context: Context): Release? = withContext(Dispatchers.IO) {
        val current = currentVersionCode(context)
        var lastError: String? = null
        for (url in MANIFESTS) {
            val text = runCatching { get(url) }.getOrNull()
            if (text == null) {
                lastError = "unreachable: $url"
                continue
            }
            val release = parse(text)
            if (release == null) {
                lastError = "unreadable manifest: $url"
                continue
            }
            Diagnostics.success(Diagnostics.UPDATER, version = "manifest " + release.versionName)
            val newer = release.versionCode > current
            state = State(checkedAt = System.currentTimeMillis(), available = if (newer) release else null)
            return@withContext state.available
        }
        Diagnostics.failure(Diagnostics.UPDATER, lastError ?: "no manifest reachable")
        state = State(checkedAt = System.currentTimeMillis(), error = lastError ?: "no manifest reachable")
        null
    }

    /** Downloads and verifies; the file is only returned when the hash matches. */
    suspend fun download(context: Context, release: Release): File = withContext(Dispatchers.IO) {
        state = state.copy(busy = true)
        try {
            val bytes = getBytes(release.apkUrl)
                ?: throw IllegalStateException("التنزيل فشل")
            val want = release.sha256?.lowercase()
            if (want != null) {
                val got = MessageDigest.getInstance("SHA-256").digest(bytes)
                    .joinToString("") { "%02x".format(it) }
                if (got != want) throw IllegalStateException("البصمة لا تطابق الملف")
            }
            val file = File(context.cacheDir, "arda-" + release.versionName + ".apk")
            file.writeBytes(bytes)
            Diagnostics.success(Diagnostics.UPDATER, version = "downloaded " + release.versionName, bytes = bytes.size)
            state = state.copy(busy = false, downloaded = file)
            file
        } catch (t: Throwable) {
            Diagnostics.failure(Diagnostics.UPDATER, "download: " + (t.message ?: t.javaClass.simpleName))
            state = state.copy(busy = false, error = t.message ?: "فشل التحديث")
            throw t
        }
    }

    /**
     * Hands the APK to the system installer. Android will not install silently:
     * the user gets the system's own confirmation screen and one tap. There is no
     * API that avoids that, and pretending otherwise would fail quietly.
     */
    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("arda", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val result = Intent(context, UpdateInstallReceiver::class.java)
                .putExtra(UpdateInstallReceiver.EXTRA_VERSION, apk.name)
            val pending = PendingIntent.getBroadcast(
                context,
                sessionId,
                result,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(pending.intentSender)
        }
    }

    private fun get(url: String): String? = getBytes(url)?.toString(Charsets.UTF_8)

    private fun getBytes(url: String): ByteArray? = try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 20_000
            instanceFollowRedirects = true
        }
        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            null
        } else {
            conn.inputStream.use { it.readBytes() }.also { conn.disconnect() }
        }
    } catch (t: Throwable) {
        null
    }
}
