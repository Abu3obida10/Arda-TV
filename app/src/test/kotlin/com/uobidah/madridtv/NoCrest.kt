package com.uobidah.madridtv

import android.graphics.drawable.Drawable
import com.uobidah.madridtv.screenhome.CrestArt

/**
 * A crest source that has nothing. For the app tests whose subject is not the crest: the home host now demands a source
 * rather than defaulting to one, so a test that does not care says so here instead of leaving the argument out.
 */
object NoCrest : CrestArt {
    override fun crest(teamKey: String): Drawable? = null
}
