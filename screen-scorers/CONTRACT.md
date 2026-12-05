# screen-scorers: how the host drives this screen

Module: `:screen-scorers`, package `com.uobidah.madridtv.scorers`. A library module with no network, no storage of
its own and no navigation. It receives data, draws it, and reports back through listeners.

## Constructor

```kotlin
val screen = ScorersScreen(context)          // a FrameLayout, layoutDirection RTL, fills its parent
```

## Inputs the host sets before or after binding

```kotlin
screen.crests   = { teamId: String? -> Drawable? }   // club crest by FotMob team id; null draws the initial on a disc
screen.photos   = { playerId: String? -> Drawable? } // player photo by FotMob player id; null draws the initial on a disc
screen.store    = prefStore                          // ScPrefStore, two methods: readString/writeString
screen.onRetry  = { /* the host reloads the feed */ }
screen.onExit   = { /* the host leaves the screen */ }
```

`ScPrefStore` is the host's own preference file. The module never touches Android storage. Until `store` is set the
default layout is used and nothing is written. Key: `ScorersPrefs.KEY` (`sc_theme`), values `podium`, `cards`, `bars`.

## Data: the host fetches, the screen never does

```kotlin
val body: String = /* the published league_scorers.json, exactly as fetched */
val all = ScorersParser.parse(body)          // List<ScCompetition>, straight from the file
val entries = ScorersPresenter.entries(all)  // List<ScEntry>, only the competitions the file lists
screen.bind(entries)                          // first call draws the screen
screen.bind(entries, stale = true)            // same list from a saved copy, after a failed load
```

`bind(list, stale)` is idempotent and cheap: call it again whenever a new body arrives. An empty list draws nothing,
never a blank labelled row. `stale = true` adds the "نسخة محفوظة" marker to the title bar.

## Refresh

```kotlin
screen.refreshLayout()   // re-reads the stored layout, for when the settings row closes
screen.showLayout(design) // forces one layout without writing the store (settings preview)
```

## Leaving

`onExit` is called on D-pad BACK (key up) and the key is consumed. If `onExit` is null the screen returns false and the
host's own back handling runs.

## Load failure

```kotlin
screen.showFailure()   // "تعذّر تحميل البيانات" plus a retry button that calls onRetry
```

## Read-only state for a host that draws its own chrome

```kotlin
screen.layout // the ScDesign on screen right now
```

## What is stubbed

Nothing in the data path. The only stand-ins are the two drawable callbacks: if the host passes no `crests` or
`photos`, every crest and photo is drawn as the initial on a disc. No network call, no image loading and no
navigation lives in this module.

## Dependencies outside the module

`project(":core-contracts")` and `project(":design-kit")`. Nothing else, and nothing from `app/`.
