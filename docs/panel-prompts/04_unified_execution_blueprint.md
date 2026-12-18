# Round 4 Panel Prompt — Unified End-to-End Execution Blueprint (Rounds 1–3 Convergence)

> **Panel Roles (`round_robin` shared group chat — Strictly 3 Turns):**
> You are the 4-model engineering & product architecture panel for **The Long Way Home** (`Claude Fable 5.2`, `Gemini 4 Neon`, `GPT-6.3 Astra`, `Kimi K3.1 Pro`) inside **one shared group chat**.
> - Speak **ONLY for yourself** in each turn. Do **not** simulate, pre-answer, or score on behalf of other panelists.
> - **Do NOT re-debate settled Round 1, Round 2, or Round 3 decisions**, and do **not** re-score or re-open the Top 10 list.
> - **Verify Remaining Unread Seams First:** Before finalizing your slice, inspect `https://github.com/toyetoye/longwayhome` directly to resolve the few hooks flagged as unread in Rounds 2–3 (`CARLOT`, `MATCH`, `hawkerAt`, `fare`/`kerbDwell` in `JourneySimulation.java` / `JourneyApplication.java`, and libGDX 1.14.2 `onOffsetsChanged` / `onCommand` dispatch to `ObservedJourney`). Report what you actually inspected vs. what remains unexecuted on device.

---

## Locked Inputs (Settled Across Rounds 1–3 — Treat as Fixed Contract)

### 1. Hard Production & Compliance Budgets
- **Energy & Thermal:** Whole animated wallpaper `<= 0.48 W` avg incremental power (`<= 0.9625 Wh` over 2 daily visible hours = `<= 5%` of `19.25 Wh`) measured differentially against a matched static-wallpaper baseline with an A/A noise run, tested under the **worst permitted combination** (lock-screen framing, night rain, steam, sign, cargo). **Awake lockscreen counts as visible.**
- **Hidden Quiescence:** `0` simulation advances, `0` renders, and `0` GL swaps within `<= 100 ms` of hiding (`visibleEngines == 0` / screen off / occluded / desktop minimized or covered).
- **Footprint & Licensing:** `< 40 MB` signed release APK (with R8 `minifyEnabled == true`, `PREVIEW_UNLOCK_ALL == false`), strict ODbL vs proprietary asset-layer separation, OSM/ODbL attribution added to `THIRD_PARTY_NOTICES.md`, `SEASONAL`/`MANUAL` weather default (no non-commercial Open-Meteo free API reliance in commercial builds), and Play Policy compliant (Phase 2 sponsor/exhibit cards `GPT-15`, `Kimi-12`, `Gemini-14` excluded from v1.0).

### 2. Phase 0A — Round 1 Core Realism & Bugfix Baseline
- **Corridor Parser, Validator & Schema v2 (`MapCorridor.java`, `tools/fetch_osm_corridor.py`):** Fix `NUM_FIELD` exponent notation (`1e-05` 1,000× curvature bug), `\u` Unicode unescaping, closing-segment wrap interpolation, top-level key matching, and `edgeFade` distortion; replace disconnected anchor chords with way-traced **geographically honest continuous chapters** (Schema v2 + `--validate-only` continuity/seam checks + canonical record digest + explicit failure instead of silent `null` procedural fallback + permanent negative-control fixtures).
- **Weather & Hidden Wakeup Hygiene (`CityWeather.java`, `AndroidJourneyPlatform.java`, `JourneyWallpaperService.java`, `Tray.java`):** Single-flight executor, bounded exponential backoff (`5/15/30/60m`), 16 KiB response cap, remove silent Reading UK fallback, default release to `SEASONAL`/`MANUAL`, strip `"Live hourly city weather"` from Windows `Tray.java`, and gate `requestFrameIfReady()` on `visibleEngines > 0` + `usable()`.
- **Metric Motion, Steering & Occupancy (`TrafficSimulation.java`, `JourneySimulation.java`):** Keep `expresswayX` temporarily behind a shared physical lateral-position accessor (`laneChangeMetres`); route all occupancy, yield, collision, and gait math through metric route space; replace linear `slide` with quintic blends + trajectory-derived yaw; fix ghost-car collision (`car.x + car.slide` swept occupancy + real vehicle dimensions in verification oracles); add curvature-aware corner braking & subtle sprung-body response.
- **Shader, Rigid Geometry & Pedestrians (`RoadBend.java`, `ScenicShaderProvider.java`, `PedestrianBatch.java`, `StreetLifeSimulation.java`, `VehicleModels.java`):** Pre-integrated `RoadBend` knots (verified `<= 1 mm` / `<= 0.05°` differential vs numerical integrator); `#ifdef JOURNEY_RIGID` variant applied identically to color & depth passes; split bent `v_worldPos` (lighting/view) from unbent `v_surfacePos` (surface grain); parameterize bridge `DECK` half-width (replacing hardcoded `12.2F` shear); displacement-driven foot-locked `PedestrianBatch` gait + non-singular limb basis; dynamic-material vehicle mesh merging; `RecoverableShadowLight` single-FBO cleanup; `CityHost.change()` partial-load disposal/recovery.

