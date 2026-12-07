import com.uobidah.madridlauncher.feature.prayer.*
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

private var failures = 0

private fun check(name: String, actual: Any?, expected: Any?) {
    val ok = actual == expected
    if (!ok) failures++
    println((if (ok) "PASS " else "FAIL ") + name + " = " + actual + (if (ok) "" else " (expected $expected)"))
}

private fun checkTrue(name: String, value: Boolean) = check(name, value, true)

private fun day(date: String, fajr: String, maghrib: String): PrayerDay = PrayerDay(
    date = LocalDate.parse(date),
    fajr = LocalTime.parse(fajr),
    sunrise = LocalTime.parse("06:37"),
    dhuhr = LocalTime.parse("11:49"),
    asr = LocalTime.parse("14:42"),
    maghrib = LocalTime.parse(maghrib),
    isha = LocalTime.parse("18:22")
)

fun main(args: Array<String>) {
    val text = File(args[0]).readText()
    val file = PrayerFile.parse(text)
    checkTrue("file parses", file != null)
    val parsed = file!!
    check("schema", parsed.schema, "prayer-times/1")
    check("days", parsed.days.size, 8)
    check("source", parsed.source, "Aladhan API (api.aladhan.com)")
    check("place label", parsed.place.label, "ساقولة - بني مزار")
    check("place lat", parsed.place.latitude, 28.570406)
    check("place zone", parsed.place.zoneId, "Africa/Cairo")
    val first = parsed.days.first()
    check("first date", first.date.toString(), "2026-12-07")
    check("first fajr", first.fajr.toString(), "05:06")
    check("first dhuhr", first.dhuhr.toString(), "11:49")
    check("first asr", first.asr.toString(), "14:42")
    check("first maghrib", first.maghrib.toString(), "17:00")
    check("first isha", first.isha.toString(), "18:22")
    check("prayers count", first.prayers.size, 5)
    check("generated_at", parsed.generatedAt.toString().take(10), "2026-12-07")

    val place = PrayerLocation.defaultPlace
    val now = Instant.parse("2026-12-07T15:29:08Z")
    val local = { d: LocalDate -> day(d.toString(), "05:00", "17:00") }

    val fresh = PrayerResolver.resolve(LocalDate.parse("2026-12-07"), parsed, now, place, local)
    check("fresh kind", fresh.kind, PrayerSourceKind.FILE)
    check("fresh fajr from file", fresh.day.fajr.toString(), "05:06")
    check("fresh label", fresh.kind.arabicLabel, "مصدر: ملف الفيد")

    val stale = PrayerResolver.resolve(LocalDate.parse("2026-12-07"), parsed, now.plus(Duration.ofHours(37)), place, local)
    check("37h kind", stale.kind, PrayerSourceKind.LOCAL)
    check("37h fajr is local", stale.day.fajr.toString(), "05:00")
    check("37h reason", stale.reason, "file is 37h old, limit is 36h")

    val other = PrayerLocation.Place("اسكندرية", 31.2001, 29.9187, "Africa/Cairo")
    val wrongPlace = PrayerResolver.resolve(LocalDate.parse("2026-12-07"), parsed, now, other, local)
    check("other place kind", wrongPlace.kind, PrayerSourceKind.LOCAL)
    checkTrue("other place reason names the label", wrongPlace.reason.contains("اسكندرية"))

    val noRow = PrayerResolver.resolve(LocalDate.parse("2027-01-01"), parsed, now, place, local)
    check("no row kind", noRow.kind, PrayerSourceKind.LOCAL)
    checkTrue("no row reason", noRow.reason.contains("no row"))

    val none = PrayerResolver.resolve(LocalDate.parse("2026-12-07"), null, now, place, local)
    check("no file kind", none.kind, PrayerSourceKind.LOCAL)
    check("no file label", none.kind.arabicLabel, "حساب محلي")

    val future = PrayerResolver.resolve(LocalDate.parse("2026-12-07"), parsed, now.minus(Duration.ofHours(5)), place, local)
    check("future stamp kind", future.kind, PrayerSourceKind.LOCAL)
    checkTrue("future stamp reason", future.reason.contains("future"))

    val today = day("2026-12-07", "05:06", "17:00")
    val tomorrow = day("2026-12-08", "05:07", "17:01")
    val event = AdhanSchedule.next(today.date.atTime(16, 45), today, tomorrow)!!
    check("adhan prayer", event.prayer, "المغرب")
    check("adhan at", event.at.toString(), "2026-12-07T17:00")
    check("adhan showAt", event.showAt.toString(), "2026-12-07T16:50")
    check("adhan due at 16:45", AdhanSchedule.isDue(today.date.atTime(16, 45), event), false)
    check("adhan due at 16:50", AdhanSchedule.isDue(today.date.atTime(16, 50), event), true)
    check("adhan due at 17:00", AdhanSchedule.isDue(today.date.atTime(17, 0), event), false)
    val afterIsha = AdhanSchedule.next(today.date.atTime(18, 30), today, tomorrow)!!
    check("after isha prayer", afterIsha.prayer, "الفجر")
    check("after isha at", afterIsha.at.toString(), "2026-12-08T05:07")

    check("morning at", AdhkarWindows.morningAt(tomorrow).toString(), "2026-12-08T06:07")
    check("evening at", AdhkarWindows.eveningAt(tomorrow).toString(), "2026-12-08T16:41")
    check("morning today", AdhkarWindows.morningAt(today).toString(), "2026-12-07T06:06")
    check("evening today", AdhkarWindows.eveningAt(today).toString(), "2026-12-07T16:40")
    val nextMorning = AdhkarWindows.next(today.date.atTime(5, 30), today, tomorrow)!!
    check("next at 05:30", nextMorning.window, AdhkarWindow.MORNING)
    check("next at 05:30 time", nextMorning.at.toString(), "2026-12-07T06:06")
    val nextEvening = AdhkarWindows.next(today.date.atTime(12, 0), today, tomorrow)!!
    check("next at noon", nextEvening.window, AdhkarWindow.EVENING)
    check("next at noon time", nextEvening.at.toString(), "2026-12-07T16:40")
    val nextDayMorning = AdhkarWindows.next(today.date.atTime(17, 0), today, tomorrow)!!
    check("next at 17:00", nextDayMorning.window, AdhkarWindow.MORNING)
    check("next at 17:00 time", nextDayMorning.at.toString(), "2026-12-08T06:07")
    check("due at its minute", AdhkarWindows.isDue(today.date.atTime(6, 6), nextMorning), true)
    check("not due a minute later", AdhkarWindows.isDue(today.date.atTime(6, 7), nextMorning), false)
    check("evening line", AdhkarWindow.EVENING.line, "وقت أذكار المساء")

    println(if (failures == 0) "ALL CHECKS PASSED" else "$failures CHECK(S) FAILED")
    if (failures != 0) throw IllegalStateException("$failures checks failed")
}
