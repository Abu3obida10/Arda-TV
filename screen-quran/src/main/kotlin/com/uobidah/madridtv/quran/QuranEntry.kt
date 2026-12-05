package com.uobidah.madridtv.quran

import android.content.Context
import android.util.Log
import android.view.View

/** The asset that could not be read and why, so a failure on a TV can be photographed and diagnosed in one shot. */
class QuranDataException(val asset: String, cause: Throwable) : Exception(cause)

/**
 * The one entry point the integrator wires: `QuranEntry.create(context)` returns the screen view, full size, focusable, RTL.
 * Set `onExit` to close it when BACK is pressed on the surah list. Audio goes through [QuranPlayer]; the default is a player
 * built on the first play, not in this factory, so a 1 GB box is not asked for an ExoPlayer before anything wants to play.
 * Call [release] when the screen is dropped.
 */
object QuranEntry {
    const val SURAH_ASSET = "quran/suwar.json"
    const val RECITER_ASSET = "quran/reciters.json"

    /** Reads and parses the bundled data. Throws [QuranDataException] naming the file, so the caller can say which one. */
    fun loadData(
        context: Context,
        surahAsset: String = SURAH_ASSET,
        reciterAsset: String = RECITER_ASSET
    ): QuranData {
        fun read(p: String) = context.assets.open(p).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val suwar = try { read(surahAsset) } catch (t: Throwable) { throw QuranDataException(surahAsset, t) }
        val reciters = try { read(reciterAsset) } catch (t: Throwable) { throw QuranDataException(reciterAsset, t) }
        return try { QuranParser.parse(suwar, reciters) } catch (t: Throwable) { throw QuranDataException(reciterAsset, t) }
    }

    /**
     * The screen, or, when the data cannot be read, a view that says so. A factory that throws leaves the user with a dead
     * button and us with no evidence; this way the press always produces something he can photograph.
     */
    fun create(
        context: Context,
        player: QuranPlayer? = null,
        store: QuranStore = PrefsQuranStore(context),
        photos: ReciterPhotos = NoPhotos,
        surahAsset: String = SURAH_ASSET,
        reciterAsset: String = RECITER_ASSET
    ): View = try {
        val data = loadData(context, surahAsset, reciterAsset)
        val p = player ?: LazyQuranPlayer { Media3QuranPlayer(context) }
        QuranScreen(context, QuranController(data, store, p), photos)
    } catch (e: QuranDataException) {
        Log.e("QuranEntry", "cannot read ${e.asset}", e.cause)
        QuranFailureView(context, e.asset, e.cause?.javaClass?.simpleName ?: e.javaClass.simpleName)
    } catch (t: Throwable) {
        // anything else that can fail while building the screen: still a screen he can photograph, never a dead press
        Log.e("QuranEntry", "cannot build the Quran screen", t)
        QuranFailureView(context, surahAsset, t.javaClass.simpleName)
    }

    fun release(screen: View) {
        if (screen is QuranScreen) screen.controller.stopAndRelease()
    }
}

/**
 * Builds the real player on the first thing that needs it, never in the router factory. Until then the screen sees a stopped
 * player with no request, which is exactly what it sees before anyone presses play.
 */
internal class LazyQuranPlayer(private val make: () -> QuranPlayer) : QuranPlayer {
    private var real: QuranPlayer? = null
    override var onState: (() -> Unit)? = null
    private fun real(): QuranPlayer = real ?: make().also { it.onState = onState; real = it }
    override val state: PlayerState get() = real?.state ?: PlayerState()
    override fun play(request: PlayRequest, queue: List<PlayRequest>) = real().play(request, queue)
    override fun toggle() = real().toggle()
    override fun next() = real().next()
    override fun prev() = real().prev()
    override fun seekBy(ms: Long) = real().seekBy(ms)
    override fun setSpeed(speed: Float) = real().setSpeed(speed)
    override fun setRepeat(on: Boolean) = real().setRepeat(on)
    override fun release() { real?.release() }
}
