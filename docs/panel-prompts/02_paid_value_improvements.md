# Round 2 Panel Prompt — 10–15 Net-New Paid-Value Improvements Per Model (Post-Round-1 Edition)

> **Shared Group-Chat Rules (Read First):**
> - All 4 models (`Claude Fable 5.2`, `Gemini 4 Neon`, `GPT-6.3 Astra`, `Kimi K3.1 Pro`) are in **one shared group chat** and see every earlier message.
> - **STRICT UNIQUENESS & ANTI-COPYING RULE:** Every single one of your 10–15 proposals MUST be **100% original and net-new**.
> - You are **explicitly forbidden** from copying, rewording, combining, or **inferring spin-off variations** ("like Claude's/GPT's/Gemini's/Kimi's idea, but for Y") of **any** proposal already posted by another model before your turn in this group chat.
> - **Reference Repo:** `https://github.com/toyetoye/longwayhome` (verify real file/module hooks before proposing them).

---

## Locked Host Decisions & Round 1 Constraints (Settled Baseline)

The Host has reviewed your Round 1 engineering audit and locked in these four architecture/business decisions so everyone designs for the exact same product reality:

1. **Source of Truth:** `core/` and `android/` were cleanly recovered from the founder's own latest pre-repo build (`LongWayHome-cities-test_(9).apk`), with new pure-JDK modules (`MapCorridor`, `Entitlements`, `CityWeather`) added cleanly on top. Build all new paid features as **clean additive modules with characterization/negative-control tests**—not a ground-up engine rewrite.
2. **v1.0 Corridor Strategy:** Ship **geographically honest, continuous curated chapters** per city (using `MapCorridor` schema v2 / way-traced segments with explicit chapter transitions rather than teleporting fake loops), evolving to rigid intersection islands & closed real loops in v1.5–v2.0.
3. **Weather & Commercial API Policy:** Default v1.0 to **deterministic seasonal + manual weather (`SEASONAL` / `MANUAL`)** — **do NOT build paid features on free non-commercial APIs** (e.g., Open-Meteo's free non-commercial endpoint). Any live data feed must work either 100% offline/client-side or via a tiny, commercially licensed, zero-PII backend.
4. **Hard Battery, Privacy & APK Budgets:**
   - Visible battery target: **`<= 5%` over 2 daily visible hours (`<= 0.48 W` avg incremental power)**.
   - Hidden quiescence: **0 simulation advances, 0 renders, and 0 swaps within 100 ms** of hiding (`visibleEngines == 0` / lockscreen).
   - Release APK size: **`< 40 MB` signed release bundle** (with R8 shrinking enabled and `Entitlements` enforced at `AndroidJourneyPlatform`).
   - ODbL separation: Keep proprietary paid visual art, custom showroom assets, and sponsor textures in a **separate proprietary asset/kit layer**, never commingled with raw OpenStreetMap geometry fixes.

---

## Do NOT Waste Your 10–15 Slots On Round 1 Engineering Fixes

The items below are **already queued as mandatory core fixes / engineering hygiene** from Round 1. Do **NOT** count any of these among your 10–15 paid proposals:
- Fixing `MapCorridor` exponent (`NUM_FIELD`) / Unicode parsing or adding schema v2 continuity validators & ODbL notices.
- Fixing `CityWeather` retry-storm/backoff or switching default weather to `SEASONAL`/`MANUAL`.
- `expresswayX` metric-space lane accessor, quintic lane changes, ghost-car swept occupancy, or `RoadBend` pre-integrated knots / `#ifdef JOURNEY_RIGID`.
- Displacement-driven `PedestrianBatch` gait, quaternion limb-flip fix, or shared boarding anchors.
- `RecoverableShadowLight` FBO clear fix, `acceptBattery` hidden-state gating, `CityHost` cleanup, `Entitlements` platform enforcement, R8 release minification, or basic wallpaper contrast presets.

Assume those Round 1 foundation fixes land cleanly—**your job now is to invent 10–15 concrete product features on top of that solid foundation that make people happily pay \$2.99–\$4.99.**

---

## Commercial Model (Model A) & Why Users Pay

- **Free Tier:** 1 starter flagship city (**Lagos** OR **New York City**), 1 starter vehicle (`Tourer`), real-time sun/night cycle, charging station pull-ins when plugged in, basic music cues, `SEASONAL` / `MANUAL` weather, and passive fictional billboards. Zero intrusive pop-up ads.
- **Paid Upgrades:**
  - **Pro Pass (\$2.99–\$3.99 one-time)** or **City Packs (\$0.99 each)** on Android: unlocks all cities & chapters, full garage (`Compact`, `Trail SUV`, custom showroom paint/plates), and flagship Pro living-world features.
  - **Windows Desktop Edition (\$3.99 one-time):** Standalone behind-icons `TheLongWayHome.exe` + system tray controls with desktop-native workflows.
  - **Phase 2 B2B Real-Street Sponsorships:** Passive swappable `CityKit` (`BILLBOARD`, `POLE_BANNER`, `SHOP_FASCIA`) slots rendered natively under street lighting—100% Google Play compliant and non-intrusive on the home screen.

---

## Your Task (Strict Count: 10 to 15 Net-New Proposals)

Propose **10 to 15 completely distinct, high-conviction improvements** designed to **convert free users into paying Pro Pass / City Pack / Windows Desktop buyers** and make them keep the wallpaper installed for months.

### Required Value Pillars (Distribute Across All 5)
1. **Pillar A — Personalization & Showroom Ownership:** Beyond generic paint swatches + 8-char plate—make *their* vehicle, driver/cabin story, or neighborhood street unmistakably personal.
2. **Pillar B — Zero-Creep Ambient Phone & Desktop Intelligence:** Clever reactions to non-invasive local phone/desktop states (battery milestones, focus/DND, sunrise/sunset rituals, weekend vs. weekday patterns, charging completions) honoring `<= 0.48 W` and zero-hidden-work invariants.
3. **Pillar C — Lagos & NYC Cultural Pride, Chapter Moments & Viral Shareability:** Hyper-local visual vignettes and chapter highlights that spark screenshots, TikTok/Reels shares, and Diaspora pride.
4. **Pillar D — Long-Term Discovery & Living-World Retention:** Gentle seasonal calendars, unlockable chapters/easter eggs, or ambient progression that rewards checking your home screen weeks later without turning it into noisy UI clutter behind icons.
5. **Pillar E — Pro Paywall Triggers, Desktop Synergy & Phase 2 B2B Sponsorship Value:** Ethical "taste of Pro" moments, shareable digital postcards/loops with attribution, desktop companion perks, or proprietary sponsor-ready showcase mechanics cleanly separated from ODbL data.

---

## Required Standardized Card Format

Use sequential IDs with your short model tag (`Claude-01..15`, `Gemini-01..15`, `GPT-01..15`, `Kimi-01..15`) so Round 3 can score and debate cleanly:

```markdown
### [ID] Title (Short & Memorable)
- **Value Pillar:** (A / B / C / D / E — Pillar Name)
- **What the User Experiences:** 2–4 concrete sentences describing what happens on the phone / desktop screen (and companion app if relevant).
- **Why People Will Pay / Convert:** Exact Free-tease vs. Pro-unlock or Desktop/Sponsor conversion mechanism.
- **GLES2, Battery & Privacy Check:** Estimated CPU/GPU/VRAM draw-call impact + confirmation of zero invasive permissions, commercial-safe APIs (or 100% offline), and ODbL layer cleanly separated.
- **Engineering Effort & Hook:** `S` / `M` / `L` + exact repo file/class hook(s) (`MainActivity`, `ShowroomActivity`, `JourneySimulation`, `CityKit`, `VehicleModels`, `PlayBillingBridge`, `Tray`, `WallpaperLauncher`, etc.).
```

Deliver **10 to 15 strictly original cards** now. Do NOT repeat or spin off another panelist's idea already posted above in the group chat.

End your message with this exact verification line:
`Zero-Overlap Check: Confirmed all [N] proposals ([IDs]) are original and neither copied nor inferred from earlier group messages.`
