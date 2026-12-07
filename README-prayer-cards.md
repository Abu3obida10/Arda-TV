# Prayer times, adhan card, adhkar reminder, weather card

Add-only. Nothing here edits a file that already exists in the launcher. The few lines that touch
`WeatherRepository.kt` and `PrayerTimes.kt` are listed below for the launcher lane to apply,
because those files are theirs.

## What it does

- A daily `prayer_times.json` published in Madrid-Releases, built from the Aladhan API (method 5,
  Egyptian General Authority) at the launcher's own coordinates.
- The launcher reads it like any other feed and renders **one source per day**: every time on a
  card comes from the same place, and nothing on the card mixes the file with the calculation.
- Missing, stale, wrong-place or wrong-day file: the launcher falls back to its own calculation
  rather than showing a number it cannot stand behind.
- An adhan card that appears ten minutes before each prayer and leaves at the prayer.
- Two adhkar reminders: one hour after Fajr, twenty minutes before Maghrib.
- A weather card that draws nothing at all when the reading it needs is missing.

Two owner rules held throughout:

1. **No card carries a source line.** There is no `sourceLine` field on any card model, so it
   cannot come back by accident. Where a reading came from belongs in the log or a details screen.
2. **Every number comes from the data, by a known key.** Nothing is computed inside a card, and a
   missing number is dropped rather than guessed, zeroed or dashed.

## Files

    launcher/src/main/java/com/uobidah/madridlauncher/feature/prayer/
      PrayerLocation.kt      the place, once: label, latitude, longitude, zone, and `current`
      PrayerFile.kt          parser for prayer_times.json; refuses what it cannot trust
      PrayerResolver.kt      picks the file or the calculation for a whole day, never per prayer
      PrayerTimesAdapter.kt  the existing PrayerTimes.forDate calculation, as the fallback
      PrayerFeed.kt          fetches the file through FeedCache; a failed fetch keeps the last copy
      AdhanSchedule.kt       ten minutes before each prayer, sunrise never
      AdhkarWindows.kt       morning and evening reminders, and how long the card stays up
      ui/PrayerCardText.kt   every word and number the cards show (no Compose, testable)
      ui/PrayerCardStyle.kt  colours, geometry, type sizes, `rememberPrayerCardScale()`
      ui/SkyArt.kt           the sky and mosque drawings, Compose Canvas, flat
      ui/PrayerCards.kt      AdhanCard, AdhkarReminderCard, BootWeatherCard

    scripts/build_prayer_times.py     the generator, standard library only
    tests/test_build_prayer_times.py  checks for the generator
    workflow/prayer-times.yml         copy to .github/workflows/ in Madrid-Releases
    verification/                     the two JVM checks and how to run them
    out/prayer_times.json             one real run of the generator
    render/                           layout renders of the three cards, and the script that drew them

## Integration points for the launcher lane

1. **Where the place is written down.** Replace the constants in `WeatherRepository.kt` and
   `PrayerTimes.kt` with reads of `PrayerLocation.current`:

       private val lat: Double get() = PrayerLocation.current.latitude
       private val lon: Double get() = PrayerLocation.current.longitude
       private val zone: String get() = PrayerLocation.current.zoneId.replace("/", "%2F")

   In `PrayerTimes.kt` the two names are `lat`/`lng`. `FAJR_ANGLE`, `ISHA_ANGLE` and
   `ASR_FACTOR` stay: those are the method, not the place. If a constant is used inside another
   `const val` expression it will not accept a `val`; that one line needs looking at.

2. **The weather reading needs its condition field.** The current URL has no condition, so a
   drawing built on it would be one fixed picture. Add two words to the same `current=` list:

       current=temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code,is_day

   `weather_code` is the WMO code and `is_day` separates day from night. They arrive in the same
   response as the day's maximum and minimum; no extra source, no extra call. Then:

       PrayerCardText.weather(maxC = daily.max, minC = daily.min,
                              weatherCode = current.weatherCode, isDay = current.isDay == 1)

3. **The prayer feed.** `PrayerFeed.load()` returns `PrayerFile?`. Resolve the day with
   `PrayerResolver.resolve(date, file, now, PrayerLocation.current) { PrayerTimes.forDate(it) }`
   and hand the same `ResolvedDay` to the prayer strip, the adhan card and both reminders. That
   is what makes "one source per day" a property of the code rather than a promise.

4. **The cards.** Mount each one when its window opens, pass `PrayerCardScale` from a
   `BoxWithConstraints` (or `PrayerCardScale.One` inside a DesignSurface that already scales
   density), and pass `dhikr = PrayerCardText.pickDhikr(chapterTexts)` to the reminder so it
   shows one whole dhikr or none.

       AdhanSchedule.isDue(now, event)     -> AdhanCard
       AdhkarWindows.isDue(now, reminder)  -> AdhkarReminderCard, keep it while
                                              AdhkarWindows.isVisible(now, reminder)
       BootWeatherCard(weatherText)        -> draws nothing when the model is null

