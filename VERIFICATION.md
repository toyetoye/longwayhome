# Verification — The Long Way Home 0.3.0

## Scope and physical-device baseline

The user confirmed that **0.2.2 worked on their Samsung Fold** before this feature update. That is the physical-device baseline for the retained wallpaper service and the ICU restore correction. It does not establish physical-device acceptance of 0.3.0.

**All 0.3.0 results in this report are local verification.** The new release has not been executed here on the user's phone, Samsung's wallpaper host, or Android 17. Desktop rendering, native ICU calls, and Android boundary harnesses each cover a different part of the application. None provides a phone frame-rate, battery, heat, or power measurement.

The previous 0.2.2 verification report is preserved unchanged at `verification/v0.2.2/VERIFICATION.md`; its pre-install acceptance wording describes that earlier release's status at the time it was written.

## Release under verification

| Property | Value / current evidence status |
| --- | --- |
| Package | `com.sprocky.longwayhome` |
| Version | **0.3.0 / code 6** |
| Minimum API | **26** |
| Compile / target API | **36 / 36** |
| Native architectures | **arm64-v8a and x86_64** |
| Build type | Debuggable development APK |
| APK filename | `LongWayHome-0.3.0.apk` |
| Final APK bytes | **3,955,908** |
| APK SHA-256 | `c6eebe19c84eb33962f2e8c4f02abd95775d874d851b9f02f312be00b96cc76d` |
| Original signing certificate SHA-256 | `376a6233f63be56bff32ad553fed1c9539a971af018aa34872ac0313ece3de97` |
| Signing verification | Original certificate retained; v2/v3 signatures independently verified with apksig 9.5.3, no warnings |

The app retains its package identity, settings and vehicle-selection preferences. The 0.2.2 ICU-safe traffic restore expressions and the existing wallpaper startup, surface-resume, and diagnostic protections remain present. The new journey checkpoint version is **3**, with explicit compatibility for earlier versions.

## Completed checks

| Check | Completed result | What the result establishes |
| --- | --- | --- |
| Journey, traffic and director suite | **17 groups passed** | Actual simulation behaviour, route continuity, checkpoints, charging and migration |
| Street-life suite | **7 groups passed** | Pedestrian motion, crossing admission, vehicle clearance, persistence and bounded streaming |
| Android startup boundaries | **19 assertions passed** | Startup ordering, redraw readiness, stored vehicle selection and depth-probe ownership in the harness |
| Android resume boundaries | **16 assertions passed** | Nonblocking replacement-surface scheduling, cancellation and teardown in the harness |
| Diagnostic boundaries | **10 assertions passed** | Event/report bounds, ordering and crash-handler delegation |
| Native ICU regression | **21 checks passed** | Real ICU compilation and matching of source-derived production regexes, with original failure patterns as negative controls |
| Scenery shader compilation | **6 variants compiled and linked** | Actual GLSL compilation/linking on desktop Mesa EGL/GLES |
| Final source desktop still captures | **7 scene cases passed** | Actual shared renderer; stable source/runtime hashes, correct dimensions, nonuniform frames and no GL error |
| Final Fold-aspect/context recovery | **Passed: 3 round trips + 3 context recreations** | Paused RGB output is identical after recovery; no GL error and zero tracked unsafe-mesh bytes |
| Final continuous 36-second recording | **Passed: 1,080 frames** | 432 × 960 H.264, 30 encoded frames/second, 36.000 seconds, no cuts; fixed simulation stepping, not a phone frame-rate measurement |
| Final APK signing | **Passed** | Original certificate retained; v2/v3 signatures verified without warnings |
| Independent package structure and payload verification | **Passed** | 108 unsigned payload entries unchanged; required DEX classes/assets present; all recorded source hashes and alignment checks pass |

These counts refer to different test types: simulation groups contain multiple assertions; the 45 Android assertions are boundary checks, not 45 device tests.

## Route director and existing checkpoint migration

`JourneyDirector` chooses connected regional sequences from town, suburb, country, riverside, woodland and hills. Geographic structures have an approach and an exit: bridges occur in riverside context and tunnels in hills. Regular district visits last **2–5 chunks** with seeded variation, rather than advancing through a fixed small list of scenes.

The actual-simulation director checks inspect **120,000 world units**, covering more than 500 chunks. They require:

