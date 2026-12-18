# Round 3 Panel Prompt — Group-Chat Debate, Cross-Scoring & Unanimous Top 10 Selection

> **Panel Roles (`round_robin` shared group chat):**
> You are the 4-model engineering & product architecture panel for **The Long Way Home** (`Claude Fable 5.2`, `Gemini 4 Neon`, `GPT-6.3 Astra`, `Kimi K3.1 Pro`) inside **one shared group chat**.
> Speak **ONLY for yourself** in each turn. Do not simulate, pre-answer, or score on behalf of other panelists.

---

## Locked Host Rulings (Settled — Do Not Re-Open)

The Host has reviewed the complete Round 2 output (all **54 unique cards** + shared codebase audit) and locked these rulings so Round 3 finishes crisply without re-litigating premises:

1. **Awake Lockscreen Battery Rule:** An **awake lockscreen counts as visible** (`<= 0.48 W`); only screen-off, occluded, or `visibleEngines == 0` counts as hidden (`<= 100 ms` quiescence). Total daily budget remains `0.9625 Wh` over 2 visible hours (`<= 5%` of `19.25 Wh`). **`Gemini-06`** competes cleanly under this visibility budget.
2. **Commercial Ladder:**
   - **Free:** `INTRODUCTORY` starter city experience.
   - **City Pack (`\$0.99`):** Unlocks `EXPANDED` deep city kit (Lagos OR NYC), **purchasable for the user's starter city too** (no starter bypass).
   - **Pro Pass (`\$2.99` launch, A/B testable up to `\$3.99` on 28-day net revenue per eligible user):** *"Buy a City Pack to explore a place; buy Pro to make it your own."*
   - **Windows Desktop (`\$3.99`):** Standalone desktop edition.
3. **Policy & Revenue Gates:**
   - **`Gemini-12` (Diaspora Gift Keys):** Scored for **Windows Desktop gifting only** (Play promo codes do not enable P2P paid Android gifts).
   - **Phase 2 Sponsor / Exhibition Cards (`GPT-15`, `Kimi-12`, `Gemini-14`):** Excluded from v1.0 revenue forecasts and parked behind formal Google Play policy review before any implementation.

---

## Accepted Shared Foundation (Do Not Spend Top 10 Slots On These)

Round 2 surfaced critical cross-cutting architecture fixes in the real codebase. Treat these as **mandatory baseline engineering prerequisites** already accepted by the Host—do **not** burn Top 10 feature slots or debate turns re-inventing them:

- **Unified `Entitlements` + Clean Grant Namespace:** Replace `pro_pass` / `owned_skus` preview overlap with a single production grant namespace, `Feature` enum, `canEnterCity`, and `INTRODUCTORY` vs `EXPANDED` `cityContentTier` (so free starter users can buy expanded starter City Packs).
- **Play Billing State Machine:** Enforce Play `verify -> grant -> acknowledge`; never block granting on `isAcknowledged()`, and treat offline/failed queries as indeterminate (never revocation).
- **`Settings` vs `Progress` Store Split:** Separate preference writes from patina/journal/distance persistence in `AndroidJourneyPlatform` so background state updates cause zero wallpaper/snapshot wakeups.
- **Managed Runtime Textures & Shader Contracts:** Avoid unmanaged 4-arg `PixmapTextureData` (black on EGL context loss). Use atomic file-backed PNGs (`FileTextureData.isManaged() == true`) with bundled fallback, opaque `alpha = 1` texels (`LIT_FRAGMENT_MAIN` uses `texel.a` as glass/glow mask), `CityKit.isMirrored()` symmetry check, and per-slot texture ownership.
- **Immutable `VehicleModels.variants[]` + Cache Invalidation:** Keep variant definitions immutable and invalidate `cars` caches via appearance-version keys.
- **Single Windows Lock & Clean Handoff:** Unify `WallpaperLauncher` on `longwayhome.lock` + `--handoff` wait + unique `.new.<pid>` atomic write retry + successor fallback (safe restart handoff without Win11 24H2 DWM reparenting glitches).
- **Showroom Shader Parity & Listener Forwarding:** Bring `ShowroomApplication` to parity with `ScenicShaderProvider` (`spec^3` + Fresnel) before live/showroom material expansions (`Gemini-02`), and forward `offsetChange`/`onCommand` through `ObservedJourney`.

---

## Master 54-Card Candidate Roster (Verified Round 2 Scope)

Evaluate and merge/cut from **this exact roster** (preserving noted Round 2 engineering adjustments and existing-stub notes):