### 3. Phase 0B — Round 2 Shared Commercial & Platform Seams
- **Single Production Grants & Billing (`Entitlements.java`, `PlayBillingBridge.java`, `android/build.gradle`):** Clean production grant namespace ignoring legacy preview `pro_pass` / `owned_skus`; unified `Feature` enum (`city-scoped` vs `owner-scoped`); separate `canEnterCity` from `cityContentTier` (`INTRODUCTORY` vs `EXPANDED`, allowing free starter users to buy expanded starter City Pack); Play `verify -> grant -> acknowledge` (`PENDING` != grant; failed/offline query = indeterminate, never revocation); enforce at `AndroidJourneyPlatform` boundary; Gradle release checks (`PREVIEW_UNLOCK_ALL == false`, `minifyEnabled == true`).
- **`Settings` vs `Progress` Store Split (`AndroidJourneyPlatform.java`, `OwnerState`):** Settings flow companion -> wallpaper via listened store; patina/journal/distance/checkpoint writes flow to isolated `Progress` store (`1,000` writes -> `0` snapshot invalidations / `0` frame wakeups). Versioned pure-JDK `OwnerState` + single appearance-version key covering `M1`, `Gemini-01`, and `Claude-11`.
- **Managed Personalized Assets & Showroom Parity (`CityKit.java`, `PlateArt.java`, `VehicleModels.java`, `ShowroomApplication.java`, `ShowroomActivity.java`):** Atomic content-addressed file-backed PNGs (`FileTextureData.isManaged() == true`) with bundled fallback; `alpha = 1` opaque texels (`LIT_FRAGMENT_MAIN` window/gloss mask), `CityKit.isMirrored()` symmetry, commit-on-Done (fix `afterTextChanged` per-keystroke write), baked slot-ownership registry + per-slot disposal safety; immutable `VehicleModels.variants[]`; `ShowroomApplication` aligned with `ScenicShaderProvider` (`spec^3` + Fresnel) behind calibrated parity capture.
- **Unified Desktop Ownership & Safe I/O (`WallpaperLauncher.java`, `WindowsDesktop.java`, `Tray.java`):** Single `longwayhome.lock` shared across wallpaper + diorama + any future mode, `--handoff` bounded wait (~3 s), `.new.<pid>` atomic write retry (fixing swallowed `IOException`), and successor-owned fallback to wallpaper mode. Forward `offsetChange` / `onCommand` via `ObservedJourney`.

### 4. Round 3 Unanimous Top 10 & Rollout Waves (`Min >= 8/10`)
- **Wave 1 (Lagos & NYC Identity, Personalization Wave 1, Capture, Desktop Controls):**
  - **`M4` — Lagos Signature Moments** (`Gemini-07`, `Claude-06`, `Gemini-09`): Hawker stub elevation + low-power `Up NEPA!` blackout/generator cheer; `Mai Suya` behind independent flag; cultural review gate.
  - **`M5` — NYC Signature Moments** (`Gemini-08`, `GPT-08`, `Kimi-05`): Capped steam/subways + one stoop trio; `Kimi-05` sweeper gated on metric collision oracle.
  - **`M2` (Phase 1) — Your Corner of the City (Sign)** (`Claude-02`): Commit-on-Done opaque street/shop fascia PNG, `isMirrored()`-aware, blocked from sponsor slots.
  - **`M1` (Phase 1) — Owner's Atelier (Cargo & Plates)** (`GPT-01`, `Claude-01`): Compatible `RoofMount` cargo + stylized original regional plate designs.
  - **`Kimi-10` — One-Take City Postcards** (`Kimi-10`): Stills-only companion export in non-exported isolated `:capture` process, read-only request (no cross-process `SharedPreferences`), explicit GL disposal, attribution required, combined peak RAM measured.
  - **`M9` (Phase 1) — Windows Workspace Suite (Freeze & Hotkeys)** (`Gemini-13`): `RegisterHotKey` via LWJGL `User32`/`JNI` (zero JNA, zero `WH_KEYBOARD_LL`), `Tray` toggle, 0-swap freeze quiescence.
