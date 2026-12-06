# Release signing

## The key

| | |
|---|---|
| Keystore | `arda-release.jks` (PKCS12, RSA 4096, SHA384withRSA) |
| Alias | `arda` |
| Subject | `CN=Arda Launcher, OU=Launcher, O=Mostafa Hassan, L=Alexandria, C=EG` |
| Valid | 2026-12-06 → 2054-04-23 (10000 days) |
| **Cert SHA-256** | `A8:48:15:0A:D7:2F:F6:89:64:D1:E0:62:D4:B3:72:EE:57:70:93:9A:FB:31:1D:30:23:73:A4:70:B6:3E:73:3A` |
| Cert SHA-1 | `36:5E:CA:97:1F:2C:A8:E3:CF:40:EC:18:89:FD:24:DD:11:9F:D1:67` |

The SHA-256 above is the identity of this app. The updater must refuse any
downloaded APK whose signing certificate digest differs from it.

## Where it lives (and where it must never live)

- **Never in this repository**, and never in the public updates repository
  (`Abu3obida10/Arda-Launcher-Updates`). `.gitignore` blocks `*.jks`,
  `*.keystore` and `signing.properties` as a second line of defence.
- Working copy on the build box: `/downloads/arda-signing/`
  - `arda-release.jks`
  - `signing.properties` (storeFile / storePassword / keyAlias / keyPassword), mode 0600
- Durable backup: the user's Instinct vault, two entries (values are write-only,
  nobody can read them back):
  - `arda-launcher-release-keystore (PKCS12 base64)` — the whole keystore, base64
  - `arda-launcher-release-keystore password` — the store/key password

### Recovering the key on a fresh box

```bash
tools vault write-file --name "arda-launcher-release-keystore (PKCS12 base64)" --key password
# -> prints a path holding the base64; decode it:
base64 -d <that-path> > /downloads/arda-signing/arda-release.jks
tools vault write-file --name "arda-launcher-release-keystore password" --key password
# -> read that path inside the signing command only, never echo it
```

Then rewrite `/downloads/arda-signing/signing.properties` with that password and
verify the fingerprint matches the table above before signing anything.

## How the build uses it

`launcher/build.gradle` reads `$ARDA_SIGNING_DIR/signing.properties`
(default `/downloads/arda-signing/signing.properties`). If it is missing, any
`packageRelease` task fails on purpose. It never falls back to the debug key:
the debug keystore is regenerated per machine, so an APK signed with it can
never be updated over.

## Version encoding

`versionCode = major*10000 + minor*100 + patch`, and the git tag is `vX.Y.Z`.
`v0.1.3` → `103`. The updater compares `BuildConfig.VERSION_CODE` with the
number decoded from the latest release tag, so the two must stay in step.

## Install note

Builds up to `v0.1.2` were signed with the Android debug key and cannot be
updated over. Installing `v0.1.3` or later requires uninstalling the old copy
once (settings are not preserved across that uninstall).