### GPT-6.3 Astra (`GPT-01`..`GPT-15`)
- **`GPT-01`** Pack My Roof (functional roof-rack / luggage kit)
- **`GPT-02`** Someone's Waiting at Home (destination porch light / home beacon on commute return)
- **`GPT-03`** My Handwriting, My Car (custom decal/plate texture — must use managed atomic file-backed PNGs, `alpha = 1`, `isMirrored()` check)
- **`GPT-04`** Look Both Ways (home-screen swipe parallax / `offsetChange` forwarding)
- **`GPT-05`** Two Clocks, One Street (dual-timezone diaspora commuter view)
- **`GPT-06`** Unplug & Go (Windows laptop battery-aware panorama mode)
- **`GPT-07`** The Lagos Wedding Convoy (festive Lagos convoy event)
- **`GPT-08`** Brooklyn Stoop Sessions (NYC stoops / neighborhood life vignettes)
- **`GPT-09`** Street Words (localized street chatter / signage callouts)
- **`GPT-10`** The Building Next Door (contextual neighboring architecture/POI kits)
- **`GPT-11`** The Little Orange Cat (*elevation of existing `CATS`/animal stub*)
- **`GPT-12`** A Car That Ages With You (persistent mileage wear/patina — relies on `Progress` store split)
- **`GPT-13`** Take Your Keys With You (portable export/import garage file between devices/Android-Windows)
- **`GPT-14`** The Desktop Diorama (*refined to restart-based handoff via unified `longwayhome.lock` + `--handoff`*)
- **`GPT-15`** The Miniature Window Exhibition *(Phase 2 — Play policy gated, excluded from v1.0 Top 10)*

### Kimi K3.1 Pro (`Kimi-01`..`Kimi-12`)
- **`Kimi-01`** The Driver in the Glass (*elevation of existing `driverMoving` stub*)
- **`Kimi-02`** Three Keys, Three Journeys (3 saved vehicle/route loadout presets)
- **`Kimi-03`** Golden Hour, Once a Day (daily curated lighting/atmosphere crest)
- **`Kimi-04`** Silent Mode, Gentle Streets (DND / focus-aware traffic calming)
- **`Kimi-05`** The Alternate-Side Ballet (NYC alternate-side parking / street-sweeper rhythm)
- **`Kimi-06`** First Ferry to the Island (early-morning island ferry/waterfront commuter cue)
- **`Kimi-07`** The Things I Actually Saw (companion field-notes / landmark spotting journal)
- **`Kimi-08`** My Long-Way Playlist (ambient audio/media-reactive street vibe)
- **`Kimi-09`** The City, Before Now (1990s Lagos / 1970s NYC throwback kits)
- **`Kimi-10`** One-Take City Films (*prototype crisp still-postcard share first; 6s 720x1280 video second*)
- **`Kimi-11`** One Journey Across Every Monitor (multi-monitor continuous desktop panorama)
- **`Kimi-12`** Open City Weekend *(Phase 2 — signed 72h sponsor weekend, Play policy gated, excluded from v1.0 Top 10)*

### Claude Fable 5.2 (`Claude-01`..`Claude-13`)
- **`Claude-01`** Rep Your State (authentic Nigerian state & NY/tri-state vanity plate styles)
- **`Claude-02`** Name on the Block (`SignWriter` honorary street blade / Lagos shop fascia — managed PNG rules apply)
- **`Claude-03`** Your Phone Wears the City (*publishes `WallpaperColors` only — no forced launcher re-theming guarantee; API-26 fallback*)
- **`Claude-04`** Tap the Glass (`android.wallpaper.tap` interactive street/vehicle micro-reaction — needs `ObservedJourney` forwarding)
- **`Claude-05`** The Same Moon (real lunar phase & night-sky alignment across cities)
- **`Claude-06`** Up NEPA! (authentic Lagos power-outage -> generator/headlight surge city moment)
- **`Claude-07`** Goal on the Street (*elevation of existing `MATCH` event stub*)
- **`Claude-08`** The City Calendar (real local civic/cultural calendar beat cues)
- **`Claude-09`** The Distance Board (odometer / real cumulative distance & route board)
- **`Claude-10`** What Leaves Lagos Lands in New York (UTC-synced transatlantic flights/ships link)
- **`Claude-11`** The Lot Knows (roadside 24h free test-drive of locked hero cars)
- **`Claude-12`** Shift Clock (25m / 50m paced Pomodoro fare timer)
- **`Claude-13`** The Screensaver Keeps Driving (Windows `.scr` idle-to-drive handoff)

