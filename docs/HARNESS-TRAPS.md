# Harness traps (all give a green test and a wrong picture)

1. Robolectric defaults to legacy graphics mode: Canvas and Bitmap draws do nothing, renders come out one flat colour while
   layout assertions pass. Use `@GraphicsMode(GraphicsMode.Mode.NATIVE)`; it also draws the real Kufi fonts.
2. A library module with no manifest gets supportsRtl=false in tests and is silently forced LTR. Any module that renders RTL
   needs its own manifest with `android:supportsRtl="true"`. Prefer explicit child ordering over direction resolution where the
   harness is the proof (browser-player bar).
3. Without an explicit land or port qualifier Robolectric flips orientation and renders at the wrong size. Use
   `w960dp-h540dp-land-tvdpi` for 1280x720 and `w360dp-h779dp-port-xxhdpi` for 1080x2336, and assert the resulting config
   width so a wrong-size render fails.
4. A harness render is not a device result. Say "harness render" in the same sentence.

## An unattached view tree never resolves layout direction

A view tree that was never attached to a window does not resolve an RTL hint: it lays the whole screen out
left to right. So a harness render of an Arabic screen shows the horizontal order of the layout direction it
was drawn in, not the order the TV will use. The IPTV module's render showed its three credential fields in the
reverse order to its code, and it read exactly like a bug in the screen; the code was right and the render was
lying.

Consequences:
- A harness render never verifies horizontal ordering, the order of chips in the top bar, or the order of
  fields in a form. Say "harness render" and treat direction as unverified.
- Direction is verified on a real attached activity with an RTL configuration: the TV is the thing that decides.
- Left and right gravity on text is direction blind. `Gravity.LEFT` stays left when the direction flips. It is a
  defect as a class, not as a case: see `tools/rtl_audit.py`, which separates a placement (a coordinate on the
  design surface, fine) from an alignment (must be START/END, or marked `// rtl:position`).

## A whole module in one test JVM is killed on a small box

`screen-quran` renders a frame up to 2560x1183 for every state it draws. On a 2 GB box the module run in a single
test JVM dies with exit 137 - an out-of-memory kill - and Gradle reports it as a task failure, which reads like a
broken test. One class per JVM (`--tests "*QuranRenderTest*"`, one invocation each) fits every class; kill any
resident Kotlin compile daemon first. If a run reports 137, check the heap before the assertions.

## The app module in one test JVM ends at 137, and its XML is a partial record

`app` holds the whole-activity probes and the render classes that walk a full home view. In a single test JVM on a
2 GB box the run can end with `Process 'Gradle Test Executor N' finished with non-zero exit value 137` - an
out-of-memory kill - and Gradle reports it as a task failure. Any XML written before the kill covers only the
classes the run reached, so a count taken from that run is a partial record, not a pass. Check for 137 before you
check the assertions.

One JVM per class completes. The setting is not on the command line; pass an init script:

    # /tmp/fork.gradle
    allprojects { tasks.withType(Test).configureEach { forkEvery = 1 } }
    ./gradlew :app:testDebugUnitTest --init-script /tmp/fork.gradle

Measured 2026-12-05 on the v3 card tree: without forking, 37 classes with XML, 84 executed, 1 failed. With
`forkEvery = 1`, 37 classes with XML, 84 executed, 0 failed, 0 errors, 0 skipped, in 10m 6s.

Forking also removes cross-class state. The one red in the shared-JVM run was
`DeadControlsTest.everyFocusableControlHasAHandler`, and it does not reproduce when that class gets its own JVM:
the views another class left open were still counted. A test that fails only in a shared JVM is polluted, not
broken - prove which before calling it a code defect.
