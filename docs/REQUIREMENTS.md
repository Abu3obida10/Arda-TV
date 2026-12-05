# Arda TV - requirements register

One line per requirement the owner has actually stated. Each line carries the date it was said and where it came from.
States: **shipped** (in the current head and verifiable), **in this cut**, **not started**, **blocked** (with the reason).
Nothing is allowed to be silently absent: if it is not shipped, it is named here.

Sources: `/memory/entities/projects/madrid-tv.md`, `/memory/knowledge/preferences/madrid-tv-design.md`,
`/memory/knowledge/decisions/madrid-tv-rebuild.md`, and the owner's messages relayed on Dec 4 2026.

## Home

| # | Requirement | Stated | Source | State |
|---|---|---|---|---|
| H1 | Royal-blue design is the main home | Dec 3 03:22 | madrid-tv.md | shipped |
| H2 | Three club match cards: Al Ahly, Real Madrid, Man United, all in the Real Madrid card's style | Dec 2 13:17-13:42 | madrid-tv.md | shipped |
| H3 | Prayer times on the home | Dec 2 13:17 | madrid-tv.md | shipped |
| H4 | Weather plus a five-day forecast for his village (Saqula) | Dec 3 03:24, 03:37 | madrid-tv.md | shipped |
| H5 | Top bar: HDMI 1 and HDMI 2 as separate buttons, search and settings | Dec 2 11:3x | madrid-tv.md | in this cut |
| H6 | Bottom news strip, sports news only | Dec 3 03:24 | madrid-tv.md | shipped |
| H7 | Home fills the whole screen: no black bands, nothing clipped | Dec 4 18:57 (voice note) | owner, relayed | in this cut |
| H8 | Launcher is always landscape; the phone does not shape the design | Dec 4 18:57 (voice note) | owner, relayed | in this cut |
| H9 | Next-prayer countdown appears once only, in the top bar, not on the prayer card | Dec 1 05:35 | madrid-tv.md | in this cut |
| H10 | No clipped text anywhere, in every layout, font and size | Nov 28-30, repeated to 1.10.7 | madrid-tv-design.md | enforced by audit |
| H11 | Use the space fully: no empty areas, bigger icons and text, content balanced | Nov 29 06:02 | madrid-tv-design.md | in this cut |

## Side menu

| # | Requirement | Stated | Source | State |
|---|---|---|---|---|
| M1 | The three-lines button opens a side menu; it does nothing today | Dec 3 20:33, Dec 4 15:14, Dec 4 18:57 | madrid-tv.md, owner | in this cut |
| M2 | The menu opens over the home with a blur behind it, and never pushes the home aside | Dec 4 18:57 | owner | in this cut |
| M3 | The same button, or Back, closes the menu; nothing else opens or closes it | Dec 3 03:27, 08:32, 12:55; Dec 4 18:57 | madrid-tv.md, owner | in this cut |
| M4 | IPTV, Adhkar, Radio, Quran and Programming leave the bottom row and live in the menu | Dec 4 18:57 | owner | in this cut |
| M5 | The bottom row keeps apps only: the all-apps tile and app shortcuts | Dec 4 18:57 | owner | in this cut |
| M6 | Settings sits at the very bottom of the side menu | Dec 2 13:17; Dec 4 18:57 | madrid-tv.md, owner | in this cut |
| M7 | One location per tile: no tile appears in both the row and the menu | Dec 4 18:57 | owner | in this cut |
| M8 | Menu items follow the reference design he sent | Dec 4 18:57 | owner | blocked: reference art not in hand |
| M9 | "All apps" entry opens the full-screen apps page | Dec 2 | madrid-tv.md | not started |

## Match cards

