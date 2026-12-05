package com.uobidah.madridtv

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.TvStage
import com.uobidah.madridtv.island.IslandCommands
import com.uobidah.madridtv.island.IslandSize
import com.uobidah.madridtv.island.IslandState
import com.uobidah.madridtv.island.IslandView
import com.uobidah.madridtv.screenhome.DEFAULT_HOME_STYLE
import com.uobidah.madridtv.screenhome.HomeModel
import com.uobidah.madridtv.screenhome.HomeScreenView
import com.uobidah.madridtv.screenhome.HomeSkins

/**
 * The home as the app shows it: the module's home view on the kit's fixed stage, with the island strip over the bar's
 * empty middle. The stage scales the 1280x720 dp design to whatever window the device gives us, so the TV and a phone
 * take the same path.
 *
 * The home view leaves clicks to its host: a card opens that match, and nothing else is routed yet.
 */
class HomeHost(
    context: Context,
    private val host: Host,
    /** Where a club's crest comes from. Required, so a home can never be built with no crest source behind it. */
    private val crests: com.uobidah.madridtv.screenhome.CrestArt
) : FrameLayout(context) {

    interface Host {
        fun openMatch(matchKey: String?)
        /** The favourite-team picker: the way to fill a held place on the home. */
        fun openFavourites()
        fun openSettings()
        fun openHisn()
        fun openIptv()
        fun openMenu()
        /** The radio screen. */
        fun openRadio()
        /** One HDMI port: the app decides how it is opened. */
        fun openHdmi(port: Int)
        /** True when [port] has a real input or an inputs app behind it, so a chip for it is not dead. */
        fun canSwitchInput(port: Int): Boolean
        /** A dock tile: the installed app it stands for. */
        fun openApp(tile: com.uobidah.madridtv.screenhome.DockTile)
        /** The all-apps button. */
        fun openAllApps()
    }

    /**
     * The HDMI ports that have something behind them, as a value. Computed once at activity start and again on resume,
     * never asked of the system from inside a layout: enumerating inputs during build() would put PackageManager work in
     * the draw path on a one-gigabyte box, which is the stutter he would call the app feeling heavy.
     */
    private var livePorts: Set<Int> = emptySet()

    /** Hands the view the ports that are really live. A change rebuilds the bar; an unchanged set does nothing. */
    fun setLivePorts(ports: Set<Int>) {
        if (ports == livePorts) return
        livePorts = ports
        // A rebind re-wires the bar with the new set; before the first bind there is nothing to rebuild and the next
        // bind picks the set up.
        if (bound != null) bind(bound)
    }

    /** What the home was last bound with, so a changed port set can rebuild the bar without a second read. */
    private var bound: HomeLoader.Loaded? = null

    /**
     * The island as it is right now. The loaded model carries the island of its read; the sound playing is not in any
     * read, so the host is asked for the island again on every bind and on every tick of the second hand.
     */
    var islandState: (() -> IslandState?)? = null

    /** What the island's card may ask of the player. Wired by the activity; a host with nothing wired keeps a dead card. */
    fun setIslandCommands(c: IslandCommands) { island.commands = c }

    /**
     * Puts an island state on screen, with what its card can do and the D-pad's way to it. The island is a focus stop only
     * while there is sound to act on, so a launcher with no audio keeps exactly the focus order it had before the card.
     */
    fun showIsland(s: IslandState?) {
        island.bind(s)
        island.visibility = if (s == null) GONE else VISIBLE
        val audio = s is IslandState.Audio
        island.isFocusable = audio
        island.isClickable = audio
        // The sound stopped while he was on the card: the press goes back to the content rather than to nothing.
        if (!audio && island.hasFocus()) firstFocus()?.requestFocus()
    }

    private val stage = TvStage(context)
    private val home = HomeScreenView(context)
    private val island = IslandView(context, IslandSize.DEFAULT)

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        setBackgroundColor(Palette.bgDeep)
        stage.setContent(home)
        addView(stage, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        island.visibility = GONE
        island.isFocusable = false
        island.isClickable = false
        addView(island, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
    }

    /** The theme changed: the island reads its colours when it draws, so it is asked to draw again. */
    fun repaintIsland() = island.repaint()

    /** [loaded] is null when the read itself failed: the home then draws its own absent state. */
    fun bind(loaded: HomeLoader.Loaded?) {
        bound = loaded
        // The bar draws a control only when the app gives it a handler, so these are set before the model check:
        // a failed read must still leave a working bar rather than a blank one.
        home.onSettings = { host.openSettings() }
        home.onMenu = { host.openMenu() }
        home.onRadio = { host.openRadio() }
        // An input chip is drawn only for a port this device can switch to. A port it cannot honour is not declared:
        // a chip that presses and changes nothing is worse than no chip, and the home must not claim a control the set
        // cannot keep. A port the TV cannot answer for at all is still offered - that press reports its own failure.
        home.onHdmi = { port -> host.openHdmi(port) }
        home.canSwitchInput = { port -> host.canSwitchInput(port) }
        // The dock's actions are handed to the view, which attaches them where it draws each tile, so a rebuild on a size
        // change re-wires itself instead of leaving the new tiles dead.
        home.onApp = { tile -> host.openApp(tile) }
        home.onAllApps = { host.openAllApps() }
        val model: HomeModel = loaded?.model ?: return
        // The cover the settings screen stored. Read here, before the bind, so the cards are drawn in it from the first
        // frame rather than after a rebuild.
        com.uobidah.madridtv.screenhome.CoverStyle.style = coverNow()
        boundCover = com.uobidah.madridtv.screenhome.CoverStyle.style
        home.bind(model, HomeSkins.of(DEFAULT_HOME_STYLE)) { keys -> crests.crestForCard(keys) }
        boundKeys = model.cards.map { it.matchKey }
        home.cardViews.forEachIndexed { i, v ->
            val key = model.cards.getOrNull(i)?.matchKey
            v.isClickable = true
            // A held place names no match, so pressing it opens the favourite-team picker instead: the column is then a
            // way to add the club whose place it holds, not a tile that takes the focus ring and does nothing. A dead
            // control on the home is worse than an empty column, because an empty column is honest.
            v.setOnClickListener { if (key == null) host.openFavourites() else host.openMatch(key) }
        }
        // The bottom row carries apps only now: everything that is not an app lives in the side menu.
        // The three-lines chip is the only way the menu opens.
        // The bar's menu chip is wired where it is drawn: the module names the inner frame and gives the focusable
        // frame the press, the same shape as the settings chip beside it. Copying the name onto the frame as well left
        // two views called the menu, so a lookup by name found the frame and reported the chip as unreachable.
        // Every control on the row is wired to what it shows: a tile opens its own app, the add tile picks an app to
        // pin, the all-apps button opens the full list. Nothing here is dead, and no index is assumed.

        val s = islandState?.invoke() ?: loaded.island
        showIsland(s)
    }

    /** The card keys of the model last laid out, in order: what tells a score change from a new card set. */
    private var boundKeys: List<String?> = emptyList()
    private var boundCover: String? = null

    /**
     * A live read. When the card set has not changed this updates the cards in place and touches nothing else, so a
     * read every three seconds cannot rebuild the home under the D-pad. It falls back to a full bind when the set has
     * changed, which is the only time a card view has to be created or thrown away. Returns true when it bound.
     */
    fun refreshLive(loaded: HomeLoader.Loaded?): Boolean {
        val model = loaded?.model ?: return false
        val keys = model.cards.map { it.matchKey }
        // A cover chosen in the settings screen is drawn by a full bind: the cheap path below only refreshes the cards it
        // already has, and it would keep drawing the old cover until the next cold start.
        if (coverNow() == boundCover && keys == boundKeys && home.cardViews.size == model.cards.size) {
            home.refreshLive(model)
            return false
        }
        bind(loaded)
        return true
    }

    /** The cover the settings screen stores, read fresh so a change reaches the cards without a restart. */
    private fun coverNow(): String =
        com.uobidah.madridtv.screensettings.Settings(com.uobidah.madridtv.screensettings.PrefsStore(context))
            .choice(com.uobidah.madridtv.screensettings.ChoiceKey.COVER).id

    /**
     * The clock's second hand. Only the texts the clock decides move: the cards, the dock and the focus order are left
     * exactly as they are, so a tick can never take the D-pad off what he was on.
     */
    fun tick(m: HomeModel) { home.tickCountdown(m) }

    /** The first focusable card, so the D-pad starts on the content and not on the bar. */
    fun firstFocus(): View? = home.cardViews.firstOrNull()
}
