# Verification and build scripts

These are the exact non-secret scripts used for the 0.3.0 build, package checks, and desktop render review. They contain no signing key, password, or signing operation. `VerifySignedApk022.java.txt` is a read-only verifier; its historical class name does not constrain the APK version.

## Reproduce the preview

Build the desktop runtime distribution with `./gradlew :desktop:installDist`, then run from the project root:

```sh
python3 verification/v0.3.0/tools/render-review-0.3.0.py --project . --java java --cases verification/v0.3.0/render-cases.json
```

The runner needs Python 3 with Pillow, FFmpeg/ffprobe, and a Linux Mesa EGL environment. It uses the actual shared renderer and checkpoint JSON in `render-checkpoints/`. The Java harness advances simulation by exactly 1/30 second per frame. The resulting MP4 is a continuous capture; render-production wall time is not phone performance. Existing video source frames are preserved; select a different case name or remove the prior generated frame directory explicitly before repeating the same video case.

The source generator for those scene checkpoints is retained as `render-checkpoints/DirectorCaptureFixtures.java.txt`. Java helper files are stored with `.java.txt` extensions so Gradle does not treat them as application or verification-suite sources.

## Build provenance

The standard project Gradle build remains the portable Android build path. The independently distributed open-source toolchain used in this workspace is documented by `../android-package/open-source-build-evidence.json` and the adjacent tool provenance files. The manual builder expects its external toolchain inputs alongside the script: `jdk21/`, `aosp-research/`, and `android-inputs/`; binaries are not duplicated in this source archive. Invoke it from that restored toolchain directory with `--project` pointing to this source tree. `stage-android.gradle` records how the exact Android dependencies were staged; its workspace output path can be changed when recreating the toolchain elsewhere.

`build-open-source-0.3.0.py --package` creates an unsigned APK and executes the Android boundary checks. Its local Android test fixture has only framework API signatures: methods throw and static initializers are empty. It is not an Android runtime emulator and is excluded from the APK. The manual builder never reads a signing key. Root-level project verification documentation states the full scope and limits of each result.

`verify-package-0.3.0.py` reads an already-signed APK and verifies its public certificate, signature rules, payload, source hashes, DEX inventory, and ZIP/ELF alignment. Signed APK creation was a separate private step; its public verification result is retained outside this tools directory.
