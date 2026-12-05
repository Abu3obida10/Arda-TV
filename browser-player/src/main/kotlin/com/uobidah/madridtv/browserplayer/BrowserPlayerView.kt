package com.uobidah.madridtv.browserplayer

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.designkit.dp

/** One stream the app can hand the player. [name] is what the list shows, [url] is what plays. */
data class StreamEntry(val name: String, val url: String)

/** What the app supplies. The module never starts an Activity and never fires an external Intent. */
interface BrowserPlayerHost {
    /** The viewer left the player. Playback is the host's to keep or stop; the module only stops on [release]. */
    fun onExit()

    /** The viewer pressed Save on a pane: the app decides where the address goes. */
    fun onSave(title: String, url: String) {}

    /** The viewer pressed OK on an empty pane and the app holds no list to offer. */
    fun onPickRequested(pane: Int) {}

    /** The size changed: the app decides what shows behind a window or a tile, and where the focus goes back to. */
    fun onDisplayChanged(display: PlayerDisplay) {}

    /** Streams the app can offer the viewer, in the order it wants them listed. */
    fun library(): List<StreamEntry> = emptyList()
}

/**
 * The in-launcher stream player: one full pane or two side by side, each with its own decoder, display size on every
 * video pane, one sound at a time. Arabic, right to left; in halves pane 1 sits on the right.
 *
 * It opens full screen, which is what he asked for, and the size control walks it down to a window and to the corner
 * tile. BACK never stops the stream: it shrinks the player to the tile and hands the screen back to the launcher.
 *
 * Keys: LEFT/RIGHT move between panes, DOWN reaches the chrome, UP returns, OK plays or pauses (or asks the app for a
 * stream on an empty pane), BACK closes a menu, then leaves the chrome, then shrinks, then leaves the player.
 */
