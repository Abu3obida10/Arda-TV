package com.uobidah.madridlauncher.ui

import android.content.Context
import android.content.Intent

/**
 * The one door a URL goes through.
 *
 * Any link in the app, wherever it comes from, opens the in-app browser screen.
 * Nothing here starts an external browser, a custom tab or a chooser: the
 * scheme is checked here, and anything that is not http or https is refused
 * rather than handed to another app.
 */
object LinkRouter {

    fun open(context: Context, url: String?): Boolean {
        val target = url?.trim().orEmpty()
        if (target.isEmpty()) return false
        val lower = target.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        val intent = Intent(context, BrowserActivity::class.java)
            .putExtra(BrowserActivity.EXTRA_URL, target)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
