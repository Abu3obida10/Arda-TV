package com.uobidah.madridtv.diag

import android.app.Activity
import android.os.Build
import android.provider.Settings
import com.uobidah.madridtv.BuildConfig
import java.io.File

/** One boot beat per launch and a fault report per caught failure. No personal data, never blocks the first frame. */
object Beat {
    /** Overridable so a test build can use a distinctive id the control side can find. */
    @Volatile var deviceOverride: String? = null

    private fun queue(a: Activity) = ReportQueue(File(a.applicationContext.filesDir, "reports"))

    private fun device(a: Activity): String =
        deviceOverride ?: Report.deviceId(Settings.Secure.getString(a.contentResolver, Settings.Secure.ANDROID_ID))

    private fun base(a: Activity): MutableMap<String, Any?> = linkedMapOf(
        "app_version" to BuildConfig.VERSION_NAME + "+" + BuildConfig.VERSION_CODE,
        "model" to Build.MODEL,
        "android" to Build.VERSION.SDK_INT,
        "density" to a.resources.displayMetrics.density.toString(),
        "px" to a.resources.displayMetrics.widthPixels.toString() + "x" + a.resources.displayMetrics.heightPixels,
    )

    fun boot(a: Activity) {
        val body = Report.body("boot", device(a), listOf(base(a).apply { put("t", "boot") })) ?: return
        queue(a).sendAsync(body)
    }

    fun fault(a: Activity, name: String, e: Throwable?, log: String) {
        val ev = base(a).apply {
            put("t", "fault")
            put("what", name)
            put("error", e?.let { it.javaClass.name + ": " + (it.message ?: "") })
            put("log", log.takeLast(1500))
        }
        val body = Report.body("fault", device(a), listOf(ev)) ?: return
        queue(a).sendAsync(body)
    }
}
