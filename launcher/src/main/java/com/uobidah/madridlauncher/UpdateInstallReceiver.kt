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
