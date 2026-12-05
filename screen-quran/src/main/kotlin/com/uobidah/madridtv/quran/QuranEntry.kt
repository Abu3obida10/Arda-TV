package com.uobidah.madridtv.quran

import android.content.Context

/**
 * The one entry point the integrator wires: `QuranEntry.create(context)` returns the screen view, full size, focusable, RTL.
 * Set `onExit` to close it when BACK is pressed on the surah list. Audio goes through [QuranPlayer]; the default is Media3
 * inside this module, and a shared service can be passed in later. Call [release] when the screen is dropped.
 */
object QuranEntry {
    const val SURAH_ASSET = "quran/suwar.json"
    const val RECITER_ASSET = "quran/reciters.json"

    fun loadData(context: Context): QuranData {
        fun read(p: String) = context.assets.open(p).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return QuranParser.parse(read(SURAH_ASSET), read(RECITER_ASSET))
    }

    fun create(
        context: Context,
        player: QuranPlayer = Media3QuranPlayer(context),
        store: QuranStore = PrefsQuranStore(context),
        photos: ReciterPhotos = NoPhotos
    ): QuranScreen = QuranScreen(context, QuranController(loadData(context), store, player), photos)

    fun release(screen: QuranScreen) = screen.controller.stopAndRelease()
}