class BrowserPlayerView(
    context: Context,
    private val host: BrowserPlayerHost,
    private val engineFactory: () -> PaneEngine = { Media3PaneEngine(context) },
) : FrameLayout(context) {

    private val prefs = PlayerPrefs(context)
    private val handler = Handler(Looper.getMainLooper())
    private var stripPx = 0
    private var interactive = true

    private val chromeActions = object : PlayerChrome.Actions {
        override fun onPlayPause() { active().togglePlay() }
        // The two track icons walk the saved links; the two discs move ten seconds.
        override fun onSkipBack() = openSibling(-1)
        override fun onSkipForward() = openSibling(1)
        override fun onRewind() { active().seekBy(-SKIP_MS) }
        override fun onForward() { active().seekBy(SKIP_MS) }
        override fun onMute() { setMuted(!muted) }
        override fun onSeekTo(positionMs: Long) { active().seekTo(positionMs) }
        override fun onSubtitles() = openSubtitles()
        override fun onOptions() = openOptions()
        override fun onSplit() = cycleSplit()
        override fun onDisplay() = cycleDisplay()
        override fun onAspect() = cycleAspect()
        override fun onClose() = host.onExit()
        override fun onSwap() = swapPanes()
    }

    private val stage = StageLayout(context)
    private val panes = ArrayList<PanePlayerView>()
    private val chrome = PlayerChrome(context, chromeActions)
    private val band = SubtitleBand(context)
    private val panel = OptionsPanel(context)
    /** Shown over the picture for about a second when the surface mode changes, then it fades out of the way. */
    private val urlEntry = UrlEntryPanel(context)
    private val modeToast = TextView(context).apply {
        BrowserTheme.styleText(this, Type.TITLE)
        gravity = Gravity.CENTER
        layoutDirection = LAYOUT_DIRECTION_RTL
        setBackgroundColor(BrowserTheme.scrim)
        val p = (resources.displayMetrics.density * 16).toInt()
        setPadding(p * 2, p, p * 2, p)
        visibility = GONE
    }
    private var active = 0

    var aspect: AspectMode = prefs.aspect
        private set
    var split: SplitMode = prefs.split
        private set
    var display: PlayerDisplay = prefs.display
        private set

    /** The stream's own name, when the app has one. Absent means the bar draws no title rather than an empty slot. */
    var title: String? = null
        private set

    /**
     * One live pane until the device answers. The app sets this from [DecoderBudget.query]; the module never assumes a
     * second decoder exists.
     */
    private var budget: DecoderBudget = DecoderBudget.single()

    private val hideBar = Runnable {
        // The panel and a focused seek line hold the chrome on screen: the timer does not take it away underneath them.
        if (panel.isOpen || chrome.seekHasFocus()) { scheduleHide(); return@Runnable }
        if (!chrome.hasFocus()) {
            chrome.visibility = GONE
            placeBand()
        } else {
            scheduleHide()
        }
    }


    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        isFocusable = true
        isFocusableInTouchMode = true
        setBackgroundColor(android.graphics.Color.BLACK)
        stage.layoutDirection = LAYOUT_DIRECTION_RTL
        stage.display = display
        addView(stage, LayoutParams(-1, -1))

        addView(band, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        addView(chrome, LayoutParams(-1, -1))
        addView(modeToast, LayoutParams(-2, -2, Gravity.CENTER))
        addView(urlEntry, LayoutParams(-1, -1))
        // Typed links go straight to the player and are kept, so the picker is never empty again after one link.
        urlEntry.onPlay = { url ->
            openStream(url)
            host.onSave(url, url)
            leaveUrlEntry()
        }
        urlEntry.onClose = { leaveUrlEntry() }
        // A diagnostic panel he cannot reach from a dead pane does not exist: one press from the failure state opens it.
        panes.forEach { it.onDiagnosticsRequested = { openOptions() } }
        addView(panel, LayoutParams(-1, -1))

        buildPanes()
        applyDisplay()
        chrome.setAspectLabel(aspect)
        refreshChrome()
        scheduleHide()
    }

    // ---- host API ---------------------------------------------------------------------------------------------

    /**
     * Height in pixels of the launcher's score strip at the bottom of the screen, 0 when there is none.
     * The panes and the chrome both end above it, so nothing here ever covers the score.
     */
    fun setScoreStripHeight(px: Int) {
        stripPx = px.coerceAtLeast(0)
        (stage.layoutParams as LayoutParams).bottomMargin = stripPx
        placeChrome()
        placeBand()
        requestLayout()
    }

    /** Tells the player how many streams this box can decode. One until the app has asked the device. */
    fun setDecoderBudget(b: DecoderBudget) { budget = b }

    fun setTitle(text: String?) {
        title = text
        chrome.setTitle(text)
    }

    /** False when the player is a window or a tile over the launcher: it then holds no focus and takes no keys. */
    fun setInteractive(on: Boolean) {
        interactive = on
        isFocusable = on
        descendantFocusability = if (on) FOCUS_AFTER_DESCENDANTS else FOCUS_BLOCK_DESCENDANTS
        if (!on) {
            panel.close()
            chrome.visibility = GONE
            clearFocus()
        } else if (display == PlayerDisplay.FULL) {
            showBar()
            requestFocus()
        }
        placeBand()
    }

    /** Shows the chrome and restarts the timer. The chrome never hides while it holds focus. */
    fun showBar() {
        if (display == PlayerDisplay.TILE || !interactive) return
        chrome.visibility = VISIBLE
        placeChrome()
        placeBand()
        scheduleHide()
    }

    fun isBarShown(): Boolean = chrome.visibility == VISIBLE

    /** Harness hook: the bar's own timeout, so a test never restates a number the player owns. */
    internal fun barHideMsForTest(): Long = BAR_HIDE_MS

    private fun scheduleHide() {
        handler.removeCallbacks(hideBar)
        handler.postDelayed(hideBar, BAR_HIDE_MS)
    }

    /** Control order as read right to left: the first one sits at the right end of the bar. */
    internal fun logicalButtons(): List<Button> = chrome.buttons()

    private fun active(): PanePlayerView = panes[active]

    // ---- display size ------------------------------------------------------------------------------------------

    fun cycleDisplay() = setDisplay(display.next())

    fun setDisplay(mode: PlayerDisplay) {
        if (mode == display) return
        display = mode
        prefs.display = mode
        applyDisplay()
        host.onDisplayChanged(mode)
    }

    private fun applyDisplay() {
        stage.display = display
        // A window and a tile sit over the launcher, so what is not the picture must be see-through.
        setBackgroundColor(if (display == PlayerDisplay.FULL) android.graphics.Color.BLACK else android.graphics.Color.TRANSPARENT)
        // The window keeps its controls: it is still a player on screen. The tile is a picture and takes no keys.
        chrome.visibility = if (display != PlayerDisplay.TILE && interactive) VISIBLE else GONE
        chrome.setDisplay(display)
        placeChrome()
        placeBand()
        if (display != PlayerDisplay.TILE) {
            requestFocus()
            scheduleHide()
        } else {
            clearFocus()
        }
    }

    private fun placeChrome() {
        val lp = chrome.layoutParams as LayoutParams
        val box = stage.box(width, height)
        lp.gravity = Gravity.BOTTOM or Gravity.START
        // Full screen means full screen: the chrome runs to the frame's own edges, and its safe area comes from the
        // numbers inside applyGeometry. A dp inset here drew a black edge he rejected and did not scale with the frame.
        lp.leftMargin = if (display == PlayerDisplay.FULL) 0 else box[0] + dp(8f)
        lp.rightMargin = if (display == PlayerDisplay.FULL) 0 else (width - box[2]) + dp(8f)
        lp.bottomMargin = if (display == PlayerDisplay.FULL) 0 else (height - box[3]) + dp(8f)
        chrome.layoutParams = lp
    }

    private fun placeBand() {
        val lp = band.layoutParams as LayoutParams
        val box = stage.box(width, height)
        lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        lp.leftMargin = box[0] + dp(24f)
        lp.rightMargin = (width - box[2]) + dp(24f)
        val above = if (chrome.visibility == VISIBLE) chrome.height + dp(12f) else dp(12f)
        lp.bottomMargin = (height - box[3]) + dp(16f) + above
        band.layoutParams = lp
        band.maxWidth = (box[2] - box[0] - dp(96f)).coerceAtLeast(0)
    }

    // ---- panes ------------------------------------------------------------------------------------------------

    private fun buildPanes() {
        while (panes.size < split.slotCount) {
            val p = PanePlayerView(context, panes.size, engineFactory)
            p.setOnClickListener { focusPane(p.index) }
            p.onCues = { lines -> if (p.index == active) band.show(lines) }
            p.onState = { st ->
                if (p.index == active) {
                    lastState = st
                    chrome.setState(st)
                    // A live source hides the skips; if he was on one, the remote must not lose its place.
                    if (!panel.isOpen) chrome.restoreFocus()
                }
            }
            p.onTracks = { if (p.index == active) lastTracks = it }
            panes += p
            stage.addView(p)
        }
        while (panes.size > split.slotCount) {
            val p = panes.removeAt(panes.size - 1)
            p.stopVideo(); p.destroyPage()
            stage.removeView(p)
        }
        stage.split = split
        if (active >= panes.size) active = 0
        panes.forEachIndexed { i, p -> p.index = i }
        applyActive()
    }

    private var lastState = PlaybackState()
    private var lastTracks = PaneTracks()

    /** Plays [url] in the pane the viewer controls. A non-web address is refused, never handed to another app. */
    fun openStream(url: String) {
        val u = StreamUrl.normalize(url)
        if (!StreamUrl.allowedToLoad(u)) return
        // MP4 means "no forced type": the player sniffs .ts and extension-less addresses.
        val kind = StreamUrl.kind(u) ?: StreamKind.MP4
        // A name when the library has one, the host when it does not: never a raw address in the panel.
        val named = host.library().firstOrNull { it.url == u }?.name
        val hostName = runCatching { android.net.Uri.parse(u).host }.getOrNull()
        sourceName = named ?: hostName
        // What the bar can say without inventing anything: the stream's own name (else its host) and what the player
        // itself knows about it, which is the kind and the host. There is no competition or round here to draw on.
        setTitle(named ?: hostName ?: context.getString(R.string.bp_direct_link))
        chrome.setMeta(listOfNotNull(kind.name, hostName).joinToString(" \u00b7 "))
        active().playVideo(StreamRequest(u, kind, null, null), aspect)
        applyActive()
        requestFocus()
    }

    /** Opens a web page in the active pane. Streams the page reveals play in the same pane. */
    fun openPage(url: String) {
        val u = StreamUrl.normalize(url)
        if (!StreamUrl.allowedToLoad(u)) return
        val pane = active()
        pane.loadPage(u) { req -> pane.playVideo(req, aspect); applyActive() }
    }

    fun cycleAspect() = setAspect(aspect.next())

    /** Muted state, so the volume stop can say which it is and the engine hears about it. */
    private var muted = false
    fun setMuted(m: Boolean) {
        muted = m
        panes.forEach { it.setMuted(m) }
        chrome.setMuted(m)
    }

    /** Previous or next in the saved links: what the track icons do. Nothing happens when there is only one. */
    private fun openSibling(delta: Int) {
        val entries = host.library()
        if (entries.size < 2) return
        val currentUrl = panes.getOrNull(active)?.currentRequest()?.url
        val at = entries.indexOfFirst { it.url == currentUrl }.let { if (it < 0) 0 else it }
        val next = ((at + delta) % entries.size + entries.size) % entries.size
        openStream(entries[next].url)
    }

    /** The word for the new mode, over the picture, for about a second. Nothing else in the bar grows a word. */
    private fun showModeName(mode: AspectMode) {
        modeToast.text = context.getString(PlayerChrome.aspectName(mode))
        modeToast.visibility = VISIBLE
        modeToast.alpha = 1f
        modeToast.animate().cancel()
        modeToast.animate().alpha(0f).setDuration(300).start()
        handler.removeCallbacks(hideModeName)
        handler.postDelayed(hideModeName, 900)
    }

    private val hideModeName = Runnable { modeToast.visibility = GONE; modeToast.alpha = 1f }

    /** Harness hook: the mode name while it is on screen, empty once it has faded. */
    fun modeNameForTest(): String = if (modeToast.visibility == VISIBLE) modeToast.text.toString() else ""

    fun setAspect(mode: AspectMode) {
        aspect = mode
        prefs.aspect = mode
        panes.forEach { it.setAspectMode(mode) }
        chrome.setAspectLabel(mode)
        showModeName(mode)
    }

    /**
     * The split control. A box that reports one decoder is told the truth instead of being handed a second pane it
     * cannot decode.
     */
    fun cycleSplit() {
        if (split == SplitMode.FULL && !budget.canSplitLive) {
            openNote(context.getString(R.string.bp_one_decoder))
            return
        }
        setSplit(split.next())
    }

    fun setSplit(mode: SplitMode) {
        split = mode
        prefs.split = mode
        buildPanes()
        refreshChrome()
    }

    fun swapPanes() {
        if (panes.size < 2) return
        val first = panes[0]; val second = panes[1]
        // Swap what plays, not the views: each decoder stays tied to its surface.
        val a = first.currentRequest(); val b = second.currentRequest()
        val aPage = first.content == PanePlayerView.Content.PAGE; val bPage = second.content == PanePlayerView.Content.PAGE
        if (aPage || bPage) return // a page pane keeps its page
        first.showEmpty(); second.showEmpty()
        if (b != null) first.playVideo(b, aspect)
        if (a != null) second.playVideo(a, aspect)
        active = 1 - active
        applyActive()
    }

    fun paneCount(): Int = panes.size
    fun paneAt(i: Int): PanePlayerView? = panes.getOrNull(i)
    fun activeIndex(): Int = active
    fun controlBar(): View = chrome
    fun isPanelOpen(): Boolean = panel.isOpen

    // ---- hooks a harness reads and presses, the same way a remote would ------------------------------------------

    /** The rows the open menu is showing, as text. Empty when no menu is open. */
    internal fun menuRowsForTest(): List<String> = panel.rowsNow().map { it.text.toString() }

    /** Presses the one chip whose description is [description], the way the remote's OK would. */
    internal fun clickChipForTest(description: String): Boolean {
        val b = chrome.buttons().firstOrNull { it.contentDescription?.toString() == description } ?: return false
        if (b.visibility != VISIBLE) return false
        return b.performClick()
    }

    internal fun chipDescriptionsForTest(): List<String> =
        chrome.buttons().filter { it.visibility == VISIBLE }.map { it.contentDescription?.toString() ?: "" }

    internal fun clickMenuRowForTest(label: String): Boolean = panel.clickRow(label)

    internal fun menuHeadersForTest(): List<String> = panel.headersNow().map { it.text.toString() }

    internal fun bandTextForTest(): String = band.text?.toString() ?: ""

    internal fun bandVisibleForTest(): Boolean = band.visibility == VISIBLE

    /** Harness hook: the app module's render test draws the band over the painted picture area. */
    fun bandViewForTest(): View = band

    /** Harness hook: the app module's render test draws the panel over the painted picture area. */
    fun panelViewForTest(): View = panel

    /** Harness hook: the settings card's box in the frame, for the rule that it never sits on the chrome. */
    internal fun panelCardForTest(): IntArray = panel.cardBoxForTest()

    /** Releases every decoder and web view. Call when the screen goes away for good. */
    fun release() {
        panes.forEach { it.stopVideo(); it.destroyPage() }
    }

    /**
     * Call from the host's onStop. A full-screen player holds no decoder in the background; a window or a tile is
     * exactly the case where it keeps playing, which is what he asked for.
     */
    fun onHostStop() {
        if (display == PlayerDisplay.FULL) panes.forEach { it.stopVideo() }
    }

    // ---- menus ------------------------------------------------------------------------------------------------

    /** The streams the app holds, as a menu. An empty library says so instead of drawing nothing. */
    fun showPicker() {
        val entries = host.library()
        val rows = ArrayList<MenuRow>()
        // With no saved link this used to be a note and a dead end. It is now the way in.
        rows += MenuRow(NEW_URL, context.getString(R.string.bp_url_new))
        if (entries.isEmpty()) rows += MenuRow(null, context.getString(R.string.bp_no_streams), note = true)
        else entries.forEach { rows += MenuRow(it.url, it.name) }
        panel.open(
            listOf(OptionsPanel.Section(context.getString(R.string.bp_pick_stream), rows)),
            { row -> when (val id = row.id) { null -> Unit; NEW_URL -> openUrlEntry(); else -> openStream(id) } },
            { requestFocus() }
        )
    }

    /** The remote types the link; nothing opens outside this app. */
    private fun openUrlEntry() {
        panel.close()
        // Hidden, not just covered: a drawn control under a dialog is still a control the remote can reach.
        chrome.visibility = View.GONE
        urlEntry.open()
    }

    /** The entry is gone: the bar comes back and takes the focus again. */
    private fun leaveUrlEntry() {
        chrome.visibility = View.VISIBLE
        refreshChrome()
        requestFocus()
    }

    /** Harness hook: the typed link panel, so a test can drive it key by key. */
    internal fun urlEntryForTest(): UrlEntryPanel = urlEntry
    /** Harness hook: whether the bar is on screen at all. A GONE bar is a bar the remote cannot reach. */
    fun chromeVisibleForTest(): Boolean = chrome.visibility == View.VISIBLE

    private fun openSubtitles() {
        val t = active().tracks()
        val rows = TrackMenus.subtitleRows(
            t.text, t.selectedText,
            context.getString(R.string.bp_subtitles_off), context.getString(R.string.bp_no_subtitles)
        )
        panel.open(
            listOf(OptionsPanel.Section(context.getString(R.string.bp_subtitles), rows)),
            { row -> active().selectText(if (row.off) null else row.id) },
            { requestFocus() }
        )
    }

    /** Harness hook: the settings panel, so a render can show what he sees when he presses the glyph. */
    internal fun openSettingsForTest() = openOptions()

    /** Harness hook: the settings panel with one row drawn as focused, so a render can show the gold box. */
    internal fun settingsFocusForTest(index: Int) = panel.focusRowForTest(index)

    private fun openOptions() {
        val t = active().tracks()
        val rows = listOf(
            MenuRow(KEY_AUDIO, context.getString(R.string.bp_audio), selected = true, opens = true,
                value = t.audio.firstOrNull { it.id == t.selectedAudio }?.label ?: context.getString(R.string.bp_auto)),
            MenuRow(KEY_SUBS, context.getString(R.string.bp_subtitles), selected = true, opens = true,
                value = t.text.firstOrNull { it.id == t.selectedText }?.label ?: context.getString(R.string.bp_none)),
            MenuRow(KEY_QUALITY, context.getString(R.string.bp_quality), selected = true, opens = true,
                value = t.video.firstOrNull { it.id == t.selectedVideo }?.label ?: context.getString(R.string.bp_quality_auto)),
            MenuRow(KEY_SPEED, context.getString(R.string.bp_speed), selected = true, opens = true, value = speedLabel(speed)),
            MenuRow(KEY_SOURCE, context.getString(R.string.bp_source), selected = true, opens = true,
                value = sourceName ?: context.getString(R.string.bp_direct_link)),
            // Split screen is always in the panel. A box with one decoder gets the row and the reason, not a control
            // that vanishes, because a choice that disappears is a choice he reports as missing.
            MenuRow(KEY_SPLIT, context.getString(R.string.bp_split_screen), selected = true, opens = true,
                value = context.getString(
                    if (split == SplitMode.FULL) R.string.bp_split_full else R.string.bp_split_halves
                )),
        )
        panel.openRoot(
            listOf(OptionsPanel.Section(context.getString(R.string.bp_watch_options), rows)),
            { key -> submenu(key) },
            { row -> pickTrack(row) },
            { requestFocus() }
        )
    }

    /** The choices behind one row of the settings panel. */
    private fun submenu(key: String): List<OptionsPanel.Section> {
        val t = active().tracks()
        return when (key) {
            KEY_AUDIO -> listOf(
                OptionsPanel.Section(
                    context.getString(R.string.bp_audio),
                    TrackMenus.audioRows(t.audio, t.selectedAudio, context.getString(R.string.bp_no_audio))
                )
            )
            KEY_SUBS -> listOf(
                OptionsPanel.Section(
                    context.getString(R.string.bp_subtitles),
                    TrackMenus.subtitleRows(
                        t.text, t.selectedText,
                        context.getString(R.string.bp_subtitles_off), context.getString(R.string.bp_no_subtitles)
                    )
                )
            )
            KEY_QUALITY -> listOf(
                OptionsPanel.Section(
                    context.getString(R.string.bp_quality),
                    TrackMenus.qualityRows(
                        t.video, t.selectedVideo,
                        context.getString(R.string.bp_quality_auto), context.getString(R.string.bp_no_quality)
                    )
                )
            )
            KEY_SPEED -> listOf(
                OptionsPanel.Section(
                    context.getString(R.string.bp_speed),
                    SPEEDS.map { MenuRow("speed:$it", speedLabel(it), selected = it == speed) }
                )
            )
            KEY_SPLIT -> {
                val title = context.getString(R.string.bp_split_screen)
                if (!budget.canSplitLive) {
                    listOf(OptionsPanel.Section(title, listOf(MenuRow(null, context.getString(R.string.bp_one_decoder), note = true))))
                } else {
                    listOf(
                        OptionsPanel.Section(
                            title,
                            listOf(
                                MenuRow(SPLIT_FULL, context.getString(R.string.bp_split_to_full), selected = split == SplitMode.FULL),
                                MenuRow(SPLIT_HALVES, context.getString(R.string.bp_split_to_halves), selected = split == SplitMode.HALVES),
                            )
                        )
                    )
                }
            }
            KEY_SOURCE -> {
                val entries = host.library()
                val rows = ArrayList<MenuRow>()
                rows += MenuRow(NEW_URL, context.getString(R.string.bp_url_new))
                if (entries.isEmpty()) rows += MenuRow(null, context.getString(R.string.bp_no_streams), note = true)
                else entries.forEach { rows += MenuRow(it.url, it.name, selected = it.name == sourceName) }
                listOf(OptionsPanel.Section(context.getString(R.string.bp_pick_stream), rows))
            }
            else -> emptyList()
        }
    }

    /** Arabic-Indic digits, because the bar is Arabic. */
    private fun arabicDigit(n: Int): String = n.toString().map { c -> ('\u0660'.code + (c - '0')).toChar() }.joinToString("")

    private fun speedLabel(s: Float): String = if (s == s.toInt().toFloat()) "${s.toInt()}.0×" else "$s×"

    /** What the source row says: the name the library gave the stream, or its address when it has none. */
    private var sourceName: String? = null

    private var speed: Float = 1f

    /** A row carries the engine's own id, whose first field is the track type: 1 audio, 2 video. */
    private fun pickTrack(row: MenuRow) {
        val id = row.id
        if (id == null) {
            // The only unpickable choice here is "automatic" on the quality list.
            active().selectVideo(null)
            return
        }
        when (id.substringBefore(':')) {
            "1" -> active().selectAudio(id)
            "2" -> active().selectVideo(id)
            // Subtitles live in the same panel, so their ids reach the same picker: without this line the row drew,
            // took the press and changed nothing, which is the dead control in its quietest form.
            "3" -> active().selectText(id)
            "split" -> setSplit(if (id.endsWith("halves")) SplitMode.HALVES else SplitMode.FULL)
            "speed" -> {
                val s = id.substringAfter(':').toFloatOrNull() ?: return
                speed = s
                active().setSpeed(s)
            }
        }
    }

    private fun openNote(text: String) {
        panel.open(listOf(OptionsPanel.Section(context.getString(R.string.bp_options), listOf(MenuRow(null, text, note = true)))), {}, { requestFocus() })
    }

    private fun closePanel() {
        panel.close()
        requestFocus()
    }

    // ---- focus, labels, keys ----------------------------------------------------------------------------------

    private fun focusPane(i: Int) {
        if (i !in panes.indices) return
        active = i
        applyActive()
        band.clear()
        requestFocus()
    }

    private fun applyActive() {
        panes.forEachIndexed { i, p ->
            p.setActive(i == active)
            p.setFramed(panes.size > 1)
            p.setMuted(AudioFocus.mutedFor(i, active))
        }
        lastState = active().state()
        lastTracks = active().tracks()
        chrome.setState(lastState)
        // In split the bar says which pane the controls are on; in one pane there is nothing to say.
        chrome.setPaneLabel(if (split == SplitMode.FULL) null else context.getString(R.string.bp_screen_n, arabicDigit(active + 1)))
        chrome.setSwapVisible(split != SplitMode.FULL)
        refreshChrome()
    }

    private fun refreshChrome() {
        chrome.setTitle(title)
        chrome.setSplit(split)
        chrome.setDisplay(display)
        chrome.setState(lastState)
        if (!panel.isOpen) chrome.restoreFocus()
    }

    /** Harness hook: the stop the remote is on, or would move to after a control disappeared. */
    fun focusTargetForTest(): View? = chrome.focusTarget()

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(e)
        if (!interactive) return super.dispatchKeyEvent(e)
        if (urlEntry.isOpen) {
            if (e.keyCode == KeyEvent.KEYCODE_BACK || e.keyCode == KeyEvent.KEYCODE_ESCAPE) { urlEntry.close(); return true }
            return super.dispatchKeyEvent(e)
        }
        if (panel.isOpen) {
            if (e.keyCode == KeyEvent.KEYCODE_BACK || e.keyCode == KeyEvent.KEYCODE_ESCAPE) {
                if (!panel.back()) closePanel()
                return true
            }
            return super.dispatchKeyEvent(e)
        }
        showBar()
        val inBar = chrome.hasFocus()
        when (e.keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                if (inBar) { requestFocus(); return true }
                // Back never stops the stream: it shrinks the player to the tile and gives the screen back.
                if (display != PlayerDisplay.TILE) { setDisplay(PlayerDisplay.TILE); return true }
                host.onExit()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { active().togglePlay(); return true }
        }
        if (inBar) {
            if (e.keyCode == KeyEvent.KEYCODE_DPAD_UP) { requestFocus(); return true }
            return super.dispatchKeyEvent(e)
        }
        if (!hasFocus()) return super.dispatchKeyEvent(e)
        when (e.keyCode) {
            // Right to left: pane 1 is on the right, so RIGHT reaches pane 1 and LEFT reaches pane 2.
            KeyEvent.KEYCODE_DPAD_RIGHT -> { if (panes.size > 1) focusPane(0); return true }
            KeyEvent.KEYCODE_DPAD_LEFT -> { if (panes.size > 1) focusPane(1); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                chrome.visibility = VISIBLE
                placeChrome(); placeBand()
                chrome.buttons().firstOrNull()?.requestFocus()
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                when {
                    active().content == PanePlayerView.Content.EMPTY -> {
                        if (host.library().isEmpty()) host.onPickRequested(active) else showPicker()
                    }
                    else -> active().togglePlay()
                }
                return true
            }
        }
        return super.dispatchKeyEvent(e)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        // One owner for the vertical order: the panel sits a fixed gap above the chrome, whatever the frame size.
        panel.anchorAboveChrome(chrome.contentTop(), (context.dp(20f) * FrameScale.factor).toInt())
        if (changed) {
            placeChrome()
            placeBand()
        }
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(hideBar)
        release()
        super.onDetachedFromWindow()
    }

    private companion object {
        /** A picker row that opens the link entry rather than a stream. */
        const val NEW_URL = "\u0000new-url"
        /** The one number that decides how long the chrome stays: five seconds without a key. */
        const val BAR_HIDE_MS = 5_000L
        const val SKIP_MS = 10_000L
        const val KEY_AUDIO = "audio"
        const val KEY_SUBS = "subs"
        const val KEY_QUALITY = "quality"
        const val KEY_SPEED = "speed"
        const val KEY_SOURCE = "source"
        const val KEY_SPLIT = "split"
        const val SPLIT_FULL = "split:full"
        const val SPLIT_HALVES = "split:halves"
        val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f)
    }
}