| # | Requirement | Stated | Source | State |
|---|---|---|---|---|
| C1 | Goals only on the card, on the scoring team's side, never the opponent's | Nov 29 20:46, 22:53 | madrid-tv-design.md | not started |
| C2 | Assists and details on tap, not on the card | Nov 29 01:47 | madrid-tv-design.md | not started |
| C3 | Channel and commentator on the card, absent means absent - no placeholder, no empty labelled row | Dec 4 18:52 | owner | shipped |
| C4 | Four or more goals a side still fit, two names per row | Dec 3 03:06-03:55 | madrid-tv.md | not started |
| C5 | Each score next to its own team; a score is never one joined string | Dec 3 03:55 | madrid-tv.md | shipped |
| C6 | No source attribution on cards; no duplicate entries | Nov 29 20:37-22:53 | madrid-tv-design.md | shipped |
| C7 | Card font auto-scales: large when sparse, smaller as scorers are added | Nov 30 10:56, 13:49 | madrid-tv-design.md | not started |
| C8 | A card builds from the favourites file when the broadcast file has no row | Dec 4 18:52 | owner | shipped |
| C9 | More than three favourite teams, and any match can be marked favourite | Nov 29 18:35-18:38 | madrid-tv.md | not started |

## Player

| # | Requirement | Stated | Source | State |
|---|---|---|---|---|
| P1 | "Strongest player": full screen, fill/stretch/crop/zoom modes | Nov 30 | madrid-tv.md | module built, not wired |
| P2 | Keeps playing in the background when switching apps | Dec 2 13:4x | madrid-tv.md | module built, not wired |
| P3 | Two picture-in-picture windows at once with a choice of whose audio plays | Nov 30 | madrid-tv.md | module built, not wired |
| P4 | Web stream links play inside the launcher, never an external browser | Dec 3 13:48 | madrid-tv.md | module built, not wired |
| P5 | IPTV via M3U/Xtream, cached on device, live/films/series split | Dec 3 03:19 | madrid-tv.md | module built, not wired |
| P6 | Audio players look like the IPTV player, same buttons | Nov 29 09:10 | madrid-tv-design.md | not started |

## Notifications and island

| # | Requirement | Stated | Source | State |
|---|---|---|---|---|
| N1 | Dynamic island, small, top-centre, drawn over everything | Dec 3 03:47 | madrid-tv.md | module built, overlay service not started |
| N2 | Goal alert: score large, club name and logo, minute, scorer and assister with photos | Nov 29 06:01-07:15 | madrid-tv-design.md | module built, not wired |
| N3 | Prayer alert: "حاليا موعد صلاة العصر", and "اقتراب صلاة العصر بعد X" before it | Nov 29 07:41 | madrid-tv-design.md | module built, not wired |
| N4 | Island size adjustable in settings | Nov 29 | madrid-tv.md | module built, settings row not wired |
| N5 | Audio pill: tiny animated sound wave that expands on focus | Dec 3 03:47-09:03 | madrid-tv.md | module built, not wired |

## Settings

| # | Requirement | Stated | Source | State |
|---|---|---|---|---|
| S1 | Sections open as popup windows or drop-downs, not expanding downward | Dec 2 10:5x, 14:13 | madrid-tv.md | module built, not wired |
| S2 | Every design option is a structurally different layout, never a recolour | Dec 3 03:56-03:58 | madrid-tv-design.md | enforced by module |
| S3 | Appearance gathers every switchable design in one place | Dec 3 08:40-08:42 | madrid-tv.md | module built, not wired |
| S4 | Back in settings returns to the tab he came from | Dec 2 | madrid-tv.md | module built, not wired |
| S5 | Settings reachable from the side menu, at its bottom | Dec 4 18:57 | owner | in this cut |
| S6 | A control that does nothing must not ship (layout row gated until home honours it) | Dec 4 18:26 | owner | enforced |
| S7 | Five extra plain Arabic fonts, and Amiri | Dec 3 03:28; Dec 2 02:33 | madrid-tv.md | not started |

## Offline, startup and updates

| # | Requirement | Stated | Source | State |
|---|---|---|---|---|
| O1 | Offline: keep the last-updated cards, red "no internet" bar with the last update time | Dec 3 09:15-09:16 | madrid-tv.md | not started |
| O2 | A failed read is labelled old and reported; it never blanks a working screen | Dec 4 18:52, 18:58 | owner | in this cut |
| O3 | Launcher opens at boot without pressing Home | Dec 2 | madrid-tv.md | not started |
| O4 | Update popup on launch when an update exists, and a "what's new" screen after | Dec 2 | madrid-tv.md | not started |
| O5 | A blank window is impossible; the guard reports and never covers content | Dec 4 18:37 | owner | shipped |
| O6 | One signing key and a monotonic versionCode, so no update needs an uninstall | Dec 4 18:41 | owner | shipped |

