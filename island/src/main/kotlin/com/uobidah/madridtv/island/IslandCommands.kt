package com.uobidah.madridtv.island

/**
 * What the island may ask of the player, and the whole of what it can do to it.
 *
 * The island holds no playback state and depends on no module: whoever feeds [PlaybackSnapshot] implements this and
 * does the work, so a press is a request and the next snapshot is what changes the card. That keeps one owner of the
 * play/pause state, the player itself, and means the island can never show a paused pill while the sound plays on.
 *
 * A host that has wired nothing keeps [NONE]: every press on the card is then a no-op, which is the behaviour before
 * this card existed, rather than a crash or a control that looks live and does nothing.
 */
interface IslandCommands {
    /** The open button: the full player, on the sound the card is showing. */
    fun openPlayer()

    /** The stop button: stop the sound. */
    fun stopPlayback()

    /** A press on the card itself: play if it is stopped, pause if it is playing. */
    fun togglePlayback()

    companion object {
        val NONE: IslandCommands = object : IslandCommands {
            override fun openPlayer() {}
            override fun stopPlayback() {}
            override fun togglePlayback() {}
        }
    }
}
