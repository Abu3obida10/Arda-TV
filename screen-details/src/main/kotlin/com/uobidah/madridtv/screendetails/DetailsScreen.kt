package com.uobidah.madridtv.screendetails

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.MatchDetails
import java.util.TimeZone

/**
 * The one class the host needs for the MATCH_DETAILS destination.
 *
 * Host contract:
 *  1. The host has a [MatchCard] (carried whole, not just its key). A key with no card opens nothing: do not construct this.
 *  2. `DetailsScreen(context, images, zone)` then `open(card)`: draws the loading state at once.
 *  3. When the fetch ends, `show(result)` with the `DataResult<MatchDetails>`. Call it again for a refreshed result.
 *  4. BACK: set [onExit]; the screen consumes BACK and calls it. [handleBack] does the same for a host that routes BACK itself.
 *  5. `focusFirst()` once attached, so the remote lands on a tab chip.
 */
class DetailsScreen(
    context: Context,
    private val images: DetailsImages = DetailsImages.None,
    private val zone: TimeZone = TimeZone.getTimeZone("Africa/Cairo"),
    /** Where the team block gets team_stats.json. The default fetches it bounded and cached; a test passes its own. */
    private val statsSource: TeamStatsSource = HttpTeamStatsSource()
) : FrameLayout(context) {
    val details = DetailsView(context)
    /** Called when the user leaves with BACK. */
    var onExit: (() -> Unit)? = null
    private var card: MatchCard? = null
    /** team_stats.json for the match on screen, null until it arrives or when the file has no entry for it. */
    private var season: TeamStatsMatch? = null
    /** The last result drawn, so the team block can be added to the page without fetching the match again. */
    private var lastResult: DataResult<MatchDetails>? = null
    private var lastStatsAsOfMs: Long? = null

    init { addView(details, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) }

    /** Shows the header and the loading placeholders for [card] straight away, and asks for that fixture's team block. */
    fun open(card: MatchCard) {
        this.card = card
        season = null
        lastResult = null
        lastStatsAsOfMs = null
        details.bind(DetailsModel.loading(card), images)
        // Joined on the card's exact match_key, with the ys id as the second key: the same key the cards and match_live use.
        statsSource.load(card.matchKey, card.live?.ysMatchId) { s ->
            val current = this@DetailsScreen.card
            if (current == null || current.matchKey != card.matchKey) return@load
            season = s
            redraw()
        }
    }

    /** Rebuilds the page from the result it already holds, now that the team block has arrived (or has not). */
    private fun redraw(nowMs: Long = System.currentTimeMillis()) {
        val c = card ?: return
        val r = lastResult ?: return
        details.bind(DetailsModel.build(c, r, zone, lastStatsAsOfMs, nowMs, season), images)
    }

    /** Draws the fetched result for the card given to [open]. Does nothing before [open]. */
    fun show(result: DataResult<MatchDetails>, statsAsOfMs: Long? = null, nowMs: Long = System.currentTimeMillis()) {
        val c = card ?: return
        lastResult = result
        lastStatsAsOfMs = statsAsOfMs
        details.bind(DetailsModel.build(c, result, zone, statsAsOfMs, nowMs, season), images)
    }

    /**
     * The live lane: the same page, redrawn with a fresher card. The score and the minute come from the card, so the page
     * is rebuilt from the result it already holds and nothing else on it is read again.
     */
    fun refreshCard(card: MatchCard, result: DataResult<MatchDetails>, statsAsOfMs: Long? = null, nowMs: Long = System.currentTimeMillis()) {
        this.card = card
        lastResult = result
        lastStatsAsOfMs = statsAsOfMs
        details.bind(DetailsModel.build(card, result, zone, statsAsOfMs, nowMs, season), images)
    }

    /** Leaves the screen: true when [onExit] was set and has been called. */
    fun handleBack(): Boolean { val f = onExit ?: return false; f(); return true }

    fun focusFirst(): Boolean = firstFocusable(details)?.requestFocus() ?: false

    private fun firstFocusable(v: View): View? {
        if (v.isFocusable && v.visibility == View.VISIBLE) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) firstFocusable(v.getChildAt(i))?.let { return it }
        return null
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && onExit != null) {
            if (event.action == KeyEvent.ACTION_UP) handleBack()
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