## Standing rules

| # | Rule | Stated | Source | State |
|---|---|---|---|---|
| R1 | Never invent channel, commentator, score, name or ayah data; unconfirmed shows as absent | Nov 28-Dec 4 | madrid-tv.md | enforced |
| R2 | Real photographic icons rather than drawn ones, everywhere | Nov 29 13:26, Dec 2 19:48, Dec 3 03:22 | madrid-tv-design.md | partly: dock uses vector art |
| R3 | Rejects plain "primitive" screens; animation, glow and focus frames are required | Dec 3 16:44-16:59 | madrid-tv-design.md | partly |
| R4 | No purple anywhere; red is reserved for live and failure | design review | madrid-tv-design.md | enforced by theme tests |
| R5 | Every release is a prerelease; the owner installs and approves | Dec 2 | madrid-tv-rebuild.md | enforced |

## Cut 6 gate fixes (mechanical gate on 049f5c42, Dec 4 19:12)

| # | Requirement | Stated | Source | State |
|---|---|---|---|---|
| G1 | One focus stop per top-bar chip: the outer frame not focusable, the inner icon focusable and clickable with the handler | Dec 4 19:12 | gate, relayed | open: the description and the handler now sit on the outer chip, which is the wrong end; the inner-icon form is not done |
| G2 | No chip with a focus stop and no handler (settings, HDMI 1, HDMI 2, weather, prayer) | Dec 4 19:12 | gate, relayed | open |
| G3 | openMenu() moves focus into the first menu row; close and Back return focus to the menu chip | Dec 4 19:12 | gate, relayed | done: the first real row is targeted by identity; focus return on close is in place. Harness cannot prove isFocused (no window focus) |
| G4 | Bottom row is installed apps plus all apps, bound by identity, no "+" tile | Dec 4 19:12, 19:12 | gate, owner | done in code: DockSource returns the launchable apps (label order, this app excluded), All apps opens the grid and launches. Production dock is still empty until AppCatalog runs on the loader thread; unverified on device |
| G5 | Every menu row gets its own real destination; no two rows share one | Dec 4 19:12 | gate, relayed | done by hiding: only Adhkar is drawn, opening screen-hisn. Radio, Quran, Programming, IPTV and Settings rows are not drawn |
| G6 | No title-only placeholder reachable from the menu | Dec 4 19:12 | gate, relayed | partly: only registered destinations are reachable. The placeholder screen itself still exists for unregistered destinations |
| G7 | fromFixture: normalise Arabic before comparing, never build an all-null card | Dec 4 19:12 | gate, relayed | open |
| G8 | The render harness must use the dock production builds | Dec 4 19:12 | gate, relayed | open: harness uses placeholder tiles with kit vectors |
| G9 | Weather chip removed from the top bar entirely; the row is the prayer chip alone from x 30 | Dec 4 19:14 | owner, relayed | open |
| G10 | Prayer chip becomes a strip: named next prayer, h/m/s countdown, clock with seconds, one tick, fixed-width digits, not drawn when there is no data | Dec 4 19:14 | owner, relayed | open: first item of the next cut |
| G11 | Radio moves into the top strip, shows playing state, starts and stops in place, Cairo Quran radio | Dec 4 19:15 | owner, relayed | open |
| G12 | Clock: one DateTimeFormatter, one Instant, pattern "h:mm a" | Dec 4 19:00 | owner, relayed | done: clock and prayer cells share one formatter, Latin digits, plain space; 8 clock tests |

## Queued, not in cut 6 (ready, held back on the parent's call)

