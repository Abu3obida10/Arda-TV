package com.uobidah.madridtv.tvinput

/** One input as the TV reports it. Plain data so the resolver and the chain are testable without a device. */
data class TvInput(
    val id: String,
    val type: Int,
    val label: String,
    val parentId: String?,
    /** The HDMI port number the framework reports for this input, or null when it does not say. */
    val portId: Int?,
    /** How [portId] was read, shown on the diagnostics screen: "hdmiDeviceInfo", "unavailable" or "error: ...". */
    val portSource: String,
    val passthrough: Boolean,
    val state: String
) {
    val isHdmi: Boolean get() = type == TYPE_HDMI
    companion object { const val TYPE_HDMI = 1007 } // TvInputInfo.TYPE_HDMI
}

sealed interface Inventory {
    /** The device has no TV input service at all (TvInputManager is not there). */
    data object NoService : Inventory
    data class Present(val inputs: List<TvInput>) : Inventory
}

sealed interface Resolution {
    val port: Int
    data class Found(override val port: Int, val input: TvInput, val by: String) : Resolution
    data class Unresolved(override val port: Int, val reason: String) : Resolution
}

enum class ApproachId(val title: String) {
    VIEW_PASSTHROUGH("ACTION_VIEW passthrough URI"),
    TV_VIEW_TUNE("TvView.tune"),
    INPUTS_APP("TV inputs app")
}

enum class Outcome {
    /** The TV itself reported the input is showing (TvView video-available callback). */
    SWITCHED,
    /** The call went through without an error. Nothing reports whether the screen changed. */
    LAUNCHED,
    /** The inputs app was opened. It cannot pick a port: the person picks. */
    OPENED_PICKER,
    FAILED,
    /** Not attempted, with the reason in the detail. */
    SKIPPED;
    val stops: Boolean get() = this != FAILED && this != SKIPPED
}

data class Attempt(val approach: ApproachId, val outcome: Outcome, val detail: String, val atMs: Long)

data class SwitchReport(val port: Int, val resolution: Resolution, val attempts: List<Attempt>) {
    val last: Attempt? get() = attempts.lastOrNull()
    val ok: Boolean get() = last?.outcome?.stops == true
}
