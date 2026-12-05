# What the home bar can hold at 1280 for the radio chip

Measured, not rendered. The numbers come from the bar's own arithmetic in `screen-home/HomeScreenView.kt`
(`leftRow`) with the app's own faces at the bar's own sizes, measured through `TextPaint` at 11sp / 12sp / 14sp
in the harness (density 1, design width 1280). They are what the bar has to spend, in design units:

| item | width |
|---|---|
| the left row's budget (`designW / 2 - 240 - 8 - 30`) | **362.0** |
| settings chip + search chip + five 6dp gaps | 98.0 |
| the radio chip's word form (`8 + 14 + 4 + "الراديو"@11sp + 12`) | **65.8** |
| the radio chip's glyph form | 30.0 |
| the prayer strip with countdown + name + clock time | 139.7 |
| the prayer strip with countdown + name (no clock time) | 100.1 |
| one HDMI chip, full (`HDMI 1`) | 78.0 |
| one HDMI chip, narrow (`1`) | 44.0 |
| one HDMI chip, tight | 36.0 |

## What fits

| HDMI form | radio word + strip with time | radio word + strip without time | radio glyph + strip without time |
|---|---|---|---|
| full (78) | 459.5, **97.5 over** | 419.9, **57.9 over** | 384.1, **22.1 over** |
| narrow (44) | 391.5, **29.5 over** | **351.9, fits with 10.1 spare** | 316.1, fits |
| tight (36) | 375.5, 13.5 over | 335.9, fits | 300.1, fits |

## The answer

- With the strip keeping its **clock time**, the radio chip can be at most **36.3dp** - that is the 30dp glyph and
  6dp of air. Anything wider takes the countdown's room.
- With the strip keeping its **countdown and prayer name** but dropping the clock time (the form the bar already
  tries), the chip can be up to **75.9dp**, and the word form needs **65.8dp**: the wider chip he asked for fits
  with 10dp to spare, provided the two HDMI chips are the narrow `1` / `2` form.
- 67dp is inside that 75.9dp ceiling. It only pushed the countdown out because the strip was still asked for its
  clock time at the same time: 98 + 88 + 67 + 139.7 = 392.7, which is 30.7 over the 362dp budget, and the strip is
  the last thing placed, so it is the thing that shrinks.
- Above 75.9dp nothing gives but the search chip, an HDMI chip, or the strip's prayer name.

Rule for the bar, in one line: `chip <= 362 - 98 - 2 * hdmiWidth - stripWidth`, with `stripWidth` 139.7 with the
clock time and 100.1 without. The radio's own side of it is in `RadioChip` (label, playing state, press).

## His TV's real layout box: 1559x720

`HomeScreenView` scales the stage to the window, so at 1559x720 `designW` is 1559 and the left row has
`1559/2 - 278 = 501.5dp`. Measured with the same faces and sizes:

| HDMI form | strip | word chip (65.8) | name chip (175.5) |
|---|---|---|---|
| full (156) | with clock time (139.7) | 459.5, fits, 42.0 spare | 569.3, **67.8 over** |
| full (156) | countdown + name only (100.1) | 419.9, fits | 529.6, **28.1 over** |
| narrow (88) | countdown + name only (100.1) | 351.9, fits | **461.6, fits, 39.9 spare** |
| narrow (88) | with clock time (139.7) | 391.5, fits | 501.2, dead heat (0.3 spare) |

So on his TV the station name can be shown, but only with the HDMI chips in their narrow `1` / `2` form and the
prayer strip without its clock time (the countdown stays). At 1280x720 the name cannot be shown at all: the row has
362dp and the name chip needs 461.6 even in the cheapest arrangement, so the word is the widest form that fits
there. These are the three things the bar trades against each other; none of them is mine to choose.

`RadioChipView` implements the choice: give it `availableDp` and it picks the name, the word, or the glyph, and
never cuts a name.
