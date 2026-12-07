package com.uobidah.madridlauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import com.uobidah.madridlauncher.data.Diagnostics

/** The system installer reports back here, so a refused install is a recorded fact. */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val version = intent.getStringExtra(EXTRA_VERSION) ?: "?"
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            // The platform does not open its own confirmation screen. It hands the
            // app an intent and the app has to launch it, or the session sits
            // pending forever and the user sees nothing. This is the one tap.
            @Suppress("DEPRECATION")
            val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val launched = runCatching { context.startActivity(confirm) }
                if (launched.isFailure) {
                    // One event, one line: a launch that failed is a failure and
                    // nothing else.
                    Diagnostics.failure(
                        Diagnostics.UPDATER,
                        "confirm: " + (launched.exceptionOrNull()?.message ?: "launch failed"),
                    )
                    return
                }
                Diagnostics.success(Diagnostics.UPDATER, version = "waiting for the user's confirmation")
            } else {
                Diagnostics.failure(Diagnostics.UPDATER, "pending with no confirmation intent")
            }
            return
        }
        if (status == PackageInstaller.STATUS_SUCCESS) {
            Diagnostics.success(Diagnostics.UPDATER, version = "installed $version")
        } else {
            Diagnostics.failure(Diagnostics.UPDATER, "install status $status: ${message ?: "no message"}")
        }
    }

    companion object {
        const val EXTRA_VERSION = "arda.update.version"
    }
}