## The drawings

Three drawings, one family: flat silhouettes in two or three colours from the card palette, filled
rather than outlined, no gradient, no shadow, no depth, drawn with Compose Canvas so they hold at
any television resolution. Each sits in its own column at the start of the card, vertically
centred, and never takes space from the text.

- `SkyDrawing` — the weather, in a 110 x 76 unit box. `Sky.UNKNOWN` draws nothing.
- `PrayerDrawing` — the mosque on the adhan card, 160 x 100. `PrayerArt.NONE` draws nothing.
- `AdhkarDrawing` — a lantern for the evening and a rising sun (half a disc over a horizon) for the
  morning. This one is drawn to the height the card ends up with, up to 220 units, so it keeps the
  same visual weight whether the dhikr takes one line or four.

| `weather_code` | state | drawing |
| --- | --- | --- |
| 0 | صافي | sun, or a crescent at night (`is_day = 0`) |
| 1, 2 | غيوم جزئية | sun or crescent behind a cloud |
| 3 | غيوم | cloud |
| 45, 48 | شبورة | cloud and three lines |
| 51-57, 61-67, 80-82 | مطر | cloud and four slanted drops |
| 71-77, 85-86 | تلج | cloud and four dots |
| 95-99 | عاصفة | cloud and a bolt |
| anything else | unknown | nothing at all |

**Dust is not in this table on purpose.** Open-Meteo's `weather_code` has no dust value: the WMO
set it returns has none, and dust comes from a separate air-quality variable. Mapping dust onto a
code that means something else would be a wrong drawing, so it is left out until the owner decides
to add that second reading.

## Constants, and why

| Constant | Value | Why |
| --- | --- | --- |
| `AdhanSchedule.LEAD` | 10 min | the owner's request |
| `PrayerResolver.MAX_FILE_AGE` | 36 h | a day file is fresh for a day and a half; beyond that it is a guess |
| `AdhkarWindows.MORNING_AFTER_FAJR` | 1 h | the owner's request |
| `AdhkarWindows.EVENING_BEFORE_MAGHRIB` | 20 min | the owner's request |
| `AdhkarWindows.VISIBLE_MINUTES` | 30 min | the card stays readable after its minute; a choice, not a fact |
| `PrayerCardText.pickDhikr` | 110 chars | one whole dhikr fits the card's line; longer ones are not cut |

The adhan sentence carries a Latin digit and the counted noun agrees with it:
«اقتراب وقت صلاة المغرب بعد 7 دقائق», «بعد 15 دقيقة», «بعد دقيقة واحدة», «بعد دقيقتين»,
«بعد ساعة» above sixty minutes, and «دخل وقت صلاة المغرب» once it is in.

The progress bar under it measures the card's own window: empty at `showAt` (ten minutes before
the prayer), full at the prayer time.

## What is verified, and what is not

Verified here, on a plain JVM, no Android involved:

- `verification/PrayerCheck.kt` — 51 checks over parsing, the 36-hour limit, the wrong-place and
  wrong-day refusals, the future timestamp, the adhan window across midnight, and both adhkar
  windows. All pass against `out/prayer_times.json`.
- `verification/CardCheck.kt` — 41 checks over every string and number the cards show: the counted
  minutes in each range, the entered-prayer sentence, the weather sentence with one number
  missing, the full weather-code table, and that an unknown code draws nothing.
- `tests/test_build_prayer_times.py` — 6 checks over the generator, including that a bad time
  fails the run instead of being repaired.

**Not verified:** the composables in `ui/PrayerCards.kt`, `ui/SkyArt.kt` and
`ui/PrayerCardStyle.kt` have never been compiled. There is no Android or Compose toolchain where
this was written. The images in `render/` are drawn by `render/render_cards.py` from the same
constants in `PrayerCardStyle.kt`, so they show the layout, the wording and the drawing geometry,
not what Compose produces.

## Running the checks

    KOTLINC=/path/to/kotlinc JSON_JAR=/path/to/json-20240303.jar sh verification/run.sh
    python3 -m unittest discover -s tests -v
    python3 render/render_cards.py

## The daily file

Copy `workflow/prayer-times.yml` to `.github/workflows/prayer-times.yml` in Madrid-Releases and
`scripts/build_prayer_times.py` to `scripts/` there. The workflow runs at 00:20 Cairo, writes
`prayer_times.json` at the repository root (the worker serves flat root names only), checks it,
and commits only if it changed. If Aladhan is unreachable the job fails before writing anything,
so a bad run never publishes a partial file; the app then uses its own calculation.
