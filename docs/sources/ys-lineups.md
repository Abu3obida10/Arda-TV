# YSscores match_lineup endpoint

Source document for the data lanes. Written 2026-12-05 by the data-feed lane from three live responses (reading window 08:30 to 08:33 Cairo). The raw bytes of those three responses are committed next to this file under `samples/`.

## What the endpoint is

`GET https://www.ysscores.com/ar/match_lineup?match_code=<match id>` with header `X-Requested-With: XMLHttpRequest` returns one JSON object describing a match's coaches, formations, lineups and injured players.

## How the URL was derived (nothing guessed)

The match page URL pattern `https://www.ysscores.com/ar/match/<id>/x` is the one advertised in the team_stats producer's note. On 2026-12-05 the page for match 5868152 was fetched (HTTP 200, 238149 bytes).

1. In the served static HTML, both coach blocks (`coach_home_title`, `coach_away_title`) contain the placeholder "غير متوفر" with an unknown-man image. The names are filled in by JavaScript after load. A reader that parses only the static HTML finds no coach at all.
2. The page's script list advertises `https://www.ysscores.com/app-js/lineup.js?v=6b0ac33c`. That script fills the coach elements from an ajax call: base URL + the literal path `match_lineup`, with parameter `match_code`.
3. The base URL comes from the page itself: `<div id="web_site_link" link="https://www.ysscores.com/ar/">`.
4. The match id comes from the page's own hidden `match_code` input (value 5868152 on that page).

Base, path and parameter all come from the page and its own script. No segment was invented.

Request discipline observed while reading: 5 seconds or more between requests to the host, and stop for the day on the first 403 or 429. Measured earlier the same day: 0.4 s pacing drew a 429 after 28 pages; 5.2 s pacing over 82 pages returned all 200.

## Verified fields

Verified against three real responses, committed under `samples/`:

| sample file | match_code | match | date | match_status |
|---|---|---|---|---|
| ys-match-lineup-5868152.json | 5868152 | Athletic Club v Real Madrid | 2026-12-06, not started | 0 |
| ys-match-lineup-5749771.json | 5749771 | Bologna v AS Roma | 2026-12-04, finished | 4 |
| ys-match-lineup-5868239.json | 5868239 | Real Sociedad v Real Madrid | 2026-12-02, finished | 4 |

Top-level keys in all three responses: `info`, `lineup`, `lineup_injureds`.

### info

- `match_status`: 0 for the pre-match match, 4 for the two finished ones. Only these two values observed.
- `type_formation`: 2 pre-match, 0 in both finished matches. See the unverified section.
- `home_formation`, `away_formation`: strings, e.g. "4-2-3-1", "3-4-3", "3-4-2-1".
- `home_team`, `away_team`: numeric YSscores team ids. For 5868152 these are 8315 home and 8633 away, the same ids our own match_stats.json records for that match_key.
- `home_coach`, `away_coach`: objects with `id`, `title` (Arabic), `link`. Populated even pre-match (match_status 0), before any lineup is official.
- `home_r_coach`, `away_r_coach`: numeric coach rating in the finished matches (6.9/6.6 and 6.3/7.1), null pre-match.

### lineup

Object keyed by team id. Per team, an object keyed by position group letter `G`, `D`, `M`, `F`, `S`; each group holds that line's starters. Example: the 4-2-3-1 of match 5868152 reads as G1 D4 M2 F3 S1. All three responses list 11 per side.

Each slot object carries:

- `team_id`
- `player`: `row_id`, `title` (Arabic name as the site writes it), `player_number`, `image` (URL), `age`, `position` (Arabic role text, e.g. "حارس المرمى"), `link` (player page), `team` (object with `row_id`, `title`, `short_title`, `full_title`, `status`, `image`, `link`)
- `type`: the string "lineup" in every slot observed
- `position`: the group letter
- `formation_position`: integer index within the group
- `rating`: string like "7.1" in the finished matches, null pre-match
- `captain`, `goal`, `assist`, `yellow`, `red`, `own_goal`, `man_match`: per-player flags and counters
- `substitute`, `substitute_time`, `substitute_plus`: present on every slot; meaning not cross-checked, see below
- `player_lineup`: present; not characterized further

### lineup_injureds

Object keyed by team id; each value is a list of unavailable players with the same `player` object shape as above. Counts observed: 5 and 3 for match 5868152, 5 and 4 for match 5868239.

## What could NOT be verified

type_formation is 2 for the pre-match match and 0 for the two played ones; I infer 2 marks an expected (not confirmed) pre-match lineup, but the endpoint does not say so. Whether the pre-match 11 is official or predicted is not verifiable from the endpoint. Bench players did not appear in any of the three responses (11 starters only), so whether substitutes are listed for other matches is unverified; the substitute_* fields exist but I did not cross-check them against a known substitution. Only 3 matches read in total, so coverage across competitions is open.
