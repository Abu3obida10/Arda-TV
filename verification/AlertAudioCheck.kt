import com.uobidah.madridlauncher.feature.audio.AlertAudioSettings
import com.uobidah.madridlauncher.feature.audio.AlertAudioTiming
import com.uobidah.madridlauncher.feature.audio.AlertSlot
import com.uobidah.madridlauncher.feature.audio.AlertSound
import com.uobidah.madridlauncher.feature.audio.PrayerName
import com.uobidah.madridlauncher.feature.prayer.AdhanSchedule
import java.time.LocalDateTime

var failures = 0
fun check(name: String, actual: Any?, expected: Any?) {
    if (actual == expected) println("PASS $name = $actual")
    else { failures++; println("FAIL $name: expected <$expected> but was <$actual>") }
}

fun main() {
    val empty = AlertAudioSettings()
    val fajr = PrayerName.FAJR
    val maghrib = PrayerName.MAGHRIB
    fun res(name: String) = AlertSound.Resource(name)

    // nothing set anywhere is the built-in sound, not a gap
    check("empty setting plays the built-in sound", empty.soundFor(fajr, AlertSlot.ADHAN), AlertSound.BuiltIn)
    check("empty setting has no iqama time", empty.iqamaAt(LocalDateTime.of(2026, 12, 8, 17, 1)), null)

    // the default covers every prayer
    val oneDefault = empty.withDefault(AlertSlot.ADHAN, res("adhan_makkah"))
    check("default reaches Fajr", oneDefault.soundFor(fajr, AlertSlot.ADHAN), res("adhan_makkah"))
    check("default reaches Isha", oneDefault.soundFor(PrayerName.ISHA, AlertSlot.ADHAN), res("adhan_makkah"))

    // an override wins for its own prayer and changes nothing else
    val withOverride = oneDefault.withOverride(fajr, AlertSlot.ADHAN, res("adhan_fajr"))
    check("override wins for Fajr", withOverride.soundFor(fajr, AlertSlot.ADHAN), res("adhan_fajr"))
    check("other prayers keep the default", withOverride.soundFor(maghrib, AlertSlot.ADHAN), res("adhan_makkah"))
    check("override leaves the default itself alone", withOverride.defaultSound(AlertSlot.ADHAN), res("adhan_makkah"))
    check("override leaves the other slots alone",
        withOverride.soundFor(fajr, AlertSlot.BEFORE_PRAYER), AlertSound.BuiltIn)

    // the three slots are independent
    val twoSlots = oneDefault.withDefault(AlertSlot.IQAMA, res("iqama_short")).withIqamaDelay(10)
    check("adhan default untouched by the iqama slot", twoSlots.defaultSound(AlertSlot.ADHAN), res("adhan_makkah"))
    check("iqama default set", twoSlots.soundFor(fajr, AlertSlot.IQAMA), res("iqama_short"))
    check("before-prayer still built-in", twoSlots.soundFor(fajr, AlertSlot.BEFORE_PRAYER), AlertSound.BuiltIn)

    // clearing an override falls back to the default, not to the built-in sound
    check("cleared override falls back to the default",
        withOverride.withoutOverride(fajr, AlertSlot.ADHAN).soundFor(fajr, AlertSlot.ADHAN), res("adhan_makkah"))

    // the iqama does not exist until its delay is set
    check("iqama disabled with no delay", empty.isEnabled(AlertSlot.IQAMA), false)
    check("iqama disabled means nothing to play", empty.soundFor(fajr, AlertSlot.IQAMA), AlertSound.BuiltIn)
    val adhan = LocalDateTime.of(2026, 12, 8, 17, 1)
    check("iqama at adhan + delay", empty.withIqamaDelay(10).iqamaAt(adhan), adhan.plusMinutes(10))
    check("a zero delay is not a delay", empty.withIqamaDelay(0).iqamaDelayMinutes, null)
    check("a negative delay is not a delay", empty.withIqamaDelay(-5).iqamaDelayMinutes, null)

    // a file from the device is a sound like any other, and it keeps its own place in the chain
    val fromFile = AlertSound.File("content://com.android.providers.downloads.documents/document/42")
    val withFile = oneDefault.withOverride(fajr, AlertSlot.ADHAN, fromFile)
    check("a file override wins for its prayer", withFile.soundFor(fajr, AlertSlot.ADHAN), fromFile)
    check("a file override leaves the default alone", withFile.defaultSound(AlertSlot.ADHAN), res("adhan_makkah"))
    check("a file override does not reach another prayer", withFile.soundFor(maghrib, AlertSlot.ADHAN), res("adhan_makkah"))
    check("a file can be the default", empty.withDefault(AlertSlot.ADHAN, fromFile).soundFor(maghrib, AlertSlot.ADHAN), fromFile)

    // the two sources survive the preferences apart from each other
    val roundFile = AlertAudioSettings.fromPrefs(withFile.toPrefs())
    check("round trip keeps a file sound", roundFile.soundFor(fajr, AlertSlot.ADHAN), fromFile)
    check("round trip keeps a resource sound", roundFile.soundFor(maghrib, AlertSlot.ADHAN), res("adhan_makkah"))

    // the stored form: two sources, one key, and nothing invented on the way back
    check("built-in is not stored at all", AlertSound.encode(AlertSound.BuiltIn), null)
    check("a resource stores its name", AlertSound.encode(res("adhan_makkah")), "res:adhan_makkah")
    check("a file stores its uri", AlertSound.encode(fromFile), "uri:" + fromFile.uri)
    check("a bare stored value is an older resource name", AlertSound.decode("adhan_makkah"), res("adhan_makkah"))
    check("a stored file comes back as a file", AlertSound.decode("uri:" + fromFile.uri), fromFile)
    check("an empty prefix decodes to nothing", AlertSound.decode("res:"), null)
    check("a blank stored value decodes to nothing", AlertSound.decode("  "), null)

    // preferences survive a round trip
    val rich = empty
        .withDefault(AlertSlot.ADHAN, res("adhan_makkah"))
        .withDefault(AlertSlot.BEFORE_PRAYER, res("reminder_soft"))
        .withOverride(PrayerName.FAJR, AlertSlot.ADHAN, res("adhan_fajr"))
        .withOverride(PrayerName.FAJR, AlertSlot.IQAMA, res("iqama_short"))
        .withIqamaDelay(12)
    val round = AlertAudioSettings.fromPrefs(rich.toPrefs())
    check("round trip keeps the defaults", round.defaults, rich.defaults)
    check("round trip keeps the overrides", round.overrides, rich.overrides)
    check("round trip keeps the delay", round.iqamaDelayMinutes, 12)

    // a key it cannot parse is dropped, not guessed at
    val dirty = mapOf(
        "alert.default.adhan" to "adhan_makkah",
        "alert.default.nonsense" to "x",
        "alert.prayer.fajr.adhan" to "adhan_fajr",
        "alert.prayer.notaprayer.adhan" to "y",
        "alert.prayer.fajr.notaslot" to "z",
        "alert.prayer.fajr" to "w",
        "alert.prayer.fajr.iqama" to "res:",
        "alert.iqama.delay" to "abc"
    )
    val cleaned = AlertAudioSettings.fromPrefs(dirty)
    check("unknown slot dropped", cleaned.defaults.keys, setOf(AlertSlot.ADHAN))
    check("unknown prayer dropped", cleaned.overrides.keys, setOf(PrayerName.FAJR))
    check("unknown slot on a prayer dropped", cleaned.overrides[PrayerName.FAJR]?.keys, setOf(AlertSlot.ADHAN))
    check("a value that decodes to nothing is dropped", cleaned.overrides[PrayerName.FAJR]?.get(AlertSlot.IQAMA), null)
    check("unparsable delay dropped", cleaned.iqamaDelayMinutes, null)

    // one ten-minute constant, shared with the adhan card
    check("before-prayer reminder uses the card's lead", AlertAudioTiming.beforePrayerAt(adhan), adhan.minusMinutes(10))
    check("the card's lead is ten minutes", AdhanSchedule.LEAD.toMinutes(), 10L)

    // a sound is cut at the next event
    val events = AlertAudioTiming.eventsFor(adhan, empty)
    check("events without a delay", events, listOf(adhan.minusMinutes(10), adhan))
    val withIqama = AlertAudioTiming.eventsFor(adhan, empty.withIqamaDelay(10))
    check("events with a delay", withIqama, listOf(adhan.minusMinutes(10), adhan, adhan.plusMinutes(10)))
    check("deadline from the reminder moment", AlertAudioTiming.deadline(adhan.minusMinutes(10), withIqama), adhan)
    check("allowed millis up to the adhan", AlertAudioTiming.allowedMillis(adhan.minusMinutes(10), adhan), 600_000L)
    check("deadline at the adhan is the iqama", AlertAudioTiming.deadline(adhan, withIqama), adhan.plusMinutes(10))
    check("no deadline after the last event", AlertAudioTiming.deadline(adhan.plusMinutes(30), withIqama), null)
    check("no deadline means no limit", AlertAudioTiming.allowedMillis(adhan, null), null)

    println(if (failures == 0) "ALL CHECKS PASSED" else "$failures FAILED")
    if (failures != 0) kotlin.system.exitProcess(1)
}
