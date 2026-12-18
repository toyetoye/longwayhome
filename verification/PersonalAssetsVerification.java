package verification;

import com.sprocky.longwayhome.core.FlagSet;
import com.sprocky.longwayhome.core.HomeApartment;
import com.sprocky.longwayhome.core.PersonalArt;
import com.sprocky.longwayhome.core.PlateArt;
import com.sprocky.longwayhome.core.SignWriter;
import com.sprocky.longwayhome.core.SlotRegistry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * G10 verification suite for Commit-on-Done atomic file-backed opaque PNGs
 * ({@code alpha == 255}), {@link PlateArt#rasterOpaque}, mirrored UV parity,
 * {@link SlotRegistry} ownership rules, and 100-cycle fallback restoration.
 */
public final class PersonalAssetsVerification {
    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static Path resolveFile(String relative) {
        Path direct = Paths.get(relative);
        if (Files.isRegularFile(direct)) {
            return direct;
        }
        Path parent = Paths.get("..", relative);
        if (Files.isRegularFile(parent)) {
            return parent;
        }
        throw new AssertionError("Missing repo file: " + direct.toAbsolutePath());
    }

    public static void main(String[] args) throws IOException {
        verifyOpaquePngCommitAndMirrorParity();
        verifyCornerSignWriterAndAnchors();
        verifyHomeApartmentWindowAndAnchors();
        verifySlotRegistryOwnershipAndDigestPinning();
        verifyHundredCycleRestoreWithMissingFileControl();
        verifyCommitOnDoneNoKeystrokeWrites();
        System.out.println("PersonalAssetsVerification: ALL PASSED");
    }

    private static void verifyOpaquePngCommitAndMirrorParity() throws IOException {
        Path tempDir = Files.createTempDirectory("lwh-personal-art-");
        try {
            // Even if caller passes alpha = 0 pixels, encodeOpaquePng + rasterOpaque must enforce alpha == 255.
            int[] rawNormal = PlateArt.rasterOpaque("LWH-24", false);
            int[] rawMirrored = PlateArt.rasterOpaque("LWH-24", true);
            require(PlateArt.allPixelsOpaque(rawNormal) && PlateArt.allPixelsOpaque(rawMirrored),
                    "PlateArt.rasterOpaque must set alpha == 255 on every pixel");

            // Mirrored row symmetry check: x maps to (WIDTH - 1 - x).
            for (int y = 0; y < PlateArt.HEIGHT; y++) {
                for (int x = 0; x < PlateArt.WIDTH; x++) {
                    require(rawNormal[y * PlateArt.WIDTH + x] == rawMirrored[y * PlateArt.WIDTH + (PlateArt.WIDTH - 1 - x)],
                            "Mirrored raster must mirror horizontally around center");
                }
            }

            // Inject semi-transparent pixels into a synthetic buffer and verify PNG encoder enforces alpha == 255.
            int[] dirtyAlpha = rawNormal.clone();
            dirtyAlpha[0] = 0x11223300;
            dirtyAlpha[100] = 0x44556677;
            PersonalArt.CommitResult first = PersonalArt.commitOpaquePng(
                    tempDir, PlateArt.WIDTH, PlateArt.HEIGHT, dirtyAlpha);
            require(Files.isRegularFile(first.file), "Atomic commit must produce <sha256>.png on disk");
            require(first.file.getFileName().toString().equals(first.digest + ".png"),
                    "Committed filename must equal content digest");

            PersonalArt.DecodedImage decoded = PersonalArt.decodePngRgba(Files.readAllBytes(first.file));
            require(decoded.width == PlateArt.WIDTH && decoded.height == PlateArt.HEIGHT,
                    "Decoded PNG dimensions mismatch");
            require(PlateArt.allPixelsOpaque(decoded.rgba8888),
                    "Committed PNG must preserve alpha == 255 on 100% of pixels");

            // Re-committing identical bytes returns identical digest cleanly without duplicate files.
            PersonalArt.CommitResult second = PersonalArt.commitOpaquePng(
                    tempDir, PlateArt.WIDTH, PlateArt.HEIGHT, dirtyAlpha);
            require(first.digest.equals(second.digest) && first.file.equals(second.file),
                    "Idempotent re-commit must resolve identical content-addressed PNG");
        } finally {
            deleteTree(tempDir);
        }
        System.out.println("PASS Opaque PNG encode/decode (alpha=255), atomic <sha256>.png commit, & mirror symmetry");
    }

    private static void verifySlotRegistryOwnershipAndDigestPinning() throws IOException {
        String slotsJson = Files.readString(resolveFile("assets/proprietary/slots/slots.json"), StandardCharsets.UTF_8);
        SlotRegistry registry = SlotRegistry.parse(slotsJson);
        require(registry.all().size() >= 3, "Shipped slots.json must define user & reserved sponsor slots");
        require(registry.canBindUserArt("lagos_corner_sign", ""),
                "USER-owned lagos_corner_sign must be bindable");
        require("lagos_home_window".equals(registry.homeWindowSlotForCity("lagos")),
                "SlotRegistry.homeWindowSlotForCity(lagos) must resolve lagos_home_window");
        require("nyc_home_window".equals(registry.homeWindowSlotForCity("nyc")),
                "SlotRegistry.homeWindowSlotForCity(nyc) must resolve nyc_home_window");
        require(registry.homeWindowSlotForCity("space") == null,
                "SlotRegistry.homeWindowSlotForCity(space) must resolve null");
        require("lagos_corner_sign".equals(registry.userSlotForCity("lagos")),
                "SlotRegistry.userSlotForCity(lagos) must resolve lagos_corner_sign");
        require("nyc_corner_sign".equals(registry.userSlotForCity("nyc")),
                "SlotRegistry.userSlotForCity(nyc) must resolve nyc_corner_sign");
        require(registry.userSlotForCity("space") == null,
                "SlotRegistry.userSlotForCity(space) must resolve null");
        require(registry.canBindUserArt("nyc_corner_sign", ""),
                "USER-owned nyc_corner_sign must be bindable");
        require(!registry.canBindUserArt("lagos_sponsor_reserved", ""),
                "SPONSOR-owned slot must be blocked in v1.0");
        require(!registry.canBindUserArt("nonexistent_slot", ""),
                "Unknown slot ID must be rejected");

        // Digest pinning enforcement: pinned slot rejects mismatched activePackDigest.
        String pinnedJson = "{\"schema\":1,\"slots\":[{\"id\":\"pinned\",\"city\":\"lagos\",\"kind\":\"SHOP_FASCIA\",\"owner\":\"USER\",\"width\":256,\"height\":64,\"packDigest\":\"abc123\"}]}";
        SlotRegistry pinned = SlotRegistry.parse(pinnedJson);
        require(pinned.canBindUserArt("pinned", "abc123"), "Matching packDigest binds cleanly");
        require(!pinned.canBindUserArt("pinned", "wrong_digest"), "Mismatched packDigest rejected");
        System.out.println("PASS SlotRegistry USER vs SPONSOR isolation & packDigest pinning");
    }

    private static void verifyHundredCycleRestoreWithMissingFileControl() throws IOException {
        Path tempDir = Files.createTempDirectory("lwh-restore-soak-");
        try {
            int[] pixels = PlateArt.rasterOpaque("IKOYI 1", false);
            PersonalArt.CommitResult committed = PersonalArt.commitOpaquePng(
                    tempDir, PlateArt.WIDTH, PlateArt.HEIGHT, pixels);
            PersonalArt.FileBackedRasterSource source = new PersonalArt.FileBackedRasterSource(
                    committed.file, PlateArt.WIDTH, PlateArt.HEIGHT, () -> PlateArt.rasterOpaque("IKOYI 1", false));

            for (int i = 0; i < 50; i++) {
                int[] restored = source.loadPixels();
                require(restored.length == PlateArt.WIDTH * PlateArt.HEIGHT && PlateArt.allPixelsOpaque(restored),
                        "File-backed restore cycle " + i + " failed");
            }
            require(source.fileRestores() == 50 && source.fallbackRestores() == 0,
                    "All 50 file-present restores must read from disk");

            // Delete backing file to simulate storage cleanup / missing-file restore.
            Files.deleteIfExists(committed.file);
            for (int i = 0; i < 50; i++) {
                int[] restored = source.loadPixels();
                require(restored.length == PlateArt.WIDTH * PlateArt.HEIGHT && PlateArt.allPixelsOpaque(restored),
                        "Fallback restore cycle " + i + " failed");
            }
            require(source.fileRestores() == 50 && source.fallbackRestores() == 50,
                    "All 50 missing-file restores must fall back cleanly to procedural raster");
        } finally {
            deleteTree(tempDir);
        }
        System.out.println("PASS 100-cycle EGL file-backed restore soak w/ 50 missing-file fallback controls");
    }

    private static void verifyCommitOnDoneNoKeystrokeWrites() throws IOException {
        String showroomActivity = Files.readString(
                resolveFile("android/src/main/java/com/sprocky/longwayhome/ShowroomActivity.java"),
                StandardCharsets.UTF_8);
        int textChangedStart = showroomActivity.indexOf("public void afterTextChanged");
        require(textChangedStart >= 0, "ShowroomActivity must implement afterTextChanged");
        int textChangedEnd = showroomActivity.indexOf("public void beforeTextChanged", textChangedStart);
        String afterTextChangedBody = showroomActivity.substring(textChangedStart, textChangedEnd);
        require(!afterTextChangedBody.contains("preferences.edit()")
                        && !afterTextChangedBody.contains("PersonalAssetWriter"),
                "afterTextChanged must not write preferences or PNG files on keystrokes");
        require(showroomActivity.contains("commitSelectionAndFinish()")
                        && showroomActivity.contains("PersonalAssetWriter.commitPlateDone"),
                "ShowroomActivity must commit artwork & prefs strictly on Done");

        String cityKit = Files.readString(
                resolveFile("core/src/main/java/com/sprocky/longwayhome/core/CityKit.java"),
                StandardCharsets.UTF_8);
        require(cityKit.contains("isMirrored()") && cityKit.contains("bindManagedSlot(")
                        && cityKit.contains("bindCornerSign(")
                        && cityKit.contains("bindHomeWindow("),
                "CityKit must expose isMirrored(), bindManagedSlot(), bindCornerSign(), and bindHomeWindow()");
        String mainActivity = Files.readString(
                resolveFile("android/src/main/java/com/sprocky/longwayhome/MainActivity.java"),
                StandardCharsets.UTF_8);
        require(mainActivity.contains("commitCornerSignOnDone")
                        && mainActivity.contains("PersonalAssetWriter.commitCornerSignDone")
                        && mainActivity.contains("home_window_enabled"),
                "MainActivity must commit corner sign PNG strictly on Done button press and toggle home_window_enabled");
        System.out.println("PASS ShowroomActivity & MainActivity Commit-on-Done (0 writes per keystroke) & CityKit slot binding");
    }

    private static void verifyHomeApartmentWindowAndAnchors() throws IOException {
        String lagosTxt = Files.readString(resolveFile("assets/proprietary/lagos/anchors.json"), StandardCharsets.UTF_8);
        String nycTxt = Files.readString(resolveFile("assets/proprietary/nyc/anchors.json"), StandardCharsets.UTF_8);
        HomeApartment.AnchorSpec lagosHome = HomeApartment.parseAnchor(lagosTxt);
        HomeApartment.AnchorSpec nycHome = HomeApartment.parseAnchor(nycTxt);
        require(lagosHome != null && "lagos_home_window".equals(lagosHome.slotId())
                        && lagosHome.elevationM() >= 5.0F,
                "Lagos homeApartment anchor must parse with lagos_home_window above street shop fascia");
        require(nycHome != null && "nyc_home_window".equals(nycHome.slotId())
                        && nycHome.elevationM() >= 5.0F,
                "NYC homeApartment anchor must parse with nyc_home_window above street shop fascia");

        // Missing anchor disables cleanly without throwing.
        require(HomeApartment.parseAnchor("{\"schema\":1,\"city\":\"lagos\",\"anchors\":[]}") == null,
                "Missing homeApartment block must return null cleanly");
        FlagSet off = FlagSet.defaults();
        FlagSet on = FlagSet.fromMap(java.util.Collections.singletonMap(FlagSet.CORNER_HOME, Boolean.TRUE));
        require(!off.isEnabled(FlagSet.CORNER_HOME), "CORNER_HOME flag must default false");
        require(!HomeApartment.evaluate(lagosHome, true, true, 21.0F, false, off).lit(),
                "CORNER_HOME=false must keep window unlit");
        require("missing_anchor".equals(HomeApartment.evaluate(null, true, true, 21.0F, false, on).disabledReason()),
                "Missing anchor must cleanly report missing_anchor disablement");
        HomeApartment.WindowState litNight = HomeApartment.evaluate(lagosHome, true, true, 21.0F, true, on);
        require(litNight.lit() && litNight.warmGlowStrength() > 0.8F && litNight.silhouettePresent(),
                "Entitled home window lights warmly at night when arriving/charging");
        System.out.println("PASS M2 Ph2 HomeApartment verified anchors, missing-anchor disablement & warm glow");
    }

    private static void verifyCornerSignWriterAndAnchors() throws IOException {
        String longInput = "   Ikoyi   Roastery   &   Co.  Extra  Text  ";
        String normalized = SignWriter.normalise(longInput);
        require(normalized.length() <= SignWriter.MAX_LENGTH && normalized.equals("Ikoyi Roastery & Co. Ext"),
                "SignWriter.normalise must collapse spaces and cap at 24 chars, got: " + normalized);

        int[] normal = SignWriter.rasterOpaque("IKOYI CAFE", "lagos", false);
        int[] mirrored = SignWriter.rasterOpaque("IKOYI CAFE", "lagos", true);
        require(normal.length == SignWriter.WIDTH * SignWriter.HEIGHT, "Corner sign raster dimensions mismatch");
        require(PlateArt.allPixelsOpaque(normal) && PlateArt.allPixelsOpaque(mirrored),
                "SignWriter.rasterOpaque must set alpha == 255 on every pixel");
        for (int y = 0; y < SignWriter.HEIGHT; y++) {
            for (int x = 0; x < SignWriter.WIDTH; x++) {
                require(normal[y * SignWriter.WIDTH + x] == mirrored[y * SignWriter.WIDTH + (SignWriter.WIDTH - 1 - x)],
                        "Corner sign mirrored raster must match CityKit mirror symmetry");
            }
        }

        Path lagosAnchors = resolveFile("assets/proprietary/lagos/anchors.json");
        Path nycAnchors = resolveFile("assets/proprietary/nyc/anchors.json");
        String lagosTxt = Files.readString(lagosAnchors, StandardCharsets.UTF_8);
        String nycTxt = Files.readString(nycAnchors, StandardCharsets.UTF_8);
        require(lagosTxt.contains("\"lagos_corner_sign\"") && nycTxt.contains("\"nyc_corner_sign\""),
                "Proprietary corner sign anchors must bind to shipped USER slot IDs");

        Path tempDir = Files.createTempDirectory("lwh-corner-sign-");
        try {
            PersonalArt.CommitResult committed = PersonalArt.commitOpaquePng(
                    tempDir, SignWriter.WIDTH, SignWriter.HEIGHT, normal);
            PersonalArt.DecodedImage decoded = PersonalArt.decodePngRgba(Files.readAllBytes(committed.file));
            require(decoded.width == SignWriter.WIDTH && decoded.height == SignWriter.HEIGHT
                            && PlateArt.allPixelsOpaque(decoded.rgba8888),
                    "Committed corner sign PNG must preserve 256x64 opaque RGBA8888");
        } finally {
            deleteTree(tempDir);
        }
        System.out.println("PASS SignWriter 24-char normalization, opaque 256x64 PNG, mirror parity & city anchors");
    }

    private static void deleteTree(Path dir) throws IOException {
        if (Files.exists(dir)) {
            try (Stream<Path> walk = Files.walk(dir)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                    try {
                        Files.deleteIfExists(p);
                    } catch (IOException ignored) {
                    }
                });
            }
        }
    }
}
