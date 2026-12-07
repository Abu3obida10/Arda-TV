# شاشات الدين — المصحف والأذكار (add-only patch)

Two screens for the launcher: a Quran page reader and حصن المسلم adhkar, both Arabic, RTL, built for
the 1080-unit canvas and the 1 GB / 32-bit Android 11 box.

Nothing here is applied to the app yet: this is a patch and a tree, for the app lane to apply and
wire. Everything is new files, so there is nothing to merge and nothing to conflict with.

## What is in the box

```
app/src/main/assets/hisn_al_muslim.json          240 KB  132 chapters, 267 adhkar
app/src/main/assets/quran_hafs.json              1.38 MB 114 suras, 6236 ayahs, 604 pages
app/src/main/assets/fonts/AmiriQuran.ttf         133 KB  Quran typeface, SIL OFL
app/src/main/assets/fonts/AmiriQuran-OFL.txt             its licence, ship it with the font
app/src/main/java/com/uobidah/madridlauncher/feature/deen/
    data/    DeenAssetSource, JsonScan, AdhkarRepository, QuranRepository, DeenContent, AndroidDeenAssets
    model/   Adhkar.kt, Quran.kt
    ui/      DeenSection, AdhkarScreens, QuranScreens, DeenCommon, DeenFonts, DeenColors,
             DeenMetrics, DeenNumbers, DeenPreferences, DeenPaging, DeenType
verification/   the JVM check harness and its expected digests (not part of the app)
```

`deen-screens.patch` is the same tree as a git patch. `deen-screens.tar.gz` is the same tree as
files, for anyone who would rather copy than apply.

## Applying it

```
git apply --check deen-screens.patch && git apply deen-screens.patch
```

The patch is add-only: every file is new, every hunk is `@@ -0,0 +1,N @@`, and there are no context
lines. It also carries the font as a binary hunk, so use `git apply`, not `patch -p1`; if you need
`patch`, take the font from the tarball instead.

Paths assume the app module is `app/` and the package is `com.uobidah.madridlauncher`. If the module
or the package directory is different, apply with a prefix and move the Kotlin tree:

```
git apply --directory=<module>/src/main --check deen-screens.patch
```

The package declaration inside the files is `com.uobidah.madridlauncher.feature.deen.*`; if your
source root differs, move the directory and leave the package line alone.

## The four integration points

1. **Navigation entry.** Call `DeenSection(destination = …, onExit = …)` from the side menu and the
   home shortcuts. `DeenDestination` has three values, and each is one drawer entry:

   | destination | opens |
   |---|---|
   | `ADHKAR_BOOK` | index in book order, «الكل» selected |
   | `ADHKAR_MORNING_EVENING` | same index, «الصباح والمساء» selected |
   | `QURAN` | sura index, then the page reader |

   `onExit` is called when back is pressed at the top of a section; wire it to the launcher's
   back/navigation. The section handles `Key.Back` and `Key.Escape` itself for its own levels.

2. **Asset registration.** Copy the four files under `app/src/main/assets/` as they are. No
   `build.gradle` change is needed: the feature adds no dependency (it uses `org.json`, which is in
   the platform, and Compose foundation, which the app already has). `.ttf` is in aapt's default
   no-compress list, so `Font(path, assetManager)` can load it.

3. **Theme source.** `DeenReaderPreferences` is the whole contract:

   ```kotlin
   interface DeenReaderPreferences {
       fun fontId(): String
       fun setFontId(fontId: String)
       fun themeMode(): DeenThemeMode      // PAPER or NIGHT
       fun setThemeMode(mode: DeenThemeMode)
       fun showPageNumber(): Boolean
       fun setShowPageNumber(show: Boolean)
   }
   ```

   Implement it over the launcher's settings store and pass it in; `InMemoryDeenReaderPreferences`
   is there so the screens work without one. The section repaints from `DeenColors` only, so paper
   and night are the same layout with a different palette.

4. **Font selection.** `DeenFonts.catalog(assets)` returns the selectable fonts: Amiri Quran from
   the APK, plus the system Naskh and sans families. If the launcher already has a font setting,
   map its ids onto these; `DeenFonts.DEFAULT_ID` is `amiri_quran`. The chips live on the two index
   screens, not on the reader, because the reader is meant to have no chrome. A missing font asset
   drops that entry from the catalogue instead of crashing, and the reader falls back to the first
   available family.

The section also reads the chosen font for the adhkar text, so both screens follow one setting.

## What the data decides, and what the code does not

- **Page boundaries are data.** `quran_hafs.json` gives `pages[]` as 604 first-ayah marks. A page is
  every ayah from its mark to the next mark. Nothing paginates, measures or slices text by length.