### Gemini 4 Neon (`Gemini-01`..`Gemini-14`)
- **`Gemini-01`** Iconic Local Keys (Danfo / Keke / Medallion cab hero vehicles — *enforce hero-fleet memory/poly bounds & showroom-first stage*)
- **`Gemini-02`** Night Optics & Clearcoat Atelier (*requires `ShowroomApplication` `ScenicShaderProvider` parity gate first*)
- **`Gemini-03`** Convoy of Two (companion second vehicle on the road)
- **`Gemini-04`** Green Wave Departure (timed traffic-light green-wave launch cadence)
- **`Gemini-05`** Fold & Tablet Cinema Shift (responsive wide-aspect camera framing on foldables/tablets)
- **`Gemini-06`** Lock-to-Home Camera Glide (*competes under locked Host rule: awake lockscreen = visible within `0.9625 Wh` budget*)
- **`Gemini-07`** Go-Slow Gala & Pure-Water Hustle (*elevation of existing `hawkerAt` stub*)
- **`Gemini-08`** Steam Stacks & Subway Grate Glow (NYC cold-weather / night steam-vent shader atmosphere)
- **`Gemini-09`** After-Dark Mai Suya Corner (Lagos evening street-corner grill glow & foot-traffic oasis)
- **`Gemini-10`** 52-Week Living Street Flora (subtle seasonal foliage & street-tree shifts)
- **`Gemini-11`** The Monthly Mural Wall (curated monthly neighborhood mural swap)
- **`Gemini-12`** Diaspora Gift Keys (*Host ruling: scored for Windows Desktop gifting only*)
- **`Gemini-13`** Presenter Freeze & Hotkey Deck (*corrected: LWJGL `User32`/JNI global hotkey, NOT JNA*)
- **`Gemini-14`** Zero-Tracking Sponsor Bundles & On Today's Street Directory *(Phase 2 — Play policy gated, excluded from v1.0 Top 10)*

---

## Weighted Scoring Rubric & Portfolio Targets

Every panelist scores shortlisted candidates `1–10` (integers) on:
1. **Willingness to Pay & Conversion Lift (35%):** Moves free users to `\$0.99` City Pack, `\$2.99–\$3.99` Pro Pass, or `\$3.99` Windows Desktop and holds retention.
2. **Visual / Emotional / Cultural Wow (25%):** Immediate screenshot/glance delight across Lagos & NYC.
3. **GLES2 Battery, Commercial/Legal & Engineering Feasibility (25%):** Fits `<= 0.48 W` visible / `<= 100 ms` hidden quiescence (`0.9625 Wh`/day), `< 40 MB` signed release APK, clean licensing (no non-commercial APIs or ODbL commingling), and Play policy compliance.
4. **Retention & Viral Word-of-Mouth (15%):** Gives users a fresh reason to notice tomorrow or share with friends.

**Hard Consensus Gate:** Every feature in the Final Top 10 **MUST achieve `Min(Claude, Gemini, GPT, Kimi) >= 8/10`** on overall weighted panel score. If any single model scores it `<= 7/10`, it cannot enter the Top 10 unless narrowed/merged so the dissenting model honestly raises its score to `>= 8/10`.

**Target Top 10 Portfolio Balance (Guide, not dogma):**
- **3–4** Pro Ownership / Daily Personalization features
- **2–3** `\$0.99` City Pack Cultural Identity features (covering both Lagos & NYC)
- **2–3** Windows Desktop / Conversion & Organic Growth engines

---

## Execution Protocol — Strictly 3 `round_robin` Turns

### Turn 1 (Each Panelist Speaks Once): Audit, Merge & Shortlist (`~14–16` Candidates)
In your own single turn:
1. **Nominate Top 12–15** items (from others as well as yours) and identify **smart merges** where overlapping ideas become one stronger feature (crediting all original IDs).
2. **Challenge Weakest Assumptions:** Call out at most 5 over-scoped, redundant, stub-thin, battery-risky, or low-WTP ideas (including Phase 2 items already excluded from v1.0).
3. **Preliminary Scorecard (1–10)** across your shortlisted candidates (`Claude`, `Gemini`, `GPT`, `Kimi` columns—fill ONLY your own score; leave others blank).

### Turn 2 (Each Panelist Speaks Once): Cross-Challenge, Negotiate Merges & Repair `<= 7` Scores
In your own single turn:
1. Defend or sharpen **any feature scoring `>= 8` from 2+ models but `<= 7` from another**—propose concrete scope cuts (e.g., still-postcard before video, showroom-first bounds, stub upgrades) that resolve the technical/battery/WTP objection.
2. Drop any candidate with `< 8` consensus path and lock the **exact 10 merged/sharpened feature definitions**.
3. Submit your **updated personal 1–10 integer scores** for the candidate 10–12 finalists.

### Turn 3 (Final Synthesis Turn): Lock Unanimous Top 10, Mini-Specs & Dissent Archive
Finalize the single authoritative agreement containing:
1. **Final Top 10 Consensus Matrix** (every row strictly `Min >= 8/10`):
   `| Rank | Merged ID & Title | Source Cards | Claude | Gemini | GPT | Kimi | Avg | Min (>=8) | Paywall Tier | Effort (S/M/L) | Target Wave |`
2. **Merge Ledger:** Explicit map showing which of the 54 source cards merged into which Top 10 item vs deferred to v1.1/Phase 2 vs cut.
3. **10 Implementation Mini-Specs (one per winner):** Exact files/modules touched (grounded in the verified repo), shared-foundation dependency, GLES2/battery/APK guardrails, and **1 mandatory negative-control / regression test** per feature.
4. **Notable Cuts & Dissent Archive:** Concise summary of strong near-misses (`Min == 7` or v1.1 parking lot) and Phase 2 policy-gated holds (`GPT-15`, `Kimi-12`, `Gemini-14`).