- Exact adjacency without gaps or overlapping chunk boundaries.
- All six regions, varied district lengths, more than 12 distinct three-region sequences, and repeated bridge/tunnel cases with appropriate surrounding land.
- Deterministic results independent of the order in which past or future roads are queried.
- Different route choices when the world seed changes.
- A bounded active chunk cache rather than retention of the entire inspected route.

Settlement and woodland density checks sample regional boundaries across **30,000 world units**. They verify continuous blends and normalized values on both sides of each join. These numeric checks cover the density functions; source-rendered scene review is documented below.

Migration tests use **real populated and refuelling checkpoints captured from unmodified 0.2.2**, embedded in `JourneyDirectorVerification.java`. They are production-generated fixtures, not the user's private saved checkpoint. Tests preserve hero position, clock, traffic IDs, traffic schedules, stations and the previous road catalogue through a migration frontier at least **2,400 world units ahead** of the saved car. They then:

1. Save and recreate the migrated version-3 state exactly.
2. Advance both worlds past the migration frontier and compare their continuing serialized states.
3. Recreate again after entering the new director and verify that a remembered earlier street remains unchanged.
4. Keep the saved car at its existing forecourt while charging continues.

The new director does not immediately replace the nearby old route. This is why an upgraded existing journey may take several minutes to reach a new region. Unknown future director versions are rejected without mutating the live journey.

Other simulation groups retain the earlier red-line, acceleration, zoom, frame-step, refuelling, unplug-departure, station identity, traffic collision, offscreen arrival and repeated checkpoint checks.

## Persistent pedestrians and traffic safety

`StreetLifeSimulation` creates people with stable identities, seeded styles, walking speeds, walking phases and varied dwell/return schedules. Their public motion states are **WALKING**, **WAITING** and **CROSSING**. People move to the curb along the pavement; crossing state is not a decorative animation layered over unmodified car motion.

The near zebra is centred at `stopLine() + 3`, outside the cross-road traffic footprint centred at `stopLine() + 10`. The existing **28-second** signal cycle is retained. A pedestrian starts only during the first second of main-road red, after a lane-clearance check, with enough time to finish before cycle second 11. The opposite-direction walking lanes are narrowly separated within the zebra. Departure and approach lanes on the pavement are also separated.

An occupied crossing blocks both the hero and oncoming cars independently of ordinary signal selection and an earlier amber commitment. The dedicated late-crossing fixture exercises that path after the signal phase changes: both committed vehicles stop, preserve body clearance, and continue after the crossing clears. Another fixture proves that a pedestrian waits at the curb when vehicles already committed to the crossing cannot stop or clear safely.

The seven completed street-life groups cover:

- Continuous curb approach, early-red admission and completion before main green.
- Actual car/person body separation, including late occupied crossings and refusal of unsafe starts.
- Exact restoration while a pedestrian is crossing, with matching future evolution for **140 seconds**.
- No motion when zero time elapses.
- Deterministic but varied styles and walking speeds.
- Recovery from invalid street data to a bounded pavement population.
- A **12-minute** streaming journey with no actor jumps or visible births/removals.

The final director configuration's streaming run observed **11 births, 4 removals, and a maximum of 11 active people across 5,699 world units**. The hard population limit is **48**. Creation occurs as zones enter a **650-unit** radius and retirement beyond **720 units**; the test checks births farther than 500 units and removals farther than 600 units from the car. It also verifies continuous movement and finite state. These are simulation-space guarantees, not a measured phone performance claim.

## ICU regression retained from the Fold repair

The earlier Fold crash was traced to unquoted closing braces in saved-traffic object regexes. The 0.3.0 code retains the two literal-delimiter expressions using `Pattern.quote(...)`.

`verification/v0.3.0/verify_icu_patterns.py` calls **native ICU 76.1** through Python `ctypes` with flag **512**, the unknown-escape checking flag used by the AOSP bridge. It does not substitute OpenJDK or Python regex matching. Both original faulty patterns remain negative controls and are rejected with **66305 / U_REGEX_RULE_SYNTAX**.

The corrected runtime expressions are evaluated by Java from the actual production source and exported with its SHA-256. The checker verifies that hash and the source expressions. In the production checkpoint advanced **35.3 seconds**, it matches all **8 vehicles and 1 junction**, preserving complete objects and order. The existing numeric, profile-ID and color patterns pass; the numeric parser also matches all **4 saved pedestrian positions**.

