package com.uobidah.madridtv.tvinput

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.media.tv.TvView
import android.view.ViewGroup

/** Reads what the TV reports. Everything here is proven only on a device: the harness has no real TvInputManager. */
object AndroidInventory {
    fun read(ctx: Context): Inventory {
        val tm = ctx.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager ?: return Inventory.NoService
        val list = try { tm.tvInputList } catch (e: Exception) { return Inventory.Present(emptyList()) }
        return Inventory.Present(list.map { describe(ctx, tm, it) })
    }

    private fun describe(ctx: Context, tm: TvInputManager, i: TvInputInfo): TvInput {
        val (port, src) = port(i)
        val state = try {
            when (tm.getInputState(i.id)) {
                TvInputManager.INPUT_STATE_CONNECTED -> "connected"
                TvInputManager.INPUT_STATE_CONNECTED_STANDBY -> "standby"
                TvInputManager.INPUT_STATE_DISCONNECTED -> "disconnected"
                else -> "unknown"
            }
        } catch (e: Exception) { "error: ${e.javaClass.simpleName}" }
        val label = try { i.loadLabel(ctx)?.toString().orEmpty() } catch (e: Exception) { "" }
        return TvInput(i.id, i.type, label, i.parentId, port, src, i.isPassthroughInput, state)
    }

    /** TvInputInfo.getHdmiDeviceInfo().getPortId() is a system API on some SDK levels, so it is read by reflection and a miss is reported. */
    private fun port(i: TvInputInfo): Pair<Int?, String> = try {
        val info = TvInputInfo::class.java.getMethod("getHdmiDeviceInfo").invoke(i)
        if (info == null) null to "no hdmiDeviceInfo"
        else (info.javaClass.getMethod("getPortId").invoke(info) as Int) to "hdmiDeviceInfo"
    } catch (e: NoSuchMethodException) { null to "unavailable" }
    catch (e: Exception) { null to "error: ${e.javaClass.simpleName}" }
}

/** ACTION_VIEW on the passthrough URI of the resolved input. */
class ViewPassthroughApproach(private val ctx: Context, private val clock: () -> Long = { System.currentTimeMillis() }) : Approach {
    override val id = ApproachId.VIEW_PASSTHROUGH
    override fun run(req: Request, done: (Attempt) -> Unit) {
        val input = req.input
        if (input == null) { done(Attempt(id, Outcome.SKIPPED, "port ${req.port} did not resolve to an input", clock())); return }
        val intent = Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(input.id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (ctx.packageManager.resolveActivity(intent, 0) == null) {
            done(Attempt(id, Outcome.FAILED, "no app handles the passthrough URI for ${input.id}", clock())); return
        }
        try { ctx.startActivity(intent); done(Attempt(id, Outcome.LAUNCHED, "started for ${input.id}", clock())) }
        catch (e: ActivityNotFoundException) { done(Attempt(id, Outcome.FAILED, "ActivityNotFoundException", clock())) }
        catch (e: SecurityException) { done(Attempt(id, Outcome.FAILED, "SecurityException: ${e.message}", clock())) }
    }
}

/**
 * TvView.tune into a full-screen TvView added to [host]. The picture shows inside this app's window (a TvView draws in
 * the app), so Back must call [dismiss]. SWITCHED only when the TV reports video available.
 */
class TvViewApproach(
    private val ctx: Context,
    private val host: () -> ViewGroup?,
    private val delayer: Delayer = MainDelayer,
    private val timeoutMs: Long = 3000,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : Approach {
    override val id = ApproachId.TV_VIEW_TUNE
    private var view: TvView? = null

    val showing: Boolean get() = view != null

    fun dismiss() { view?.let { v -> try { v.reset() } catch (e: Exception) { /* already released */ }; (v.parent as? ViewGroup)?.removeView(v) }; view = null }

    override fun run(req: Request, done: (Attempt) -> Unit) {
        val input = req.input
        if (input == null) { done(Attempt(id, Outcome.SKIPPED, "port ${req.port} did not resolve to an input", clock())); return }
        val h = host()
        if (h == null) { done(Attempt(id, Outcome.SKIPPED, "no host view to draw the TvView in", clock())); return }
        dismiss()
        var finished = false
        fun end(o: Outcome, d: String) { if (finished) return; finished = true; if (o == Outcome.FAILED) dismiss(); done(Attempt(id, o, d, clock())) }
        val tv = TvView(ctx)
        view = tv
        tv.setCallback(object : TvView.TvInputCallback() {
            override fun onVideoAvailable(inputId: String) { end(Outcome.SWITCHED, "video available from $inputId") }
            override fun onConnectionFailed(inputId: String) { end(Outcome.FAILED, "connection failed for $inputId") }
            override fun onDisconnected(inputId: String) { end(Outcome.FAILED, "disconnected from $inputId") }
        })
        h.addView(tv, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        try { tv.tune(input.id, TvContract.buildChannelUriForPassthroughInput(input.id)) }
        catch (e: Exception) { end(Outcome.FAILED, "tune threw ${e.javaClass.simpleName}: ${e.message}"); return }
        delayer.after(timeoutMs) { end(Outcome.FAILED, "no video within ${timeoutMs} ms") }
    }
}

/** Last resort: open the saved TV inputs app. It cannot choose the port, so the outcome is OPENED_PICKER, never SWITCHED. */
class InputsAppApproach(private val ctx: Context, private val prefs: InputPrefs, private val clock: () -> Long = { System.currentTimeMillis() }) : Approach {
    override val id = ApproachId.INPUTS_APP
    override fun run(req: Request, done: (Attempt) -> Unit) {
        val pkg = prefs.inputsApp
        if (pkg == null) { done(Attempt(id, Outcome.SKIPPED, "no inputs app saved", clock())); return }
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent == null) { done(Attempt(id, Outcome.FAILED, "$pkg has no launch intent", clock())); return }
        try { ctx.startActivity(intent); done(Attempt(id, Outcome.OPENED_PICKER, "opened $pkg; pick the input there", clock())) }
        catch (e: ActivityNotFoundException) { done(Attempt(id, Outcome.FAILED, "ActivityNotFoundException for $pkg", clock())) }
        catch (e: SecurityException) { done(Attempt(id, Outcome.FAILED, "SecurityException: ${e.message}", clock())) }
    }
}

data class AppEntry(val label: String, val pkg: String)

/** Candidates for the inputs app: launchable apps whose name or package mentions input, source, hdmi or signal. */
fun interface AppLister { fun candidates(): List<AppEntry> }

class PackageAppLister(private val ctx: Context) : AppLister {
    private val hint = Regex("(?i)input|source|hdmi|signal|مصدر|مدخل")
    override fun candidates(): List<AppEntry> {
        val pm = ctx.packageManager
        val out = LinkedHashMap<String, AppEntry>()
        for (cat in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val q = Intent(Intent.ACTION_MAIN).addCategory(cat)
            for (r in pm.queryIntentActivities(q, PackageManager.MATCH_ALL)) {
                val p = r.activityInfo.packageName
                if (p == ctx.packageName) continue
                val l = r.loadLabel(pm).toString()
                if (hint.containsMatchIn(l) || hint.containsMatchIn(p)) out.putIfAbsent(p, AppEntry(l, p))
            }
        }
        return out.values.toList()
    }
}

