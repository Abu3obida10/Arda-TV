# Arda TV — design spec (living document)

Last updated: 4 December 2026. Covers only what the owner has approved so far: home, all-matches
(three directions), settings, and the compact match alert. Remaining screens are added as they are
approved. Every render referenced here is a harness render, not a device screenshot.

## 1. Units, canvas, fonts

- Design canvas is **1280x720**. One design unit = **1dp**. At 1920x1080 multiply everything by **1.5**.
- Nothing is positioned in pixels at 1080p: build from the dp table and let the platform scale.
- Fonts, all OFL and free to ship:
  - **Noto Kufi Arabic** — display and UI text (the `kufi` family below).
  - **Cairo** — all numerals, clocks, scores, kickoff times (`cairo`).
  - **Reem Kufi** — optional alternate display face, not used in these four screens.
- Arabic line box: Kufi fonts carry a ~1.9x line height. Any fixed-height container must be sized from
  the line box, not the glyph height, or Arabic clips. Every string in these screens is measured at
  draw time and shrunk to its box; the floor is 8.5sp and nothing was drawn at the floor.

## 2. Palette

Royal blue and gold base. Green, teal and silver exist **only** inside the theme previews in settings,
because those come from the owner's own reference designs.

| token | hex | use |
| --- | --- | --- |
| ink900 | #05091A | screen ground, darkest |
| ink800 | #080E26 | strip and ticker ground |
| ink700 | #0B1436 | card gradient end |
| royal700 | #12235E | card gradient mid |
| royal600 | #1A3180 | card gradient start |
| royal500 | #22409E | chips, day badges |
| gold600 | #C4922E | gold gradient end |
| gold500 | #E0B24A | gold gradient mid |
| gold400 | #F0C860 | focus ring, accents, primary gold |
| gold300 | #F7D88A | numerals, times, section labels |
| gold100 | #FFECBE | verse text |
| paper | #F4F7FF | primary text |
| paper2 | #D6E1FA | secondary text |
| muted | #96A9D4 | tertiary text, channels |
| dim | #687CAC | captions, hints |
| red | #D6403A | the عاجل badge only |

## 3. Global rules

- **Safe margin 30dp** on all sides; content lives in 30..1248 x, 14..694 y. Nothing crosses it.
- **Focus**: 2dp gold400 ring plus a 16dp gold glow at 60% around the focused element. Only one
  element is focused at a time.
- **RTL**: reading order is right to left. Scores, times and numerals stay in Latin digits, set in
  Cairo. Names are right-aligned to their anchor, never centred, except in symmetric cards.
- **No source attribution anywhere in the UI.** No "المصدر", no watermark, no attribution row.
- **No placeholder crests.** A missing crest draws nothing; a placeholder frame is a dashed circle.
- **Text never clips.** Every box in this document is a hard bound: a string longer than the box is
  shrunk until it fits, then wrapped. A render with a clipped glyph is a bug, not a style choice.

## 4. Home

Render: `home_default_1920x1080.png`, `home_default_1280x720.png`.

**Grid.** Top bar (0..64), three match cards (74..372), prayer and weather row (378..484), apps dock
(494..578), verse strip (592..638), ticker (644..694).

**Top bar**, height 64.
- Right: clock `cairo` 42sp extra-bold paper at x=1204, meridiem 16sp gold300; date 14sp paper and
  Hijri date 11sp dim stacked under it at x=1072.
- Centre-right: prayer pill 856 (name 12sp muted, time 15sp gold300) and weather 12sp paper2 at 688.
- Centre: gold radio pill 192x34 at x=300 with a 12sp ink900 label — the live Quran radio.
- Left: settings chip 94x34, HDMI 2 and HDMI 1 chips 80x34, all 13sp, 17dp radius.

**Match card**, 396x298, radius 18.
- Competition 12sp gold300 top-right; day badge 58x22 royal500, 11sp paper.
- Crests 26dp at 56dp from each end; club names 15sp bold paper, right and left aligned, max 200.
- Kickoff 24sp extra-bold gold300 centred, meridiem 10sp under it.
- Divider 1dp gold400 at 40% across 16dp inset.
- Channel 11.5sp paper2 and commentator 11sp muted on two rows, labels 10sp dim on the far side.

**Prayer and weather row**: two panels, weather 516 wide at x=30, prayer 690 wide at x=558, both
56dp tall header + 74dp tiles, radius 14. Four weather tiles (day 10sp, temp 20sp gold300, condition
10sp). Five prayer tiles, the current one filled gold with a 12sp ink900 name, the rest glass with a
12sp paper name and 11sp gold300 time.

