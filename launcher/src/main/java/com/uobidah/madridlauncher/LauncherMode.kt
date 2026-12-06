package com.uobidah.madridlauncher

/**
 * The single seam that the open product question turns on:
 *
 *  - REPLACEMENT_HOME: this app becomes the TV home screen and carries the
 *    matches inside it. The match panel is real content owned by this app.
 *  - COMPANION_APP: the old Madrid TV app stays the home screen and this app
 *    is a separate launcher beside it. The match panel becomes a hand-off
 *    tile that opens the old app, and this app never becomes Home by default.
 *
 * Everything else in the shell (top bar, app grid, channels row, verse bar,
 * ticker) is identical in both modes.
 */
enum class LauncherMode {
    REPLACEMENT_HOME,
    COMPANION_APP,
}

object LauncherConfig {
    /** Flip this one value when the user answers; nothing else in the shell changes. */
    val mode: LauncherMode = LauncherMode.REPLACEMENT_HOME

    /** Package of the existing Madrid TV app, used only in COMPANION_APP mode. */
    const val LEGACY_APP_PACKAGE: String = "com.uobidah.launcher"
}
