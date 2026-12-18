# Third-party notices

The original application source and procedural scene in this delivery are supplied for Kenzo's project. This notice does not place that original project under an open-source licence. Third-party components retain their own licences and copyrights.

## Android runtime dependencies

| Component | Version or family | Licence | Upstream |
| --- | --- | --- | --- |
| libGDX core, Android backend and native platform libraries | 1.14.2 | Apache 2.0 | https://github.com/libgdx/libgdx |
| libGDX JNI loader | 2.5.2 | Apache 2.0 | https://github.com/libgdx/gdx-jnigen |
| AndroidX Core and its transitive AndroidX libraries | Core 1.17.0 | Apache 2.0 | https://android.googlesource.com/platform/frameworks/support/ |
| Kotlin standard library | 2.0.21 | Apache 2.0 | https://github.com/JetBrains/kotlin |
| Kotlin coroutines | 1.8.1 | Apache 2.0 | https://github.com/Kotlin/kotlinx.coroutines |
| Google Play Billing Library | 7.1.1 | Apache 2.0 | https://developer.android.com/google/play/billing |
| JetBrains Java annotations | 23.0.0 | Apache 2.0 | https://github.com/JetBrains/java-annotations |
| Guava ListenableFuture | 1.0 | Apache 2.0 | https://github.com/google/guava |
| JSpecify annotations | 1.0.0 | Apache 2.0 | https://github.com/jspecify/jspecify |

libGDX is copyright its respective contributors. AndroidX is copyright The Android Open Source Project and respective contributors. Kotlin and the JetBrains components are copyright JetBrains and respective contributors. The linked projects contain their complete copyright and notice history.

The Apache 2.0 terms supplied by libGDX are reproduced in `licenses/libGDX-1.14.2-LICENSE.txt`. The APK includes this notice and the licence text in its assets.

To inspect the complete resolved Android dependency graph:

```bash
./gradlew :android:dependencies --configuration debugRuntimeClasspath
```

## Map data

The coastlines of the Earth in the space tour (`assets/space/earth.jpg`, and the reduced copy of the data in `art/reference/earth-land-110m.json`) are drawn from **Natural Earth** 1:110m land polygons. Natural Earth places its data in the public domain and asks for no permission or credit; it is credited here by choice: "Made with Natural Earth. Free vector and raster map data @ naturalearthdata.com." No other map, photograph, satellite image or space-agency image is used: the other planets are painted impressions generated in the project.

The real-world Lagos and New York City road corridor alignments, bridge spans, street names, crossings, transit stops, and building footprints/heights baked into `assets/routes/*_corridor.json` and Schema v2 chapter packs under `assets/routes/<city>/*.v2.json` are derived from **OpenStreetMap** data (`© OpenStreetMap contributors`, available under the Open Database License — ODbL-1.0, https://www.openstreetmap.org/copyright). All ODbL-derived geometry and attributes remain physically separated under `assets/routes/` from proprietary creative assets, signage, and anchors under `assets/proprietary/`.

## Lettering

The words on shop signs, hoardings and speech bubbles were drawn into the project's own images with **DejaVu Sans Bold** (DejaVu Fonts, derived from Bitstream Vera; free licence, https://dejavu-fonts.github.io/License.html). Only the finished pictures are included; the font file is not part of the application.

## Development viewer and build tooling

The desktop review module uses the libGDX LWJGL3 backend and LWJGL 3.3.3, including its EGL bindings. LWJGL's BSD 3-Clause licence is reproduced in `licenses/LWJGL-3.3.3-LICENSE.txt`. The source archive contains dependency declarations, not a bundled desktop distribution. Transitive desktop native/audio dependencies are resolved from their upstream artefacts by Gradle.

The included Gradle wrapper is part of Gradle 8.14.8. Its licence and bundled notices are reproduced in `licenses/Gradle-8.14.8-LICENSE.txt`. The Gradle distribution itself, Android SDK, JDK and local build caches are not included in this delivery.

Exact upstream licence sources retained with this package:

- https://raw.githubusercontent.com/libgdx/libgdx/1.14.2/LICENSE
- https://raw.githubusercontent.com/LWJGL/lwjgl3/3.3.3/LICENSE.md
- Gradle 8.14.8 distribution `LICENSE`

`RecoverableShadowLight` is an application helper for the pinned renderer version. It uses libGDX public/protected APIs. Its explicit one-shadow-framebuffer assumption must be revisited if more render targets or post-processing effects are added.

`JourneyLiveWallpaper` adapts the lifecycle setup of libGDX’s `AndroidLiveWallpaper` while changing resume scheduling. Its source retains the original copyright and Apache 2.0 notice.