**Apps dock**: six 84x84 tiles, radius 18, 8dp gaps, glyph 28dp gold300, label 10.5sp paper2.
The "all apps" button is a plus tile plus a 112dp label at 14sp.

**Verse strip** 1218x46 radius 12: verse 16sp gold100 centred with ornaments, surah and ayah 11sp
dim at the far end, the second half-verse 13sp paper2 at the near end. **No attribution.**

**Ticker** 1218x50 radius 10: عاجل badge 30x36 red, items 12sp paper2 separated by gold ornaments,
"آخر تحديث" 10sp dim at the near end.

**States**: default (card 1 focused), and per-card focus. Long club names shrink to fit their 200dp box.

## 5. All-matches

Renders: `all_matches_grid_*`, `all_matches_list_*`, `all_matches_compact_*` at both sizes.

**Header** 1220x48 radius 14 at y=14: title 19sp extra-bold at the right, subtitle 11.5sp dim, back
chip 84x32 with a gold chevron, match count 12sp paper2 at the far end.

**Day tabs** at y=78, right aligned: اليوم / غدًا / أمس / أول أمس / الجدول, each 104x32, active in gold
with ink900 text, the rest glass with paper2.

**Direction chips** at y=114, right aligned under the tabs: شبكة عمودين / قائمة عمودية / صف مضغوط,
each 132x36, radius 18, active gold with a glow, the rest glass. **The grid is the default.** The
direction is a control, not three separate screens: the same twelve matches render in all three.

**Direction 1 — grid (default)**: two columns, six rows. Card 596x70, radius 16, 18dp column gap,
10dp row gap, starting at y=174. Card contents: competition 10sp gold300 top-right, day badge 48x17,
crests 13dp, club names 11.5sp bold paper, kickoff 17sp extra-bold gold300 centred, channel 8.5sp
muted.

**Direction 2 — vertical list**: one column 1220 wide, twelve rows 39dp tall, 5dp gaps, from y=172.
Row: day badge 44x16 at the near edge, second crest and club at 110dp, kickoff 16sp centred, first
crest and club right aligned, competition and channel 8.5sp muted on the second line, commentator
8.5sp dim at the far edge.

**Direction 3 — compact**: one column 1220 wide, twelve rows 34dp tall, 6dp gaps, from y=172.
Row: day badge 40x16, channel 8.5sp dim, second club with its crest at 132dp, kickoff 16sp centred,
first club and crest right aligned.

**States**: focused row or card (gold ring), each of the three directions, and any day tab. Long names
shrink inside their boxes; the twelve rows always fit without paging.

## 6. Settings

Renders: `settings_1920x1080.png`, `settings_1280x720.png`.

**Grid**: content pane 842x574 at x=30 y=90 (radius 18), category list 360 wide at x=890, rows 58dp
tall with 12dp gaps, radius 14. Active row gold with ink900 text and a gold glyph; the rest glass with
12sp paper2 and a gold300 glyph.

**Theme grid**: 3 columns x 2 rows inside the pane, cards 258x160, 16dp column gap, 14dp row gap, from
y=160. Each card is a **miniature of the home screen in that palette** (top bar, three match cards,
prayer row, dock, strip, ticker), not a colour swatch.
- Name 12sp bold paper at 106dp from the card top, right aligned.
- Default tag: gold pill 80x26, radius 13, text 10sp ink900, 12dp below the name, 12dp clear of the
  card border. The pill must be wider than its word — a 56dp pill clipped الافتراضي.
- Card radius 14, 1dp gold400 at 27% normally, 2dp at 90% plus glow on the active theme.

**Theme set**, in the owner's order: الأزرق الملكي (default), الزمردي, الفيروزي, الذهبي الليلي,
النهاري, الرمادي الفضي.

**Layout chips**: four 172x46 glass chips at y=520 (الرئيسية / المباريات / المشغل / البطاقة العائمة), then a
live-preview button 400x44 at y=612 with 11sp hint text.

**States**: default (theme 1 + layout 1 selected), and any theme or layout selected.

## 7. Compact match alert

Renders: `alert_compact_place_b_1920x1080.png` (in place), `alert_compact_card_1920x1080_2040x930.png`
(the card at 1:1), `alert_compact_topright_1280x720.png`, `alert_compact_bottomright_1920x1080.png`.

