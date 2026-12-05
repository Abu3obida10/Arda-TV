# Station list: the urls in `RadioStations.kt` and what they answered

Every url below was fetched from the build box on **2026-12-04** with
`curl -sSL -D headers -o body --max-time 12 -r 0-200000 <url>`, and the response is recorded here.
Nothing here was remembered or reconstructed: a station that does not play is worse than no station.

## إذاعة القرآن الكريم من القاهرة

| # | url | status | content-type | edge identity | bytes received |
|---|---|---|---|---|---|
| 1 (primary) | `https://stream.zeno.fm/tv0x28xvyc9uv` | `302` then `200` | `audio/mpeg` | `icy-name: Egypt Quran Radio`, `icy-br: 80` | 288,202 bytes in 12 s, cut by the timeout because a live stream never ends |
| 2 (fallback) | `https://stream.radiojar.com/8s5u5tpdtwzuv` | `302` then `200` | `audio/mpeg` | `icy-name: Mini2's Broadcast` | 122,176 bytes in 12 s, same reason |

How the two were identified:

- `stream.zeno.fm/tv0x28xvyc9uv` is the fallback the LG webOS "Quran Radio Cairo" app publishes for this station,
  and its edge announces itself as *Egypt Quran Radio*.
- `stream.radiojar.com/8s5u5tpdtwzuv` is the url the Radio Browser directory lists for
  "إذاعة القرآن الكريم من القاهرة" and the url several station lists use for it. Its edge announces a generic
  streamer label (`Mini2's Broadcast`), which is why it is the fallback and not the primary.

The station's own site, `https://misrquran.gov.eg/`, was also checked: its bundle
(`/js/app.e406918a.js`) carries one stream url,
`https://service.webvideocore.net/CL1olYogIrDWvwqiIKK7eCxOS4PStqG9DuEjAr2ZjZQtvS3d4y9r0cvRhvS17SGN/a_7a4vuubc6mo8.m3u8`,
which answered `200 application/vnd.apple.mpegurl` with a master playlist carrying a single **1280x720 video**
variant. That is the official source and it is not shipped here: a video variant on a 1 GB TV costs decode work for
a radio screen with no video. It is the first thing to try if both mp3 edges ever die.

## Recitation stations, added 2026-12-05

He said the bar's slot should switch stations, so the list grew. Each url below was fetched with
`curl -sSL -o body --max-time 8 <url>` and then **decoded**: `ffmpeg -i body -af volumedetect` read the audio out of
the capture and measured a level, which is what separates a stream that plays from one that only answers `200`. The
name each url belongs to comes from the catalogue that serves it: `https://mp3quran.net/api/v3/radios?language=ar`
maps that exact url to that exact name.

**The catalogue's own host is not reliable.** Every url the catalogue publishes is on `backup.qurango.net`, and on
2026-12-05 that host answered `500` from its own nginx on roughly half of all requests: 2 of 5, then 2 of 5, then 1 of
3, with a 177-byte html body. `qurango.net` serves the same stations from the same service and answered `200
audio/mpeg` on 12 of 12 requests for the six below. So `qurango.net` is the primary url in the app and the
catalogue's own url is the fallback, which is what `Station.urls` is for.

**Shipped (seven)**: إذاعة القرآن الكريم من القاهرة، عبدالباسط عبدالصمد، محمد صديق المنشاوي، محمود خليل الحصري،
ماهر المعيقلي، عبدالرحمن السديس، مشاري العفاسي. The column shows four rows and scrolls by whole rows, so the list is
longer than the screen without a row ever being cut.

| station | url | status | content-type | received in 8 s | decoded | mean level |
|---|---|---|---|---|---|---|
| عبدالباسط عبدالصمد | `https://qurango.net/radio/abdulbasit_abdulsamad` | `200` | `audio/mpeg` (127 kb/s) | 372,279 B | 23.27 s | -22.3 dB |
| محمد صديق المنشاوي | `https://qurango.net/radio/mohammed_siddiq_alminshawi` | `200` | `audio/mpeg` (127 kb/s) | 380,471 B | 23.78 s | -20.6 dB |
| محمود خليل الحصري | `https://qurango.net/radio/mahmoud_khalil_alhussary` | `200` | `audio/mpeg` (127 kb/s) | 376,375 B | 23.52 s | -19.0 dB |
| ماهر المعيقلي | `https://qurango.net/radio/maher` | `200` | `audio/mpeg` (127 kb/s) | 380,471 B | 23.78 s | -14.2 dB |
| مشاري العفاسي | `https://qurango.net/radio/mishary_alafasi` | `200` | `audio/mpeg` (127 kb/s) | 376,375 B | 23.52 s | -18.7 dB |
| عبدالرحمن السديس | `https://qurango.net/radio/abdulrahman_alsudaes` | `200` | `audio/mpeg` (127 kb/s) | 376,375 B | 23.52 s | -11.0 dB |

Every one of the six answered `200` with decoded audio on two separate passes, a few minutes apart. Each one also
keeps its catalogue url (`https://backup.qurango.net/radio/<same path>`) as the fallback.

**Verified but held back: سعد الغامدي.** `https://backup.qurango.net/radio/saad_alghamdi` answered `200 audio/mpeg`
(338,876 B in 6 s, decoded, -18.8 dB) on 2 of 4 requests, but `https://qurango.net/radio/saad_alghamdi` answered
`502` on all 4 requests. A station that fails half the time is a control that does nothing, so it is a constant in
`RadioStations` and not in `ALL`. Adding it is one line once its host is up.

Candidates dropped, and why:

- **شيخ أبو بكر الشاطري** (`/radio/shaik_abu_bakr_al_shatri`): `500` with a 177-byte html body, twice. It is in the
  catalogue, but it did not serve audio when asked, so it is not in the app.
- Every other entry in the catalogue is a reciter this launcher has no reason to prefer over the ones above; the
  list is meant to be a handful, not 177 rows.

Every candidate was asked twice before it was accepted, and the ones that failed were asked again until the pattern
was clear: a station is in the list because it played every time it was asked, not because it played once.

## What is not verified

- **Content.** Nothing on this box can listen to a stream. The identity of each url rests on the edge's own
  announcement and on the directories that publish it for this station, not on hearing the recitation.
- **Playback on the TV.** The module's tests use a fake engine. The Media3 engine has not run on the JVC.
- **Reciter identity by ear.** The recitation streams were verified as *playing* (decoded audio, measured level) and
  as *named* by the catalogue that serves them, but nothing here can hear the voice, so the reciter is confirmed by the
  catalogue's own url-to-name mapping and not by recognition.
- **Other Egyptian stations.** Nothing beyond إذاعة القرآن الكريم من القاهرة was added: the other Egyptian streams found
  could not be identified beyond a name in a directory. Adding one is a single entry in `RadioStations.ALL`.