| # | Item | State | Owner |
|---|---|---|---|
| Q1 | screen-hisn module and the Adhkar destination | applied, builds; the module's own four test classes not run on this head | me |
| Q2 | screen-settings module and the Settings row | patch applies; the three page rows (favourite teams, score sources, device diagnostics) have no page yet, so the row stays hidden | me |
| Q3 | screen-settings pages | contracts received, not started | me |
| Q4 | screen-allmatches | patch received, superseded copy expected; not applied | me |
| Q5 | data-feed patch 3, 4, 5, 6 | patches in hand, not applied; 4-6 name host call sites that are mine | me |
| Q6 | device booster: five Android ports, three permissions, honest reporting | patches in hand, not applied | me |
| Q7 | Dynamic island overlay service, per-prayer audio, reciters and floating player, ibtihalat, Quran and moshaf, goal clips, sites player, phone-to-TV transfer, favourite-team notifications, offline red bar with last-update time, auto-update, what's new | not started | me |
| Q8 | Ticker text fixes ("يونانيتد", bidi score order) | not started | data/ticker owner |

## Received after cut 6 started (Dec 4 19:20-19:25), queued with owners

| # | Item | State | Owner |
|---|---|---|---|
| B1 | match_stats numbers block on the details page: state from match_live only, percent strings parsed, only the stats the file carries | queued: producer file published to the path, path read-back did not match the committed bytes, so unverified | me |
| B2 | Details destination: DetailsModel.loading on press, then build(card, result); a key with no card opens nothing | contract in hand | me |
| B3 | Settings destination with its three pages (favourite teams, score sources, device diagnostics), canOpen from what can actually be populated | patch v2 in hand | me |
| B4 | Prayer destination: PrayerScreenView, bind(state, clockText), onToggleAdhan, onLeave, focusFirst; countdown via PrayerScreenModel.countdown | patch in hand | me |
| B5 | All-matches destination: AllMatchesScreen(context, zone, clock, crests), bind, listener, handleBack | revised patch in hand, one more revision expected | me |
| B6 | IPTV destination: module has no screen view, only a data layer | blocked on an entry class | module owner |
| B7 | Scorers destination: ScorersScreen exists, no bind/listener contract documented | blocked on the contract | module owner |
| B8 | data-feed patches 4, 5, 6, 7, 8: news strip marquee, links, dedup, ArabicText age/count, Kooora headlines | queued, host call sites are mine | me |
| B9 | Kit text view: a wrapped label can draw past its box; shrink to a 0.55 floor then ellipsize, audit the two-line case at 16, 18 and 20sp. First test case, reported by the all-matches owner: two ArdaText stacked in a vertical LinearLayout inside a HorizontalScrollView at 1080x2336 xxhdpi (360dp), the second a short "7/12" day-tab label whose layout height plus padding exceeds its measured height. Root cause unverified (their guess is textSize/maxLines changing during measure); the test must fail on the old code and pass on the fix | queued, design-kit is mine | me |
| B10 | Search control in the top bar, opening a full-screen search over apps, IPTV channels and matches, D-pad first with recents | queued, needs a press test | me |
| B11 | Weather chip out of the bar; the weather panel stays and grows to five days for Saqula | queued | me |
| B12 | Browser player destination: no other owner, wire it from its own source | queued | me |

## Open defect in the collector publish path (found Dec 4 19:25)

The producer's match_stats file was published as commit 25c31e17 on Madrid-Releases main (2026-12-04T17:25:11Z), but the
path serves different bytes: producer adb10b54660c73384e62..., path dbc8567d06b1ee33f3ba2..., and the collector's own
copy after the run was 0db646a32388ce2f65c0.... Something between the guard and the commit rewrites match_stats.json
(make_state.py is the likely step). Owner: me. State: open, first in my queue behind the strip fixes. Until it is fixed,
the published path is not evidence of what the producer wrote, and no producer verification should be run against it.

## One value, one home (Dec 4 19:26)

| # | Item | State | Owner |
|---|---|---|---|
| V1 | The home reads the settings LAYOUT value (السينمائي among them) so that row changes the screen instead of only storing a choice; key and values taken from the settings screen | queued, pairs with the home rebuild's two layouts | me |
| V2 | The settings screen's colour schemes become design-kit tokens (four schemes, values to come from the settings owner), so no module keeps its own copy of a palette | queued, waiting on the four scheme values | me |

## Bar handlers (Dec 4 19:28)

