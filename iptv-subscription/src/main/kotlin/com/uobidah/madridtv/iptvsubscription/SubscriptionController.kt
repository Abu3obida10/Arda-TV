package com.uobidah.madridtv.iptvsubscription

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.IptvChannel

/** What the screen is showing. One stage at a time, so the view never has to guess which state is current. */
sealed interface Stage {
    /** Nothing typed yet, or the box was cleared. The saved sources are still listed. */
    data object Idle : Stage
    /** What the paste turned out to be, before anything is fetched. */
    data class Understood(val detected: com.uobidah.madridtv.iptvsubscription.Detected) : Stage
    data object Checking : Stage
    data class PlaylistReady(val summary: PlaylistSummary) : Stage
    /** A panel answered: its account, and the catalogue it gave, which may be missing sections. */
    data class PanelReady(val account: XtreamAccount, val catalog: XtreamCatalog) : Stage
    data class Failed(val reason: FailureReason, val detail: String) : Stage
    data class Saved(val record: SourceRecord) : Stage
}

/**
 * The subscription screen's logic, with no views in it: one box, one check, one save. It decides what the paste is,
 * fetches only what it needs, keeps the last good answer so Save stores exactly what was checked, and hands the view
 * one [Stage] at a time through [onStage].
 *
 * Nothing the user has not seen is ever stored: Save writes the source that is on screen, not the latest thing that
 * happened to arrive.
 */
class SubscriptionController(
    private val host: IptvHost,
    private val store: SourceStore,
    private val playlists: PlaylistReader,
    private val panels: XtreamClient,
    private val onStage: (Stage) -> Unit
) {
    /** The answer Save will store. Null while nothing has checked out. */
    /** Told the address he just typed, so the guarded network knows whose host may be read in the clear. */
    internal var onEnter: ((String) -> Unit)? = null

    private var pendingPlaylist: PlaylistSummary? = null
    private var pendingPanel: PanelSnapshot? = null
    private var generation = 0

    private data class PanelSnapshot(
        val panel: SourceUrl.Panel,
        val username: String,
        val password: String,
        val label: String,
        val account: XtreamAccount,
        val catalog: XtreamCatalog
    )

    fun sources(): List<SourceRecord> = store.list()

    /** The one box. The paste is detected first so the screen can say what it understood before the network is used. */
    fun paste(text: String) {
        onEnter?.invoke(text)
        val detected = SourceDetect.of(text)
        pendingPlaylist = null
        pendingPanel = null
        when (detected) {
            is Detected.Unknown -> onStage(Stage.Failed(FailureReason.PARSE_ERROR, detected.why))
            is Detected.Playlist -> checkPlaylist(detected.url)
            is Detected.Xtream -> {
                val user = detected.user
                val pass = detected.pass
                if (user != null && pass != null) checkPanel(detected.host, user, pass)
                else onStage(Stage.Understood(detected))
            }
        }
    }

    /** The Xtream form: host, username and password typed separately. */
    fun checkPanel(hostText: String, username: String, password: String) {
        if (username.isBlank() || password.isBlank()) {
            onStage(Stage.Failed(FailureReason.PARSE_ERROR, "username and password are required"))
            return
        }
        onEnter?.invoke(hostText)
        val parsed = when (val r = SourceUrl.panel(hostText)) {
            is UrlResult.Ok -> r.value
            is UrlResult.Bad -> { onStage(Stage.Failed(FailureReason.PARSE_ERROR, r.why)); return }
        }
        pendingPlaylist = null
        pendingPanel = null
        val gen = ++generation
        onStage(Stage.Checking)
        host.io(Runnable {
            val login = panels.login(parsed, username, password)
            val stage: Stage = when (login) {
                is DataResult.Failure -> Stage.Failed(login.reason, login.detail)
                is DataResult.Ok -> {
                    val account = login.value
                    if (!account.active && account.status != null) {
                        // The panel answered and refused the login: that is an answer, not a network failure.
                        Stage.Failed(FailureReason.NOT_FOUND, "login refused: ${account.status}")
                    } else {
                        when (val cat = panels.catalog(parsed, username, password)) {
                            is DataResult.Failure -> Stage.Failed(cat.reason, cat.detail)
                            is DataResult.Ok -> {
                                pendingPanel = PanelSnapshot(
                                    parsed, username, password, SourceUrl.label(parsed.baseUrl), account, cat.value
                                )
                                Stage.PanelReady(account, cat.value)
                            }
                        }
                    }
                }
            }
            host.main(Runnable { if (gen == generation) onStage(stage) })
        })
    }

    private fun checkPlaylist(url: String) {
        val gen = ++generation
        onStage(Stage.Checking)
        host.io(Runnable {
            val r = playlists.check(url)
            val stage: Stage = when (r) {
                is DataResult.Failure -> Stage.Failed(r.reason, r.detail)
                is DataResult.Ok -> { pendingPlaylist = r.value; Stage.PlaylistReady(r.value) }
            }
            host.main(Runnable { if (gen == generation) onStage(stage) })
        })
    }

    /** Stores exactly what is on screen. Nothing pending means nothing was checked, so nothing is saved. */
    fun save() {
        val playlist = pendingPlaylist
        val panel = pendingPanel
        val now = host.nowMs()
        val record = when {
            playlist != null -> store.savePlaylist(playlist.url, playlist.name, playlist.channels, now)
            panel != null -> store.saveXtream(
                panel.panel, panel.username, panel.password, panel.label, panel.catalog.channels.size, now
            )
            else -> { onStage(Stage.Failed(FailureReason.NO_DATA, "nothing checked yet")); return }
        }
        pendingPlaylist = null
        pendingPanel = null
        onStage(Stage.Saved(record))
    }

    fun remove(id: String) {
        store.remove(id)
        onStage(Stage.Idle)
    }

    /** The channels of a saved source, for the host to open in its player or browser. */
    fun channelsOf(id: String, then: (DataResult<List<IptvChannel>>) -> Unit) {
        val record = store.load(id)
        if (record == null) {
            then(DataResult.Failure(FailureReason.NOT_FOUND, "no such source"))
            return
        }
        when (record.kind) {
            SourceKind.PLAYLIST -> host.io(Runnable {
                val r = playlists.channels(record.address)
                host.main(Runnable { then(r) })
            })
            SourceKind.XTREAM -> {
                val login = store.login(id)
                if (login == null) {
                    then(DataResult.Failure(FailureReason.PARSE_ERROR, "the saved login can no longer be opened"))
                    return
                }
                val parsed = when (val p = SourceUrl.panel(record.address)) {
                    is UrlResult.Ok -> p.value
                    is UrlResult.Bad -> { then(DataResult.Failure(FailureReason.PARSE_ERROR, p.why)); return }
                }
                host.io(Runnable {
                    val r = panels.catalog(parsed, login.username, login.password)
                    host.main(Runnable {
                        then(
                            when (r) {
                                is DataResult.Failure -> DataResult.Failure(r.reason, r.detail)
                                is DataResult.Ok -> DataResult.Ok(r.value.channels)
                            }
                        )
                    })
                })
            }
        }
    }
}