**Placement, locked**: top-right corner, right margin 36, top 294 at 1080p (right 24, top 196 at
720p). Card occupies x 1416..1896, y 294..496 at 1080p. It floats over content, clear of the clock,
the date and the ticker. Do not move it flush to the top: at the very top it covers the clock.

**Card**: 480x202 at 1080p / 320x135 at 720p, radius 27 (18dp), 2.25dp gold400 stroke, royal600 to
ink800 vertical gradient, drop shadow 6dp down, gold glow at 35%. Gold accent bar on the leading edge.

| element | size | colour | anchor |
| --- | --- | --- | --- |
| score | 36dp (54px at 1080p) | gold300 | right, 16dp inset |
| minute | 14dp (21px) | paper2 | beside the score, 108dp from the right |
| club line | 10dp (15px) | muted | right, max 200dp |
| scorer photo | 15dp radius circle (22.5px) | placeholder ring | leading edge |
| scorer name | 11.5dp (17px) | paper | right of the photo, max 150dp |
| goal tag | 9.5dp (14px) | gold300 | far side |

Divider 1dp gold400 at 22% between the score block and the scorer row. No competition line, no
assister line and no source text at this size. **The score never goes below 40sp at 1080p**: if the
content does not fit, drop the assister line before shrinking type.

**States**: goal (shown), kickoff and full time reuse the skeleton with the score slot replaced by the
kickoff time; missing crest draws nothing; missing minute collapses in place without moving anything.

## 8. Island strip (1920x1080 reference)

Files: island_strip_1920x1080, island_live_1920x1080. Harness renders, not device screenshots.

| State | Height | Text | Content (right to left) |
|---|---|---|---|
| Prayer pill | 28dp | 16sp | gold dot 10dp, prayer name + time (Cairo 700, paper), divider 1dp, countdown "متبقي" (Kufi 500, muted, 12sp) |
| Live minute | 34dp | 18sp | score (Cairo 800, gold300), divider, minute (Cairo 800, paper2), club (Kufi 600, muted, 14sp) |
| Goal moment | 40dp | 20sp | score (gold300), divider, scorer (Kufi 700, paper), "هدف" tag (Kufi 700, gold300, 16sp) |

- Capsule: full-round corners (radius = height / 2), fill ink gradient, 1dp gold400 stroke at 35% alpha, soft drop shadow.
- Width follows content: sum of ink widths + gaps + 20dp side padding each side, minimum 3.4 x height.
- Gaps: dot 10, name to divider 16, divider to next 14, scorer to tag 22.
- Centered on the strip anchor, grows in place. No other element on the page moves when the state changes.
- Text is centered vertically on its ink box, not the line box.
- Never clip: if a scorer name exceeds the max capsule width, shrink the name (measure at draw time) before dropping the tag. No logos, no source text.

### 8.1 Top bar and the island reservation (values in dp at the 1280x720 base)

- The centre band x 400..880 (480 of 1280, 37.5%, centred on 640) belongs to the island. Nothing else draws there, in any state.
- Right of band, unchanged: date block (right edge 1072), clock 42sp (right edge 1204), menu button 1212..1250. The island never reaches them: longest scorer name ends at x 863.
- Left of band, from x 20, height 34, gap 5, y 18..52: settings (icon only, 34 wide), HDMI 1 (64), HDMI 2 (64), weather chip (80, icon + "16° صافٍ"), prayer chip (92, dot + prayer name + time). Left cluster ends at x 374, 26 clear of the band.
- Cairo Quran pill is removed from the bar; the reciters screen carries it.
- Island max width 460. If a goal scorer name makes it wider, shrink the name down to 12sp before anything else; never drop the "هدف" tag.
- The prayer chip is hidden while the island shows the prayer pill (same fact twice otherwise) and returns when the pill goes. Only one of them is on screen.
- Chip text is centred on its ink box, not the line box. Icons sit 5dp clear of text.
- App tile labels sit inside the tile (icon centre at tile top + 26, label centre at + 55 on a 72 tall tile) so descenders are never cut by the border.

### 8.2 Ticker badge
"عاجل" badge 42x30 at x 1192..1234, y 654..684 inside the strip (x 30..1248, y 644..694): 14 clear right, 10 clear top and bottom. Text centred on its ink box. Headlines start at x 1178.

## 9. Scorers and assists (1280x720 base; files scorers_*, assists_*)

