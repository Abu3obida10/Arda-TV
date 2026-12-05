package com.uobidah.madridtv.quran

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/** What the screen asks the player to play. [photoUri] stays null until a licensed photo source exists. */
data class PlayRequest(
    val reciterId: Int, val reciterName: String, val moshafId: Int, val moshafName: String,
    val surahNumber: Int, val surahName: String, val audioUrl: String, val photoUri: String? = null
)

enum class PlayStatus { STOPPED, PLAYING, PAUSED }

/** [request] is the item that is current now (it changes when the queue moves on). */
data class PlayerState(
    val status: PlayStatus = PlayStatus.STOPPED, val request: PlayRequest? = null,
    val positionMs: Long = 0, val durationMs: Long = 0, val speed: Float = 1f, val repeat: Boolean = false
)

/**
 * The seam between this screen and whatever plays audio. The screen only calls these methods and reads [state];
 * the integrator can replace [Media3QuranPlayer] with a shared service without touching a view.
 * All calls are made on the main thread. [onState] fires on every change except position, which the view reads by polling [state].
 */
interface QuranPlayer {
    val state: PlayerState
    var onState: (() -> Unit)?
    /** Plays [request]; [queue] (which contains it) is what next and previous move through. */
    fun play(request: PlayRequest, queue: List<PlayRequest> = listOf(request))
    fun toggle()
    fun next()
    fun prev()
    fun seekBy(ms: Long)
    fun setSpeed(speed: Float)
    fun setRepeat(on: Boolean)
    fun release()
}

class Media3QuranPlayer(context: Context) : QuranPlayer {
    private val exo = ExoPlayer.Builder(context.applicationContext).build()
    private var queue: List<PlayRequest> = emptyList()
    override var onState: (() -> Unit)? = null
    private var wantRepeat = false

    init {
        exo.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) { onState?.invoke() }
        })
    }

    override val state: PlayerState get() {
        val req = queue.getOrNull(exo.currentMediaItemIndex)
        val st = when {
            req == null || exo.playbackState == Player.STATE_IDLE || exo.playbackState == Player.STATE_ENDED && !exo.hasNextMediaItem() && !wantRepeat -> PlayStatus.STOPPED
            exo.playWhenReady && exo.playbackState != Player.STATE_ENDED -> PlayStatus.PLAYING
            else -> PlayStatus.PAUSED
        }
        val dur = if (exo.duration < 0) 0L else exo.duration
        return PlayerState(st, req, exo.currentPosition.coerceAtLeast(0), dur, exo.playbackParameters.speed, wantRepeat)
    }

    override fun play(request: PlayRequest, queue: List<PlayRequest>) {
        this.queue = queue
        val start = queue.indexOf(request).coerceAtLeast(0)
        exo.setMediaItems(queue.map { MediaItem.fromUri(it.audioUrl) }, start, 0L)
        exo.prepare(); exo.playWhenReady = true
        onState?.invoke()
    }

    override fun toggle() {
        if (queue.isEmpty()) return
        if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(0, 0L)
        exo.playWhenReady = !exo.playWhenReady
        onState?.invoke()
    }
    override fun next() { if (exo.hasNextMediaItem()) exo.seekToNextMediaItem() }
    override fun prev() { exo.seekToPreviousMediaItem() }
    override fun seekBy(ms: Long) {
        val d = if (exo.duration < 0) Long.MAX_VALUE else exo.duration
        exo.seekTo((exo.currentPosition + ms).coerceIn(0L, d))
    }
    override fun setSpeed(speed: Float) { exo.playbackParameters = PlaybackParameters(speed); onState?.invoke() }
    override fun setRepeat(on: Boolean) { wantRepeat = on; exo.repeatMode = if (on) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF; onState?.invoke() }
    override fun release() { exo.release(); queue = emptyList() }
}

/** Reciter portraits. There is no licensed source yet, so [NoPhotos] is the default and every card shows the initials placeholder. */
interface ReciterPhotos {
    fun photo(reciterId: Int): android.graphics.Bitmap?
}
object NoPhotos : ReciterPhotos { override fun photo(reciterId: Int): android.graphics.Bitmap? = null }
