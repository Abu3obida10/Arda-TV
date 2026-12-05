# Arda TV design kit

The visual layer of `v3/design-kit`. Royal blue and gold on navy, one Kufi family for text, one for display,
21 vector icons, nine gradients, a focus frame that reads from three metres. Everything here is a token:
screens pick a token, never a raw colour, size or radius.

Contact sheet: `contact-sheet-tokens-2560x1440.png` and `contact-sheet-icons-1280x720.png` (harness renders,
not device screenshots).

## 1. Colour

Royal blue and gold, and nothing else. There is no turquoise, no purple and no green in the kit, and
`TokensTest.paletteStaysInTheRoyalBlueGoldFamily` fails the build if one appears. A healthy state is gold,
never green. Red exists for two things only: live and failure.

Surfaces (darkest to lightest)

| token | hex | use |
|---|---|---|
| bgDeep | #060A18 | page background |
| bgRaise | #0B1330 | raised page band, popup behind |
| card | #111C3D | default card body |
| cardStrong | #16244C | emphasised card, active prayer |

Lines

| token | hex | note |
|---|---|---|
| stroke | #7E8CAE | 1dp hairline, 4.5:1 on cardStrong |
| strokeHi | #B4C4E0 | 1dp hairline on a busy background |

Royal blue ramp: royal900 #081334, 800 #0D1E52, 700 #14307A, 600 #1B3E9C, 500 #2450C4, 400 #3D6FE0,
300 #6E96F0, 200 #A8C0FA. Text-safe on dark: 200 and 300 only. 400 to 900 are fills and gradient stops.

Gold ramp: gold700 #7A5E14, 600 #A8821F, 500 #C9A227, 400 #E3B341, 300 #F2CD6B, 200 #F8E2A0,
100 #FDF3D6. `focus` is gold400. Gold text on card is 7.8:1 or better.

Text: textPrimary #F5F2E9 (warm off-white, never pure white: pure white blooms on a TV panel),
textSecondary #C7D0E8, textMuted #94A1C0, textOnAccent #17110A (on gold fills).

Status: live #D42B3C is a badge fill, liveText #FF8A93 is the same message as text, liveSoft #8E1F2B is
the offline bar, error #F0705F.

Measured: every text token clears 4.5:1 on all four surfaces (lowest is textMuted on cardStrong at 5.8:1),
strokes clear 3:1, the focus ring clears 3:1. `TokensTest.everyTextTokenClearsContrastOnEverySurface` holds
these numbers.

The first cut's `teal`, `indigo`, `violet` and `ok` slots are kept as deprecated aliases so no screen breaks,
but they now hold royal and gold values. Migrate call sites to the named ramps.

## 2. Gradients

Nine tokens in `Gradients.ALL`. `angleDeg` is the direction the gradient flows, clockwise from "to the right":
0 left to right, 90 top to bottom, 45 and 135 the diagonals.

| token | angle | stops |
|---|---|---|
| hero | 90 | #0D1E52 0, #14307A .55, #060A18 1 |
| card | 45 | #16244C 0, #0B1330 1 |
| cardFocused | 45 | #2450C4 0, #14307A 1 |
| cardStrong | 45 | #1B3E9C 0, #0D1E52 1 |
| goldSheen | 45 | #F8E2A0 0, #E3B341 .5, #C9A227 1 |
| goldFocus | 90 | #FDF3D6 0, #E3B341 1 |
| island | 90 | #0A1430 at alpha 0.94, #0A1430 at alpha 0.62 |
| ticker | 0 | #0B1330 0, #14307A 1 |
| veil | 90 | #060A18 0, #0B1330 1 |

`CardArt.fill(context, gradient, cornerDp)` turns any of them into a rounded, hairlined drawable.
`CardArt.capsule` does the same for pills.

## 2b. Density: a dp threshold is not a screen-size threshold

His TV reports 1920x1080 at density 3, which is 640dp across. His phone reports about 930dp. So a branch
written as `widthPixels / density >= 900` is FALSE on his TV and TRUE on his phone: the layout is inverted
between the two devices, and the TV gets the branch that was written for a small window.

That is not one screen's bug. Every dp threshold in the tree was calibrated against a density his TV does not
have. So:

- Decide branches in pixels, never in dp. `widthPixels >= 1600` says big window on both of his devices and
  stays false on a genuinely small one.
- Size on the design surface, in surface pixels, and let the surface scale to the window. A rail at 312dp is
  33% of a 930dp phone and 49% of his 640dp TV: the same dp is a different share of every screen.
- The settings page still does both wrong: dp for every dimension, and a dp branch for the rail, the padding
  and the type. It is left alone until its redesign. `SettingsFillsHisWindowTest` pins its geometry at his
  window so any change to it is measured instead of eyeballed.
