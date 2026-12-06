# Arabic and RTL rules

Binding for every screen. The user set these on 2026-12-06; a change needs his word, not a preference.

## 1. Digits are Latin, everywhere

`0123456789`. No Arabic-Indic `٠١٢٣٤٥٦٧٨٩` reaches a screen. Not the date, not the clock, not the countdown, not the
score, not the minute, not the table position, not a page number, not a verse count, not a pane number.

Why: the user read Arabic-Indic `٥` as `٧` and `٠٠:٠٠` as a cut time, and read `٢٩/١١` as `١١/٢٩`. A digit that can be
misread is a wrong fact, not a style.

How it is enforced:

- `design-kit` `Txt` folds every string it makes through `Digits.toLatin`. Any screen that builds text with `Txt.make`
  or `AmTheme.label` or `HomeViews.text` is Latin by construction.
- A view that must not go through the kit's shrink-to-fit measure (short fixed lines, canvas drawing) is responsible for
  its own digits, and it writes them Latin. It does not convert.
- Reading Arabic-Indic is still allowed and wanted on the way **in**: `Digits.toLatin`, `HomeModelBuilder.toLatinDigits`,
  `ScorersFormat.latinDigits`, `TeamStatsReader`, `Youm7.westernDigits`, `ChannelIndex` all turn a source's Eastern
  digits into Latin. Converting in is correct; converting out is banned.
- There is no `arabicDigits()`. Three of them were deleted on 2026-12-06 (`screen-allmatches`, `screen-home`,
  `screen-quran`), plus `browser-player`'s `arabicDigit()` and `QuranText.arabic()`. Do not bring one back.

## 2. Dates are day first

`29/11`, `4/12`, `5/12`: day/month, Latin, no zero padding, matching the word form `29 نوفمبر` used elsewhere. Never
month/day. A numeric date never changes meaning because of the reading direction: the number run is drawn left to
right inside an RTL line, so day stays on the left of the slash.

## 3. Unknown values say which kind of unknown they are

Two states, two phrases, and they are not interchangeable:

- `لم يُعلن بعد` — a source exists and will publish it later: the commentator, the channel, the expected lineup.
- `متحدش` — no source determined it and nothing is pending: a kickoff time nobody published, a value that was never set.

`غير متاح` stays for a field that is simply not available on this build or this device (prayer times, weather, a
competition with no source). Never invent a value to fill the gap, and never print a zero for one.

## 4. One term per concept

- القناة (the channel), القنوات (a list), البث (the stream), المعلق (the commentator), الملعب, الحكم.
- المباراة in running text, and the pill's short words مباشر / انتهت / متأجل.
- التشكيلات is the tab; التشكيل is one confirmed sheet; التشكيل المتوقع is the projection. They are not synonyms.
- الهدافون is the list, هدافو البطولات is the screen title, الهداف is one man.
- التبديلات, الغائبون, الأساسيون, البدلاء.

## 5. Voice

The app speaks **simplified Modern Standard Arabic**. Egyptian colloquial is not allowed outside the developer
diagnostic screens (`tv-input`, `device-booster`), where it stays.

Two phrases keep their spoken form on the user's explicit instruction and are not to be "corrected" to MSA:
`لم يُعلن بعد` and `متحدش`.

One term per idea, and the same idea does not get a second word on a second screen. A sentence the user would not
accept reading on a television does not ship. Mixed register inside one screen is a defect: do not put `مفيش` beside
`لم تُنشر`.

## 6. A counted noun takes its Arabic form

A number in front of a noun is not "the number, then the noun". The noun changes with the count:

| Count | Form | Example |
| --- | --- | --- |
| 1 | singular, the numeral usually dropped | `قبل دقيقة` · `قناة واحدة` |
| 2 | the dual | `قبل دقيقتين` · `قناتان` |
| 3 to 10 | the plural | `5 دقائق` · `5 قنوات` |
| 11 and up | the singular again | `20 دقيقة` · `11 قناة` |

`ArabicMinutes` (`data-prayer-weather`) and `ArabicText.Noun` (`data-feed`) already carry these four cases. Build a new
counted phrase on one of them, or repeat the four cases; never write `"$n قناة"`.
