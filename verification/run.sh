#!/bin/sh
# Compiles and runs the three JVM checks. Needs kotlinc 2.0.x and org.json on the classpath.
#
#   KOTLINC=/path/to/kotlinc  JSON_JAR=/path/to/json-20240303.jar  sh verification/run.sh
#
# None of the checks touch Android or Compose: the composables are not compiled here.
set -e
KOTLINC=${KOTLINC:-kotlinc}
JSON_JAR=${JSON_JAR:-json.jar}
SRC=launcher/src/main/java/com/uobidah/madridlauncher/feature/prayer
AUDIO=launcher/src/main/java/com/uobidah/madridlauncher/feature/audio
OUT=${OUT:-/tmp/prayer-verification}
mkdir -p "$OUT"

$KOTLINC -nowarn -cp "$JSON_JAR" \
  $SRC/PrayerLocation.kt $SRC/PrayerFile.kt $SRC/PrayerResolver.kt $SRC/AdhanSchedule.kt $SRC/AdhkarWindows.kt \
  verification/PrayerCheck.kt -include-runtime -d "$OUT/check.jar"
java -Dfile.encoding=UTF-8 -cp "$OUT/check.jar:$JSON_JAR" PrayerCheckKt out/prayer_times.json

$KOTLINC -nowarn -cp "$JSON_JAR" \
  $SRC/PrayerLocation.kt $SRC/PrayerFile.kt $SRC/PrayerResolver.kt $SRC/AdhanSchedule.kt $SRC/AdhkarWindows.kt \
  $SRC/ui/PrayerCardText.kt verification/CardCheck.kt -include-runtime -d "$OUT/card.jar"
java -Dfile.encoding=UTF-8 -cp "$OUT/card.jar" CardCheckKt

$KOTLINC -nowarn -cp "$JSON_JAR" \
  $AUDIO/AlertAudio.kt $AUDIO/AlertAudioSettings.kt $AUDIO/AlertAudioTiming.kt \
  $SRC/PrayerLocation.kt $SRC/PrayerFile.kt $SRC/PrayerResolver.kt $SRC/AdhanSchedule.kt \
  verification/AlertAudioCheck.kt -include-runtime -d "$OUT/audio.jar"
java -Dfile.encoding=UTF-8 -cp "$OUT/audio.jar:$JSON_JAR" AlertAudioCheckKt
