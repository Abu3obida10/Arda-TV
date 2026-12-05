package com.uobidah.madridtv.tvinput

import android.os.Handler
import android.os.Looper

/** What an approach is asked to do. [input] is null only for the inputs-app approach, which needs no resolved input. */
data class Request(val port: Int, val input: TvInput?)

interface Approach {
    val id: ApproachId
    /** Runs once and calls [done] exactly once, on the main thread. Must not throw. */
    fun run(req: Request, done: (Attempt) -> Unit)
}

/** Preferences: which approach goes first, and the saved TV inputs app. */
interface InputPrefs {
    var preferred: ApproachId?
    var inputsApp: String?
}

class MemoryPrefs(override var preferred: ApproachId? = null, override var inputsApp: String? = null) : InputPrefs

class SharedInputPrefs(ctx: android.content.Context) : InputPrefs {
    private val sp = ctx.getSharedPreferences("tv_input", android.content.Context.MODE_PRIVATE)
    override var preferred: ApproachId?
        get() = sp.getString("preferred", null)?.let { n -> ApproachId.values().firstOrNull { it.name == n } }
        set(v) { sp.edit().putString("preferred", v?.name).apply() }
    override var inputsApp: String?
        get() = sp.getString("inputsApp", null)
        set(v) { sp.edit().putString("inputsApp", v).apply() }
}

/** Every attempt, from the buttons and from the diagnostics screen, newest last. The diagnostics screen shows it. */
class AttemptLog(private val cap: Int = 40) {
    val entries = ArrayList<SwitchReport>()
    fun add(r: SwitchReport) { entries.add(r); while (entries.size > cap) entries.removeAt(0) }
}

/**
 * Switches to a named HDMI port. The chain is tried in order (preferred approach first, then the rest in the written
 * order) and stops at the first approach whose outcome [Outcome.stops]. Every attempt is recorded.
 */
class InputSwitcher(
    val inventory: () -> Inventory,
    private val approaches: List<Approach>,
    private val prefs: InputPrefs,
    val log: AttemptLog = AttemptLog(),
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    fun resolutions(): Map<Int, Resolution> = PortResolver.resolve(inventory())

    /** True when an inputs app is saved, so a failed press has also tried to open the TV's own list. */
    val hasInputsApp: Boolean get() = prefs.inputsApp != null

    fun order(): List<Approach> {
        val p = prefs.preferred
        return approaches.sortedBy { if (it.id == p) 0 else 1 } // stable: the written order is kept for the rest
    }

    /** True when [port] has something behind its button: a resolved input, or an inputs app to open. */
    fun canSwitch(port: Int): Boolean =
        resolutions()[port] is Resolution.Found || prefs.inputsApp != null

    fun switchTo(port: Int, done: (SwitchReport) -> Unit = {}) {
        val res = resolutions()[port] ?: Resolution.Unresolved(port, "port $port is not supported")
        val req = Request(port, (res as? Resolution.Found)?.input)
        val attempts = ArrayList<Attempt>()
        val chain = order()
        fun step(i: Int) {
            if (i >= chain.size) { finish(port, res, attempts, done); return }
            chain[i].run(req) { a ->
                attempts.add(a)
                if (a.outcome.stops) finish(port, res, attempts, done) else step(i + 1)
            }
        }
        step(0)
    }

    /** Diagnostics: run one approach alone for [port], regardless of the chain. */
    fun tryOne(port: Int, id: ApproachId, done: (SwitchReport) -> Unit = {}) {
        val res = resolutions()[port] ?: Resolution.Unresolved(port, "port $port is not supported")
        val ap = approaches.firstOrNull { it.id == id }
        if (ap == null) { finish(port, res, listOf(Attempt(id, Outcome.SKIPPED, "approach not installed", clock())), done); return }
        ap.run(Request(port, (res as? Resolution.Found)?.input)) { finish(port, res, listOf(it), done) }
    }

    private fun finish(port: Int, res: Resolution, attempts: List<Attempt>, done: (SwitchReport) -> Unit) {
        val r = SwitchReport(port, res, attempts.toList())
        log.add(r)
        done(r)
    }
}

/** A hand-run main-thread timeout helper, replaceable in tests. */
interface Delayer { fun after(ms: Long, r: Runnable) }
object MainDelayer : Delayer {
    private val h = Handler(Looper.getMainLooper())
    override fun after(ms: Long, r: Runnable) { h.postDelayed(r, ms) }
}
