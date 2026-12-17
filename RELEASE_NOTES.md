# The Long Way Home 0.3.0 — Connected regions and street life

**Version code: 6.** This update adds a rule-driven regional journey, persistent pedestrians and richer environmental graphics to the existing Android wallpaper.

The user confirmed that **0.2.2 works on their physical Fold**. That is the device baseline carried into this release. **0.3.0 has local simulation and shared-renderer checks so far; it still needs its own physical-phone check.** The retained Fold fixes and local recovery tests do not establish this version's phone frame pacing, heat or battery use.

## A director chooses the next logical district

The new seeded `JourneyDirector` generates six connected regions: **Town, Suburb, Country, Riverside, Woodland and Hills**. It remembers recent choices, varies regional dwell and reduces immediate backtracking. Regular districts last two to five chunks, and individual chunk lengths vary; the established opening town stays as a short initial section.

Town transitions pass through suburbs. Country connects to river, woodland and hill settings, while longer rural runs eventually lead back toward another settlement. Bridges are placed within river runs and tunnels within hill runs, with matching land approaches and exits. These rules determine the actual route chunks and structure placement.

Planner state is immutable per chunk and reproducible from the saved world identity. Looking ahead, revisiting an old coordinate or recreating the app does not consume a shared random sequence or change that road. Active route caching remains bounded even when a distant region is inspected.

Settlement and woodland density blend across **72 world units**, extending 36 units to each side of a chunk boundary. Buildings thin out and tree density changes over that interval.

## Existing saves keep the road already ahead

Checkpoint **version 3** includes the director version and a migration boundary, as well as driving, traffic and street-life state. When a version 1 or 2 save is opened, its original road generator is retained to a boundary at least **2,400 world units ahead** of the saved car. Existing visible road, traffic identities, junction schedules and selected petrol stations are preserved. The director begins beyond that boundary, which stays fixed across later checkpoints.

An upgraded journey can therefore continue along familiar road for several minutes before reaching the new district sequence. The new scenery materials, foliage and pedestrians can already appear on the retained route. Fresh journeys use the new director from the start. No data deletion is needed.

Compatibility tests use populated driving and parked charging fixtures captured from the actual 0.2.2 simulation. They compare the old road/station signatures, preserve traffic fields, drive two restored worlds through the migration boundary and recreate the journey afterward.

## Pedestrians and occupied crossings

People walk along pavements, wait at marked crossings and cross during a reserved early-red interval when approaching traffic can stop or has cleared. Main-road vehicles wait until the occupied crossing clears. An independent crossing-distance check also protects against an already-committed car or a later signal-phase change.

Pedestrians have persistent identities, varied appearance and walking speeds, and saved walking phase and movement state. Their population and active street zones are bounded. Zones are introduced outside the camera envelope as the car travels. Pedestrians and other traffic continue while the hero refuels.

## More detailed environmental graphics

- Layered foliage, varied crowns, visible branches and bark, with different phases of wind movement on nearby trees.
- Procedural asphalt, paving, grass, roof, water and bark shading; animated water variation and rain-driven surface darkening.
- More developed houses and shop fronts, with doors, awnings, framed windows, sills, chimneys, planters and roadside details.
- Time-dependent daylight, sky colour and window glow, using the existing device-time/manual-time controls.
- Regional vegetation and building density, with connected river and hill scenery around the relevant structures.

The art remains a stylized miniature world. The release does not claim photorealistic rendering or measured performance on the user's phone.

## Existing functionality retained

The original **Tourer, Compact and Trail SUV** remain selectable, and traffic uses their variants. No new licensed car models are included. Permanent charging stops, full-charge parking, unplugging/departure, the silent media cue, manual weather moods, stop close-ups and pause controls remain available.

The 0.2.1 Fold surface/resume handling and diagnostics, the 0.2.2 Android ICU parser correction, managed-resource recovery and display-size adaptation are retained. There are no new permissions, accounts or online services.

There is still one implemented **Riverside world profile**. The six regions are fictional districts within that world; real-city packs, additional selectable worlds, animals and live weather have not been added. The main road remains on a straight principal axis, with cutaway tunnels and station canopies. Curved/branching roads and a larger authored asset library remain later work.

## Install and review

Install **LongWayHome-0.3.0.apk / code 6** over the existing app using the supplied development signing identity. Keep the existing app and data. If Android needs the wallpaper selected again after updating, open **Preview & set wallpaper** and apply it to the Home screen.

On the phone, check cover-to-inner display changes and back again, lock/unlock, the saved vehicle and journey, a crossing, charging/unplugging and the media cue. Allow an upgraded journey to reach its migration boundary before assessing the new regional sequence.

If a failure occurs, use **Copy diagnostics** and confirm **0.3.0 / code 6** in the report header. Older captured failures remain explicitly labelled as historical.

## Verification status

The final director/world source passed **17 simulation/director groups** and **7 dedicated street-life groups** locally. Coverage includes a generated route spanning 120,000 world units, all six region types, structure context, variable dwell, density continuity, deterministic recreation, migration of old checkpoints and bounded populations. The existing driving, traffic, charging and checkpoint-continuity checks remain active.

