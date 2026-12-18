# The Long Way Home — v1.0.0 Commercial Release Checklist

## 1. Prerequisites & Tooling
- **JDK:** Java 17 (Microsoft JDK 17 verified at build time; `jpackage` included).
- **Android SDK:** Install Android SDK Platform 36 (`compileSdk 36`, `minSdk 26`, `targetSdk 36`) and Android Build-Tools, then set either `ANDROID_HOME` in your environment or `sdk.dir=C:\\Users\\<user>\\AppData\\Local\\Android\\Sdk` in `longwayhome/local.properties` (ignored by Git).

---

## 2. Cloud Builds via GitHub Actions (No Local Android SDK Needed)
If Android Studio / Android SDK is not installed on your local PC, [build.yml](../.github/workflows/build.yml) builds both platforms automatically on GitHub:
1. Push `main` to a GitHub repository (or trigger **Run workflow** manually from the **Actions** tab).
2. The `android-and-core` job runs `:core:check`, all three `:android:verifyWallpaper*` checks, `:android:assembleDebug`, and `:android:bundleRelease`.
3. Download **TheLongWayHome-Android-Debug-APK** from the workflow run's **Artifacts** section to sideload directly onto your Android phone.
4. The `windows-desktop` job also uploads **TheLongWayHome-Windows-Zip** containing the complete `TheLongWayHome/` folder (`TheLongWayHome.exe`, `app/`, and `runtime/`).

---

## 3. Android Build & Play Console Setup (Model A)

### A. Pre-Flight Verification & Debug APK
Once `ANDROID_HOME` is configured, run from `C:\Users\omola\LongWayHome\longwayhome`:
```powershell
.\gradlew.bat verifyRelease --no-daemon
.\gradlew.bat :android:assembleDebug --no-daemon
```
Confirm all verification tasks pass and inspect `android/build/outputs/apk/debug/`.

### B. Play Console SKUs & Billing Wiring
1. In Google Play Console -> **Monetize -> In-app products**, create one-time managed products matching `core/src/main/java/com/sprocky/longwayhome/core/Entitlements.java`:
   - `lwh_pro_pass` (Pro Pass — unlocks all cities, `INTRODUCTORY`/`EXPANDED` tiers, full garage, `ATELIER`, `CORNER`, `CAMERA_DIRECTOR`, `HERO_FLEET`, and `POSTCARD_CLEAN`)
   - `lwh_city_lagos` (Lagos City Pack — upgrades Lagos starter or non-starter to `EXPANDED`)
   - `lwh_city_nyc` (New York City Pack — upgrades NYC starter or non-starter to `EXPANDED`)
   - `lwh_city_riverside` (Riverside pack)
   - `lwh_city_stadiums` (Football & Tennis match venues)
2. Companion-only Play Billing (`com.android.billingclient:billing:7.1.1`) runs strictly inside `android/src/main/java/com/sprocky/longwayhome/PlayBillingBridge.java` (invoked by `MainActivity` / `ShowroomActivity`) and writes verified SKUs atomically to `lwh_grants_v1` via `GrantStore` after signature verification (`verify -> grant -> acknowledge`). `JourneyWallpaperService` reads `lwh_grants_v1` strictly read-only and never instantiates `BillingClient`.
3. `BuildConfig.PREVIEW_UNLOCK_ALL` is `false` on release builds (`android/build.gradle`) and legacy `pro_pass` / `owned_skus` preference keys are ignored.
4. Verify `MainActivity` Pro Pass purchase + City Pack + Restore purchases flows on a Play Console license-tester account.

### C. Release Signing & `.aab` Bundle
1. Generate an upload keystore outside the repository (never commit `.jks`/`.keystore` files):
   ```powershell
   keytool -genkeypair -v -keystore C:\keys\longwayhome-upload.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
   ```
2. Add `signingConfigs.release` in `android/build.gradle` reading store path/passwords from environment variables or `gradle.properties` (outside Git), and build:
   ```powershell
   .\gradlew.bat :android:bundleRelease --no-daemon
   ```
   Output: `android/build/outputs/bundle/release/android-release.aab`.

### D. Google Play Data Safety & Policy Notes
- **Location / GPS:** Not requested and never accessed (`AndroidManifest.xml` does not declare `ACCESS_COARSE_LOCATION` or `ACCESS_FINE_LOCATION`).
- **Network (`INTERNET` / `ACCESS_NETWORK_STATE`):** Used for Google Play Billing reconciliation in the companion app (`v1.0` defaults weather strictly to 100% offline `SEASONAL` / `MANUAL` modes without querying external free-tier weather APIs).
- **No Home-Screen Ad Violations:** v1.0 displays fictional/static roadside textures (Phase 2 swappable `CityKit` billboard/shop-fascia slots stay strictly passive and are not interactive ad SDKs).

---

## 4. Android Hardware QA Matrix
- **Live Wallpaper Picker vs. Home Screen:** Verify setting via MainActivity **"Preview & set wallpaper"**, switching between Lagos & NYC, and pressing Home.
- **Foldable / Screen Resize:** Fold and unfold (or switch split-screen/orientation), verifying surface recovery; test **"Copy diagnostics"** button in `MainActivity`.
- **Phone Signals:**
  - Plugging in the charger guides the hero vehicle smoothly into the next EV charging bay (`charging_mode = 0` or test stop `1`).
  - Playing audio/music triggers soft pulsing ambient glow + 5-bar equalizer animations on roadside billboards without audio playback from the wallpaper itself.
- **Weather & Seasonal Themes:**
  - Toggle **Follow seasonal city weather** (100% offline), or switch to manual moods (`Clear skies`, `Overcast`, `Rain`).
  - Verify Lagos Harmattan amber haze (Dec–Feb) and NYC winter snowfall + road sheen (Dec–Feb when snow/rain mood is active).
- **Battery & Thermal:** Monitor wallpaper idle FPS (~30 fps) and draw-call budget on mid-tier GLES2/GLES3 devices over 30 minutes of typical home-screen usage.

---

## 5. Windows Desktop Edition Packaging & Distribution

### Build Standalone Windows App Image & Portable Zip
From `C:\Users\omola\LongWayHome\longwayhome`:
```powershell
.\gradlew.bat :desktop:packageWindowsZip --no-daemon
```
This creates a self-contained runtime + executable bundle at `desktop/build/dist/TheLongWayHome/` and a matching portable archive at `desktop/build/dist/TheLongWayHome-Windows-1.0.0.zip` containing:
- `TheLongWayHome.exe` (places the live city wallpaper behind desktop icons and adds the yellow car tray icon near the clock)
- `Launch Windowed Preview.bat` (runs `--window` for previewing in a standard resizable window)
- `app/assets.jar` & `runtime/` (zero external Java installation required for end users)
- `README.txt` & `THIRD_PARTY_NOTICES.md`

### Tray Controls & Startup Shortcut
- Right-click the tray icon near the Windows clock to switch **City**, **Car**, **Weather** (Seasonal automatic or Clear / Overcast-Harmattan / Rain-Snow), **Music cue**, **Pause**, or **Close**.
- Settings and per-city journeys persist cleanly under `%APPDATA%\LongWayHome`.
- To launch automatically on sign-in, copy a shortcut to `TheLongWayHome.exe` into `shell:startup`.
- For storefront distribution (itch.io / Gumroad / Microsoft Store / direct download), zip `desktop/build/dist/TheLongWayHome` or build a signed installer via `jpackage --type exe` (requires WiX Toolset v3+).
