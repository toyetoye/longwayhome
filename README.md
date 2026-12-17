# The Long Way Home — 0.3.0

An Android live wallpaper with a continuous driving journey: the car follows traffic lights, passes through connected districts and visits a permanent petrol station when the phone connects to power. Other cars and pedestrians have their own persistent movement. Media playback adds a silent visual music cue.

**This development build is 0.3.0 / version code 6.** The user confirmed that 0.2.2 works on their physical Fold, establishing the device baseline for this update. The new 0.3.0 features have local simulation and shared-renderer checks; this exact version still needs its own phone check. Local captures do not measure phone frame pacing, battery use or temperature.

## Install this update

1. Install `LongWayHome-0.3.0.apk` over the existing app. Keep the existing installation and app data so your vehicle, settings and saved journey are retained. The supplied update keeps the package and development signing identity and advances the version code to 6.
2. Return to the Home screen. If Android needs the wallpaper to be selected again after the update, open **The Long Way Home → Preview & set wallpaper** and apply it to the Home screen. On the Fold, also open the inner screen and check that the journey follows the display change.
3. Check a fold/unfold cycle, lock/unlock, a charging stop and the media cue. If the wallpaper goes black or Android falls back to its default wallpaper, use **Copy diagnostics** in the app and confirm the report says **0.3.0 / code 6**.

The diagnostics report remains local until you choose to share it. It can include an explicitly labelled historical failure; compare timestamps before treating that record as a new crash.

This is a debug-signed development build for Android 8 or newer, with ARM64 and x86_64 native libraries. See [VERIFICATION.md](VERIFICATION.md) for the packaged-build evidence and the remaining physical-phone checks.

## Connected regions and a remembered route

A new seeded `JourneyDirector` chooses the next logical district from the current region, recent choices and the length of the current run. It generates actual route chunks and geographic structures. Regular districts last two to five chunks, with varied chunk lengths; the established opening town remains a short starting section. Towns lead through suburbs, and long rural stretches eventually lead toward another settlement.

| Region | Character and route rules |
| --- | --- |
| Town | Denser buildings, shop fronts, signals, pavements and pedestrian crossings. |
| Suburb | Lower building density and a gradual transition between town and open country. |
| Country | More open land, scattered buildings and links to other rural regions. |
| Riverside | A river setting; bridges are placed within river regions, with land approaches and exits. |
| Woodland | Denser trees, linked to country, riverside or hills. |
| Hills | Raised scenery and trees; tunnels occur within hill regions with matching approaches. |

The director remembers recent districts and reduces immediate backtracking. Regional sequences and dwell lengths vary instead of following a fixed four-scene rotation. The world is deterministic: returning to a coordinate or restoring a checkpoint reproduces the same road. Buildings and other components still come from a reusable visual kit.

Settlement and woodland density blend over **72 world units**, extending 36 units to each side of a chunk boundary. This lets buildings thin out and trees become denser across adjoining districts. Active route caches remain bounded; inspecting a distant stretch replays its history without retaining the whole journey in memory.

### Continuing an existing journey

Checkpoint **version 3** records the director version and migration boundary, alongside the driving, traffic and pedestrian state. Saves from versions 1 and 2 keep the original route through a boundary at least **2,400 world units ahead** of the saved car. Existing roads, traffic identities, intersection schedules and the selected station remain intact in that area. The new director takes over beyond that boundary, which is then retained in later saves.

On an existing journey, the new district sequence therefore appears after several more minutes of driving. The updated materials, foliage and street life can appear on the retained road immediately. A new journey uses the director from the start. Installing this update does not require clearing the saved journey.

## Street life and richer scenery

Pedestrians walk along pavements, wait at marked crossings and cross during a reserved part of the main-road red phase. Admission checks allow for approaching vehicles and the time needed to clear the road. An occupied crossing continues to stop the hero and oncoming traffic even if a signal phase changes or a car had already committed to passing the light.

People retain their identities, appearance, position, walking phase and future movement across checkpoints. Their active population is bounded, and new street zones are populated outside the camera envelope as the journey advances.

Trees now use layered, varied foliage, visible branches and bark. Nearby crowns sway with different phases. Building variants add shop fronts, awnings, doors, framed windows, sills, chimneys and roadside details. Window glow, daylight colour, sky and shadows respond to the selected time of day.

Procedural surface shading adds variation to **asphalt, paving, grass, roofs, water and bark**. Water has animated surface variation. Rain mood darkens appropriate surfaces, with a gradual wetness change during normal playback. Fine surface detail fades with distance to reduce visual noise. The visual direction remains a stylized miniature world; this is a step toward richer real-time scenery.

## Cars and existing phone features

The three existing original vehicles remain selectable: **Tourer, Compact and Trail SUV**. Changing the model keeps the journey position. Traffic also uses these variants, with persistent identities and movement rather than periodic in-view resets.

Permanent stations remain part of the seeded road. Connecting power selects an existing reachable station; the car may first clear a traffic light, bridge or tunnel. Unplugging lets it return to the road. Full charge finishes the hose animation while the car remains parked until unplugged. Other traffic and pedestrians continue while the hero is at the station.

