package com.uobidah.madridtv.browserplayer

/** Split view has one sound: the pane the viewer controls. Pure logic, JVM-testable. */
object AudioFocus {
    fun mutedFor(index: Int, active: Int): Boolean = index != active
}
