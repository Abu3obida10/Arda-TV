package com.uobidah.madridtv.iptvsubscription

import android.content.Context

/**
 * The module's single entry point. The shell calls [create], gets the screen and the controller, and never touches
 * the classes behind them. Everything the module needs from the app arrives in [IptvHost]: nothing here opens a
 * socket, reads a keystore or writes a file by itself.
 *
 * From the app:
 *
 *   val sub = IptvSubscription.create(host, context)
 *   sub.screen.onClose = { leave() }                       // BACK at the root of the screen
 *   sub.screen.onOpenSource = { id -> openChannels(id) }   // a saved source was chosen
 *   sub.screen.onPasteFromPhone = { ... }                  // optional: the host's QR pairing calls screen.paste(text)
 *   container.addView(sub.screen.view)
 *   sub.start()
 *   ...
 *   sub.stop()
 */
object IptvSubscription {

    fun create(host: IptvHost, context: Context): Subscription {
        val store = SourceStore(host.store, host.secrets)
        // Every read this module makes goes through the cleartext rule, so the app's port is never asked for a host
        // he has not either saved or just typed.
        val http = GuardedHttpPort(host.http) { store.list().map { it.address }.toSet() }
        val playlists = PlaylistReader(http)
        val panels = XtreamClient(http)
        lateinit var controller: SubscriptionController
        val screen = IptvScreen(context)
        controller = SubscriptionController(host, store, playlists, panels) { stage -> screen.render(stage) }
        controller.onEnter = { http.enter(it) }
        screen.attach(controller)
        return Subscription(controller, screen)
    }

    class Subscription(val controller: SubscriptionController, val screen: IptvScreen) {
        /** Called when the screen comes to the front: it re-reads the saved sources and returns to idle. */
        fun start() = screen.start()
        /** Called when the screen leaves: in-flight answers are ignored from here on. */
        fun stop() = screen.stop()
    }
}

/**
 * Where a paste can also come from: the phone. The module does not own pairing; the host draws the code and hands
 * the text it receives to [IptvScreen.paste]. Null means the host has no pairing, and the screen says so by not
 * offering it.
 */
interface PairingPort {
    /** Starts pairing and calls back with whatever the phone sends. */
    fun start(onText: (String) -> Unit)
    fun stop()
}