Street-life persistence adds no regex: it uses bounded literal array/object delimiters and the already checked numeric parser. The native library used here is not asserted to be the phone's exact ICU build.

Evidence and reproduction scripts are in `verification/v0.3.0/`:

```bash
# After compiling the current core classes; java and javac must be available.
python3 verification/v0.3.0/export_icu_fixture.py --classes core/build/classes/java/main
python3 verification/v0.3.0/verify_icu_patterns.py
```

## Graphics checks and material lifetime audit

The scenery shader's **six variants** compiled and linked on **Mesa EGL 1.5, OpenGL ES 3.2, llvmpipe**: scenery with shadow, scenery without shadow, unlit scenery, and untagged shadow, emissive and blended materials. The exported vertex/fragment shader hashes and driver identification are recorded in the shader evidence. This checks actual shader compiler/linker acceptance; it does not certify every GLES2 phone driver or measure a phone GPU.

A focused audit of the installed **libGDX 1.14.2** source found that `ModelInstance` copies its material and attributes, while `ModelCache` retains the instance material. Updating only the original glass template would therefore leave existing cached windows at their earlier emission values. The renderer now records identity-unique window materials from each finished tile cache and updates those references during lighting changes. The template remains available for newly built tiles, and cached material references are released with their owning tile. The existing renderable-copy path preserves the same material reference.

The lifetime review found no additional unbounded actor/material retention in the new paths: tree/style model keys use finite palettes; dynamic pools retain peak usage per key; retired vehicle instances are removed; streamed tiles own their tree records and cached meshes and are disposed outside the retention window. This is a source/lifetime audit, not a long-duration Android heap or battery profile.

### Final desktop capture and recovery evidence

The **seven final still-scene cases passed** using the actual shared production renderer and checkpoints generated by the current simulation. The capture runner verified stable source and installed-runtime hashes, exact output dimensions, nonuniform images, `FINAL_GL_NO_ERROR`, and `UNSAFE_MESH_BYTES 0` for each completed case.

| Case | Output dimensions | Vehicle selection |
| --- | --- | --- |
| Town crossing, day, cover | 432 × 960 | Tourer |
| Town crossing, day, inner | 1224 × 924 | Tourer |
| Suburb, day, cover | 432 × 960 | Compact |
| Country, day, cover | 432 × 960 | Tourer |
| Riverside, day, inner | 1224 × 924 | Tourer |
| Woodland, rain, cover | 432 × 960 | Trail |
| Hills, dusk, cover | 432 × 960 | Trail |

The **1224 × 924** inner case preserves the aspect of the user's reported **2448 × 1848** inner surface at half resolution. It is not the earlier near-square desktop approximation. These final scene captures are distinct from development-iteration review images.

The final recovery case completed **three cover → inner → cover round trips**, with pause/resume around surface changes, followed by **three actual EGL context destructions/recreations**. It exercised the managed resource invalidation path and preserved the paused scene. The final cover image's **RGB pixels are exactly identical** to the before-recovery image. All transitions and the final capture completed without a GL error; tracked unsafe mesh-buffer bytes were **0**. That allocation counter is not a measurement of the app's total Java/native/GPU memory.

The **36-second continuous recording passed** its frame-count, dimensions and timing checks. `previews/v0.3.0/crossing-continuous-cover.mp4` contains **1,080 frames**, encoded as H.264/yuv420p at **432 × 960**, **30 frames/second** and **36.000 seconds**, with **no edited cuts**. It follows the actual shared renderer from the crossing checkpoint and finishes in the suburb with nine traffic actors. The simulation advances at a fixed **1/30-second step**; the encoded frame rate is not a measured phone frame rate. File size is **6,848,419 bytes**, SHA-256 `415d979bedcb810bfab758e89e99b61bbca08e144c8619a614f1467ec79e0484`.

All **nine final rendering cases** passed. The aggregate evidence records **81 source/runtime hashes** that remained unchanged through capture, including the installed desktop runtime. Per-case checkpoints, settings, diagnostics, images, hashes and the video probe result are retained in `verification/v0.3.0/render/render-evidence.json` and its sibling case records. Development-iteration captures are not used as substitutes for these final results.

Final scene stills and sampled middle/end video frames were visually reviewed for coherent scenery, crossing presentation and continuation into the suburb. This review concerns the captured frames; it is not an exhaustive visual assertion over every possible generated route.

