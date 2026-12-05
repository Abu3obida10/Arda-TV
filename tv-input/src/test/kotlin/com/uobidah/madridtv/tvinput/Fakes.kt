package com.uobidah.madridtv.tvinput

fun hdmi(id: String, port: Int?, label: String = "", parent: String? = null) =
    TvInput(id, TvInput.TYPE_HDMI, label, parent, port, if (port != null) "hdmiDeviceInfo" else "unavailable", true, "connected")

val TUNER = TvInput("tuner/1", 0, "Antenna", null, null, "unavailable", false, "connected")

class FakeApproach(override val id: ApproachId, var outcome: Outcome, val detail: String = "fake") : Approach {
    val requests = ArrayList<Request>()
    override fun run(req: Request, done: (Attempt) -> Unit) { requests.add(req); done(Attempt(id, outcome, detail, 0)) }
}

class FakeAppLister(private val l: List<AppEntry>) : AppLister { override fun candidates() = l }

fun chain(inv: Inventory, prefs: InputPrefs = MemoryPrefs(),
          v: Outcome = Outcome.LAUNCHED, t: Outcome = Outcome.SWITCHED, a: Outcome = Outcome.OPENED_PICKER):
    Triple<InputSwitcher, List<FakeApproach>, InputPrefs> {
    val aps = listOf(FakeApproach(ApproachId.VIEW_PASSTHROUGH, v), FakeApproach(ApproachId.TV_VIEW_TUNE, t), FakeApproach(ApproachId.INPUTS_APP, a))
    return Triple(InputSwitcher({ inv }, aps, prefs), aps, prefs)
}