Actual-renderer captures and display/context-recovery checks are recorded in [VERIFICATION.md](VERIFICATION.md), which contains the final packaged-build evidence. Local simulation and rendering results are separate from the physical Fold review of this exact release.

---

## Release history

The sections below retain the earlier release records. Their descriptions of pending work and device acceptance refer to the time of those releases. The later user confirmation of 0.2.2 on the physical Fold is recorded above.

### The Long Way Home 0.2.2 — Saved-traffic restore correction

#### Confirmed device failure

The user supplied diagnostics from 0.2.1 / code 4 on a Samsung SM-F971B, Android 17 / API 37. `PatternSyntaxException` originates in Android's ICU compiler and is called by `TrafficSimulation.restore`, through `JourneySimulation.restore` and `JourneyApplication.create`. The previous process records confirm `JAVA_CRASH` exits. No completed renderer frame is logged in those failed runs.

Both vehicle and junction restore patterns contain an unquoted closing `}`. Desktop OpenJDK accepts the pattern, whereas native ICU rejects it. This accounts for the gap in the earlier desktop-only checkpoint verification. The earlier surface-handoff hypothesis did not identify this captured failure; the 0.2.1 lifecycle changes remain independently useful but are not claimed as the fix for this trace.

#### Correction

Quote both literal JSON object delimiters with `Pattern.quote` in both saved-traffic patterns. The serialized checkpoint schema, vehicle identities, intersection schedules and journey settings are unchanged. No broad exception handler or silent reset is used to conceal the syntax failure.

Add native ICU compatibility verification and focused checkpoint recreation/continuation checks. The build remains on the existing libGDX/Android dependency versions and retains the local diagnostics feature.

#### Install and verify

Install **0.2.2 / code 5** over 0.2.1 using the original development signing identity. Keep app data. Open the Fold, apply from **Preview & set wallpaper**, then fold/unfold, lock/unlock and reopen the preview. Verify both active displays retain the journey and your vehicle/settings remain selected.

If there is another failure, use **Copy diagnostics** again and confirm the report identifies 0.2.2 / code 5. The report may still contain an explicitly labelled older captured failure; compare its timestamp with the new event history.

The old pattern's ICU failure and the corrected pattern's success were verified locally at release. The user subsequently confirmed that 0.2.2 works on the physical Fold; that confirmation establishes the device baseline for 0.3.0.

---

### The Long Way Home 0.2.1 — Fold transition update

#### User report

On a Samsung Z Fold, opening the inner screen briefly shows black, then the default wallpaper returns on both inner and cover screens. This is consistent with a wallpaper service/process failure or disconnect; no device crash trace has yet established the precise cause.

#### Changes

The pinned libGDX 1.14.2 wallpaper backend can block the main thread while waiting for a rendered resume frame. A display handoff can still need a surface callback on that thread. The update keeps normal input/audio/GLSurfaceView lifecycle handling but queues the listener's resume notification on the GL thread. Pending notifications are cancelled when no longer applicable.

Surface initialization is guarded until the shared view and positive dimensions exist. Inactive or destroyed engines cannot replay stale resize data into a replacement surface. Visibility bookkeeping is refreshed for recreated surfaces.

Settings now provides **Copy diagnostics**. It records local, bounded lifecycle events, exception classes/code frames and available previous process-exit reasons. No automatic upload, new permission, account or external service is added.

#### Installation and acceptance

Install 0.2.1 over 0.2.0 without removing the app. It uses version code 4 and the original development signing certificate. Apply from the unfolded screen and check: cover → inner → cover, portrait/landscape on the inner screen, lock/unlock, preview exit, paused journey and a station visit. Vehicle and journey continuity should survive each transition.

If the fallback recurs, open the settings app and use **Copy diagnostics**. Retest on the physical Fold is required; scheduling tests and desktop EGL recovery tests are not Samsung hardware validation.

---

### The Long Way Home — 0.2.0

**Graphics and continuity development preview**  
**Date:** 26 November 2026

This update develops the working Android wallpaper with new vehicle models, a saved car choice, persistent traffic and stations, improved depth precision, and a more continuous view of the route. It also introduces a world-profile foundation for future cities.

The previous **0.1.1** build was confirmed by the user to render on the phone, visit the station when connected to power, and show the media cue during playback. Those observations establish the functional baseline. **The new 0.2.0 APK still needs its own physical-phone validation.** Desktop rendering and simulation checks do not establish phone battery use, temperature or frame timing.

#### Choose your car

Settings now includes **Your car → Vehicle model**, with three choices:

| Model | Character |
| --- | --- |
| Tourer | A classic touring car. |
| Compact | A smaller hatchback. |
| Trail SUV | A taller SUV. |

The choice is saved on the device and supplied to the wallpaper through the settings bridge. The vehicles use new Blender-authored meshes, with separate wheel parts and distinct body, glass, tyre, metal and lamp materials. The Blender source and export script are included in the source project. Traffic also uses the vehicle variants.

