package com.uobidah.madridlauncher.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

/** What a tap on a quick tile or a menu row does. Returns true when it opened something. */
object Actions {
    private fun start(c: Context, i: Intent): Boolean = try {
        c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: Exception) { false }

    private fun pkg(c: Context, vararg names: String): Boolean {
        for (n in names) {
            val i = c.packageManager.getLaunchIntentForPackage(n)
                ?: c.packageManager.getLeanbackLaunchIntentForPackage(n)
            if (i != null && start(c, i)) return true
        }
        return false
    }

    fun quick(c: Context, label: String): Boolean {
        val ok = when (label) {
            "الإعدادات" -> start(c, Intent(Settings.ACTION_SETTINGS))
            // Inside the app, through the one router. He said no link may leave
            // the app, including one he brings in himself.
            // No fixed external address here: the tile opens the panel's own
            // browser when it has one, and says so plainly when it does not.
            "المتصفح" -> pkg(c, "com.android.chrome", "com.google.android.tv.browser", "com.android.browser")
            "الملفات" -> pkg(c, "com.google.android.apps.nbu.files", "com.android.documentsui", "com.google.android.documentsui", "com.mediatek.filemanager", "com.android.fileexplorer") ||
                start(c, Intent(Intent.ACTION_GET_CONTENT).setType("*/*"))
            "موسيقى" -> start(c, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))
            "نتفليكس" -> pkg(c, "com.netflix.mediaclient", "com.netflix.ninja")
            "يوتيوب" -> pkg(c, "com.google.android.youtube.tv", "com.google.android.youtube", "com.google.android.youtube.tvunplugged")
            "شاهد" -> pkg(c, "com.shahid.mbc", "net.mbc.shahid")
            else -> false
        }
        if (!ok) toast(c, "غير متاح على هذا الجهاز")
        return ok
    }

    fun menu(c: Context, label: String): Boolean {
        val ok = when (label) {
            // In the app, with a station list and a player behind it. The web
            // page this used to open had nothing playing on a TV with no browser.
            "إذاعة القرآن" -> start(
                c,
                Intent(c, com.uobidah.madridlauncher.radio.RadioActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            else -> false
        }
        if (!ok) toast(c, "هذه الشاشة قيد البناء")
        return ok
    }

    fun toast(c: Context, msg: String) = Toast.makeText(c, msg, Toast.LENGTH_SHORT).show()
}