One screen, two tabs: الهدافون (default) and التمريرات الحاسمة. Same row, only the active metric changes.
- Header: back button left, title 19sp Kufi 800 right, league and season 11.5sp dim. Tabs 132x32, pill, active gold gradient, at y 78.
- Section title 12sp gold300 at y 126. Column labels 10.5sp at y 152: active metric label gold300, others dim.
- Rows: x 30..1250, 58 tall, 8 gap, first row at y 176, seven rows. Radius 14, glass fill, 1dp hairline. Focused row: gold gradient fill and glow, all text ink900/ink800.
- Columns, right to left: rank (centre x 1226, Cairo 16/800) | portrait (r 19, centre x 1186) | name 15sp Kufi 700 over position 10sp, right edge 1156, max width 250, shrinks before it clips | club crest r 13 at x 880 with 9sp monogram | club name 12.5sp, right edge 856, max 170 | goals centre x 640 | assists centre x 560 | comparison bar x 130..510 with its own header "مقارنة بالأعلى" (right edge 510), 40 clear of the assists number.
- Row stroke: solid 1dp, white 16% on resting rows, gold 59% on the focused row. No dashes anywhere.
- Active metric number 22sp gold300; the other 18sp paper2. Bar length = active value / value of the leader of the ACTIVE metric (never a fixed maximum), so early in the season the leader is still a full bar. The fill grows from the right edge (RTL).
- Sorted by the active metric. Ties keep the previous order.
- All text is centred on its ink box. Last-updated line 10sp dim at y 660, right edge 1250. No source attribution.
- States (files scorers_offline_cached, scorers_offline_empty, scorers_empty):
  - Offline with cached data: rows stay as they are. A pill 520x36 at x 40..560, y 76..112 on the tabs line: red dot, "غير متصل · نعرض آخر بيانات محفوظة", and an "أعد المحاولة" chip. The footer turns gold: "آخر تحديث: اليوم 11:30 · لا يوجد اتصال حالياً". Nothing shifts.
  - Offline, nothing cached: panel x 330..950, y 176..560: crossed signal icon in an 88 disc, title 20sp "لا يوجد اتصال بالإنترنت", line 12.5sp, gold button 188x44 "إعادة المحاولة" with focus glow.
  - Empty season: same panel, trophy-free cup icon, "لا توجد بيانات بعد", button "تحديث".
  - Header and tabs stay in every state. The retry button takes initial focus.

## 11. Reciters (files reciters_*)

- Grid 4 x 2, cards 288x196, gap 14 horizontal and 16 vertical, first row y 132. Radius 18, gradient royal600 to ink800, 1dp gold stroke 27%. Focused card: 2dp gold stroke 92% and glow.
- Card: portrait r 36 centre y + 60; name 14sp Kufi 700 centred at y + 118, fits 248 wide, shrinks to 12sp, then a second line; riwaya 10.5sp muted at y + 150 (max 258 wide, shrinks); surah count 10sp dim at y + 174. Riwaya and count come from the data and vary per reciter (the mock shows حفص, ورش, قالون, الدوري and counts 114, 96, 58). If every card shows the same text, the binding is broken.
- Playing badge: 30x22 gold pill with three equaliser bars on the leading (top-right) corner, 12 clear of both edges. It never touches name or portrait.
- Player bar x 30..1250, 64 tall, at y 610. Right to left: portrait r 22 | title 15sp over sub 11sp, right edge 1176, max 240 | elapsed | progress x 470..890 filling from the right | remaining | prev, play/pause, next | speed chip | repeat chip. Skip icons mirror in RTL: prev points right, next points left. Play circle 40.

## 12. Ibtihalat (files ibtihalat_*)

- List on the right (primary side in RTL), x 560..1250; player card on the left, x 30..530, y 100..560.
- List title 12sp gold300 at y 100. Rows 56 tall, 12 gap, first at y 120, six visible. Resting row: glass fill, solid white 16% stroke. Selected row: gold fill, glow, ink text.
- Row, right to left: disc 30 (play on resting rows, pause on the playing row), 12 from the row edge | title 14sp Kufi 700 over reciter 10.5sp, 14 right of the disc edge, max width = row width minus 90, shrinks | duration (Cairo 12) 16 from the left edge. Nothing overlaps the disc.
- Footer under the list: "عرض 6 من 18 · اضغط لأسفل لعرض المزيد", 10.5sp dim, y 540.
- Player card: portrait r 56 at y 190; title 20sp Kufi 800, wraps to two lines before it drops below 14sp; reciter 12sp muted; waveform 40 bars, played part gold and growing from the right; elapsed on the right, total on the left; transport at y 468: prev (right), play/pause 60 (centre x 280), next (left), skip icons mirrored; hint 10sp dim at y 534.
- Offline, empty and long-list states follow the scorers panel pattern (section 9). Not rendered yet.