- **Ayah text is verbatim.** `QuranText.page(n)` returns the ayah strings exactly as the asset has
  them. The only thing added is a number marker between ayahs, which is layout, not text.
- **No re-shaping.** One text run per page, handed to Compose's text engine with the selected font,
  so Arabic shaping and the Uthmani marks are the font's and HarfBuzz's job. Lines wrap at word
  boundaries. There is no hyphenation, no manual line splitting, no character-count slicing.
- **Basmala** is inside ayah 1 for suras 2–114 (except 9) and is ayah 1 of sura 1, exactly as Tanzil
  ships it, so it is rendered as part of the ayah and never prepended twice.
- **Counts are the asset's.** `repeat.label` is drawn; nothing is composed in Kotlin, and a dhikr
  with `count == null` never gets a badge.
- **Adhkar titles.** Chapter rows use `title_plain` (the asset's own kashida-free copy) because the
  tatweel padding reads badly at 26 units; the chapter header uses `title` verbatim. No title is
  edited either way.
- **Digits.** Every number the UI draws is Arabic-Indic. Digits inside the text are left alone:
  converting them would be editing the matn.

## Decisions you should know about

1. **Page number is off by default.** The owner's standing rule is "no page numbers"; the screen
   spec asks for a page number in the footer. The rule wins, so `showPageNumber` defaults to false
   and the footer shows only the Tanzil attribution. Flip the default in `DeenReaderUiState` (or
   through the preference) if the spec is meant to win.
2. **The Quran screen is a page reader, not a sura scroller.** The sura index opens the sura's first
   page and the reader moves page by page, because the page marks are the only boundaries the data
   gives. A sura is not one screen; it is however many pages the mushaf gives it.
3. **Paging keys.** Forward is the left key, backward is the right key, matching RTL reading. Both
   readers read it from `DeenPaging`; swap the two lines there to invert them.
4. **Ayah markers** are `﴿١﴾` (U+FD3F, Arabic-Indic digits, U+FD3E) at 20 units. `۝` + digits is
   the other convention, but it only renders as a proper ornament where the font maps it; the
   ornate parentheses are in every Arabic font, including the bundled one.
5. **The font ships in the APK.** Amiri Quran is a Quran typeface under SIL OFL. Its cmap covers
   100% of the code points in both assets (checked against the two files, all 62 Quran code points
   and all 75 adhkar ones), so nothing falls back glyph by glyph. Keep `AmiriQuran-OFL.txt` next to
   it: the OFL requires the licence to travel with the font.
6. **Highlight hook only.** `QuranSection(highlight = AyahRef(sura, aya))` marks one ayah. There is
   no audio, no reciter and no tafsir in this build, and per-ayah focus is not wired: the page is
   one text run, which is what keeps the wrapping right.

## Verification: what was checked, and what was not

**Checked, by running it.** The data layer has no Android types, so it was compiled with kotlinc and
run on a JVM against the two real assets (`verification/`). Results, all exact matches against an
independent parse of the same files:

| check | result |
|---|---|
| suras / ayahs / pages / juz | 114 / 6236 / 604 / 30 |
| SHA-256 of all 6236 ayah strings, joined | `be0c7f21…5d448b` — identical to the asset |
| SHA-256 of all 604 page boundaries (count, first, last) | `9832cf93…d30ffb4` — identical |
| page 1 | 7 ayahs, starting at the basmala |
| page 604 | ends at 114:6 |
| sura → page (1, 2, 3, 9, 112, 114) | 1, 2, 50, 187, 604, 604 |
| adhkar chapters / items / occasions / badges | 132 / 267 / 21 / 21 |
| SHA-256 of all 267 texts, references, 132 titles | identical to the asset |
| chapter item counts sum | 267 |
| parse time, one thread | Quran 113 ms, adhkar 30 ms |

**Not checked.** There is no Android SDK here, so the Compose layer was never compiled and never
rendered. It uses only stable, long-standing APIs (`BasicText` rather than Material `Text`, so it
does not care whether the app is on Material 2, Material 3 or TV Material; `LazyVerticalGrid`, which
needs Compose 1.2+; `produceState` and `kotlinx-coroutines`, which Compose already pulls in), but
expect to fix small things at first compile. Nothing has been seen on a screen: the type sizes,
spacing, focus rings and the night palette are reasoned from the spec, not looked at.

Also unverified by nature: that Amiri Quran shapes every mark the way the printed mushaf does. The
coverage check proves every code point has a glyph; it does not prove the shaping is what a Qari
would expect. Worth one look on the TV before this ships.
