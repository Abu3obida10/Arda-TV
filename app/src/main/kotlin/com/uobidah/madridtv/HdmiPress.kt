package com.uobidah.madridtv

import com.uobidah.madridtv.tvinput.SwitchReport

/** What an HDMI chip says when its press did not reach the input. A press that worked says nothing. */
object HdmiPress {
    /** Arabic: "Could not switch to HDMI n on this TV". The port number is Latin, never Arabic-Indic. */
    fun failureLine(report: SwitchReport): String? =
        if (report.ok) null
        else "\u062a\u0639\u0630\u0631 \u0627\u0644\u062a\u062d\u0648\u064a\u0644 \u0625\u0644\u0649 HDMI " + report.port +
            " \u0639\u0644\u0649 \u0647\u0630\u0627 \u0627\u0644\u062a\u0644\u0641\u0632\u064a\u0648\u0646"
}
