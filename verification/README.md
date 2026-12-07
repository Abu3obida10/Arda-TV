# Deen content check

The data layer has no Android types, so it can be built and run on a plain JVM. This harness loads
both real assets and prints counters and SHA-256 digests; the values it printed when this patch was
built are in `expected.txt`, produced by an independent parse of the same two files.

```
kotlinc -cp json-20240303.jar \
  $(find app/src/main/java/com/uobidah/madridlauncher/feature/deen -name '*.kt' | grep -v AndroidDeenAssets) \
  verification/DeenContentCheck.kt -include-runtime -d check.jar

java -cp check.jar:json-20240303.jar DeenContentCheckKt \
  app/src/main/assets/quran_hafs.json app/src/main/assets/hisn_al_muslim.json
```

`json-20240303.jar` is org.json, which Android ships in the platform; on a JVM it has to be on the
classpath. The digests must match `expected.txt` exactly. If they do not, an asset changed and the
content lane owns that, not this patch.