The assets are integrated into the current GLES2-compatible renderer. A broader glTF/PBR material pipeline remains a separate future evaluation.

#### A continuous population of traffic

Traffic vehicles now have persistent identities, world positions, speeds and individual travelled distances. Wheel rotation follows each vehicle's own movement, including while the hero car is stopped at a light or parked at a station.

New traffic enters outside the supported camera envelope and is retired after leaving it. The previous timer-based opposing-car position reset and time-window-only crossing cars have been removed. Cars follow lane spacing and signal rules. A vehicle already committed to a crossing continues through; main-road traffic can wait for it to clear.

The population and future arrival schedules are included in the journey checkpoint. The active vehicle and junction populations are bounded.

#### Stations belong to the route

Town and country chunks now contain permanent, seeded station locations with suitable land for their forecourts. Connecting power selects the next reachable station. The car continues through intervening road sections and traffic lights before entering the forecourt. Charging and unplugging no longer create or remove station scenery.

The car's body heading follows its entry or exit path, while its front-wheel angle follows the path's curvature. A full battery finishes refuelling while the car remains parked until the phone is disconnected, as in the earlier build.

Checkpoint version 2 preserves traffic as well as the hero journey. Existing version-1 journey saves are supported. An active station visit from an older save retains its saved forecourt until the car is well beyond its visible area; overlapping newly generated station geometry is suppressed during that migration.

#### Cleaner rendering and steadier scenery

- **Depth precision:** the camera's near plane is now 3 world units. Android prefers a compatible 24-bit depth configuration and falls back to 16 bits when the upgrade is unavailable. The actual selected depth format is logged for diagnosis.
- **Scenery caching:** retained caches for route chunks replace the periodic rebuilding of the whole visible world. Coordinate rebasing translates the cached scenery without recreating it.
- **Coverage:** the route is prepared beyond the camera's visible area, with framing adapted for portrait and landscape surfaces.
- **Camera focus:** the focus point is smoothed alongside camera position and zoom, including stops and refuelling views.
- **Art direction:** a more muted road and ground palette accompanies the new vehicles and renderer refinements.

These changes address the defects identified in the graphics audit. They still need to be checked across the actual phone's camera views and Android surface lifecycle.

#### Foundation for different cities

`WorldProfile` separates the route identity, seed and basic art palette from vehicle choice and driving behaviour. This release contains **one Riverside world profile**. Additional city scenery, road layouts, landmarks and selectable city packs have not yet been produced.

The intended next step is to establish the quality and performance of this world, then build distinct places against the same car, traffic, charging and camera interfaces.

#### Verification already exercised in the simulation

The renderer-independent verification suite has passed 12 groups, including:

- Red-light stopping, bounded acceleration, restart, frame-rate independence and checkpoint continuation.
- Charging, full-battery parking, departure, and selection of stations on suitable land.
- An unchanged station catalogue when charging is toggled, plus migration of an older saved station visit.
- A ten-minute driving journey checking stable traffic IDs, offscreen arrivals/removals, continuous movement, individual wheel distance, safe crossings and bounded active world state.
- Ten minutes with the hero parked while traffic continues independently, without indefinite queue growth.
- Traffic identities, positions and future arrivals continuing after checkpoint restore.
- A distant saved journey retaining a bounded set of active chunks, and rejection of a checkpoint belonging to another world seed.

See the accompanying verification documentation and evidence for final packaged-build checks. This file intentionally does not claim measured phone performance.

#### Phone checks for this update

1. **Open the preview and apply the wallpaper.** Check the car panels, lane markings and fields for the striped or broken-looking surfaces shown in the earlier screenshot.
2. **Try all three car models.** Change **Your car → Vehicle model**, return to the wallpaper, and confirm the choice remains after reopening the app. Also change the model while the journey is paused and confirm that the view redraws.
3. **Watch a continuous drive.** Include traffic lights and a change of scenery. Watch for cars appearing or vanishing in view, sudden terrain edges, abrupt focus changes, and periodic pauses.
4. **Connect and disconnect power.** Confirm the car drives to an existing station, passing any intervening junction safely. Check that nearby buildings and trees remain stable. Repeat using the explicit test power controls, and try a full test battery.
5. **Exercise the phone lifecycle.** Check screen off/on, opening other apps, returning home, reopening the preview, and restarting the phone. Where the launcher supports rotation, check both portrait and landscape. The wallpaper follows the surface size provided by Android.
6. **Recheck the media cue.** Play and stop media, including while parked. The wallpaper remains silent.
7. **Use it for a longer session.** Note any heat, power drain, pauses or loss of settings. Capture reproducible cases with the selected car, time/weather settings, charging state and the approximate point in the journey.

#### Current scope

Weather remains manually selected. The route still follows a principal straight axis, and the tunnel remains cut away to keep the car visible. Several environmental assets remain procedural. Curved or branching routes, a broader realistic scenery library, live weather and additional cities are later work.
