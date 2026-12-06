package com.uobidah.madridtv.screensearch

import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout

/**
 * The one way into the search: [SearchEntry.create] gives the host a view it can put in its container, and three calls
 * it already knows how to make - [loading] before its read lands, [bind] when it does, and [handleBack] on the remote's
 * back key. Nothing else about this module has to be known to wire it.
 *
 *     val search = SearchEntry.create(context, listener)          // listener: open match / app / setting, or exit
 *     router.register(Dest.SEARCH) { search }
 *     search.loading()
 *     Thread { search.bind(SearchData(...)) }.start()
 */
class SearchHost(
    context: Context,
    private val screen: SearchScreen
) : FrameLayout(context) {

    private val stage = SearchStage(context)

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        setBackgroundColor(com.uobidah.madridtv.designkit.Palette.bgDeep)
        stage.setContent(screen)
        addView(stage, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    /** The screen itself, for a host that wants to read its state. */
    val view: SearchScreen get() = screen

    fun loading() = screen.loading()

    fun bind(data: SearchData) = screen.bind(data)

    /** Returns false when the search has nothing left to undo and the host should leave the destination. */
    fun handleBack(): Boolean = screen.handleBack()
}

/** The entry point the top bar's search button calls. One factory, one optional initial query. */
object SearchEntry {

    /**
     * @param initialQuery what the search starts on. Empty is the normal case: the screen opens on his clubs and the next
     * matches, so the common search needs no typing at all.
     * @param memory where recent searches are kept. Null in a harness; the device store otherwise.
     * @param art the host's real club crests and app icons. Null draws no art at all, never a placeholder.
     */
    fun create(
        context: Context,
        listener: SearchScreen.Listener,
        initialQuery: String = "",
        memory: SearchMemory? = null,
        art: SearchArt? = null
    ): SearchHost {
        val store = memory ?: PrefsSearchMemory(context)
        val screen = SearchScreen(context, listener, initialQuery, store, art = art)
        screen.loading()
        return SearchHost(context, screen)
    }
}
