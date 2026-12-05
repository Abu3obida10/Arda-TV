package com.uobidah.madridtv.hisn

import android.content.Context
import android.util.Log
import android.view.View

/**
 * The one entry point the integrator wires: `HisnEntry.create(context)` returns the screen view, full size, focusable,
 * RTL. Set `onExit` to close it when BACK is pressed on the first screen. Data is bundled in assets/hisn.
 */
object HisnEntry {
    const val DATA_ASSET = "hisn/hisn_almuslim.json"

    fun loadBook(context: Context): HisnBook =
        HisnParser.parse(context.assets.open(DATA_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() })

    /**
     * The screen, or, when it cannot be built or its data cannot be read, a view that says so with the asset and failure
     * type at the foot. A factory that throws leaves a dead press and no evidence.
     */
    fun create(context: Context, store: HisnStore = PrefsHisnStore(context)): View = try {
        HisnScreen(context, HisnController(loadBook(context), store))
    } catch (t: Throwable) {
        Log.e("HisnEntry", "cannot build the Hisn screen", t)
        HisnFailureView(context, DATA_ASSET, t.javaClass.simpleName)
    }
}
