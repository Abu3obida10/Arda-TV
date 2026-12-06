#!/usr/bin/env bash
# One command that proves a build before it reaches the user.
#   ./tools/verify.sh
# Prints PASS/FAIL per check, writes per-screen PNGs, exits non-zero on any failure.
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export ANDROID_HOME="${ANDROID_HOME:-/downloads/android-sdk}"
export JAVA_HOME="${JAVA_HOME:-/downloads/toolchain/jdk-17.0.21.1+2}"
export PATH="$JAVA_HOME/bin:$PATH"
GRADLE="${GRADLE:-/downloads/toolchain/gradle-8.9/bin/gradle}"
BT="$ANDROID_HOME/build-tools/35.0.0"
OUT="${HARNESS_OUT:-/downloads/madrid-harness}"
APK="$ROOT/launcher/build/outputs/apk/release/launcher-release.apk"
SHOTS="$ROOT/launcher/build/screenshots"

EXPECT_PACKAGE="com.uobidah.madridlauncher"
EXPECT_MIN_SDK="30"
EXPECT_TARGET_SDK="30"
EXPECT_ABI="armeabi-v7a"

FAILED=0
pass() { printf '  PASS  %s\n' "$1"; }
fail() { printf '  FAIL  %s\n' "$1"; FAILED=1; }
check() { if [ "$2" = "$3" ]; then pass "$1 ($3)"; else fail "$1 (expected $3, got $2)"; fi; }

echo "== 1/4 build: release APK, then the headless suite"
LOG="$ROOT/build-verify.log"
: > "$LOG"
rm -rf "$SHOTS"
if "$GRADLE" -p "$ROOT" assembleRelease --console=plain > "$LOG" 2>&1; then
  pass "assembleRelease"
else
  fail "assembleRelease (see build-verify.log)"
  tail -20 "$LOG"
fi
# The test JVM and the Gradle daemon do not both fit in this box's memory, so the
# suite runs daemonless with a bounded heap.
"$GRADLE" --stop > /dev/null 2>&1
if "$GRADLE" -p "$ROOT" testDebugUnitTest --no-daemon -Dorg.gradle.jvmargs=-Xmx800m --console=plain >> "$LOG" 2>&1; then
  pass "testDebugUnitTest (headless screen walk)"
else
  fail "testDebugUnitTest (see build-verify.log)"
  tail -20 "$LOG"
fi

echo "== 2/4 screenshots"
mkdir -p "$OUT/screenshots"
COUNT=$(ls "$SHOTS"/*.png 2>/dev/null | wc -l)
if [ "$COUNT" -ge 6 ]; then
  cp "$SHOTS"/*.png "$OUT/screenshots/"
  pass "$COUNT screens rendered to $OUT/screenshots"
else
  fail "only $COUNT screens rendered (expected at least 6)"
fi

echo "== 3/4 APK contract"
if [ -f "$APK" ]; then
  BADGING="$("$BT/aapt2" dump badging "$APK" 2>/dev/null)"
  TREE="$("$BT/aapt2" dump xmltree --file AndroidManifest.xml "$APK" 2>/dev/null)"

  PKG=$(printf '%s\n' "$BADGING" | sed -n "s/^package: name='\([^']*\)'.*/\1/p" | head -1)
  MIN=$(printf '%s\n' "$BADGING" | sed -n "s/.*sdkVersion:'\([0-9]*\)'.*/\1/p" | head -1)
  [ -n "$MIN" ] || MIN=$(printf '%s\n' "$TREE" | sed -n 's/.*minSdkVersion(0x0101020c)=\([0-9]*\).*/\1/p' | head -1)
  TGT=$(printf '%s\n' "$BADGING" | sed -n "s/.*targetSdkVersion:'\([0-9]*\)'.*/\1/p" | head -1)

  check "package" "$PKG" "$EXPECT_PACKAGE"
  check "minSdk" "$MIN" "$EXPECT_MIN_SDK"
  check "targetSdk" "$TGT" "$EXPECT_TARGET_SDK"

  ABIS=$(unzip -l "$APK" | awk '{print $4}' | grep '^lib/' | cut -d/ -f2 | sort -u | tr '\n' ' ' | sed 's/ *$//')
  if [ -z "$ABIS" ]; then
    pass "no native libraries in the APK"
  elif [ "$ABIS" = "$EXPECT_ABI" ]; then
    pass "native libraries: $ABIS only"
  else
    fail "native libraries: '$ABIS' (device supports $EXPECT_ABI only)"
  fi

  STRAY=$(unzip -l "$APK" | awk '{print $4}' | grep '^lib/' | grep -v "^lib/$EXPECT_ABI/" | head -5)
  if [ -z "$STRAY" ]; then pass "no library outside lib/$EXPECT_ABI"; else fail "libraries outside lib/$EXPECT_ABI: $STRAY"; fi

  if printf '%s\n' "$BADGING" | grep -q "native-code: '$EXPECT_ABI'"; then pass "manifest native-code is $EXPECT_ABI"; else fail "manifest native-code missing $EXPECT_ABI"; fi

  if printf '%s\n' "$TREE" | grep -q 'android.intent.category.HOME'; then pass "HOME category declared"; else fail "HOME category missing"; fi
  if printf '%s\n' "$TREE" | grep -q 'android.intent.category.LEANBACK_LAUNCHER'; then pass "LEANBACK_LAUNCHER category declared"; else fail "LEANBACK_LAUNCHER category missing"; fi
  if printf '%s\n' "$BADGING" | grep -q "leanback-launchable-activity.*banner="; then pass "TV banner present"; else fail "TV banner missing"; fi
  if "$BT/apksigner" verify "$APK" > /dev/null 2>&1; then pass "APK signature verifies"; else fail "APK is not signed"; fi

  SIZE=$(du -h "$APK" | cut -f1)
  printf '  INFO  %s (%s)\n' "$APK" "$SIZE"
else
  fail "no release APK at $APK"
fi

echo "== 4/4 result"
if [ "$FAILED" -eq 0 ]; then
  echo "HARNESS PASS  screens: $OUT/screenshots"
  exit 0
else
  echo "HARNESS FAIL"
  exit 1
fi
