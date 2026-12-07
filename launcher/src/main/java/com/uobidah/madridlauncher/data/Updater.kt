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

    private val HOSTS = setOf("raw.githubusercontent.com", "api.github.com")

    /**
     * THE ONLY PLACE THE RELEASE SOURCE IS NAMED.
     *
     * The first entry must match the repo and branch the publisher actually
     * writes to, or the app will look somewhere nobody publishes and fail
     * quietly. As of 0.1.27 that is Abu3obida10/Arda-Launcher-Updates, branch
     * main, file update.json at the repo root, with the APK beside it. The
     * second entry is the older Madrid-Releases/apk path and is only a
     * fallback. If the publisher writes anywhere else, change this list and
     * say so in the commit message.
     */
    val MANIFESTS = listOf(
        // The contents API first, the raw branch URL second. raw.githubusercontent.com
        // answers from a cache keyed on the branch ref, not the file: on the 0.1.36
        // push it served the 0.1.35 manifest for minutes after the write, and a
        // ?t= stamp or Cache-Control: no-cache changed nothing, because neither is
        // part of that cache key. The contents API read the new body immediately.
        // It needs no token on a public repo, and a device checking a few times a
        // day is nowhere near the unauthenticated rate limit.
        "https://api.github.com/repos/Abu3obida10/Madrid-Releases/contents/update.json?ref=apk",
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

    /** Harness only: stage a state so the update-available screen can be drawn. */
    internal fun setStateForTest(s: State) {
        state = s
    }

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
        val hash = o.optString("sha256").trim().lowercase()
        // No hash, no install: an unverified APK is not worth the risk of a
        // truncated download or a swapped file.
        if (hash.length != 64 || !hash.all { it in "0123456789abcdef" }) null
        else if (code <= 0 || !allowed(url)) null
        else Release(
            versionCode = code,
            versionName = name.ifEmpty { code.toString() },
            apkUrl = url,
            sha256 = hash,
            notes = o.optString("notes").trim().ifEmpty { null },
        )
    }.getOrNull()

    /** null means "nothing newer", which is not an error. */
    suspend fun check(context: Context): Release? = withContext(Dispatchers.IO) {
        // Two manifests at ten seconds each can leave the row empty for twenty
        // seconds on an offline box, which reads as a hang. Say what is happening.
        state = State(checkedAt = state.checkedAt, busy = true)
        val current = currentVersionCode(context)
        var lastError: String? = null
        for (base in MANIFESTS) {
            val text = runCatching { get(base) }.getOrNull()
            if (text == null) {
                lastError = "unreachable: $base"
                continue
            }
            val release = parse(text)
            if (release == null) {
                lastError = "unreadable manifest: $base"
                continue
            }
            Diagnostics.success(Diagnostics.UPDATER, version = "manifest " + release.versionName)
            val newer = release.versionCode > current
            state = State(checkedAt = System.currentTimeMillis(), available = if (newer) release else null)
            return@withContext state.available
        }
        // The reason is technical, so it goes to the diagnostics record; the
        // sentence on the TV is Arabic like every other line he can read.
        Diagnostics.failure(Diagnostics.UPDATER, lastError ?: "no manifest reachable")
        state = State(checkedAt = System.currentTimeMillis(), error = "تعذر التحقق من التحديث. جرب تاني بعد شوية")
        null
    }

    /** Downloads and verifies; the file is only returned when the hash matches. */
    suspend fun download(context: Context, release: Release): File = withContext(Dispatchers.IO) {
        state = state.copy(busy = true)
        try {
            val bytes = getBytes(release.apkUrl)
                ?: throw IllegalStateException("التنزيل فشل")
            val want = release.sha256 ?: throw IllegalStateException("الملف من غير بصمة")
            val got = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }
            if (got != want) throw IllegalStateException("البصمة لا تطابق الملف")
            val file = File(context.cacheDir, "arda-" + safeName(release.versionName) + ".apk")
            file.writeBytes(bytes)
            Diagnostics.success(Diagnostics.UPDATER, version = "downloaded " + release.versionName, bytes = bytes.size)
            state = state.copy(busy = false, downloaded = file)
            file
        } catch (t: Throwable) {
            Diagnostics.failure(Diagnostics.UPDATER, "download: " + (t.message ?: t.javaClass.simpleName))
            state = state.copy(busy = false, error = "تعذر تنزيل التحديث")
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

    /**
     * Only https on the one host the manifests and APKs live on. Anything else -
     * plain http, another host, a redirect that leaves the host - is refused, so
     * a tampered manifest cannot point the app at a server of its choosing.
     */
    private fun allowed(url: String): Boolean = runCatching {
        val u = java.net.URI(url)
        u.scheme == "https" && u.host in HOSTS && u.userInfo == null
    }.getOrDefault(false)

    /** versionName becomes part of a file name, so nothing but plain characters survive. */
    private fun safeName(v: String): String =
        v.map { if (it.isLetterOrDigit() || it == '.' || it == '-' || it == '_') it else '_' }
            .joinToString("").take(32).ifEmpty { "update" }

    private fun get(url: String): String? = getBytes(url, accept = acceptFor(url))?.toString(Charsets.UTF_8)

    /** The contents API answers with JSON metadata unless the raw body is asked for. */
    private fun acceptFor(url: String): String? =
        if (java.net.URI(url).host == "api.github.com") "application/vnd.github.raw" else null

    private fun getBytes(url: String, accept: String? = null): ByteArray? = if (!allowed(url)) null else try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 20_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "arda-launcher")
            accept?.let { setRequestProperty("Accept", it) }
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