- **Wave 2 (Adaptive Camera, Living Calendar, Trial Conversion, Desktop Diorama):**
  - **`M3` — Adaptive Camera Director** (`Gemini-06`, `Gemini-05`, `GPT-04`): Single 4-step arbiter (`lock/home -> aspect -> offset -> bounded smooth`), Android 14 `getWallpaperFlags()` + `KeyguardManager` fallback; lock framing `<=` home cost.
  - **`M6` — The Living Year** (`Claude-08`, `Gemini-10`): Offline civic calendar (`validUntil` silent lapse) + 52-week foliage shifts; commissioned murals deferred.
  - **`Claude-11` — The Lot Knows** (`Claude-11`): Explicit companion-app 24h Compact/Trail trial outside `owned_skus`, expiry enforced immediately in entitlement logic, safe-stop/transition swap back (never wake hidden renderer).
  - **`M9` (Phase 2) — Windows Workspace Suite (Diorama)** (`GPT-14`): Restart-based diorama via `longwayhome.lock` + `--handoff`, 50-cycle + crash-injection + Win10/Win11 24H2 soak.
- **Wave 3 (Roadworthy Hero Fleet, Calibrated Optics, Home Anchor):**
  - **`Gemini-01` — Iconic Local Keys** (`Gemini-01`): Roadworthy Lagos Danfo + NYC medallion cab derivative, custom lettering, non-EV `kerbDwell()`, Pro-scoped, nothing sold until both drive.
  - **`M1` (Phase 2) — Night Optics** (`Gemini-02`): Unlocked only after Showroom-to-street calibrated parity test passes.
  - **`M2` (Phase 2) — Home Apartment Window** (`GPT-02`): Placed in same visible neighborhood composition once Schema v2 chapter anchors exist.

---

## Convergence Task — Role-Owned Blueprint (Zero Duplication)

### Turn 1 (Each Panelist Delivers Its Assigned Architecture Slice Once)

- **`Claude Fable 5.2` — Master System Architecture, Data Contracts & Codebase Boundary Map:**
  1. Resolve any unread `JourneySimulation` / `JourneyApplication` stubs (`CARLOT`, `MATCH`, `hawkerAt`, `fare`/`kerbDwell`) directly from the repo.
  2. Define the clean end-to-end **Module & Data Boundary Diagram** connecting Offline Map Bake -> Schema v2 Pack Loader -> Metric Simulation Core (`JourneySimulation`, `TrafficSimulation`, `StreetLifeSimulation`) -> Appearance/Director Layer (`OwnerState`, `MomentDirector`, hero-stop arbiter, camera arbiter) -> Platform Hosts (`Android` / `:capture` / `Windows`).
  3. Specify exact pure-JDK data structures and invariants: Schema v2 JSON contract, `Entitlements.Feature` + grant migration schema, `CityKit` slot registry, `OwnerState`, and `Settings` vs `Progress` stores.

