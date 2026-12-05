package com.uobidah.madridtv.hisn

import android.content.Context

/**
 * The one entry point the integrator wires: `HisnEntry.create(context)` returns the screen view, full size, focusable,
 * RTL. Set `onExit` to close it when BACK is pressed on the first screen. Data is bundled in assets/hisn.
 */
object HisnEntry {
    const val DATA_ASSET = "hisn/hisn_almuslim.json"

    fun loadBook(context: Context): HisnBook =
        HisnParser.parse(context.assets.open(DATA_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() })

    fun create(context: Context, store: HisnStore = PrefsHisnStore(context)): HisnScreen =
        HisnScreen(context, HisnController(loadBook(context), store))
}
