# Building on this box

The sandbox this repo is built in has 2 GB of RAM and one core. Gradle's defaults do not fit it, and the failure is not
obvious: the build does not report an out-of-memory error, the daemon simply disappears and the task that was running
reports `Gradle build daemon disappeared unexpectedly`. Check `dmesg` before believing anything else.

## The configuration that works

```
./gradlew :app:assembleRelease \
  -Dorg.gradle.jvmargs=-Xmx1200m \
  -Dkotlin.compiler.execution.strategy=in-process \
  --max-workers=1 --no-parallel \
  -x lintVitalRelease
```

- **1200m** daemon heap, with the Kotlin compiler running **in-process**. Without that flag Kotlin starts a second
  daemon that holds 400-450 MB of its own, and two of them resident next to the Gradle daemon is enough to lose the
  build.
- **900m is not enough.** R8 runs inside the daemon during `minifyReleaseWithR8` and the daemon dies there.
- **1400m loses the daemon mid-R8.** The heap plus the JVM's own footprint crosses what the box can give, and the OOM
  killer takes it.
- `gradle.properties` carries the repo default `-Xmx2g`. It cannot fit this box. Override it on the command line every
  time rather than editing the file.

## Before a release build

Kill leftover JVMs first. A killed build leaves its Kotlin compile daemons behind, and the next build then starts with
them already holding memory:

```
pkill -f java; sleep 2; free -m
```

A build that died this way looks like this in `dmesg`:

```
oom-kill: ... task=java
Out of memory: Killed process 2686 (java) total-vm:3133056kB, anon-rss:917704kB
```

## Unit tests

```
./gradlew :screen-details:testDebugUnitTest \
  -Dorg.gradle.jvmargs=-Xmx1000m \
  -Dkotlin.compiler.execution.strategy=in-process \
  --max-workers=1 --no-parallel
```

- A test JVM that exits with **137** was killed by the box, not failed by a test. That is the ceiling, not a result.
  Re-run it under these settings and report the real pass or fail.
- Robolectric suites are slow here. One module of a hundred-odd tests does not finish inside a two-minute foreground
  call; run it in batches of classes and collect each batch's XML, or run it where a longer wall clock is available.

## Running a build in a shell call

A gradle process backgrounded with `&` is killed when the shell call returns. Run builds in the foreground, in chunks
that fit the call's timeout: gradle resumes from the tasks that already completed, so a chunked build finishes rather
than restarting.

## Worktrees

Switching between branches and worktrees leaves stale daemons and locks:

```
./gradlew --stop
git worktree add -f /home/sandbox/<name> <commit>
cp local.properties /home/sandbox/<name>/
```

## Java 17 is not the default `java`

The box's `java` on PATH is OpenJDK 11, and the Android Gradle plugin refuses it:

```
Android Gradle plugin requires Java 17 to run. You are currently using Java 11.
```

The JDK 17 that builds are made with lives outside the system path, so every build sets it explicitly:

```
export JAVA_HOME=/home/sandbox/toolchain/jdk17
./gradlew :app:testDebugUnitTest ...
```

A build that dies in about five seconds with that message has not run at all: nothing was compiled, nothing was tested,
and no test result can be read from it.
