package verification;

import com.sprocky.longwayhome.core.CapturePlatform;
import com.sprocky.longwayhome.core.CaptureRequest;
import com.sprocky.longwayhome.core.Compat;
import com.sprocky.longwayhome.core.PersonalArt;
import com.sprocky.longwayhome.core.PlateArt;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Kimi-10 / PR #26 verification suite for {@link CaptureRequest},
 * {@link CapturePlatform}, isolated {@code :capture} process manifest wiring,
 * and {@code FileProvider} postcard paths.
 */
public final class CaptureRequestVerification {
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
        verifyDefaultsAndClamping();
        verifyJsonRoundTripAndPlatform();
        verifyPostcardRenderAndPathSafety();
        verifyAndroidManifestAndUiWiring();
        System.out.println("CaptureRequestVerification: ALL PASSED");
    }

    private static void verifyDefaultsAndClamping() {
        CaptureRequest def = CaptureRequest.builder().build();
        require(def.width() == 720 && def.height() == 1280,
                "Default CaptureRequest must be 720x1280");
        require("lagos".equals(def.city()), "Default city must fall back safely to lagos");

        CaptureRequest clamped = CaptureRequest.builder()
                .city("../etc/passwd")
                .width(99999)
                .height(10)
                .weatherMode(9)
                .timeHours(-3.0F)
                .build();
        require("lagos".equals(clamped.city()), "Unknown/traversal city must sanitize to lagos");
        require(clamped.width() == CaptureRequest.MAX_WIDTH && clamped.height() == CaptureRequest.MIN_HEIGHT,
                "Dimensions must clamp safely");
        require(clamped.weatherMode() == 2 && clamped.timeHours() >= 0.0F && clamped.timeHours() < 24.0F,
                "Weather & time must clamp safely");
        System.out.println("PASS CaptureRequest 720x1280 defaults & input bounds clamping");
    }

    private static void verifyJsonRoundTripAndPlatform() {
        CaptureRequest src = CaptureRequest.builder()
                .city("nyc")
                .chapterId("fifth_ave_midtown")
                .distanceM(1425.5)
                .timeHours(18.5F)
                .weatherMode(1)
                .charging(true)
                .carModel(2)
                .carColor(0x224466)
                .carPlate("NYC 77")
                .plateStyle(Compat.PLATE_NYC)
                .cornerSignText("SoHo Roasters")
                .build();
        CaptureRequest roundTripped = CaptureRequest.fromJson(src.toJson());
        require("nyc".equals(roundTripped.city())
                        && "NYC 77".equals(roundTripped.carPlate())
                        && Compat.PLATE_NYC.equals(roundTripped.plateStyle())
                        && "SoHo Roasters".equals(roundTripped.cornerSignText())
                        && roundTripped.charging(),
                "CaptureRequest JSON round-trip must preserve all customization fields");

        CapturePlatform platform = new CapturePlatform(roundTripped);
        require("nyc".equals(platform.city()), "CapturePlatform.city() mismatch");
        require(platform.snapshot().charging && "NYC 77".equals(platform.snapshot().carPlate),
                "CapturePlatform.snapshot() must reflect request state");
        platform.save("checkpoint-1");
        require("checkpoint-1".equals(platform.load()), "CapturePlatform save/load must work offline");
        System.out.println("PASS CaptureRequest JSON round-trip & pure-JDK CapturePlatform");
    }

    private static void verifyPostcardRenderAndPathSafety() throws IOException {
        Path tmp = Files.createTempDirectory("lwh-postcard-test-");
        try {
            CaptureRequest req = CaptureRequest.builder()
                    .city("nyc")
                    .width(720)
                    .height(1280)
                    .build();
            Path out = req.resolveOutputFile(tmp);
            require(out.getParent().equals(tmp.toAbsolutePath().normalize()),
                    "Postcard output path must stay directly inside cache postcards folder");
            byte[] png = PersonalArt.encodeOpaquePng(req.width(), req.height(), req.renderPreviewRgba());
            PersonalArt.DecodedImage decoded = PersonalArt.decodePngRgba(png);
            require(decoded.width == 720 && decoded.height == 1280 && PlateArt.allPixelsOpaque(decoded.rgba8888),
                    "Postcard PNG must decode to opaque 720x1280 RGBA8888");
        } finally {
            Files.walk(tmp)
                    .sorted(java.util.Comparator.reverseOrder())
                    .forEach(p -> {
                        try {
                            Files.deleteIfExists(p);
                        } catch (IOException ignored) {
                        }
                    });
        }
        System.out.println("PASS Offline 720x1280 opaque postcard render & cache-path confinement");
    }

    private static void verifyAndroidManifestAndUiWiring() throws IOException {
        String manifest = Files.readString(resolveFile("android/src/main/AndroidManifest.xml"), StandardCharsets.UTF_8);
        require(manifest.contains(".PostcardCaptureActivity")
                        && manifest.contains("android:process=\":capture\"")
                        && manifest.contains("FileProvider")
                        && manifest.contains("postcard_paths"),
                "AndroidManifest.xml must declare PostcardCaptureActivity in :capture and FileProvider");
        String pathsXml = Files.readString(resolveFile("android/src/main/res/xml/postcard_paths.xml"), StandardCharsets.UTF_8);
        require(pathsXml.contains("cache-path") && pathsXml.contains("postcards/"),
                "postcard_paths.xml must expose cache-path postcards/");
        String mainActivity = Files.readString(
                resolveFile("android/src/main/java/com/sprocky/longwayhome/MainActivity.java"), StandardCharsets.UTF_8);
        require(mainActivity.contains("Save City Postcard") && mainActivity.contains("PostcardCaptureActivity"),
                "MainActivity must expose Save City Postcard action targeting PostcardCaptureActivity");
        System.out.println("PASS Android :capture isolation manifest, FileProvider & MainActivity postcard action");
    }
}