| # | Item | State | Owner |
|---|---|---|---|
| V3 | The bar's chips draw only when a handler is set, so the host must set onSearch (new search button), onSettings and onMenu; a missing handler is a build-time problem, not a silently hidden control | queued, pairs with the home module's bar change | me |
| V4 | The home strip and radio are still a preview inside the module and the countdown does not tick; no cut ships a strip that is not ticking, and the seconds come off the existing tick rather than a second timer | waiting on the home module | home owner |

## IPTV subscription module (Dec 4 19:29)

Three patches in /downloads, apply in order (0001 parsing, 0002 panel client and playlist reader, 0003 screen and
controller); built against 4c64bf6, so rebase if context does not apply. New module :screen-iptvsubscription, package
com.uobidah.madridtv.iptvsubscription, external imports com.uobidah.madridtv.contracts only.

| # | Item | State | Owner |
|---|---|---|---|
| I1 | Wire IptvSubscription.create(host, context) with HttpPort, SecretPort (keystore), StorePort, two executors and nowMs; addView(sub.screen.view); sub.start()/stop() | queued, patches in hand | me |
| I2 | HttpPort refuses an http request for any host that is not a saved IPTV source, so nothing else in the launcher can fall back to cleartext | queued, mine, must land with I1 | me |
| I3 | Convert the module's four local-colour places (Chrome plus three small view classes) to design-kit tokens and leave the rest of the screen alone | queued, mine | me |
| I4 | Do not register the IPTV destination until the on-screen keyboard lands: a screen he cannot fill in is a dead row | blocked on the keyboard | module owner |

## Scorers and assists screen (Dec 4 19:30)

Patch scorers-v3-kit-e0e3adc8 in /downloads, screen-scorers only, applies onto 948f94e1, 26 tests green. New module
:screen-scorers, package com.uobidah.madridtv.scorers, depends on :core-contracts and :design-kit only.

| # | Item | State | Owner |
|---|---|---|---|
| SC1 | Add the include line and the app dependency, then wire ScorersScreen(context): crests, photos, store (ScPrefStore over app prefs, key sc_theme, podium/cards/bars, default cards), onRetry, onExit | queued, patch in hand | me |
| SC2 | Data path: ScorersParser.parse(body), ScorersPresenter.entries(all), bind(entries); bind(entries, stale = true) for a saved copy after a failed load; nothing to stop | queued | me |
| SC3 | BACK: onExit fires and consumes the key, so the host's back handling must respect it | queued | me |
| SC4 | The module's manifest sets supportsRtl=true; an empty manifest was silently forcing LTR in tests, so the same check is owed on every other module | queued, mine to sweep | me |
| SC5 | Do not register the scorers destination until the three fixes sent back to the owner land; do not reorder or restyle it meanwhile | blocked on the owner's fixes | module owner |

## Settings values handed over (Dec 4 19:31)

Layout key, exactly as stored: ChoiceKey.LAYOUT, id look.layout, written through SettingsStore.writeText as a string in
the SharedPreferences file madrid_settings_v3. Values "match_cards" (بطاقات المباريات) and "cinematic" (السينمائي),
default "match_cards". The home reads settings.choice(ChoiceKey.LAYOUT).id, or HomeLayout.current. The settings row keeps
its label and both values. Supersedes the placeholder wording in V1.

Four schemes as design-kit theme tokens, one slot set each (bg, bgRaise, card, cardStrong, accent, onAccent, text,
muted, stroke, line):
- royal (كحلي ملكي): #FF060A18, #FF0B1330, #FF111C3D, #FF16244C, gold400 #FFE3B341, textOnAccent, textPrimary, textMuted, #FF7E8CAE, #FF14307A - already kit values.
- emerald_gold (زمردي وذهبي): #FF04120C, #FF081E15, #FF0E2A1E, #FF14382A, gold400, textOnAccent, textPrimary, #FF9DB8A9, #FF86A895, #FF1D4A37.
- navy_gold (كحلي وذهبي): #FF03060F, #FF070D1E, #FF0C1630, #FF121F42, gold300 #FFF2CD6B, textOnAccent, textPrimary, textMuted, stroke, #FF1A2A55.
- teal_mint (فيروزي ونعناعي): #FF041214, #FF08201F, #FF0D2D2C, #FF133D3B, #FF6FE3C3, textOnAccent, textPrimary, #FF9CBDB9, #FF86A8A4, #FF1B4F4C.
The settings module reads them by name and deletes its local table once they land, so this is not urgent but it is the only
thing keeping two screens from disagreeing about a colour.