| Setting | Behaviour |
| --- | --- |
| Your car | Tourer, Compact or Trail SUV. |
| Follow the time on your phone | Uses local device time; the time slider can select a manual hour. |
| Weather mood | Clear skies, overcast or rain. Weather is manually selected in this version. |
| Gentle close-ups at stops | Enables the closer stop/refuelling view. |
| Pause the journey | Freezes motion; a setting change redraws the paused view. |
| Power connection | Follow the real phone, try refuelling or try unplugged driving. |
| Test battery level | Used with a simulated power state. |
| Media cue | Follow active media, try the cue or keep it quiet. The wallpaper produces no audio. |

Checkpoints save the journey, traffic and street life locally about every five seconds while visible. The renderer adapts to the surface dimensions supplied by Android. A portrait-only launcher is not forced to rotate; Android's wallpaper host controls screen visibility.

The Fold surface/resume handling, managed-resource recovery, local diagnostics and the Android ICU checkpoint-parser correction from 0.2.1/0.2.2 are retained.

## Current scope

There is one implemented world profile, **Riverside**, containing the six region types. These are connected fictional districts within that world. Additional real-city packs, landmarks and selectable city worlds remain future work.

This update retains the three original car models; it adds no licensed vehicle models or animals. Live weather integration is also future work. The main road still follows a straight principal axis. Curved or branching roads, a broader authored asset library and a glTF/PBR material pipeline need further development. Tunnels and station canopies retain cutaways to keep the car visible.

## Build

Open as a Gradle project in Android Studio, or use the included wrapper with JDK 17 or newer, Android SDK platform 36 and Build Tools 35.0.0. Configure the SDK using Android Studio, `ANDROID_HOME` or your own `local.properties`.

```bash
./gradlew :android:assembleDebug \
  :android:verifyWallpaperStartup :android:verifyWallpaperResume \
  :android:verifyWallpaperDiagnostics \
  :core:verifySimulation :core:verifyStreetLife :android:lintDebug
```

Use `gradlew.bat` on Windows. The normal Gradle APK output is `android/build/outputs/apk/debug/android-debug.apk`.

Pinned dependencies: libGDX 1.14.2, AGP 8.13.2 and Gradle 8.14.8. Java source/target is 17; local verification uses JDK 21. The source distribution does not include the signing key. A source build signed with another developer's debug key cannot replace the supplied APK in place.

`verifySimulation` covers driving, traffic, charging, route logic, regional blending, historical checkpoints and migration. `verifyStreetLife` checks crossing admission, vehicle clearance, continuous movement, bounded streaming and checkpoint restoration. The recorded local results and native ICU compatibility checks are described in [VERIFICATION.md](VERIFICATION.md).

## Desktop review and actual-renderer captures

The desktop module runs the same core renderer. It provides an art and verification viewer; desktop wallpaper installation is a separate future feature.

```bash
./gradlew :desktop:run
```

Keyboard controls: C charging, M media, R weather, N day/night and Space pause. Resize the window to review framing. `-Djourney.car=0`, `1` or `2` selects a review vehicle.

On Linux with Mesa surfaceless EGL, the offscreen harness draws the actual meshes, materials, shadows, foliage and pedestrians:

```bash
./gradlew :desktop:captureOffscreen \
  -Djourney.width=720 -Djourney.height=1280 \
  -Djourney.advance=4 -Djourney.car=0 -Djourney.paused=true \
  -Djourney.capture=/absolute/path/crossing.png
```

`-Djourney.checkpoint=/absolute/path/checkpoint.json` starts from a saved world, including a particular district or live crossing. Other review properties include `journey.charging`, `journey.battery`, `journey.time`, `journey.weather`, `journey.media`, `journey.frames`, `journey.frameDir` and `journey.depth`.

The harness reports the actual selected depth size. `journey.contextLossCount=3` exercises managed-resource recovery. `journey.rotate=true` changes orientation and returns; `journey.transitionWidth`, `journey.transitionHeight` and `journey.transitionCycles` allow explicit display-size transitions. `journey.sweepSeconds=600` advances and render-checks the streamed world at two-second intervals. These are functional rendering checks, not measurements of phone performance.

## Asset authoring and project layout

The original cars were generated and saved through Blender. See `art/README.md` and `assets/vehicles/README.md` for the source kit, export contract and coordinate system. Their compact JSON meshes load into Java-managed libGDX buffers for context recovery. Scenery and the new surface variations are generated in code. The separate Blender studio preview in `art/` remains an art review with its own lighting.

- `core/`: journey director, driving, traffic, street life, profiles, asset loading and shared renderer.
- `android/`: native wallpaper service, device signals, settings and local diagnostics.
- `desktop/`: shared-renderer viewer and EGL capture/recovery harness.
- `assets/vehicles/`: packaged original vehicle meshes and manifest.
- `art/`: editable Blender kit, authoring script and art-review image.
- `verification/`: simulation checks, historical checkpoint fixtures and recorded build/render evidence.
- `previews/`: actual-renderer captures.
- `licenses/` and `THIRD_PARTY_NOTICES.md`: dependency notices.

## Data and permissions

There is no server, analytics, advertising, payment flow or network access in this build. It requests no internet, location, microphone or notification permission. Media activity is detected without recording audio. AndroidX adds its app-private signature-protected receiver permission; the wallpaper service requires the system's `BIND_WALLPAPER` permission. Journey data and preferences stay on the device.

## Next milestones

Review the new district transitions, crossings and graphics on the physical Fold, then measure frame pacing, memory, heat and power under repeatable conditions. That evidence will guide quality settings and further material and asset work. Connected curves, city-specific scenery, additional original vehicles and a provider/location design for live weather remain later stages.
