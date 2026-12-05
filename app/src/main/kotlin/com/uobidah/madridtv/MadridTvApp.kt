package com.uobidah.madridtv

import android.app.Application
import com.uobidah.madridtv.diag.CrashGuard

class MadridTvApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Before any screen exists, so a crash anywhere - including the first menu press - leaves a record on disk.
        CrashGuard.install(this)
    }
}
