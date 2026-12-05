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

## What is not verified

- **Content.** Nothing on this box can listen to a stream. The identity of each url rests on the edge's own
  announcement and on the directories that publish it for this station, not on hearing the recitation.
- **Playback on the TV.** The module's tests use a fake engine. The Media3 engine has not run on the JVC.
- **Other stations.** Deliberately absent: every other Egyptian stream found could not be identified beyond a name
  in a directory, and a wrong station is worse than a short list. Adding one is a single entry in `RadioStations.ALL`.