- A render at density 1 is not evidence about his TV. At mdpi dp and px agree, so every dp branch comes out
  right and every audit passes while his device gets something else; that is how two days of green hid a
  broken layout. Render at `w640dp-h360dp-xxhdpi`, his window, or the audit proves nothing about him.

## 2c. The box a screen lays out in

One rule, and it is the opposite of what a fixed-stage habit assumes:

**A screen keeps 720 units of height and derives its width from the window's aspect.** It does not keep 1280
units of width and derive its height.

His TV reports a 2560x1183 window, which is 2.16 to 1, not 16:9. `TvStage` gives every screen a surface as
tall as `Stage.H_DP` and as wide as the window's aspect asks, and scales by the width ratio. So:

- On his TV a screen lays out at **1559 x 720 units**, and gains 279 units of width.
- On a 16:9 window it lays out at **1280 x 720**, exactly as every harness render assumed.
- No screen ever lays out at 1280 x 591. That number comes from keeping the width fixed and letting the height
  follow, and it is wrong here: it takes 129 units of height off every screen, and the home's verse strip and
  ticker, the reciters player bar, the settings hint and the hisn browse row all fall off the bottom.

What that means when you lay a screen out:

- Pin to the edges and let the middle take what is left. A screen laid out at 1559 wide with its content
  pinned to a 1280-wide centre leaves 279 units of dead surface, which is the same complaint in a new place.
- Never size a row, a rail or a card row from a constant that assumes 1280 across.
- Type stays at its designed size: the scale is the width ratio, so 16sp is drawn at the same physical size it
  was on the 16:9 render.
- A page that genuinely cannot fit 720 units of height is the page's own problem, not the stage's. Do not solve
  it by shrinking the type; solve it by laying the page out to fit, or by scrolling it.

## 3. Type

Two faces, both bundled, both SIL Open Font License 1.1 (see section 7).

- Display: Reem Kufi (variable 400 to 700). Screen titles, scores, the clock. Sharper, more geometric Kufi.
- Text: Noto Kufi Arabic (variable 100 to 900). Everything else, including any string that must never fall
  back to a system face: it covers every Arabic letter, every harakah and the Quranic marks.

Scale in sp on the 1280x720 dp stage. Nothing renders below 16sp: that is the smallest size that reads from
three metres on a 720p panel, so the kit has no smaller step at all. `Type.MIN` is 16, not 12.

| token | sp | face |
|---|---|---|
| SCORE | 64 | Reem Kufi 700 |
| DISPLAY | 56 | Reem Kufi 700 |
| HERO | 38 | Reem Kufi 700 |
| HEADLINE | 34 | Reem Kufi 600 |
| TITLE_L | 30 | Noto Kufi 600 |
| TITLE | 26 | Noto Kufi 600 |
| BODY_L | 22 | Noto Kufi 400 |
| BODY | 20 | Noto Kufi 400 |
| LABEL | 18 | Noto Kufi 500 |
| CAPTION | 16 | Noto Kufi 500 |

Line height is `Type.LINE` (1.3x). Display steps use `Type.TRACK_DISPLAY` (-0.02) so big numbers do not drift.

Quran verse text with full Quranic annotation marks is not set in either face: use Amiri, which the app
already bundles for the verse strip.

## 4. Spacing, radius, shape

Spacing is a 4dp grid: XS 4, S 8, M 12, L 16, GAP 16, XL 24, XXL 32, XXXL 40, SCREEN 48.

Radius: CHIP 12, CARD_S 16, CARD 24, HERO 28, PANEL 28, PILL 999.

`CardShape` fixes the proportions so a card keeps its aspect on every panel:
MATCH 4:3, TILE 1:1, ROW 3:1, WIDE 21:9, PANEL, PILL. A screen picks a shape, never a raw width or height.

Icon sizes: SM 24, MD 32, LG 40, XL 48. An icon-only control never goes under 32. Adhkar is drawn as a
beaded ring and needs 40 or more to read as beads rather than a dotted circle.

## 5. Focus

`FocusFrame` wraps any focusable card: 4dp gold400 ring, an 8dp glow built from three stacked translucent
strokes (no shadow layer, cheap on a weak GPU), a 1.5dp bgDeep hairline just inside the ring so the gold
reads on a light card, and a 1.045 scale. It reserves 12dp on every side, so the ring is never clipped.

States are part of the contract: a card at rest uses `Gradients.card` with `Palette.stroke`, focused uses
`Gradients.cardFocused` with `Palette.gold600`. `CardView.artRest()` and `CardView.artFocused()` do both.

Motion: `Motion.FOCUS_MS` 140ms, `Motion.PANEL_MS` 220ms.

## 6. Icons

21 canonical icons in `Icons.CANONICAL`, each a vector drawable on a 24x24 grid, drawn with one 1.75 stroke,
round caps and round joins, no fill and no glyph character. At 48dp the stroke lands at 3.5dp.

home, tv-live, radio, quran, adhkar, prayer, football, calendar, star, settings, search, apps, hdmi, sun,
cloud, play, pause, volume, refresh, wifi-off, chevron.

