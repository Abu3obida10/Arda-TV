# INTEGRATION LEDGER — Arda-TV

Base: `d4e5f13` (alpha.27 lineage). Branch: `integration`. Nothing was pushed to `main`.

## What is on the branch now

| # | Patch / lane | Commits | sha256 of the patch | State |
|---|---|---|---|---|
| 1 | Arabic / RTL (`arda-fix-rtl-arabic-on-d4e5f13-9d17e7ee.patch`) | 1 | `361b2f28…` | applied, 37 files +209/−140 |
| 2 | text-fit (`arda-text-fit-9ad7d2c9.patch`) | 14 | `ecd91f50…` (file) | applied clean |
| 3 | details-load (`details-load-f074b1f3.patch`) | 10 | `51496f60…` (file) | applied clean |
| 4 | code-health (`arda-code-health-7commits-5c67ee17.patch`) | 7 | `4df28f34…` | applied, 2 conflicts resolved |
| 5 | launcher-notifications v2 (`launcher-notifications-v2-54bf8b56.patch`) | 5 | `28e63c44…` (file) | applied, 1 conflict resolved |
| 6 | adhkar 1–4 (`feat-adhkar-1-4-636c3648.patch`) | 4 | `760804ed…` | applied, commit 4 hand-merged |
| 7 | adhkar 5 (`adhkar-5-match-bar-2996d73e.patch`) | 1 | `db949202…` | hand-merged |
| 8 | mushaf wiring (`feat-mushaf-wiring-ddf33a5f.patch`) | 1 | — | applied, delete/modify resolved |
| 9 | verse-16-fit (`verse-16-fit-5b45af19.patch`) | 2 | `1737b07a…` | applied clean |

45 commits ahead of `d4e5f13`, plus one integration-fix commit.

## Conflicts, both sides, and how each was settled

1. **`app/.../CrestCache.kt` — two downsampling implementations.**
   details-load adds `decodeCrest(bytes, maxPx = CREST_MAX_PX)` sampling on the **longest edge**; code-health adds
   `decode(bytes, maxPx)` sampling only when **both** edges exceed the bound, wrapped in `try/catch`.
   Settled by union: details-load's longest-edge sampling, plus code-health's `catch (t: Throwable) -> null`. No behaviour
   from either side was dropped. The `CrestsAreDecodedBoundedTest` both patches ship still applies.
2. **`CrestCache.kt` — duplicate constants.** Both patches declared `CREST_MAX_PX` / `FACE_MAX_PX` with different values
   (192/128 vs 160/192). Kept **192/128** (details-load): code-health's pair makes a face larger than a crest, which
   contradicts the code's own comment that a face is drawn smaller.
3. **`CrestCache.kt` — the attempt map.** code-health bounds `attempted` to 512 entries; details-load had added a second
   crest map `byUrl`. Both kept: `byUrl` is a different map, not a duplicate.
4. **`MatchAlerts.kt` (launcher) — dead title block.** launcher-notifications replaced the inline `title` when-block with
   `titleOf(kind)`; the old block was left behind and would fail the build (`allWarningsAsErrors`). Took launcher's side
   (deleted). **Also changed**: `titleOf("kickoff")` said «بدأت المباراة» while the rest of the app says
   «انطلقت المباراة» (island/Face.kt, MomentText.kt and its tests). Changed to «انطلقت المباراة» to match the terminology
   the RTL patch was asked to unify. **Tell me if you want it the other way.**
5. **`screen-settings/.../SettingKey.kt` (adhkar 4).** The patch's context still had «الجزيرة الديناميكية»; the RTL patch
   renamed it «البطاقة العائمة». Applied the three `ADHKAR_*` keys and the `default` when-block onto the renamed text.
6. **`MatchAlerts.kt` (adhkar 5).** The `evaluate()` hunk expected the pre-launcher body (no quarter-hour line). Applied
   the queue, banner, kickoff switch and constants onto the current body.
7. **`MushafView.kt` — delete vs modify.** code-health fixed the asset name in the old view; mushaf-wiring deletes the
   view and adds `MushafText`. Took the delete, and deleted `MushafAssetLoadsTest.kt` with it — its three assertions
   (114 surahs, 6236 verses, 7 in al-Fatiha) are all in `MushafTextTest`, which is the stronger test.

## What the merges left broken, and what I fixed

`integration: fix what the merges left broken` (27c9bba):
- `QuranScreen.kt` — the RTL patch left a doc comment **unclosed**, swallowing the rest of the file.
- `MushafText.kt`, `MushafTextTest.kt`, `QuranScreen.kt` — the mushaf patch calls `QuranText.arabic()` and `arabicDigits()`,
  which the RTL patch deleted. Replaced with Latin digits, as the RTL rule requires.

## Build and tests — read this before trusting the branch

Toolchain set up here: JDK 17, Android SDK 34, Gradle 8.9, `assembleDebug` from scratch.
**`:app:assembleDebug` compiles clean — no Kotlin errors** across all 20 modules after the fixes above. The last run
reached `:app:packageDebug` and then **the Gradle daemon was killed** (2 GB heap in this container), so the packaging step
is **not confirmed**. Unit tests were **not run**. The first green `assembleDebug` + tests still has to happen.

## Branches on the remote that are NOT on this branch

`main` is an orphan (`f9d5f20` "Initial commit", not related to `d4e5f13`). `feat/render-harness`,
`feat/mushaf-wiring`, `feat/adhkar`, `feat/launcher-notifications`, `design/system`, `perf/*`, `fix/rtl-arabic`,
`fix/text-fit`, `fix/details-load` **do not exist on the remote** — only their patches reached me.

Two other lineages exist and were **not** merged: `preview-combined` (79 commits ahead of `d4e5f13`, 25 behind) and
`standings-wip` (45 ahead, 25 behind). They forked from `alpha.25` (`e8fe6b6`) and do not contain `d4e5f13`. Merging them
is a separate decision, not a mechanical merge.

## Tests, first run (`:screen-home:testDebugUnitTest`, `--no-daemon --max-workers=1 -Xmx1400m`)

**Two failing tests, one cause: the Arabic/RTL patch removes Arabic-Indic digits, and these tests assert them.**

1. `theDateBlockAndThePrayerTimesAreArabicIndicWhileTheClockIsLatin` (HomeScreenRenderTest.kt:130) — red in 13 render
   classes. Its own doc comment states the rule: «the bar's date block and prayer times stay Arabic-Indic … the clock
   stays Latin». The RTL patch converts every one of them to Latin.
2. `rowTwoRadioAndPrayerStripTickAndEveryControlHasAHandler` (CardColumnsTest) —
   `ComparisonFailure: countdown ticked expected:<٠١:١٣:٤٩> but was:<01:13:49>`. Same cause.

**Not settled, and deliberately not weakened.** Neither test was edited and no baseline was re-cut. This is a spec
question: the RTL patch was asked to make digits Latin everywhere, and the repo has a written rule that the date block,
the prayer times and this countdown stay Arabic-Indic. Someone has to say which one wins.

## Not done

- `:app:testDebugUnitTest` and the other modules: not run. The clock ran out.
- `:app:packageDebug` on its own: not run.
- The two other lineages (`preview-combined`, `standings-wip`): not merged, not attempted.