## 13. IPTV subscription (files iptv_m3u, iptv_xtream, iptv_accepted, iptv_failed)

- Tabs 150 wide on the header line: ملف M3U (default) and "Xtream Codes" (kept in Latin on purpose: it is the product name providers print on their pages). Wrapped URL lines are measured so ink stays inside the field's inner bounds (x 590..1222); first line measured 594..1218.
- Form panel x 560..1250, y 128..520. QR hand-off panel x 30..540, same height: title 15sp, sub 10.5sp, QR 228 with 14 quiet zone, local address (hassan-tv.local/iptv) Cairo 12sp gold300 under it.
- M3U tab: one field for the link, 44 tall while it fits one line, 68 when it needs two. The URL is LTR Cairo 12.5sp, wraps to two lines inside the field and is never truncated, however long. Hint under it: "ألصق الرابط كاملاً من صفحة المزوّد، لا يُقتطع مهما طال" 10.5sp dim.
- Xtream tab: three fields (server, username, password), 44 tall, 16 apart, values Cairo 14sp, password masked. Labels 11.5sp gold300 above each field, right edge 1234.
- Buttons on both tabs: "اتصال واختبار" gold 150x40 (initial focus, glow), "لصق من الهاتف" ghost 170x40.
- Accepted state: under the buttons, a gold check disc leads "تم قبول الرابط · 12,450 قناة · 3,180 فيلماً · 940 مسلسلاً" 11sp gold300, so the user sees exactly what was accepted, then "تُحفظ البيانات على الجهاز فقط" 10.5sp dim.
- Failed load: a card x 578..1234, 96 tall, red-tinted fill with solid red stroke, "!" disc on the right leading "تعذّر تحميل القائمة" 13.5sp, reason line 10.5sp ("الرابط غير صحيح أو انتهت صلاحية الاشتراك. تحقّق منه في صفحة المزوّد."), and two buttons: "إعادة المحاولة" gold, "تعديل الرابط" ghost. It is a recoverable state inside the form, never a crash screen; the URL stays visible above it.
- Status strip x 30..1250, y 536..664: four counters (channels, films, series, last update) Cairo 22sp gold300 over 11sp labels, dividers between, and a status line 11sp. On a failed first load the counters are replaced by "لم تُحمَّل أي قنوات بعد" + "تظهر الأرقام هنا بعد أول تحميل ناجح" so the strip never shows fake zeros.
- Credentials are stored on device only; no source or provider names appear anywhere.

## 14. Muslim fortress (files hisn_*)

- Header as other screens. Chapter grid 3 x 2 at y 84: cards 396x84, gap 18 / 12, radius 14. Right to left: ornament 8 at 30 from the right edge | name 15sp Kufi 700 over count 11sp, right edge 56 from the card edge, max 286 wide. Selected chapter: gold fill, glow, ink text.
- Reader panel x 30..1250, y 276..664: chapter title 16sp gold300, timing line 11sp dim.
- Dhikr rows 88 tall, 12 gap, first at y 348, three visible. Right to left: number disc 24 at x 1196 | Arabic text (diacritics kept) 15sp Kufi 500 right edge 1180, left limit 190, wraps to two lines, shrinks to 11sp before it clips | repeat pill 106x44 at x 62..168 (gold when focused, outlined when resting): "مرة واحدة" or "100 مرة".
- Focused row: soft glow, gold 1dp stroke, brighter fill. No source or reference text anywhere in the UI.
- Long dhikr: line boxes of fully voweled Arabic are about 1.9x the font size; rows are sized from that, so two lines of 15sp fit in 88.

## 15. Not yet specified

Match details (other owner).


## 16. What these renders prove

Every image in this document is a design harness render. They prove the design (grid, sizes, colour, states), never the code. The proof that a module works is a render produced by the actual app on the TV profile.

## 17. Match details: the team card's player rows

The team card draws, in this order, each side's top scorers, top assists, then the penalties row. The three are one
kind of row: a rank, a name, a value, and the player's face at the row's outer edge.

**The penalties row.** Each side's own player with the most penalties his own row prints, with his count. The count is
read off the same team_stats top-scorers row the scorers block already draws, keyed by the ys_player_id that row already
carries, under the Arabic name that row already carries. There is no second file, no second id space, and no name
matching anywhere in it.

