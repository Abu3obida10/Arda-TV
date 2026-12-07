# أصوات التنبيهات — Notification sounds

Add-only lane. Nothing here edits an existing launcher file; the wiring points are listed at the
bottom for whoever mounts it.

## What ships

| file | what it is |
|---|---|
| `feature/audio/AlertAudio.kt` | `AlertSlot` (five: three for a prayer, two daily reminders), `PrayerName` (five prayers), `AlertSound` |
| `feature/audio/AlertAudioSettings.kt` | the settings and the precedence rule, as plain data |
| `feature/audio/AlertAudioTiming.kt` | when each sound starts, and the moment it is cut |
| `feature/audio/AlertAudioStore.kt` | one preference file, written whole |
| `feature/audio/AlertAudioLibrary.kt` | the sounds the build actually carries, read from resources |
| `feature/audio/AlertAudioFiles.kt` | the files the user brings from the device: grants, readability, display name |
| `feature/audio/AlertAudioPlayer.kt` | plays one slot, stops at the next event, logs every skip |
| `feature/audio/ui/AudioSettingsScreen.kt` | the settings page, in design B, and the sound picker as a screen of its own |
| `verification/AlertAudioCheck.kt` | 57 JVM checks over the settings, the precedence, the two sources, the daily reminders and the timing |

## The one rule

For a prayer and a slot, the sound is the first of these that exists:

1. that prayer's own override
2. the slot's default
3. the app's built-in sound

Nothing set at any level is not a gap: it means the built-in sound, which is the state the app
ships in. An override on one prayer changes neither the default nor any other prayer, and the
three slots never read each other.

## The two daily reminders

The morning and evening adhkar reminders are slots too (`MORNING_ADHKAR`, `EVENING_ADHKAR`), and
they sit in their own strip on the page. No prayer owns them, so they carry a default sound and
nothing else: there is no per-prayer override for them, and a check asserts that. Their default is
set exactly like any other, including a file from the device.

## The iqama

There is no iqama time in the prayer data, so the iqama is a setting: «الإقامة بعد الأذان بـ [ ]
دقيقة». Until that number is set the iqama event does not exist and its slot cannot play. Once it
is set, the iqama is the adhan plus that many minutes.

## Ten minutes, once

The before-prayer reminder is `AdhanSchedule.LEAD`, the same constant the adhan card uses. There is
no second ten anywhere in this lane; a check asserts they are the same value.

## Where a sound comes from

There are two, and they are kept apart:

- a **library sound**, packaged in the build, played as `R.raw.<name>`. The library is read from
  the resources themselves, so a build with no sounds reports an empty library.
- a **file from the device**, which the user picks in the settings. It is stored as a URI in the
  same preference key as a library sound, and it is read through the content resolver, never
  through `R.raw`.

A stored value carries its source: `res:<name>` or `uri:<uri>`. A value with no prefix is a bare
resource name written by an earlier build and reads as one. The built-in sound is not stored at
all: choosing it removes the key, so a cleared choice and a choice never made are the same state.

A picked file's grant is taken as **persistable** (`takePersistableUriPermission`). Without that
the grant dies with the picker and the sound is unreadable after the next restart.

If the file is gone by the time the sound is due, the slot falls back to the app's built-in sound
and the reason is logged. A prayer never goes silent because a file moved, and the launcher never
crashes over audio. This is the one place where a missing sound falls back rather than skipping:
a missing *library* sound is still skipped in silence, because the build is expected to carry what
it lists.

## Cutting a sound

A sound is cut at the next scheduled event, not at a timer of its own. The deadline is the next
event in `AlertAudioTiming.eventsFor(adhan, settings)`, so a long adhan is cut by the iqama, and a
long iqama is cut by the next prayer's reminder. `allowedMillis` is what the player schedules.

## A sound that is not there

Skipped in silence, with the reason logged, and nothing played in its place. No fallback sound,
no crash, no name invented. The library is read from the build's own resources: a build with no
sounds reports an empty library, the picker says so, and every slot stays on the built-in sound.
No file name is written in any source file.

## The settings page

One page, three parts, top to bottom:

1. **One line per slot, above the rows.** A caption naming the chosen prayer, then one slim line
   per slot between two thin rules: the slot's name, its value, and a small drawing for the slot
   (clock for the time before the prayer, bell for the adhan, crescent for the iqama). The value
   is the sound that prayer will actually play, and it is worked out by the same function the row
   below reads (`slotLine`), so the summary can never claim a sound the row denies. When the
   prayer owns the sound, the line says so by name and in the accent (`الظهر: ملف من الجهاز`);
   otherwise it shows the default. The before-prayer line's minutes come from
   `AdhanSchedule.LEAD`, so it cannot keep an old number. OK on a line opens the picker for the
   owner of the sound that line shows, and the picker's title names that owner.
