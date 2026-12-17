# The Long Way Home — v1.0 Commercial Roadmap

## Product Vision & Scope

- **Core Promise:** A living, ambient 3D city wallpaper for Android (and companion Windows Desktop build) that follows your phone through the day—morning rush, golden hour, night cruise, battery charging stops, active media playback, and city-specific weather.
- **Launch Cities (v1.0):** **Lagos** and **New York City (NYC)**—built to be unmistakably recognizable in road geometry, street furniture, local transit/traffic mix, and neighborhood transitions.
- **Visual Direction:** **Crisp stylized miniature realism**—high-craft, unmistakable real-world silhouettes with rich lighting, grounded contact shadows, glass/wet-road reflections, and clean readability behind phone icons, engineered for a strict GLES2 mobile battery budget.
- **Focused Scope:**
  - **Included:** Living city streets, iconic landmarks (including stadium matches as active city venues), and marine/air craft (lagoon ferries/canoes, planes near airport corridors).
  - **Parked for Post-v1:** `SpaceTour` (archived outside v1.0 so engineering stays focused on city fidelity and mobile polish).

## Commercial Strategy (Model A: Freemium + Tiny Fee)

1. **Android Live Wallpaper (Freemium):**
   - **Free Tier:** Choose 1 flagship launch city (**Lagos** or **NYC**) on first launch, 1 starter vehicle, live time-of-day, charging station visits, music reaction, and classic fictional street billboards. No intrusive ads.
   - **Pro Pass / One-Time Unlock ($2.49–$3.99 or $0.99 city packs):** All cities (Lagos, NYC, plus future cities), full vehicle garage (danfo, keke, SUV, coupe, yellow cab, EV), live city weather sync, extra camera angles, and clean/classic billboard toggle.
2. **Windows Desktop Edition ($3.99 one-time):**
   - Packaged standalone desktop wallpaper using the shared `core` engine with all launch cities unlocked.
3. **Phase 2 Sponsorship Readiness (Built into `CityKit` Now):**
   - Reserve dedicated swappable **roadside billboard** and **ground-floor shop-fascia** texture slots in every city kit, defaulting to witty local fictional businesses in v1.0.
   - Once a city reaches critical DAU, activate curated local business sponsorships rendered natively under the scene's day/night lighting—strictly passive on the home screen (Google Play policy compliant), with an optional directory inside the companion settings app.

## Implementation Stages

### Stage 1 — Shader, Lighting & Grounding *(Done — `7bafda3`)*
- Added hemisphere + asphalt ground-bounce lighting, wall-base ambient occlusion, and vertex-color support in `ScenicShaderProvider`.
- Added soft contact-shadow decals under all vehicles and pedestrians plus `decalPool` and managed `RadialTextureData`.
- Added analytic sky/horizon reflections on car glass, painted bodywork, building window masks (`facades.png` alpha), and wet rain asphalt.
- Added additive night light-pool decals under streetlights, bridge arches, headlights, and brake lights.

### Stage 2 — Modular `CityKit`, Iconic Lagos & NYC Corridors & Street Slots *(Done — `7bafda3`)*
- Wired `CityKit` (`kit.json` + `facades.png`), `RoadBend`, `landmarks`, and `match` cleanly into the unified `core` engine.
- Crafted iconic corridors and landmarks:
  - **Lagos:** Lekki–Ikoyi Link Bridge (sweeping white A-frame pylon, cyan accents, stay fans), Third Mainland Bridge (Y-arm curved luminaires, lagoon horizon, Victoria Island skyline, `fork_lagos` highway gantry), Island green-and-white & Mainland black-and-white curbs, BRT/footbridge/danfo/keke/okada traffic.
  - **NYC:** Brooklyn Bridge (gothic portals with warm uplighting & cable "necklace of pearls"), sage-green protected bike lanes + bollards, cantilevered yellow mast-arm signals + green street blades, Midtown towers, brownstones, yellow cabs, delivery trucks.
- Standardized Phase 2 `SlotKind` (`BILLBOARD`, `POLE_BANNER`, `SHOP_FASCIA`) slots inside `CityKit`.

### Stage 3 — Draw-Call Diet & Living Characters *(Done — `0207913`)*
- Batched static vehicle body, gloss/glass, and wheel assemblies using vertex colors, reducing draw calls from 17–23 down to 9–13 per vehicle while keeping recolorable paint, plates, doors, and emissives.
- Extracted `PedestrianBatch` to batch all dynamic pedestrians into a single vertex-colored slab draw call (`depthBatch` + `batch`) with walking legs and rain/snow umbrellas.

### Stage 4 — Phone-Reactive & City-Dynamic Life *(Done — `0207913`)*
- Implemented per-city hourly demand curves (`TrafficSimulation.demandAt`: Lagos early 06:45 rush & evening gridlock vs. NYC 08:30/17:45 commute & 22:00 Midtown pulse).
- Added non-blocking hourly cached Open-Meteo `CityWeather` (no GPS permission), Lagos seasonal Harmattan amber haze (Dec–Feb), and NYC winter snow/slushy asphalt sheen.
- Upgraded music cues from floating yellow notes to subtle billboard 5-bar neon equalizers (`MediaBoard`) and warm hero cabin/aura pulsing.

### Stage 5 — Commercial Polish, Packaging & Release QA *(Done in v1.0.0)*
- Added pure-JDK `Entitlements` Model A gating + `:core:verifySimulation` coverage, `PlayBillingBridge`, `INTERNET` permission, and polished `MainActivity` companion UI (`weather_live` toggle + Pro Pass card).
- Upgraded Windows Desktop `Tray` & `WallpaperLauncher` (City/Car/Weather/Live Weather/Music Cue controls) and added `packageWindowsApp` (`jpackage` standalone `.exe` app-image).
- Added `docs/RELEASE_CHECKLIST.md` for Android SDK signing/Play Console rollout and Windows desktop distribution.