**A zero is never drawn as a leader, and a side with no such player gets no line.** This is deliberate and it must not
be "fixed" into a zero. The rows are the competition's listed scorers, so a zero there says only that this listed player
has none, not that nobody in the squad takes penalties. A zero shown as a leading value is a claim the data cannot
support, and a row we do not draw is better than a claim we cannot support. An absent count is treated the same way as a
zero here, and only here: the number is a leader, not a stat. Absent and published-zero stay different things: a player
with a published 0 and no row drawn is correct, and a player with no published count and a 0 drawn is the defect.

**The row draws exactly where the stats block draws, and nowhere else.** It reads the same team row the block already
draws, so a fixture with no season view has no player rows and therefore no penalties row: there is nothing to read a
count from. No join and no coverage figure is needed to state that, and it must not be widened by matching a
competition or a player by name. The same holds per side: a side whose listed scorers carry no count above zero draws no
line on that side.

**Faces.** The face comes off the same row as the count and the Arabic name, the team file's own player row, keyed by
the ys_player_id it carries. Never looked up by name, never a silhouette, never another player's face. A row with no
face draws the player's initial on a disc in the card ink. The face keeps its own 32dp square: a slot that wraps its
content gives a real photo its bitmap's size and a letter its text's size, which is a head taller than the row and a
sliver, respectively, and the square is sized from the 16sp letter it has to hold, because an Arabic line box is about
1.87 times its font size and a 28dp square clipped that letter at every density.

**What the harness render proves.** `TeamStatsRenderTest` writes `team-block-full-tv1280x720.png` and
`team-block-full-tv2560x1183.png` from a fixture that carries a count and a face on its player rows, with a stand-in
loader, so the penalties row and the face slots appear in the picture. The stand-in draws a plain disc, not a face: the
picture proves the row and the slot, never the face itself. The fallback disc is asserted separately, on its ink, its
letter and its size.

## 18. Match details: the live detail contract

The details page reads two shapes from the live worker, and the block draws from them without guessing:

- `live_ticks.json` every 3 seconds: score, minute, status, events. Small, and never a source of lineup detail.
- `live_ticks.json?detail=1` every 30 seconds, plus once when a match starts or when it is opened: `lineup`, `cards`,
  `subs`. ETags differ per shape, so a 304 is "no change" and the page keeps what it drew.

**coverage is the gate.** `full` means the detail is there. `score_only` means score and events only, with no lineup and
no cards: the block draws nothing at all for it, exactly as it draws nothing for a match with nothing published. An
empty shell is not drawn because a field exists.

**name_state is the other gate.** `matched` means the name and the photo are confirmed and are drawn. `pending` means
they are not confirmed, the fields are null, and nothing may be invented. **A pending row is still drawn, with its
minute, its side and its type, and only the name and the face are absent.** A card that vanishes because the name is
unconfirmed is a different and worse failure than a card with no name on it: the first says nothing happened, the second
says something happened and we do not yet know who. The same rule as everywhere else on this page:
absent is an answer, and a placeholder name is not.

**lineup.** `lineup.home` and `lineup.away` carry `formation`, `is_probable`, `status`, `updated_utc`, `starters[]` and
`bench[]`. A starter is `id, name, short_name, number, position, photo, x, y`; a bench entry is the same minus `x` and
`y`. `is_probable` decides the title: true reads التشكيل المتوقع, false reads التشكيل, and the two never share a heading.
`updated_utc` is drawn as the as-of line, so a lineup that has gone stale says so rather than looking current.

**x and y** are 0 to 100: x across the pitch, y from that team's own goal toward the opponent's. A player whose x or y
is null gets no coordinate and no invented position, which in practice means the pitch is not drawn until the whole XI
carries both.

**cards[]** is `seq, minute, added, team, type, player_id, player_name, player_photo, name_state`, where type is
`yellow`, `red` or `second_yellow`. **subs[]** is `seq, minute, added, team, in{id,name,photo}, out{id,name,photo},
player_name, player_photo, name_state`, and `player_name` is the player who came on, which is the row's subject.

**Shirt numbers.** A starter carries `number`. A goal row draws a number only after the scorer-to-starter join is proved
on a real payload; until then the row draws its photo disc and no ring, because a decorative ring is a claim that a
number exists behind it.

**A match that has not kicked off** has no row of its own; its lineup lives under `upcoming[match_key]` and moves onto
the row when it starts. The block reads it from there rather than drawing nothing.
