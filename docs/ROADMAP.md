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

### Stage 1 — Shader, Lighting & Grounding
- Add hemisphere + asphalt ground-bounce lighting and subtle wall-base ambient occlusion in `ScenicShaderProvider`.
- Add soft contact-shadow decals under all vehicles and pedestrians.
- Add analytic sky/horizon reflections on car glass, painted bodywork, building window masks (`facades.png` alpha), and wet rain asphalt.
- Add additive night light-pool decals under streetlights, headlights, and brake lights.

### Stage 2 — Modular `CityKit`, Iconic Lagos & NYC Corridors & Street Slots
- Wire `CityKit` (`kit.json` + `facades.png`), `RoadBend`, `landmarks`, and `match` cleanly into the unified `core` engine.
- Craft distinct iconic corridor loops and street furniture:
  - **Lagos:** Black-and-white medians, BRT lane, overhead pedestrian footbridges, utility poles/wires, roadside stalls/umbrellas, lagoon bridge with ferries/canoes, danfos/kekes/okadas.
  - **NYC:** Brownstones transitioning to glass midtown towers, fire escapes, rooftop water towers, manhole steam vents, green subway entrances, scaffolding sheds, yellow cabs & delivery trucks.
- Standardize swappable billboard and ground-floor shop-fascia slots inside `CityKit`.

### Stage 3 — Draw-Call Diet & Living Characters
- Batch static vehicle body parts from 17–23 draw calls down to **1–2 draw calls per vehicle**, retaining animated wheels, steering, headlights, taillights, and indicators.
- Replace 17-primitive stick-figure pedestrians with **4–6 stylized low-poly humanoid meshes** with smooth walk cycles and city-specific props (umbrellas, bags, Lagos roadside hawkers).

### Stage 4 — Phone-Reactive & City-Dynamic Life
- Implement per-city hourly traffic curves (rush-hour congestion vs. late-night expressway).
- Add optional hourly cached city weather (no GPS permission required): wet reflective roads & umbrellas in rain, harmattan haze in Lagos, winter snow in NYC.
- Polish charging-station pull-in/plug-in/exit flow and upgrade music reactions from floating notes to subtle environmental cues (digital billboard equalizers, warm pulsing lounge windows, subtle cabin glow).

### Stage 5 — Commercial Polish, Packaging & Release QA
- Build companion settings UI (`MainActivity`) with city/car selector, battery/charging/media controls, and Google Play Billing integration.
- Validate Android battery, thermal behavior, fold/unfold transitions, and context recovery on real hardware alongside automated GLES2 & offscreen render verification.
- Package Windows desktop installer/distribution alongside Android release.
