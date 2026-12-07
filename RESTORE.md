# Restoring this repo

Two artifacts exist outside the machine that built 0.1.25. Both were checked by
restoring from them, not by trusting a hash alone.

## 1. Full history (preferred)

    cat arda-launcher.bundle.part-aa arda-launcher.bundle.part-ab arda-launcher.bundle.part-ac > arda-launcher.bundle
    sha256sum arda-launcher.bundle   # eaff56adc6b1fe1381c0b5f6651cc3a0174c06eadea969c867e97e6bd6f03a6d
    git bundle verify arda-launcher.bundle        # "The bundle records a complete history"
    git clone arda-launcher.bundle madrid-launcher
    cd madrid-launcher && git log --oneline -1    # 9f96453 0.1.25: pin fontScale to 1.0 in the design surface

The parts are 18,000,000 + 18,000,000 + 1,251,035 bytes. Bundle size 37,251,035.

## 2. Source only (emergency, no history)

    mkdir madrid-launcher && tar -xzf arda-launcher-head-9f96453.tar.gz -C madrid-launcher

192 entries, 72 Kotlin, sha256 8bbf4b07c41d68daf9a2ee275af3bce8bef9c169014d5ed2c2f9b8e35c36a643.
This restores the tree but not the commits, so it cannot tell anyone why a
change was made.

## What neither archive carries

    JAVA_HOME=/downloads/toolchain/jdk-17.0.21.1+2
    ANDROID_HOME=/downloads/android-sdk
    ARDA_SIGNING_DIR=/downloads/arda-signing
    local.properties: sdk.dir=/downloads/android-sdk

    Gradle 8.9 at /downloads/toolchain/gradle-8.9/bin/gradle (the wrapper is in
    the repo, but a box with no network cannot fetch a distribution).
    build-tools 35.0.0 for aapt.

    Test fixtures the harness reads by absolute path, all under /downloads:
    team_crests.json, match_stats.json, player_names_ar.json, match_center.json,
    channels_frequencies.json. Renders are blank without them.

## Signing key, and why it is the most fragile part

The release key is at /downloads/arda-signing/arda-release.jks with
signing.properties beside it. It is NOT in this repo and must never be. The APK
it signs has certificate SHA-256
a848150ad72ff68964d1e062d4b372ee5770939afb311d302373a470b63e733a.

Losing it is worse than losing this source: an APK signed with a different key
cannot install over an existing one, so the only path is uninstall and
reinstall, which wipes the user's settings. If this key exists only on the
machine that built the last release, back it up before anything else.

## Build and test

    gradle --offline --no-daemon -PnoMinify :launcher:assembleRelease
    gradle --offline --no-daemon :launcher:testDebugUnitTest

-PnoMinify is for speed on a slow box; minification is off for the size work
that has not happened yet. Tests run one JVM per class (see launcher/build.gradle):
each render test captures a 1920x1080 ARGB bitmap, and sharing one JVM at 640m
made later classes miss Compose's 60-second idle budget and report a false red.