These are **desktop shared-renderer tests**, not an execution of Samsung's Android wallpaper service. The successful desktop context-recovery result does not by itself prove phone fold/unfold behaviour.

## Build and package provenance

The build uses the same independently distributed open-source components as the accepted 0.2.2 build: resolved runtime libraries, the official manifest merger, **AAPT2 8.13.2-14304508**, **D8/R8 8.13.17**, and **ApkSigner 8.13.2**. Compile/resource linking uses the API-36 AOSP distribution `org.robolectric:android-all:16-robolectric-13921718-2`; that framework and verification substitutes are not intended as application payload.

The Android boundary harness executes real app/libGDX code with substituted framework/GL operations and throwing framework fixtures. Its 45 passing assertions do not execute Android 17 or Samsung's wallpaper host.

The three selectable cars continue to use the actual supplied mesh/material assets in `assets/vehicles/`. The final verifier confirms the Tourer, Compact and Trail assets are present, the frozen source/asset inputs remain unchanged, and the signed payload matches the unsigned build. The compiled manifest and wallpaper metadata are retained in the package evidence.

**Independent final package verification passed.** ApkVerifier from **apksig 9.5.3**, requested with Android **API 26–37 signature rules**, verified v2/v3 signatures with the original certificate and no warnings. This range is a signature-rule check, not Android 17 execution.

All **108 unsigned payload entries** remain byte-identical after signing. The DEX contains **4,940 classes**, including the director, street-life simulation, scenery shader and retained wallpaper/diagnostic classes. Framework, verification and desktop classes are absent; no generated desktop native-extraction cache is packaged. All **38 recorded frozen input hashes** match. Both ARM64 and x86_64 native libraries satisfy **16 KiB ZIP and ELF load-segment alignment**, and all **19 stored entries** meet their required alignment. Exact APK size/hash and certificate identity are recorded above.

Detailed results are in `verification/v0.3.0/android-package/signed-package-evidence.json`, with the compiled manifest, wallpaper metadata, signature check, tool provenance, compilation logs and frozen build-input hashes beside it. The local signing result is `verification/v0.3.0/signing-verification.log`.

Standard Android SDK/AGP `assembleDebug` and Android lint have not run in this environment. The conventional Gradle project is included for builds in an Android SDK environment. No SDK licence acceptance was synthesized or bypassed.

## Evidence retained with this release

All paths below are relative to the project root. Earlier release evidence remains under its own version directory.

| Evidence | Location |
| --- | --- |
| 17 simulation/director and 7 street-life groups | `verification/v0.3.0/core-tests.log` |
| Final core/desktop compilation and repeated behaviour suites | `verification/v0.3.0/android-package/core-desktop-build.log` |
| Final Android compilation and 45 boundary assertions | `verification/v0.3.0/android-package/android-build-and-tests.log` |
| Native ICU checks, source-pattern provenance and real checkpoint | `verification/v0.3.0/native-icu-evidence.json`, `patterns.json`, `checkpoint35.3.json`, `icu-export.log`, `icu-check.log` |
| Six actual GLES shader compile/link results and exact GLSL | `verification/v0.3.0/shader/` |
| Frozen-source scene captures, context recovery and renderer diagnostics | `verification/v0.3.0/render/` |
| Source-generated capture checkpoints and case settings | `verification/v0.3.0/render-checkpoints/`, `render-cases.json` |
| Final package, DEX, alignment, signature and tool provenance | `verification/v0.3.0/android-package/` |
| Non-secret build, capture and read-only verification helpers | `verification/v0.3.0/tools/` |
| Rendered scene images | `previews/v0.3.0/` |

The included helper sources record how the evidence was produced. They do not contain the app's private signing key. In a conventional configured development environment, the behaviour suites run with `./gradlew :core:verifySimulation :core:verifyStreetLife`.

## Physical acceptance for 0.3.0

After installing the final 0.3.0 update over the working 0.2.2 installation, the remaining device acceptance is to confirm wallpaper preview/application, repeated fold/unfold and lock/unlock, retained settings and chosen car, charging/refuelling, and continued music integration. Observe street crossings and longer-region transitions on both displays. Local test results do not predict the phone's frame pacing, temperature or battery draw.

If a new failure appears, **Copy diagnostics** provides bounded local surface events and the last recorded failure. Confirm the report identifies **0.3.0 / code 6** and use timestamps to distinguish a new event from a retained earlier failure.