Settings patch: take screen-settings-cumulative-a6f1160-v5-d43947e4.patch, not v4. It renames a section header, fixes the
last-error wording, and moves its baseline fixture inside the module so it no longer reads a repo-root file.

## Direction (RTL)

- **V5.** A harness render does not verify horizontal ordering: an unattached view tree lays out left to right.
  Chip order in the top bar, the IPTV credential row and any form's field order are verified only on an attached
  activity with an RTL configuration. State before a cut: unverified for every screen; no attached-activity
  direction test exists yet. Source: parent, 19:57, found by the IPTV module.
- **V6.** Left/right gravity on text is a class defect, not a case. `tools/rtl_audit.py` reports 23 uses in
  screen-home: 11 placements (fine, they are coordinates) and 12 alignments that must become START/END once the
  app root sets an RTL direction. State: script added, 12 alignment uses open, all in the shipping home the
  rebuild replaces. Source: parent, 19:57; audit run 20:00.

## Decisions that gate the RTL build

- **D1.** Do not convert a left/right alignment that lives in a file the home rebuild replaces: the rebuild's skin
  is written with start and end from its first line and the use disappears with the file. Re-run
  `tools/rtl_audit.py` after the swap and convert only the survivors. Source: parent, 19:57.
- **D2.** Setting the app root to RTL mirrors every screen at once. It ships as its own build, with the audit
  conversion in the same commit and before/after renders of the top bar and one form row. It is not bundled with
  the IPTV rebase or with any screen work, so a defect afterwards has one candidate. Source: parent, 19:57.
- **D3.** The parent tells the user before that build reaches him, not after. A launcher that suddenly mirrors is
  read as "البرنامج باظ". Source: parent, 19:57.

## Direction, as the tree actually stands (read 20:01)

- Manifest line 13 sets `android:supportsRtl="true"`. `MainActivity` calls `setContentView` (line 146) and never
  sets a layout direction; no forced locale anywhere in `app/src/main`. So direction is inherited from the device.
- Two worlds, and we do not know which: an Arabic TV means the app is already RTL there and every harness render
  approved tonight is mirrored relative to the real screen; an English TV means the app is LTR and the renders are
  accurate. Nothing in memory records his TV's system language. The first real device check settles it.
- **D4.** SUPERSEDED at 20:05. The app is pinned to LTR, not forced RTL. Evidence: on Dec 3 he asked for the menu on
  the right with the title and HDMI 1, HDMI 2 and settings on the left; the home pins LTR, places absolutely, and an
  attached render proved the tree is pixel-identical in an RTL configuration and a bare one everywhere except the
  ticker. A root that resolves RTL while the home is pinned LTR would leave the launcher and its own screens
  disagreeing about which side controls live on. Source: parent, 20:05 (reverses the 20:01 instruction).
- **D5.** That build carries three steps in this order: pin the locale or the root direction to LTR so modules inherit
  it, keep the `tools/rtl_audit.py` conversion (start/end under an LTR pin is still the tidier form and costs
  nothing), then prove horizontal ordering on a real device render rather than a harness one. It reaches the parent
  before it reaches the user. Source: parent, 20:05.
- **D6.** The one deliberate exception: a row that must read right to left for its content sets its own direction and
  says why in a comment. The IPTV credential row is the case - the server address is the first thing he reads from the
  right. Local and deliberate, never inherited. Source: parent, 20:05.

## Hisn al-Muslim

- **H1.** Landed at 477a73bd with the include line (settings.gradle.kts:24) and HisnEntry wired in MainActivity.
- **H2.** The module drew its own scroll thumb at the left edge; removed at 20:03, matching the fade and row counter
  that carry position on every other list. Source: parent, 20:02.
- **H3.** The dock/fold mode-toggle spec (spec-mode-toggle-0b7ec524.md) governs the home shell, not individual
  screens. Hisn ships as one layout (grid, three tabs, per-row counters); its A/B pair is superseded and it is not a
  screen the mode system has to re-lay-out. Source: parent, 20:02.

