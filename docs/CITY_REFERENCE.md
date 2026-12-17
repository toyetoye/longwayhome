# City Visual Reference Spec (YouTube 4K/8K Ground Truth)

Grounded from real POV driving footage before building Stage 2:
- **Lagos, Nigeria:** *Driving in Lagos, Nigeria: Lagos Mainland to Lagos Island - 4K Africa driving tour* (`youtube.com/watch?v=aIuTxasD3uw`)
- **New York City:** *Driving Beautiful New York City at Sunset 8K Dolby Vision HDR - Midtown to Times Square* (`youtube.com/watch?v=Armi6i01c8M`)

---

## 1. Lagos, Nigeria

- **Road & Curb Geometry:**
  - Medium-to-light weathered grey asphalt (`#686A6C`–`#7B7D7F`) with thin, widely spaced white dashed lane dividers and minimal crosswalks.
  - Alternating painted concrete curbs/medians: **black-and-white** blocks on Mainland corridors (`#1E2226` / `#E6E8EA`), **green-and-white** (`#1E5631` / `#E6E8EA`) on Lagos Island corridors, and bare concrete Jersey barriers (`~0.85m`) on bridges/flyovers.
  - Dusty sandy unpaved shoulders (`1.5–2m`) alongside concrete drainage gutters on Mainland side streets.
- **Vehicle Mix & Palette:**
  - Transit pops: amber-yellow **keke napeps**, golden-yellow **danfos** with black horizontal stripes, **okada** motorcycles, **minibuses**, **city buses**, and **lorries**.
  - ~75–85% of private traffic is muted neutral colors (charcoal, black, silver-slate, white) so commercial transit stands out naturally.
- **Architecture & Setbacks:**
  - Open tropical skyline (1–3 story Mainland buildings) set back behind **2.2–2.8m concrete perimeter compound walls** (weathered cream/beige/grey stucco with metal gates) and topped with pitched **corrugated zinc / longspan roofs** (`zinc_rust`, `zinc_grey`, `longspan_red`, `longspan_blue` in `assets/cities/lagos/facades.png`).
  - Victoria Island / Lagos Island commercial corridor transitions to taller glazed towers.
- **Street Furniture & Native Phase 2 Slots:**
  - Slender **twin-arm Y-shaped median streetlights** (`9–11m`) carrying **paired vertical pole banners** (`SlotKind.POLE_BANNER`).
  - Elevated green-steel **unipole billboards** (`SlotKind.BILLBOARD`), green highway directional gantries (`fork_lagos`), concrete utility poles with overhead cables, and **green-and-white / blue-and-white striped vendor umbrellas**.
  - **Solar EV Charging Forecourt:** green-and-white solar-canopy EV bays matching the Lagos station look.
- **Signature Landmarks:**
  - **Lekki–Ikoyi Link Bridge:** White central A-frame / twin-rib cable-stayed pylon straddling the lagoon deck with symmetric fans of white steel stay cables and lagoon watercraft below.
  - **Third Mainland Bridge:** Long elevated lagoon viaduct on twin concrete piers, Jersey barriers, Y-arm median lamps, overhead green directional gantry, and Victoria Island / Lagos Island skyline framing the horizon.
  - **Mainland Pedestrian Footbridge & VI Commercial Tower / National Theatre Crown:** Steel/concrete overhead footbridge spanning the arterial road plus distinctive Victoria Island glazed towers.
- **Atmosphere:** Diffuse tropical overcast/haze sky, soft warm earthy ground tones, gentler shadows.

---

## 2. New York City (Manhattan)

- **Road & Curb Geometry:**
  - Dark charcoal asphalt (`#2F3337`–`#3E4248`) with high-contrast bright white markings: **thick continental zebra crosswalks** at every junction, stop bars, and cast-iron manhole covers.
  - **Sage-green buffered bike lane** (`#4E8C6F`) flanked by white flexible plastic bollards along the avenue curb.
- **Vehicle Mix & Palette:**
  - **25–40% amber-yellow NYC taxis** (`#F2A900`–`#FF9F00`, predominantly SUV/crossover/minivan silhouettes with roof medallions), **35–45% glossy black/dark rideshare SUVs & sedans**, **10–15% white/dark-brown delivery box trucks**, plus city buses.
- **Architecture & Setbacks:**
  - **Zero-setback continuous street walls** right on the sidewalk edge forming vertical urban canyons: 3–5 story red-brick/brownstone walk-ups mixed with 8–16 story tan/grey brick lofts, limestone, and glass towers (`assets/cities/nyc/facades.png`).
  - Continuous ground-floor retail with awnings and glowing storefront windows, rooftop wooden water towers, and **dark hunter-green (`#18382B`) sidewalk construction sheds**.
- **Street Furniture & Native Phase 2 Slots:**
  - Galvanized cantilevered **mast-arm traffic signal poles** with **vertical yellow signal housings (`#EAB308`)** and **forest-green street-name blades (`#1B5E3A`)**.
  - **Illuminated ground-floor shop fascias** (`SlotKind.SHOP_FASCIA`) and **Midtown wall/rooftop LED billboards** (`SlotKind.BILLBOARD`).
  - Red fire hydrants, dark-green trash bins, and sidewalk tree pits with low picket guards.
- **Signature Landmarks:**
  - **Brooklyn Bridge:** Wide East River crossing with **twin Gothic pointed-arch granite towers**, crenelated cornices, sweeping main suspension cables, and vertical suspender / diagonal stay fans.
  - **Midtown / Times Square Canyon & Art-Deco Spire:** Stepped Empire-inspired Art-Deco skyscraper spire illuminated at night plus multi-tier glowing Times Square billboards.
- **Atmosphere:** High-contrast canyon daylight (warm grazing sun on upper floors vs cool street-level shadow), transitioning to deep indigo dusk with warm amber storefront and billboard spill on dark asphalt.
