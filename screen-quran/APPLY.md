# screen-quran for the alpha.16 base, 1212b95

This is the module as a directory replacement. The base already carries `include(":screen-quran")` in
settings.gradle.kts and already carries an older copy of this module, so installing it is one step:

    rm -rf <tree-root>/screen-quran
    tar xzf screen-quran-module-<date>.tar.gz -C <tree-root>

Nothing outside screen-quran/ changes. The app-side wiring is a separate patch, delivered on its own:
`quran-wiring-1212b95.patch`, sha256 f97306abe240eec0e60deb1047f054f997ad09eabcc400930ddaba5edd01610e, which applies
at -p1 from the tree root. It is not inside this tarball, on purpose: a copy of a patch inside a module tarball is a
stale copy the moment the base moves, and one of those already cost a round trip.

Then:

    ./gradlew :screen-quran:testDebugUnitTest --console=plain

## What changed in this cut

The dead `QuranText.latin` helper is gone. `QuranText.arabic` is now the module's only digit converter and it is applied
where a count's string is built. The rule behind that: a digit decision belongs where the string is BUILT, never where it
is DRAWN. The old helper converted every string on its way to the glyph, which silently Latinised the surah range, the
header counts and the reader's page counter while each call site looked correct.

## Offline

`:screen-quran:testDebugUnitTest` runs offline on a small box with:

    ./gradlew --offline --max-workers=1 -Dorg.gradle.jvmargs=-Xmx600m -Dorg.gradle.daemon=false :screen-quran:testDebugUnitTest

At 700m it was OOM-killed (exit 137) twice on a 2 GB box with other JVMs alive; 600m runs the whole suite in under a
minute. `:app:testDebugUnitTest` needs network on this image: androidx.concurrent:concurrent-futures:1.0.0 and
androidx.annotation:1.3.0 are in the Gradle cache as POMs only.

## Assets

The module carries under a megabyte of assets, all from public sources, unmodified:

- quran/suwar.json, quran/reciters.json: mp3quran snapshots fetched 2026-12-04, with DATA-NOTICE.txt recording the
  source and date.
- fonts/cairo_v.ttf (OFL, licence text beside it), plus the design-kit fonts the module uses through :design-kit.

## What the tests are

52 tests: fit, logic, search, render, harness, direction, the player bar.

## Tafsir removed (the alpha.20 cut, base 2d61c87)

The 27 MB tafsir asset is gone, and with it every read path: TafsirIndex.kt, QuranReader.kt, the screen's reader
(state, openReader/readerNext/closeReader, its key handling and its draw pass), TafsirTest.kt, and the two reader
tests in QuranRenderTest.kt. No shipped screen opened the reader - the surah list, reciter grid, search, favourites
and player bar are untouched - so the screen looks and behaves as it did. `tools/gen_tafsir_index.py` stays as the
generator it was, for the day the data comes back.