## Module intake gate

- **M1.** Before a module is called applied: the module's claimed test count must match the `@Test` count in its own
  source and the total the module's test task reports. A patch that lands in the wrong root passes a compile and
  fails this check (iptv-subscription, 20:21: 112 vs 155, caused by applying the mbox without `--directory=v3`).
- **M2.** Any cut that carries a module must show that module's test task in the build log with its passing count.
  A count carried forward in a message does not put a module in a cut. Source: parent, 20:22.
- **M3.** A stale `build/test-results` directory makes Gradle treat the test task as up to date and report an old
  count that passes: a false green, not a false red. Delete the results before counting, and count from the JUnit XML
  per class. Source: IPTV module agent, 20:23; same shape as M1, one level down.
- **M4.** `android:usesCleartextTraffic="true"` lands in the same commit as the constructed `IptvHost`, or it does not
  land. A head with the flag and no guard in the path is strictly worse than no flag: the protection is given up for
  nothing, and that head can be cut. The flag was removed at 264fbd36+1 for exactly this reason and returns with the
  host. Source: parent, 20:24.
- **M5.** A render only counts if it is produced from a head in this repo. A module that renders from its own working
  copy is not done, it is undelivered: the artifact looks right and the code is not in the build, which is the same
  false green as M1 and M3 one layer out. A module that cannot get its work here says so before it renders, not after.
  Applies to every module. Source: parent, 20:24 (home agent rendered for hours from its own copy; 15864df was never in
  this repo).

## Cut 7 (head 3f68a6ef)

- Cut head **3f68a6ef**; branch tip at export time **927e0c50** (3f68a6ef + DeadControlsTest committed
  unchanged). A test file is not in the APK, so the artifact is the same either way. Source: parent, 20:51.
- Fixed by this head, not by a fix: the five dead top-bar chips that were red at 049f5c42 - settings, HDMI 1,
  HDMI 2, the weather chip and the menu frame. The home owner's rule draws a control only when the host gives it a
  handler, so the controls are gone rather than dead. Source: DeadControlsTest at head, 20:51.
- Destination inventory at this head: real modules exist for ALL_MATCHES (screen-allmatches), MATCH_DETAILS
  (screen-details), SETTINGS (screen-settings), SCORERS (screen-scorers), IPTV (iptv-subscription) and PLAYER
  (browser-player). MainActivity registers only Dest.HISN and Dest.HOME, so all six fall through to a title-only
  placeholder. Five are wiring; IPTV is wiring plus its host. Source: settings.gradle.kts and MainActivity, 20:51.

## The top bar, honestly

- Up to and including 3f68a6ef the bar drew controls with no handlers (the dead-chip class DeadControlsTest named).
- From 1675f445 the bar draws only controls the app supplies a handler for: the settings chip and the three-lines menu
  button. Not drawn, and not dead: search (no search screen), HDMI 1 and HDMI 2 (no input-switching code exists in the
  app at all), the radio chip (no player, no station list, no audio code).
- AppBarSuppliesHandlersTest binds the app's real HomeHost and asserts the settings chip and the menu button are in the
  tree, have a focus stop, and that pressing each reaches the app's callback. The module's own tests set their own
  callbacks, so 132 green there could not see a host that supplies none - a test that supplies its own host cannot
  detect a host that supplies nothing.

- **M6.** No app-level render harness exists. Every render sent tonight came from a module test that supplies its own
  host, so none of them could show an empty bar. That is the root cause of cut 7's empty top bar: a green suite and a
  good-looking render coexisted with a bar that had no buttons. Build it next - real MainActivity host, real bar, PNG
  at 1920x1080. Source: parent, 20:58.
- **M7.** A render is presented as the app only if it comes from the app. Module harness renders are previews, and are
  labelled as previews or not sent. Source: parent, 20:58.
- **M8.** A control that looks present and cannot be pressed is the recurring shape: the dead chips in cut 5, the empty
  bar in cut 7, and AppBarSuppliesHandlersTest's first failure, where the content description sat on the chip's inner
  image and not on the frame that is the focus stop. Name it, test for it, and check the focus stop rather than the
  drawn child. Source: parent, 20:58.
