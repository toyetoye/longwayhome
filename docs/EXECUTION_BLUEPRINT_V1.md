# The Long Way Home — Unified Execution Blueprint v1.0

**Locked Baseline Revision (`main`):** `caa061ea8af75a38148b23c9deac9b92be166503`
**Authority:** Unanimous 4-Model Engineering & Product Architecture Panel Consensus (`Claude Fable 5.2`, `Gemini 4 Neon`, `GPT-6.3 Astra`, `Kimi K3.1 Pro`) across Rounds 1–4.

---

## 1. Commercial Ladder & Product Positioning

> *"Buy a City Pack to explore a place; buy Pro to make it your own."*

| Tier | Price | Entitlements & Scope |
|---|---:|---|
| **Free** | `\$0.00` | `INTRODUCTORY` starter city experience (Lagos OR NYC), `Tourer` vehicle, real-time sun/night cycle, charging-station pull-ins, basic music cues, `SEASONAL`/`MANUAL` weather, passive fictional signage. Zero pop-up ads. |
| **City Pack** | `\$0.99` | `EXPANDED` deep city chapters + cultural moments for Lagos OR NYC (**purchasable for the user's starter city too**, separated via `canEnterCity` vs `cityContentTier: INTRODUCTORY \| EXPANDED`). |
| **Pro Pass** | `\$2.99` launch (`\$3.99` testable on 28-day net dev revenue per eligible install) | Unlocks all expanded cities (`canEnterCity` + `EXPANDED`), full garage (`Compact`, `Trail SUV`, hero `Danfo` & `NYC Cab`), personal ownership/customization features (`ATELIER`, `CORNER`, `CAMERA_DIRECTOR`, `HERO_FLEET`, `POSTCARD_CLEAN`). |
| **Windows Desktop** | `\$3.99` | Standalone `TheLongWayHome.exe` behind desktop icons + system tray + global `RegisterHotKey` Presenter Freeze + restart-based Desktop Diorama. |

*(Phase 2 Sponsor/Exhibition concepts `GPT-15`, `Kimi-12`, `Gemini-14` are strictly excluded from v1.0 pending formal Google Play Policy and legal review.)*

---

## 2. Locked Production, Technical & Compliance Budgets

1. **Whole-Wallpaper Energy & Thermal Ceiling:** `<= 0.48 W` avg incremental power (`<= 0.9625 Wh` over 2 daily visible hours = `<= 5%` of `19.25 Wh`) measured differentially on physical Adreno/Mali hardware against a matched static-wallpaper baseline (preceded by a 30-minute A/A static-vs-static noise control), tested under the **worst legal combined configuration** (awake lockscreen framing, night rain, steam, personalized sign, compatible cargo). **Awake lockscreen counts as visible.**
2. **Hidden Quiescence:** `0` simulation advances, `0` renders, and `0` GL swaps within `<= 100 ms` of hiding (`visibleEngines == 0` / screen off / occluded / desktop minimized, covered, or session-locked; Windows active fullscreen/occlusion poll at `25 ms` while visible).
3. **Frame Pacing Targets:** `P95 CPU <= 10 ms`, `P95 GPU <= 22 ms`, `P99 presented interval <= 50 ms`, zero steady-state per-frame heap allocations in render loops, extra full-screen render targets `= 0`.
4. **Footprint & Release Hardening:** Signed release APK `< 40,000,000` bytes with R8 `minifyEnabled == true`, `shrinkResources == true`, and `BuildConfig.PREVIEW_UNLOCK_ALL == false` in release.
5. **ODbL & Weather Compliance:** Strict physical separation between OSM-derived data (`assets/routes/<city>/*.v2.json`) and proprietary creative assets/anchors (`assets/proprietary/**`); unified OSM/ODbL notice merged into `THIRD_PARTY_NOTICES.md`, companion Legal screen, and every `Kimi-10` postcard; `weather.live` locked off (`SEASONAL`/`MANUAL` default, no non-commercial Open-Meteo dependency).
6. **Pure-JDK Architecture Boundary (`G19`):** L1–L3 modules (`CityWeather`, `Entitlements`, `FlagSet`, `JourneyDirector`, `JourneyPlatform`, `JourneySimulation`, `MapCorridor`, `MatchSimulation`, `PlateArt`, `SpaceTour`, `StreetLifeSimulation`, `TrafficSimulation`, `WorldProfile`) contain zero `com.badlogic.*`, `android.*`, `androidx.*`, or `org.lwjgl.*` bytecode dependencies; all `core` classes contain zero `android.*`, `androidx.*`, `com.badlogic.gdx.backends.*`, or `org.lwjgl.*` dependencies.

---

## 3. Master Sequential 34-PR Roadmap

### Phase 0A — Core Realism & Stability Foundation (`PR #1` – `PR #13`)

| PR# | Phase | Scope | Exact Repo Files Created / Modified | Dependencies | Gates | Exit Criteria |
|---:|---|---|---|---|---|---|
| **#1** | 0A | Build spine, source audit, `FlagSet`, `G19`, release artifact check & CI | `build.gradle`, `core/build.gradle`, `android/build.gradle`, `+android/proguard-rules.pro`, `.github/workflows/build.yml`, `A/PlayBillingBridge.java`, `+C/FlagSet.java`, `+V/ArchitectureVerification.java`, `+V/FeatureFlagsVerification.java`, `+V/source_audit.py`, `+V/release_artifact.py`, `docs/EXECUTION_BLUEPRINT_V1.md` | Frozen `HEAD` | `G00`, `G18` artifact, `G19` | Aggregate `check` green; `FlagSet` defaults false; `G19` bytecode scan passes w/ synthetic negative controls; `PREVIEW_UNLOCK_ALL == false` & R8 configured on release; local source audit archived; CI builds Debug APK, ephemeral-signed Release APK `< 40 MB`, Release AAB & Mesa offscreen capture. |
| **#2** | 0A | `MapCorridor` parser correctness (`NUM_FIELD`, Unicode `\u`, wrap seams) & parser-fixed golden baseline | `C/MapCorridor.java`, `+C/CorridorJson.java`, `+V/CityPackParserVerification.java`, `+V/fixtures/corridors/`, `+V/corridor_oracle.py` | #1 | `G01` | `1e-05` -> `0.00001 ± 1e-12`; `\u1ECD` intact; nested keys/malformed numbers rejected; closing interpolation & seam fade fixed; NYC before/after captures reviewed. |
| **#3** | 0A | `CityWeather` commercial policy, retry/cap hardening & hidden-render wakeup gating | `C/CityWeather.java`, `A/AndroidJourneyPlatform.java`, `A/JourneyWallpaperService.java`, `A/JourneyLiveWallpaper.java`, `A/MainActivity.java`, `D/Tray.java`, `D/WallpaperLauncher.java`, `desktop/build.gradle`, `+V/WeatherPolicyVerification.java` | #1–#2 | `G03`, Android host checks | Release `SEASONAL`/`MANUAL` only; live weather option stripped from `Tray.java`, Windows `README.txt` template & `RELEASE_CHECKLIST.md`; single-flight + 5/15/30/60m backoff + 16 KiB cap; no Reading UK fallback; `requestFrameIfReady()` gated on `visibleEngines > 0 && usable()`. |
| **#4** | 0A | Offline deterministic Schema v2 OSM extractor, geography validators & merged ODbL notice | `T/fetch_osm_corridor.py`, `+T/corridor_manifest.json`, `+T/corridor_validate.py`, `+T/corridor_digest.py`, `+T/requirements.lock`, `+V/fixtures/corridors/disconnected/`, `THIRD_PARTY_NOTICES.md`, `assets/licenses/THIRD_PARTY_NOTICES.md` | #2 | `G02` bake | Pinned extract deterministic SHA-256; disconnected chords fail geography validation; connected fixture passes (`<= 0.5 m` seams, `<= 0.25 m` centerline error); unified ODbL notices merged. |
| **#5** | 0A | Pure-JDK Schema v2 loader (`PackResult`) & `ChapterPlan` abstraction | `C/MapCorridor.java`, `C/CorridorJson.java`, `+C/CityPack.java`, `+C/PackResult.java`, `+C/ChapterPlan.java`, `+C/LegacyChapterPlan.java`, `+C/PackChapterPlan.java`, `+V/CityPackVerification.java` | #4 | `G01`, `G02`, `G19` | `ChapterPlan` owns `following()` chunk production, spans, crossings, venues, stops, event eligibility & lookahead; malformed packs return `Rejected(reason)` loudly (never `null`). |
| **#6** | 0A | Way-traced Lagos & NYC continuous Schema v2 chapters behind `route.schema_v2` | `R/lagos/*.v2.json`, `R/nyc/*.v2.json`, `+R/chapters.json`, `C/JourneySimulation.java`, `C/JourneyDirector.java`, `C/JourneyApplication.java`, `C/CityHost.java`, `+V/ChapterPlanVerification.java` | #5 | `G02`, `G00` | Continuous chapters in Lagos & NYC; zero leakage from `EXPRESSWAY_ROUTE`, `streetFrom()`, procedural `venue()`, `EVENT_HOSTS`, or `fareSpot()` on v2 chapters; explicit `next` chapter cuts. |
| **#7** | 0A | Metric route-space lateral accessor (`expresswayX` wrapped safely) | `C/TrafficSimulation.java`, `C/StreetLifeSimulation.java`, `C/JourneySimulation.java`, `+C/RouteMotion.java`, `+V/MotionVerification.java` | #6 | `G04` char. | Absolute lane centers (`2.38 m`, `5.95 m`, `9.5219118 m`) verified; canonical golden traces unchanged; no double-warp across `\|x\| = 2.6`. |
| **#8** | 0A | Quintic lane changes, trajectory yaw, swept occupancy, corner braking & `StopKind` arbiter | `C/TrafficSimulation.java`, `C/JourneySimulation.java`, `C/StreetLifeSimulation.java`, `C/RouteMotion.java`, `+C/StopKind.java`, `V/JourneySimulationVerification.java`, `V/StreetLifeSimulationVerification.java`, `V/MotionVerification.java` | #7 | `G04`, `G00` | Metric quintic blends; zero ghost-car overlap with real vehicle widths; 20/30/120 Hz identical canonical ticks; `CHARGE_BAY`, `FARE_KERB`, `PLUGGED_KERB` routed through `JourneySimulation.requestStop()`. |
| **#9** | 0A | Distance-driven foot-locked `PedestrianBatch` gait & stable vertical-limb basis | `C/StreetLifeSimulation.java`, `C/PedestrianBatch.java`, `+C/GaitPose.java`, `V/StreetLifeSimulationVerification.java` | #8 | `G06` | Blocked walkers `0` phase advance; `<= 2 cm` foot drift; vertical limbs non-singular; single pedestrian batch retained. |
| **#10** | 0A | Pre-integrated `RoadBend` knots (`BendTable`), legacy `.w` reset & v2 elevation profiles | `C/RoadBend.java`, `+C/BendTable.java`, `C/PackChapterPlan.java`, `+V/RoadBendVerification.java`, `T/fetch_osm_corridor.py` | #6–#8 | `G05` | `<= 1 mm` & `<= 0.05°` vs reference over 10k points; `u_journeyRamp.w` reset per `set()`; v2 multi-span elevation baked in vertices + CPU profile. |
| **#11** | 0A | `#ifdef JOURNEY_RIGID` across all 3 shader paths, lighting space split & single-FBO cleanup | `C/RoadBend.java`, `C/ScenicShaderProvider.java`, `C/JourneyApplication.java`, `C/VehicleModels.java`, `C/RecoverableShadowLight.java`, `D/OffscreenCapture.java` | #10 | `G05`, shader diffs | `LIT_VERTEX`, `legacyConfiguration()`, & `depthProvider()` honor `JOURNEY_RIGID`; `v_worldPos` (bent) vs `v_surfacePos` (unbent) split; single-FBO cleanup in `RecoverableShadowLight`. |
| **#12** | 0A | Vehicle body pitch/roll response & dynamic-material batch consolidation | `C/VehicleModels.java`, `C/TrafficSimulation.java`, `C/JourneyApplication.java`, `+C/BodyResponse.java`, `V/MotionVerification.java` | #8, #11 | `G04`, desktop diffs | Bounded pitch/roll; reduced vehicle draw calls; zero per-frame heap allocations. |
| **#13** | 0A | Safe `CityHost.change()` cleanup, host `dt = 0` resume guard & Android/Windows quiescence | `C/CityHost.java`, `A/JourneyWallpaperService.java`, `A/JourneyLiveWallpaper.java`, `A/AndroidJourneyPlatform.java`, `D/WallpaperLauncher.java`, `D/WindowsDesktop.java`, `+V/VisibilityVerification.java` | #3, #11–#12 | Android host checks, Phase 0A soak | No `120 s` hidden catch-up replay; `CityHost.change()` cleans partial loads & guards fallback; 100-cycle lifecycle monitor green; Phase 0A device baseline measured. |

### Phase 0B — Commercial, Persistence & Platform Foundations (`PR #14` – `PR #20`)

| PR# | Phase | Scope | Exact Repo Files Created / Modified | Dependencies | Gates | Exit Criteria |
|---:|---|---|---|---|---|---|
| **#14** | 0B | Unified production `Entitlements`, `Feature` enum, `Grants` & `Trial` model | `C/Entitlements.java`, `+C/Grants.java`, `+C/Trial.java`, `+C/ContentTier.java`, `+V/EntitlementsVerification.java` | #13 | `G07` policy, `G19` | `canEnterCity` vs `INTRODUCTORY`/`EXPANDED` separated; legacy `pro_pass`/`owned_skus` ignored; starter expanded City Pack purchasable; Pro revocation preserves City Packs. |
| **#15** | 0B | `OwnerState`, `Compat`, `RoofMount` & `Settings`/`Progress` store split | `+C/OwnerState.java`, `+C/Compat.java`, `+C/RoofMount.java`, `C/JourneyPlatform.java`, `A/AndroidJourneyPlatform.java`, `C/CityHost.java`, `D/WallpaperLauncher.java`, `+V/OwnerStateVerification.java`, `+V/JournalIsolationVerification.java` | #14 | `G08`, `G09`, `G19` | `1,000` progress writes -> `0` snapshot invalidations & `0` wakeups; `1` settings write -> `1` wakeup; idempotent garage/checkpoint migration; effective-appearance digest cached on change. |
| **#16** | 0B | Companion-only Play Billing (`verify -> grant -> acknowledge`) & platform enforcement | `android/build.gradle`, `android/proguard-rules.pro`, `A/PlayBillingBridge.java`, `A/MainActivity.java`, `A/AndroidJourneyPlatform.java`, `+A/GrantStore.java`, `+C/PurchaseReconciler.java`, `docs/RELEASE_CHECKLIST.md` | #14–#15 | `G07`, `G18` | Billing runs strictly in companion app (`WallpaperService` read-only on `lwh_grants_v1`); `PENDING` != grant; failed query preserves grants; enforced at `AndroidJourneyPlatform`. |
| **#17** | 0B | Managed commit-on-Done file-backed PNGs (`alpha = 1`), `isMirrored()` & `SlotRegistry` | `+C/SlotRegistry.java`, `+C/PersonalArt.java`, `+A/PersonalAssetWriter.java`, `C/CityKit.java`, `C/PlateArt.java`, `C/VehicleModels.java`, `A/ShowroomActivity.java`, `+V/PersonalAssetsVerification.java`, `+P/slots/` | #11, #15 | `G10` | Zero PNG writes per keystroke (`Done` only, atomic `<sha256>.png`); fallback-aware `TextureData` (modeled on `RadialTextureData`); sponsor slots blocked; 100-cycle EGL restore w/ missing-file control. |
| **#18** | 0B | Immutable owner vehicle instances & calibrated Showroom shader parity | `C/VehicleModels.java`, `C/ShowroomApplication.java`, `C/ScenicShaderProvider.java`, `A/ShowroomActivity.java`, `+V/AppearanceVerification.java`, `D/OffscreenCapture.java` | #11–#12, #15–#17 | `G09`, `G10` | `variants[]` byte-identical across 10k frames; 500 edits bounded; `ShowroomApplication` uses `ScenicShaderProvider` (`JOURNEY_RIGID`); optics flag still off. |
| **#19** | 0B | `ObservedJourney -> PresentationEvents -> CityHost` & unified Windows `longwayhome.lock` | `A/JourneyWallpaperService.java`, `+C/PresentationEvents.java`, `C/CityHost.java`, `D/WallpaperLauncher.java`, `D/WindowsDesktop.java`, `D/Tray.java`, `+D/DesktopOwnership.java`, `+D/AtomicCheckpoint.java`, `+V/DesktopHandoffVerification.java` | #13, #15 | `G11`, `G14` adapter, `G19` | `core` stays Android-free (`G19`); single `longwayhome.lock`, `--handoff` wait, `.new.<pid>` bounded retry, `sampled` volatile, `25 ms` fullscreen/occlusion poll while visible. |
| **#20** | 0B | Full commercial integration baseline (`verifyRelease` + canonical ODbL audit) | `build.gradle`, `.github/workflows/build.yml`, `+V/release_policy.py`, `THIRD_PARTY_NOTICES.md`, `docs/RELEASE_CHECKLIST.md`, `A/MainActivity.java` | #14–#19 | `G00–G11`, `G18`, `G19` | Full `verifyRelease` active; canonical `THIRD_PARTY_NOTICES.md` matched against companion legal screen & packaged assets; paid Wave 1–3 flags still off until Wave gates pass. |

### Wave 1 — Paid Cultural Identity, Personalization Wave 1, Capture & Desktop Hotkeys (`PR #21` – `PR #27`)

| PR# | Wave | Top 10 Feature | Exact Repo Files Created / Modified | Dependencies | Gates | Exit Criteria |
|---:|---|---|---|---|---|---|
| **#21** | W1 | `MomentDirector` / `MomentArbiter` & existing-event extraction | `+C/MomentDirector.java`, `+C/MomentPlan.java`, `+C/MomentArbiter.java`, `C/JourneyApplication.java`, `C/JourneySimulation.java`, `+V/MomentVerification.java` | #20 | `G12` char., `G00` | Lifts existing event chooser cleanly; `NARRATIVE` mutually exclusive across visible chunks; zero hero-stop mutations. |
| **#22** | W1 | **`M4` — Lagos Signature Moments** | `C/MomentDirector.java`, `+C/LagosMoments.java`, `C/StreetLifeSimulation.java`, `C/PedestrianBatch.java`, `C/JourneyApplication.java`, `C/Overlays.java`, `+P/lagos/moments/` | #21 | `G12`, `G04`, `G06` | Hawker elevation (swept-envelope safe) + low-power `Up NEPA!` blackout (`<=` lit-window work) behind `moments.lagos`; `Mai Suya` independently flagged; cultural review. |
| **#23** | W1 | **`M5` — NYC Signature Moments** | `C/MomentDirector.java`, `+C/NycMoments.java`, `C/JourneyApplication.java`, `C/Overlays.java`, `C/PedestrianBatch.java`, `+P/nyc/moments/` | #21 | `G12`, `G06` | Steam (`<= 18` billboards / `<= 12%` coverage) + subway grate pool + stoop trio behind `moments.nyc`; sweeper kept off until collision-verified. |
| **#24** | W1 | **`M2` (Ph 1) — Personalized Corner Sign (`Claude-02`)** | `+C/SignWriter.java`, `A/MainActivity.java`, `A/PersonalAssetWriter.java`, `C/CityKit.java`, `C/SlotRegistry.java`, `+P/lagos/anchors.json`, `+P/nyc/anchors.json` | #17, #20 | `G10`, `G09` | Commit-on-Done opaque street blade / shop fascia (`isMirrored()`, `packDigest`-verified, `USER`-owned slot only). |
| **#25** | W1 | **`M1` (Ph 1) — Roof Cargo & State Plates (`GPT-01`, `Claude-01`)** | `+C/RoofCargoKit.java`, `C/RoofMount.java`, `C/Compat.java`, `C/VehicleModels.java`, `C/PlateArt.java`, `C/ShowroomApplication.java`, `A/ShowroomActivity.java`, `+P/garage/` | #18, #20 | `G09`, `G10` | `Tourer`/`Compact`/`Trail` `RoofMount` kits + stylized state plates; incompatible vehicles drop cargo via `Compat`. |
| **#26** | W1 | **`Kimi-10` — One-Take City Postcards (`:capture`)** | `+C/CaptureRequest.java`, `+C/CapturePlatform.java`, `+A/PostcardCaptureActivity.java`, `A/MainActivity.java`, `android/src/main/AndroidManifest.xml`, `+android/src/main/res/xml/postcard_paths.xml`, `+V/CaptureRequestVerification.java` | #22–#25 | `G13`, `G18` | `720×1280` still PNG in `android:process=":capture"`, exported=false, immutable read-only request, OSM credit always kept, 3×10 capture memory check. |
| **#27** | W1 | **`M9` (Ph 1) — Windows Presenter Freeze & Hotkeys (`Gemini-13`)** | `+D/DesktopHotkeys.java`, `D/WallpaperLauncher.java`, `D/WindowsDesktop.java`, `D/Tray.java`, `desktop/build.gradle` | #19 | `G11`, `G18` | LWJGL `User32` `RegisterHotKey` (`UnregisterHotKey` in `finally`, zero `WH_KEYBOARD_LL`); freeze yields `0` ticks & `0` swaps. |

### Wave 2 — Daily Intelligence, Living Calendar, Trial Conversion & Desktop Diorama (`PR #28` – `PR #31`)

| PR# | Wave | Top 10 Feature | Exact Repo Files Created / Modified | Dependencies | Gates | Exit Criteria |
|---:|---|---|---|---|---|---|
| **#28** | W2 | **`M3` — Adaptive Camera Director (`Gemini-06`, `Gemini-05`, `GPT-04`)** | `+C/CameraDirector.java`, `+C/CameraInputs.java`, `+C/CameraPose.java`, `C/JourneyApplication.java`, `C/PresentationEvents.java`, `A/JourneyWallpaperService.java`, `A/AndroidJourneyPlatform.java`, `+V/CameraDirectorVerification.java` | #19, #20 | `G14`, `G19` | `lock/home -> aspect -> offset -> bounded smooth`; API-34 flags + `< 34` `KeyguardManager`; hidden = `0` interpolation; lock power `<=` home power. |
| **#29** | W2 | **`M6` — The Living Year (`Claude-08`, `Gemini-10`)** | `+C/CityCalendar.java`, `+C/StreetPhenology.java`, `C/JourneyApplication.java`, `C/CityKit.java`, `+P/lagos/calendar.json`, `+P/nyc/calendar.json`, `+V/LivingYearVerification.java` | #21–#23 | `G15`, `G12`, `G19` | Offline civic calendar w/ `validUntil` silent lapse + 52-week flora; zero murals; leap/DST fixtures pass. |
| **#30** | W2 | **`Claude-11` — The Lot Knows (`24h` Model Trial)** | `+C/TrialPolicy.java`, `+A/TrialStore.java`, `C/Entitlements.java`, `C/JourneySimulation.java`, `C/MomentDirector.java`, `A/MainActivity.java`, `A/AndroidJourneyPlatform.java`, `+V/TrialsVerification.java` | #14–#16, #18, #21 | `G16`, `G07`, `G09` | Explicit companion activation (`trial_revision` nudge without breaking `G08`); high-water-mark expiry enforced immediately in logic; safe boundary swap back; never alters grants. |
| **#31** | W2 | **`M9` (Ph 2) — Restart-Based Desktop Diorama (`GPT-14`)** | `+D/DioramaMode.java`, `D/DesktopOwnership.java`, `D/AtomicCheckpoint.java`, `D/WallpaperLauncher.java`, `D/Tray.java`, `D/WindowsDesktop.java`, `V/DesktopHandoffVerification.java` | #19 | `G11` | `longwayhome.lock` + `--handoff` restart switch; 50-cycle + crash-injection soak on Win10 & Win11 24H2. |

### Wave 3 — Roadworthy Hero Fleet, Calibrated Optics & Home Window (`PR #32` – `PR #34`)

| PR# | Wave | Top 10 Feature | Exact Repo Files Created / Modified | Dependencies | Gates | Exit Criteria |
|---:|---|---|---|---|---|---|
| **#32** | W3 | **`Gemini-01` — Iconic Local Keys (Danfo & NYC Cab)** | `+C/HeroFleet.java`, `C/Compat.java`, `C/VehicleModels.java`, `C/JourneyPlatform.java`, `C/JourneySimulation.java`, `C/TrafficSimulation.java`, `C/ShowroomApplication.java`, `A/ShowroomActivity.java`, `+P/garage/local/`, `+V/HeroFleetVerification.java` | #8, #15, #18, #20 | `G17`, `G04`, `G09` | Roadworthy Danfo + NYC medallion cab derivative in both cities; `PLUGGED_KERB` non-EV dwell (never alters fare counts); no Keke; no showroom-only sale. |
| **#33** | W3 | **`M1` (Ph 2) — Night Optics & Clearcoat (`Gemini-02`)** | `+C/VehicleOptics.java`, `C/VehicleModels.java`, `C/ScenicShaderProvider.java`, `C/Overlays.java`, `C/ShowroomApplication.java`, `A/ShowroomActivity.java`, `V/AppearanceVerification.java` | #18, #25 | `G09`, `G18`, calibrated parity | Calibrated Showroom vs street captures match on Matte/Satin/Clearcoat + halogen/LED/amber beams. |
| **#34** | W3 | **`M2` (Ph 2) — Someone's Waiting at Home (`GPT-02`)** | `+C/HomeApartment.java`, `C/SlotRegistry.java`, `C/CityKit.java`, `C/JourneyApplication.java`, `A/MainActivity.java`, `P/lagos/anchors.json`, `P/nyc/anchors.json` | #6, #17, #24 | `G02`, `G09`, `G10`, `G18` | Verified residential anchor in same visible corner composition; missing anchor disables cleanly; full combined device energy & `< 40 MB` sign-off. |

---

## 4. Verification Gates (`G00` – `G19`) & Feature Flags

- **`G00`:** `verifySimulation` & `verifyStreetLife` characterization suites.
- **`G01`:** `verifyCityPackParser` (exponent notation, Unicode, nested keys, closing interpolation).
- **`G02`:** `verifyCityPacks` (Schema v2 bake/loader, canonical digest, disconnected failure fixture, zero procedural leakage on v2 chapters).
- **`G03`:** `verifyWeatherPolicy` (offline single-flight backoff, 16 KiB cap, release `SEASONAL`/`MANUAL` only).
- **`G04`:** `verifyMotion` (metric lane centers `2.38`/`5.95`/`9.5219118 m`, `4.165 m` midpoint, swept bus occupancy, tick determinism).
- **`G05`:** `verifyRoadBend` (`<= 1 mm` / `<= 0.05°` differential, rigid color/depth/legacy parity, multi-span v2 elevations).
- **`G06`:** extended `verifyStreetLife` (displacement gait, zero blocked advance, `<= 2 cm` drift, limb basis).
- **`G07`:** `verifyEntitlements` (clean namespace, preview non-migration, `INTRODUCTORY`/`EXPANDED`, Play state machine).
- **`G08`:** `verifyJournalIsolation` (`1,000` progress writes -> `0` wakeups, `1` settings write -> `1` wakeup).
- **`G09`:** `verifyOwnerState` / `verifyAppearance` (immutable `variants[]`, bounded caches, `Compat` rules).
- **`G10`:** `verifyPersonalAssets` (commit-on-Done atomic PNG, `alpha = 1`, `isMirrored()`, fallback restore, slot ownership).
- **`G11`:** `verifyDesktopHandoff` (single `longwayhome.lock`, crash injection, freeze/hotkeys).
- **`G12`:** `verifyMoments` (one `NARRATIVE` across visible chunks, zero hero-stop mutations, Up NEPA low power).
- **`G13`:** `verifyCaptureRequest` (immutable request, isolated `:capture`, byte-identical checkpoint).
- **`G14`:** `verifyCameraDirector` (keyguard/flags truth table, hidden = `0` interpolation).
- **`G15`:** `verifyLivingYear` (`validUntil` silent lapse, leap/DST fixtures).
- **`G16`:** `verifyTrials` (`trial_revision`, immediate expiry, safe-boundary revert, zero grant pollution).
- **`G17`:** `verifyHeroFleet` (`PLUGGED_KERB`, full footprints, both Danfo & Cab roadworthy).
- **`G18`:** `verifyReleaseArtifact` (`PR #1+` APK size/signing/R8) + `verifyRelease` (`PR #20+` full compliance, attributions, `FlagSet`, zero Phase 2 flags).
- **`G19`:** `verifyArchitecture` (bytecode scan enforcing pure-JDK L1–L3 and Android/LWJGL-free `core`).

**Locked `FlagSet` Keys (default `false` in `core/src/main/java/com/sprocky/longwayhome/core/FlagSet.java`):**
`weather.live`, `route.schema_v2`, `motion.metric_v2`, `render.rigid_v2`, `render.shadow_4tap`, `moments.lagos`, `moments.nyc`, `atelier.cargo`, `atelier.plates`, `atelier.optics`, `corner.sign`, `corner.home`, `share.postcards`, `camera.director`, `city.living_year`, `trial.lot`, `hero.danfo`, `hero.cab`, `windows.hotkeys`, `windows.diorama`. (`sponsor.*` / `exhibit.*` rejected in v1.0.)
