package com.uobidah.madridtv

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.TvStage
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
        fun openSettings()
        fun openHisn()
        fun openIptv()
        fun openMenu()
        /** A dock tile: the installed app it stands for. */
        fun openApp(tile: com.uobidah.madridtv.screenhome.DockTile)
        /** The all-apps button. */
        fun openAllApps()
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

    /** [loaded] is null when the read itself failed: the home then draws its own absent state. */
    fun bind(loaded: HomeLoader.Loaded?) {
        // The bar draws a control only when the app gives it a handler, so these are set before the model check:
        // a failed read must still leave a working bar rather than a blank one.
        home.onSettings = { host.openSettings() }
        home.onMenu = { host.openMenu() }
        // The dock's actions are handed to the view, which attaches them where it draws each tile, so a rebuild on a size
        // change re-wires itself instead of leaving the new tiles dead.
        home.onApp = { tile -> host.openApp(tile) }
        home.onAllApps = { host.openAllApps() }
        val model: HomeModel = loaded?.model ?: return
        home.bind(model, HomeSkins.of(DEFAULT_HOME_STYLE)) { keys -> crests.crestForCard(keys) }
        home.cardViews.forEachIndexed { i, v ->
            val key = model.cards.getOrNull(i)?.matchKey
            v.isClickable = true
            v.setOnClickListener { host.openMatch(key) }
        }
        // The bottom row carries apps only now: everything that is not an app lives in the side menu.
        // The three-lines chip is the only way the menu opens.
        // The bar's menu chip is wired where it is drawn: the module names the inner frame and gives the focusable
        // frame the press, the same shape as the settings chip beside it. Copying the name onto the frame as well left
        // two views called the menu, so a lookup by name found the frame and reported the chip as unreachable.
        // Every control on the row is wired to what it shows: a tile opens its own app, the add tile picks an app to
        // pin, the all-apps button opens the full list. Nothing here is dead, and no index is assumed.

        val s = loaded.island
        island.bind(s)
        island.visibility = if (s == null) GONE else VISIBLE
    }

    /**
     * The clock's second hand. Only the texts the clock decides move: the cards, the dock and the focus order are left
     * exactly as they are, so a tick can never take the D-pad off what he was on.
     */
    fun tick(m: HomeModel) { home.tickCountdown(m) }

    /** The first focusable card, so the D-pad starts on the content and not on the bar. */
    fun firstFocus(): View? = home.cardViews.firstOrNull()
}