2. **Five prayer cards**, each with its adhan time when the caller supplies one. The chosen card
   carries a quiet mark only: one step lighter fill and a thin accent bar along its bottom. The
   accent focus border belongs to one place on this page, the row the remote is on, so the two
   states can never be read as the same thing.
3. **The chosen prayer's three rows**: `قبل الصلاة`, `الأذان`, `الإقامة`. A row that still takes
   the default writes no value at all; a row with an override shows the sound's name in a chip
   right next to the row's name. The iqama row stays muted, and its sound cannot be opened, until
   the delay is a number.

The same three slot names are used in the strip and in the rows. Latin digits throughout. The
strip's iqama line shows the delay, because the delay is what gates that slot's sound; the iqama
sound itself is set in the same editor as the delay.

Focus is a flat list: the three default lines, then the five cards, then the three rows of the
chosen prayer. Up and down walk the list, left and right stay inside the current part (in a
right-to-left page the left arrow moves to the next item), OK opens the sound picker for a default
line or a row, and on a card it opens that prayer. `Back` leaves the picker.

## The picker is a screen, not a window

There is no dialog anywhere in this lane. Choosing a sound opens a page of its own
(`AlertPickerPage`): the app background runs edge to edge, the title is «اختيار الصوت», the line
under it names the prayer and the slot being changed, and every choice is a wide card with a single
ring on the one the remote is on. `إلغاء` is the last row, not a button, and the legend runs along
the bottom. The settings page stays mounted underneath but takes no keys while the picker is open,
and asks for the remote back when it closes. The iqama's delay is a stepper on the same screen, so
the number and its sound are one place.

Rendered: `render/design-b-picker-1920.png` (the adhan, library empty) and
`render/design-b-picker-iqama-1920.png` (the iqama with its delay set).

## A file name is not a layout

A sound the user brings from the device is labelled with the file's own name, and that name can be
anything. Every place the name is drawn is bounded: the strip's value line, the row's chip (capped
at `CHIP_MAX_WIDTH`) and the picker's option row all take one line and ellipsize, so a long name
shortens instead of pushing the row past its edge. When the provider gives no name at all, the label
is «ملف من الجهاز»: the source, not an invented title.

## Keys

`alert.default.<slot>`, `alert.prayer.<prayer>.<slot>`, `alert.iqama.delay`. The slot keys are
`before`, `adhan`, `iqama`, `adhkar_morning` and `adhkar_evening`. A key that does not
parse is dropped, which leaves that setting unset rather than guessed at.

## Wiring it in

- Mount `AudioSettingsScreen` behind the launcher's settings entry, passing `store.read()`,
  `library.available()` and `store::write`. The page also takes `adhanTimes: Map<PrayerName, String>`
  (already formatted, Latin digits) for the times on the cards; a prayer missing from the map
  simply has no time on its card.
- At the three moments, call `settings.soundFor(prayer, slot)` and hand the result, with
  `AlertAudioTiming.deadline(...)`, to `AlertAudioPlayer.play`. A null `resourceName` is the
  built-in sound: the caller plays it, because only the caller knows what it is.
- The iqama moment comes from `settings.iqamaAt(adhan)`.

## What is verified, and what is not

Verified, compiled and run: `AlertAudioCheck` (57 checks) covers the precedence in both
directions, slot independence, clearing an override, the iqama gate, the preference round trip,
dropping keys that do not parse, the shared ten minutes, the deadline and allowed-time maths, and
the two sound sources: a file override wins for its prayer and nothing else, both sources survive
the preferences apart from each other, an older bare value reads as a resource, and a value that
decodes to nothing is dropped.

Not verified: the Android files (`AlertAudioLibrary`, `AlertAudioPlayer`, `AlertAudioStore`,
`AudioSettingsScreen`) are written but never compiled or run here, because they need the Android
SDK and Compose. The file picker uses `rememberLauncherForActivityResult`, which needs
`androidx.activity:activity-compose` on the classpath and a `ComponentActivity` host; that
dependency has not been checked against this project. `AlertAudioPlayer` has not played a single sound. The screen has not been opened
on a device, and its focus and key handling have not been tried with a remote. There is no sound
in the build yet, so the library is empty and the picker's empty state is the only state that has
been designed. The picker screen has been drawn, not compiled: it is the same Compose the rest of
the page is.

The screen is a rewrite of an earlier version that was rejected for repeating itself. It follows
the render at `render/design-b-focus-1920.png` and `render/design-b-override-1920.png` (1920x1080,
same units as the code), not the older mock in `render/render_settings.py`.
