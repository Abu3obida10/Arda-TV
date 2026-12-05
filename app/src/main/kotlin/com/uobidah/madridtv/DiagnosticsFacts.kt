package com.uobidah.madridtv

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.datafeed.FeedRepository
import com.uobidah.madridtv.diag.StartupGuard
import com.uobidah.madridtv.screensettings.pages.DeviceFacts
import com.uobidah.madridtv.screensettings.pages.Fault
import com.uobidah.madridtv.screensettings.pages.FeedRow
import com.uobidah.madridtv.screensettings.pages.NetworkFacts
import java.net.Inet4Address

/**
 * The facts the diagnostics page shows, read from the device and from the one repository. Runs off the main thread.
 *
 * The page's own rule is that a fact this device will not give is drawn as غير متاح: so nothing here is defaulted to
 * zero or to "fine". A feed that has not been read says so, and a read that failed says so even when a last good copy
 * is still being shown.
 */
class DiagnosticsFacts(
    val device: DeviceFacts,
    val feeds: List<FeedRow>,
    val network: NetworkFacts,
    val faults: List<Fault>
) {
    companion object {
        /**
         * match_stats.json is deliberately not in this list: it is the 2.5 MB file and the details page already reports
         * its own state. These five are the ones a wrong picture is built from.
         */
        fun read(ctx: Context, repo: FeedRepository, now: Long = System.currentTimeMillis()): DiagnosticsFacts {
            val dm = ctx.resources.displayMetrics
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val mem = ActivityManager.MemoryInfo()
            if (am != null) am.getMemoryInfo(mem)
            val freeMb = runCatching {
                StatFs(Environment.getDataDirectory().path).availableBytes / (1024L * 1024L)
            }.getOrNull()
            val pkg = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
            val code: Int? = pkg?.let { p ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) p.longVersionCode.toInt()
                else @Suppress("DEPRECATION") p.versionCode
            }
            val device = DeviceFacts(
                model = Build.MODEL,
                manufacturer = Build.MANUFACTURER,
                androidRelease = Build.VERSION.RELEASE,
                sdkInt = Build.VERSION.SDK_INT,
                ramMb = if (am != null) (mem.totalMem / (1024L * 1024L)).toInt() else null,
                storageFreeMb = freeMb?.toInt(),
                // Raw pixels and the measured density, not a guess: his TV reports a density that makes dp collapse, so
                // the next build has to say what it measured instead of us inferring it from how a screen looks.
                screen = dm.widthPixels.toString() + "x" + dm.heightPixels + " px, density " +
                    String.format(java.util.Locale.US, "%.2f", dm.density) + " @" + dm.densityDpi + "dpi, sp " +
                    // density * fontScale is what scaledDensity reports, without the deprecated read: the figure is the
                    // same and the row keeps saying what the device measured.
                    String.format(java.util.Locale.US, "%.2f", dm.density * ctx.resources.configuration.fontScale),
                appVersion = pkg?.versionName,
                versionCode = code,
                uptimeHours = SystemClock.elapsedRealtime() / 3_600_000L
            )

            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val active = cm?.activeNetwork
            val caps = if (cm != null && active != null) cm.getNetworkCapabilities(active) else null
            val type = when {
                caps == null -> null
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "\u0648\u0627\u064a \u0641\u0627\u064a"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "\u0633\u0644\u0643\u064a"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "\u0634\u0628\u0643\u0629 \u0627\u0644\u062c\u0648\u0627\u0644"
                else -> "\u063a\u064a\u0631 \u0645\u0639\u0631\u0648\u0641"
            }
            val ip = if (cm != null && active != null) {
                runCatching {
                    cm.getLinkProperties(active)?.linkAddresses
                        ?.firstOrNull { it.address is Inet4Address && !it.address.isLoopbackAddress }
                        ?.address?.hostAddress
                }.getOrNull()
            } else null
            // The response time is not measured here: a made-up latency is worse than غير متاح.
            val network = NetworkFacts(
                connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
                type = type,
                localIp = ip,
                latencyMs = null,
                checkedAtEpochMs = now
            )

            val feeds = ArrayList<FeedRow>()
            // parsed = the file has been read and understood at some point this session; lastFaultAr says whether the
            // freshest attempt worked. A copy that is being shown after a failed read is labelled as an old copy.
            fun <T> add(id: String, nameAr: String, r: DataResult<T>, rowsOf: (T) -> Int?) {
                val fresh = when (r) { is DataResult.Ok -> r.value; is DataResult.Failure -> null }
                val kept = when (r) { is DataResult.Ok -> null; is DataResult.Failure -> r.fallback?.value }
                val gen = when (r) { is DataResult.Ok -> r.sourceUpdatedMs; is DataResult.Failure -> r.fallback?.sourceUpdatedMs }
                val value = fresh ?: kept
                feeds.add(
                    FeedRow(
                        id = id,
                        nameAr = nameAr,
                        parsed = value != null,
                        generatedAtEpochMs = gen,
                        rows = value?.let(rowsOf),
                        lastFaultAr = when {
                            fresh != null -> null
                            kept != null -> KEPT_OLD
                            else -> NOT_READ
                        }
                    )
                )
            }
            add("match_channels", "\u0627\u0644\u0642\u0646\u0648\u0627\u062a", repo.broadcastRows()) { it.size }
            add("match_live", "\u0627\u0644\u0646\u062a\u0627\u0626\u062c \u0627\u0644\u0645\u0628\u0627\u0634\u0631\u0629", repo.matchLive()) { it.size }
            add("live_ticks", "\u062a\u062d\u062f\u064a\u062b\u0627\u062a \u0627\u0644\u0645\u0628\u0627\u0634\u0631", repo.liveTicks()) { it.matches.size }
            add("favorites_fixtures", "\u0627\u0644\u0645\u0641\u0636\u0644\u0629", repo.favorites()) { it.matches.size }
            add("team_crests", "\u0627\u0644\u0634\u0639\u0627\u0631\u0627\u062a", repo.crests()) { it.size }

            val faults = StartupGuard.faults().map { Fault(it.atEpochMs, it.tag, it.message) }
            return DiagnosticsFacts(device, feeds, network, faults)
        }

        /** Said when the fresh read failed and a last good copy is still what the app is drawing from. */
        private const val KEPT_OLD = "\u062a\u0639\u0630\u0631\u062a \u0627\u0644\u0642\u0631\u0627\u0621\u0629 \u0627\u0644\u0622\u0646\u060c \u0648\u0627\u0644\u0645\u0639\u0631\u0648\u0636 \u0646\u0633\u062e\u0629 \u0633\u0627\u0628\u0642\u0629"

        /** Said when there is no copy at all: the feed has never been read on this device. */
        private const val NOT_READ = "\u0644\u0645 \u062a\u062a\u0645 \u0627\u0644\u0642\u0631\u0627\u0621\u0629 \u0628\u0639\u062f"
    }
}