Only `chevron` mirrors under RTL. Media transport never mirrors.

`bell` and `clock` are kept from the first cut as legacy names so no screen breaks. They are drawn in the
same system but are not part of the 21.

## 7. Fonts and licences

| file | family | licence | source |
|---|---|---|---|
| assets/fonts/kufi_v.ttf | Noto Kufi Arabic 2.109, variable 100 to 900 | SIL Open Font License 1.1, Copyright Google LLC | https://github.com/notofonts/arabic |
| assets/fonts/reemkufi_v.ttf | Reem Kufi, variable 400 to 700 | SIL Open Font License 1.1, Copyright 2015-2022 The Reem Kufi Project Authors | https://github.com/aliftype/reem-kufi |

Both are free to bundle and ship in a free or paid app, with no fee and no attribution requirement beyond
keeping the licence text with the font. The licence text of both ships in assets/fonts
(`OFL-NotoKufiArabic.txt`, `OFL-ReemKufi.txt`). Neither file is modified, so the Reserved Font Name rules are
satisfied as they stand: do not rename the families inside the fonts.

## 8. Arabic and RTL

Every token names a logical side, never a physical one: there is no `left` or `right` in the kit, and
`TokensTest.rtlTokensNameNoSide` checks it. Text is laid out RTL with Latin digits (`Digits.toLatin` folds
Arabic-Indic digits), which is what the launcher uses everywhere: 3:50:00, 1448, 5:04 ص.

## 9. Nothing clipped, no ellipsis

`Txt.make` and `Txt.display` set `ellipsize = null`. `ArdaText` shrinks by 1sp at a time down to the 16sp
floor, then wraps onto a second line. A string that still does not fit means the layout is wrong, not the
string. `TokensTest.nothingIsEverTruncated` fails the build if an ellipsis comes back.

## 10. Tests

`TokensTest` runs on a plain JVM, no device and no Robolectric: palette hue families, contrast on every
surface, nine gradients and their stops, the 16sp floor, the 4dp grid, the 21 icons in one stroke, the
ellipsis ban, the font licences, and the RTL naming rule.

## Theme set (supersedes the single-palette sections above)

User rule, relayed 17:52: royal blue and gold stays the default main theme. Teal, emerald and green are
allowed inside their own theme sets. Purple is banned in every theme and TokensTest fails on it.

`Themes.current` drives `Palette` and `Gradients`, so a screen asks for a slot and never a colour.
Every theme fills the same slots, owns its nine gradient stops, and carries a layout variant id.
The variants are structurally different layouts, not recolours.

| Theme id | Hues | Layout variant | Structure | Art |
|---|---|---|---|---|
| ROYAL (default) | blue + gold | ROYAL_ROW | wide hero card over one row of six cards | round corners |
| TEAL_MINT | teal/mint + mint | MINT_ASYMMETRIC | tall feature tile, 2x3 small grid, icon rail on the edge | round corners |
| EMERALD_GOLD | emerald + gold | EMERALD_SPLIT | prayer/verse column beside a 3x2 grid | round corners |
| NAVY_GOLD_PATTERN | navy + gold | NAVY_CUT | centred tab bar, three staggered cards | cut corners (20dp chamfer) + Islamic geometric pattern |

Contrast floors are the same for every theme: text 4.5:1 on all four surfaces, stroke/strokeHi/focus 3:1,
`textOnGold` on gold400 and `textOnAccent` on accent500 at 4.5:1 (teal uses a dark label, the others white).
Worst measured text ratio per theme: ROYAL 5.84, TEAL_MINT 6.41, EMERALD_GOLD 5.94, NAVY 5.77.
Cut corners and the pattern are theme art (`ThemeArt.kt`: `ChamferDrawable`, `PatternTile`), applied through
`ThemeArtwork.surface()` / `pattern()` and `CardView.themeArt()`. The v2 mockups were used for colour
relationships, pattern treatment and layout ideas only.

## Two more themes (second patch)

| Theme id | Look | Layout variant | Art |
|---|---|---|---|
| DAY (النهاري) | genuinely light: paper surfaces, navy-ink text, royal blue accent, gold fills | DAY_AIRY (search pill, big clock block, 2x2 wide cards) | SOFT corners (1.6x radius), no pattern |
| SILVER_GREY (الرمادي الفضي) | dark cool grey, slate accents, muted gold | SILVER_BANDS (four full-width horizontal bands with a side bar) | SQUARE corners (0.25x radius) + 45 degree hairline pattern |

Light theme contrast: the same floors hold. Worst text 4.93 (textMuted on cardStrong), stroke 3.59, focus ring is a deeper gold (`focus` is now a slot, gold400 on the dark themes) and gold/accent text uses gold700/accent700 because gold400 and accent300 are fills on light surfaces. SILVER worst text 5.34, stroke 3.83. Purple stays banned in both.
