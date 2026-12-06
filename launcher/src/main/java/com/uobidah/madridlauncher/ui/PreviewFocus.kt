package com.uobidah.madridlauncher.ui

/**
 * Render harness only. Forces one home card into its focused state so a
 * screenshot shows the same state as the approved design render. The app never
 * sets this; it stays null and the remote drives focus.
 */
object PreviewFocus {
    var cardIndex: Int? = null
}
