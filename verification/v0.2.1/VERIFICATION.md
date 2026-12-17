# Verification — The Long Way Home 0.2.1

## Scope and remaining uncertainty

The user reports that unfolding a Samsung Z Fold briefly shows black, then both the inner and cover Home screens revert to the default wallpaper. That is consistent with a wallpaper service/process failure or disconnect. No phone crash trace has yet established its precise cause.

This release addresses a concrete blocking dependency in the pinned libGDX wallpaper resume path and adds guarded surface initialization and local diagnostics. The code and package checks below passed. No physical Samsung phone or Android wallpaper-host instrumentation ran in this environment. Installing this exact update and testing repeated folding/unfolding is still required.

## Exact delivered package

- Filename: **LongWayHome-0.2.1.apk**
- Package: **com.sprocky.longwayhome**
- Version: **0.2.1 / code 4**
- Bytes: **4,334,512**
- SHA-256: `5199b4a7129a816a933c6fa08fb406da99f23a22b3c3013ede4f2d3d2f315be2`
- Signing certificate SHA-256: `376a6233f63be56bff32ad553fed1c9539a971af018aa34872ac0313ece3de97`
- ApkVerifier verifies the v2/v3 signatures with no warnings and the original certificate. This permits an in-place update over the supplied 0.2.0 build.
- Minimum API 26, target API 36, ARM64 and x86_64 native libraries.
- Debuggable development build. Existing journey/settings preferences and application identity are preserved.
- No network, location, recording or notification permission is added. The AndroidX app-private signature receiver permission remains.

## Code changes and rationale

### Non-blocking resume

The libGDX 1.14.2 wallpaper implementation waits on Android's main thread until a GL frame acknowledges resume. During a surface transition the GL frame may depend on a surface callback that is still queued on that same thread.

`JourneyLiveWallpaper` keeps the pinned backend's input/audio/GLSurfaceView setup, but queues `ApplicationListener.resume()` on the render thread and returns to Android's event loop. Epoch checks cancel obsolete resume notifications after pause, a superseding resume, surface loss or service teardown. Initial `create()` semantics are retained.

This relies on the pinned wallpaper backend not calling `graphics.pause()` from its own pause path; the graphics running flag remains available. The dependency must be reviewed when libGDX is upgraded.

### Surface readiness

`JourneyWallpaperService` buffers initialization-time resize callbacks until the shared view exists, waits for positive surface dimensions before forwarding visibility/resume, discards resize callbacks with no live surface, refreshes visibility when a surface is recreated, and cancels pending resume work only when the linked surface disappears. It resets that engine's stale visible bookkeeping without synchronously pausing after surface destruction.

The existing single active surface architecture remains. The app does not claim independent concurrent rendering across multiple displays.

### Diagnostics

A separate local preferences file retains up to 64 bounded lifecycle events and a bounded last-failure report. The uncaught handler records exception classes/code frames and then delegates the original crash. Available Android API 30+ process-exit reasons help distinguish Java/native crashes, ANRs and process termination. Exception messages, media titles, journey content and system trace streams are omitted.

**Copy diagnostics** in Settings is user-operated. Nothing is transmitted automatically.

## Verification performed

### Android source and boundary tests

All production Android/core Java sources compile. The following plain-JVM checks passed using the real application and libGDX 1.14.2 code, with a generated throwing Android API fixture for framework boundaries:

| Verification | Result |
| --- | --- |
| Existing startup, car selection and depth-probe boundaries | 19 assertions passed. |
| Resume scheduling, callback progress, render-thread delivery and cancellation | 16 assertions passed. |
| Diagnostic bounds, ordering, input sanitation and original crash-handler delegation | 10 assertions passed. |

The legacy scheduling test models the old waiting dependency; it does not claim to reproduce the user's Samsung failure. The replacement tests invoke the actual new helper while substituting only Android/GL boundary operations. The framework fixture is for local tests only and is never packaged in the APK. These are not Android instrumentation or GPU-driver tests.

The existing **12 journey/traffic simulation groups** also passed, covering traffic/stations, checkpoints, elapsed-time behaviour and long-distance world restoration.

### Actual shared-renderer recovery

A Mesa desktop EGL test used the actual scene meshes, shaders, materials and shadows:

- Start at **432 × 960**.
- Switch to **900 × 1000** and back, **three complete round trips**.
- Pause/resume the scene around each surface change.
- Destroy/recreate the EGL context **three times** and restore managed graphics resources.
- Render a paused daylight Trail SUV junction scene throughout.

Result: **GL_NO_ERROR** at every transition, context recreation and final capture. Additional unsafe mesh bytes: **0**. The recovered image matches the original in every RGBA channel, and the PNG bytes are identical. The larger-size capture was visually inspected.

Evidence is in `verification/v0.2.1/egl-fold-evidence.json`, `egl-fold.log` and the associated captures. This checks shared-renderer resource recovery; it does not verify Android's wallpaper-engine handoff or Samsung's graphics driver.

### Exact signed-package checks

The final signed APK passed ZIP integrity and independent signature checks for API 26–36. All 111 payload entries from the unsigned package remain byte-identical after signing. The compiled manifest retains the wallpaper service, its system-protected binding, launcher/settings activity, XML metadata and AndroidX startup components.

Both native libraries are stored uncompressed, begin on 16 KiB ZIP boundaries and have 16 KiB-aligned ELF load segments. All 19 uncompressed entries satisfy the relevant 4-byte or 16 KiB alignment requirement. The DEX contains 4,924 classes, including the new lifecycle and diagnostics helpers; framework and verification-test classes are absent. All three vehicle assets remain present. Recorded production source, resource and asset hashes match the frozen build inputs.

The detailed evidence and compiled manifest/resource dumps are in `verification/v0.2.1/android-package/`.

### Build provenance

This APK was assembled using independently distributed open-source Android build components: the resolved Gradle runtime dependency graph, the official Android manifest merger, AAPT2 8.13.2-14304508, D8/R8 8.13.17 and ApkSigner/ApkVerifier 8.13.2. Compilation and resource linking used the API 36 AOSP framework distribution `org.robolectric:android-all:16-robolectric-13921718-2`. That framework is a compile/link library and is not bundled in the app.

Runtime dependency, source, resource and tool hashes are retained in this release's build evidence. Standard Android SDK/AGP `assembleDebug` and Android lint were not run for this release; source compilation, manifest/resource generation, DEX generation, packaging and signature validation used the route above. The project remains buildable by its normal Gradle configuration in an environment with the standard Android SDK installed.

## Physical Fold acceptance

1. Install this APK over the existing version, keeping app data.
2. Fully open the Fold, launch The Long Way Home, open **Preview & set wallpaper**, and apply to the Home screen.
3. Fold and unfold several times; verify both active screens keep the journey.
4. Check lock/unlock, exiting the wallpaper preview, inner-screen rotation, a paused journey and a charging/station visit.
5. Verify the chosen car and saved journey survive.
6. If either screen goes black or returns to the default wallpaper, reopen Settings and tap **Copy diagnostics**, then share the copied report in the project chat.

A successful physical check is needed before describing the user's particular Fold failure as resolved. The previous 0.2.0 evidence remains under `verification/v0.2.0/` as historical evidence.