- **`GPT-6.3 Astra` — Sequential PR-by-PR Build Roadmap (Phase 0A -> 0B -> Waves 1–3):**
  1. Lay out the **exact step-by-step build sequence** (PR #1 through PR #N) from today's `main` commit (`cee`/HEAD) through Wave 3, showing how every PR keeps `gradle check`, desktop capture, and signed Android APK green and independently releasable.
  2. Provide concrete, low-complexity implementation specs for the tricky integrations: `RoofMount` + model-compatibility matrix (`Gemini-01` vs `M1` vs `Claude-11`), commit-on-Done file-backed PNG writer, immutable read-only `:capture` payload, and `M4`/`M5` chapter moment triggers without breaking `JourneySimulation` stop ownership.
  3. Define the minimal **Schema v2 Corridor Bake Workflow** (`tools/fetch_osm_corridor.py` pinned extract + way-traced Lagos & NYC continuous chapters + chapter transitions).

- **`Gemini 4 Neon` — GLES2 Rendering, Device Lifecycle & Security/Compliance Execution Plan:**
  1. Verify libGDX `AndroidLiveWallpaperService` `onOffsetsChanged` / `onCommand` / `ObservedJourney` dispatch directly and lock the **exact GLES2 Shader & Showroom Parity Spec** (`v_worldPos` vs `v_surfacePos`, `#ifdef JOURNEY_RIGID` color + depth, `DECK` width parameter, `ShowroomApplication` `ScenicShaderProvider`, 4-tap PCF / steam fill-rate caps, `RecoverableShadowLight` single-FBO cleanup).
  2. Lock the **Android & Windows Host Lifecycle Plan**: visibility/quiescence state machine, API-34 `getWallpaperFlags()` + `KeyguardManager` lock/home truth table, Windows `longwayhome.lock` + `--handoff` + `.new.<pid>` retry + `SHQueryUserNotificationState`/fullscreen/lock throttle + mixed-DPI resize + LWJGL `User32` `RegisterHotKey`.
  3. Lock the **Billing, APK & Legal Checklist**: Play Billing `verify -> grant -> acknowledge` wiring, R8 shrinking rules, `< 40 MB` APK asset allocation budget across Waves 1–3, and ODbL / `THIRD_PARTY_NOTICES.md` + asset-separation verification.

- **`Kimi K3.1 Pro` — Master CI Pipeline, Negative-Control Oracle Matrix, Power/Thermal & Launch Experiment Protocol:**
  1. Map every PR to **automated pure-JDK Gradle gates** (`verifySimulation`, `verifyCityPacks`, `verifyEntitlements`, `verifyMotion`, `verifyJournalIsolation`, etc.) with exact **negative-control tests** (each must fail on current `main` and pass after its PR).
  2. Specify the **Worst-Case Device Benchmark & Soak Protocol**: exact hardware matrix (Adreno, Mali, Fold, Win10/Win11 24H2), 4 fixed-seed scenes, static-baseline differential power (`<= 0.48 W` / `<= 0.9625 Wh` + A/A noise run), `<= 100 ms` hidden quiescence audit, 100-cycle EGL texture-restore audit, `:capture` peak combined RAM audit, and 50-cycle + crash-injection Windows diorama audit.
  3. Define the **Feature-Flag & Instant Rollback Table** plus the **Post-Launch Acceptance Protocols** (blind recognition study protocol and `$2.99` vs `$3.99` Pro Pass 28-day net revenue per eligible user experiment with cannibalization/uninstall guardrails).

### Turn 2 (Cross-Audit & Conflict Resolution)
In one single turn per model:
- Inspect the other 3 slices for **any mismatch** in class/method names, Gradle tasks, coordinate frames, preference keys, shader uniforms, APK/power allocations, or PR dependency ordering.
- Resolve all mismatches cleanly and flag any remaining single-point-of-failure before Turn 3 locks the spec.

### Turn 3 (Final Authoritative Execution Blueprint)
Produce the single unified, contradiction-free engineering handbook structured into **5 mandatory sections**:
1. **Unified Architecture & Boundary Diagram** (from offline OSM/Overture/proprietary bake to Android & Windows surfaces).
2. **Master Sequential PR Roadmap (`PR #1` .. `PR #N`)** — table with `PR# | Phase/Wave | Scope | Exact Repo Files Created/Modified | Dependencies | Automated Gate | Exit Criteria`.
3. **Locked Shared Contracts & Feature-Flag Manifest** — exact pure-JDK signatures, Schema v2 JSON contract, store names (`Settings` vs `Progress` vs `Grants`), and build/runtime flags.
4. **Master Verification, Device Soak & Rollback Matrix** — CI gates, negative controls, power/thermal/APK sign-offs, and per-feature kill switches.
5. **Day-1 Execution Handoff ("Start PR #1 Right Now")** — the exact first 3 PRs ready for the coding agent to implement immediately with zero ambiguity.
