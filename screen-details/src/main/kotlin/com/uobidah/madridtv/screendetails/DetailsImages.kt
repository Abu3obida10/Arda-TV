package com.uobidah.madridtv.screendetails

import android.graphics.drawable.Drawable
import com.uobidah.madridtv.contracts.Side

/**
 * Where the page gets its pictures. Both calls answer from what is already loaded: a null means there is no
 * picture, and the page then draws nothing in that place (never a placeholder). The host calls
 * [DetailsView.bind] again when a picture arrives late.
 */
interface DetailsImages {
    /** The club crest of one side of the fixture. */
    fun crest(side: Side, header: HeaderUi): Drawable?

    /**
     * The scorer's photo. [imageUrl] is the scorer image exactly as published; this is only called when the feed
     * gave one, so a goal without it never reaches the host and draws no circle.
     */
    fun playerPhoto(playerId: String?, playerName: String, imageUrl: String): Drawable?

    object None : DetailsImages {
        override fun crest(side: Side, header: HeaderUi): Drawable? = null
        override fun playerPhoto(playerId: String?, playerName: String, imageUrl: String): Drawable? = null
    }
}
