package com.uobidah.madridtv

import android.app.Activity
import android.view.View
import android.widget.FrameLayout
import com.uobidah.madridtv.browserplayer.BrowserPlayerHost
import com.uobidah.madridtv.browserplayer.BrowserPlayerView
import com.uobidah.madridtv.browserplayer.DecoderBudget
import com.uobidah.madridtv.browserplayer.PlayerDisplay
import com.uobidah.madridtv.browserplayer.StreamEntry
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * The player's home in the app: one [BrowserPlayerView] over the whole launcher, opened from the side menu.
 *
 * It lives above the router's container rather than inside it, because a player that BACK shrinks to a corner tile has
 * to outlive the screen that opened it. The router's destination is only the backdrop the player is drawn over.
 *
 * The host answers three things the module cannot know: where a saved stream goes, what the app can offer when the
 * viewer asks for one, and what to show when the player changes size.
 */
class LauncherPlayer(
    private val activity: Activity,
    private val wrap: FrameLayout,
    /** Called when the player hands the screen back to the launcher and keeps playing in the corner. */
    private val onBackToLauncher: () -> Unit,
) : BrowserPlayerHost {

    private val overlay = FrameLayout(activity)
    val view = BrowserPlayerView(activity, this)
    private val library = StreamLibrary(activity)

    var isShowing: Boolean = false
        private set

    /** True while the stream is a corner tile over the launcher: the launcher owns the keys then. */
    val isTileShowing: Boolean get() = isShowing && view.display == PlayerDisplay.TILE

    init {
        overlay.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        overlay.visibility = View.GONE
        wrap.addView(overlay, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        // What the box can decode, asked once, before anything promises him a second pane.
        view.setDecoderBudget(DecoderBudget.query())
    }

    /** Opens the player full screen, on [url] when one is given and on its own stream list otherwise. */
    fun open(url: String?) {
        overlay.visibility = View.VISIBLE
        isShowing = true
        view.setInteractive(true)
        view.setDisplay(PlayerDisplay.FULL)
        view.requestFocus()
        if (url != null) view.openStream(url) else view.showPicker()
    }

    /** BACK while the stream is a tile: the tile is the thing on screen, so BACK closes it. */
    fun close() {
        view.release()
        overlay.visibility = View.GONE
        isShowing = false
    }

    /** The activity is going away for good. */
    fun release() = view.release()

    // ---- BrowserPlayerHost --------------------------------------------------------------------------------------

    override fun onExit() {
        // The module only calls this from the tile: the stream stays alive and the launcher comes back.
        if (view.display == PlayerDisplay.TILE) {
            view.setInteractive(false)
            onBackToLauncher()
        } else {
            close()
        }
    }

    override fun onDisplayChanged(display: PlayerDisplay) {
        when (display) {
            PlayerDisplay.FULL -> {
                overlay.visibility = View.VISIBLE
                view.setInteractive(true)
                view.requestFocus()
            }
            PlayerDisplay.WINDOW -> {
                overlay.visibility = View.VISIBLE
                view.setInteractive(true)
            }
            PlayerDisplay.TILE -> {
                // A tile is a picture over the launcher: it holds no focus, so the remote drives the home again.
                view.setInteractive(false)
                onBackToLauncher()
            }
        }
    }

    override fun onSave(title: String, url: String) {
        library.add(title, url)
    }

    override fun library(): List<StreamEntry> = library.read()
}

/**
 * The streams the app can hand the player, kept in one small JSON file on the device.
 *
 * It is filled by the player's own Save control, so a stream the viewer finds in a page is still there next time. It is
 * not a catalogue: nothing here is fetched, guessed or invented.
 */
class StreamLibrary(activity: Activity) {

    private val file = File(activity.filesDir, "streams.json")

    fun read(): List<StreamEntry> {
        if (!file.isFile) return emptyList()
        val text = runCatching { file.readText() }.getOrNull() ?: return emptyList()
        val array = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        val out = ArrayList<StreamEntry>()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val url = o.optString("url", "")
            if (url.isBlank()) continue
            out += StreamEntry(o.optString("name", url), url)
        }
        return out
    }

    fun add(name: String, url: String) {
        val current = read()
        if (current.any { it.url == url }) return
        val array = JSONArray()
        for (e in current + StreamEntry(name, url)) {
            array.put(JSONObject().put("name", e.name).put("url", e.url))
        }
        runCatching { file.writeText(array.toString()) }
    }
}
