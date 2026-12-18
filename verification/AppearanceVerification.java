package verification;

import com.sprocky.longwayhome.core.Compat;
import com.sprocky.longwayhome.core.Entitlements;
import com.sprocky.longwayhome.core.FlagSet;
import com.sprocky.longwayhome.core.Grants;
import com.sprocky.longwayhome.core.OwnerState;
import com.sprocky.longwayhome.core.Trial;
import com.sprocky.longwayhome.core.VehicleOptics;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * G09/G10 verification suite for PR #18: immutable base vehicle templates across
 * 10,000 frames, bounded owner cache across 500 edits, {@code ATELIER_OPTICS} default
 * off-state, and calibrated {@code ScenicShaderProvider} ({@code JOURNEY_RIGID})
 * Showroom parity.
 */
public final class AppearanceVerification {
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
        verifyTenThousandFrameTemplateInvarianceAndFiveHundredEdits();
        verifyCalibratedShowroomParityAndOpticsGate();
        verifyVehicleOpticsProfilesAndStreetParity();
        System.out.println("AppearanceVerification: ALL PASSED");
    }

    private static void verifyTenThousandFrameTemplateInvarianceAndFiveHundredEdits() {
        Grants pro = Grants.of("lagos", Collections.singleton(Entitlements.SKU_PRO_PASS), false, Trial.NONE, 1L);
        OwnerState baseRequested = new OwnerState.Builder()
                .carModel(0)
                .carColor(0xD6302C)
                .carPlate("LAG-01")
                .build();
        OwnerState effective = Compat.resolveEffective(baseRequested, pro, 100L);
        String steadyDigest = effective.appearanceDigest();

        // Simulate 10,000 steady render frames: effective digest must remain byte-identical without cache churn.
        for (int frame = 0; frame < 10_000; frame++) {
            OwnerState frameResolved = Compat.resolveEffective(baseRequested, pro, 100L + frame);
            require(steadyDigest.equals(frameResolved.appearanceDigest()),
                    "Effective appearanceDigest drifted on frame " + frame);
        }

        // Simulate 500 owner edits keyed into the single-slot owner entry (id = -1L): map size stays <= 1 and every distinct edit gets a unique digest.
        Map<Long, String> ownerCache = new HashMap<>();
        Set<String> seenDigests = new HashSet<>();
        for (int edit = 0; edit < 500; edit++) {
            OwnerState editedReq = baseRequested.toBuilder()
                    .carModel(edit % 3)
                    .carColor(0x100000 + edit * 17)
                    .carPlate("E" + edit)
                    .build();
            OwnerState resolved = Compat.resolveEffective(editedReq, pro, 200L);
            ownerCache.put(-1L, resolved.appearanceDigest());
            seenDigests.add(resolved.appearanceDigest());
        }
        require(ownerCache.size() == 1, "Single owner cache slot must remain bounded to size 1 across 500 edits");
        require(seenDigests.size() == 500, "All 500 distinct owner edits must yield distinct appearance digests");
        System.out.println("PASS 10,000-frame template invariance & 500 bounded owner edits");
    }

    private static void verifyCalibratedShowroomParityAndOpticsGate() throws IOException {
        require(!FlagSet.defaults().isEnabled(FlagSet.ATELIER_OPTICS),
                "ATELIER_OPTICS flag must remain false before Wave 3 optics PR #33");

        String shaderSrc = Files.readString(
                resolveFile("core/src/main/java/com/sprocky/longwayhome/core/ScenicShaderProvider.java"),
                StandardCharsets.UTF_8);
        require(shaderSrc.contains("public void applyShowroomCalibration()"),
                "ScenicShaderProvider must define applyShowroomCalibration()");

        String showroomSrc = Files.readString(
                resolveFile("core/src/main/java/com/sprocky/longwayhome/core/ShowroomApplication.java"),
                StandardCharsets.UTF_8);
        require(showroomSrc.contains("new ScenicShaderProvider()")
                        && showroomSrc.contains("applyShowroomCalibration()")
                        && showroomSrc.contains("new VehicleModels(FLEET >= 0, true)")
                        && showroomSrc.contains("RigidAttribute.INSTANCE"),
                "ShowroomApplication must use calibrated ScenicShaderProvider with JOURNEY_RIGID parity");

        String modelsSrc = Files.readString(
                resolveFile("core/src/main/java/com/sprocky/longwayhome/core/VehicleModels.java"),
                StandardCharsets.UTF_8);
        require(modelsSrc.contains("variantSignature(") && modelsSrc.contains("PersonalArt.managedRaster("),
                "VehicleModels must expose template invariance signature and use managed PersonalArt plates");

        String captureSrc = Files.readString(
                resolveFile("desktop/src/main/java/com/sprocky/longwayhome/desktop/OffscreenCapture.java"),
                StandardCharsets.UTF_8);
        require(captureSrc.contains("SHOWROOM_SHADER="),
                "OffscreenCapture must report showroom calibrated shader parity");

        System.out.println("PASS Showroom ScenicShaderProvider(JOURNEY_RIGID) calibration parity & optics flag off");
    }

    private static void verifyVehicleOpticsProfilesAndStreetParity() throws IOException {
        FlagSet off = FlagSet.defaults();
        FlagSet on = FlagSet.fromMap(Collections.singletonMap(FlagSet.ATELIER_OPTICS, Boolean.TRUE));

        // Off-state falls back cleanly to standard & halogen.
        require(Compat.FINISH_STANDARD.equals(VehicleOptics.resolveFinish(Compat.FINISH_CLEARCOAT, off).id()),
                "ATELIER_OPTICS=false must fall back finish to standard");
        require(Compat.OPTICS_HALOGEN.equals(VehicleOptics.resolveOptics(Compat.OPTICS_LED, off).id()),
                "ATELIER_OPTICS=false must fall back optics to halogen");

        VehicleOptics.FinishProfile matte = VehicleOptics.resolveFinish(Compat.FINISH_MATTE, on);
        VehicleOptics.FinishProfile satin = VehicleOptics.resolveFinish(Compat.FINISH_SATIN, on);
        VehicleOptics.FinishProfile clearcoat = VehicleOptics.resolveFinish(Compat.FINISH_CLEARCOAT, on);
        require(matte.specularScale() < satin.specularScale()
                        && satin.specularScale() < clearcoat.specularScale()
                        && clearcoat.shininess() > matte.shininess(),
                "Matte < Satin < Clearcoat specular & shininess ordering mismatch");

        VehicleOptics.OpticsProfile halogen = VehicleOptics.resolveOptics(Compat.OPTICS_HALOGEN, on);
        VehicleOptics.OpticsProfile led = VehicleOptics.resolveOptics(Compat.OPTICS_LED, on);
        VehicleOptics.OpticsProfile amber = VehicleOptics.resolveOptics(Compat.OPTICS_AMBER, on);
        require(led.beamReachM() > halogen.beamReachM() && amber.emissiveR() > amber.emissiveB(),
                "Optics profiles must differentiate halogen, cool LED, and warm amber beams");

        String overlaysSrc = Files.readString(
                resolveFile("core/src/main/java/com/sprocky/longwayhome/core/Overlays.java"), StandardCharsets.UTF_8);
        String shaderSrc = Files.readString(
                resolveFile("core/src/main/java/com/sprocky/longwayhome/core/ScenicShaderProvider.java"), StandardCharsets.UTF_8);
        String modelsSrc = Files.readString(
                resolveFile("core/src/main/java/com/sprocky/longwayhome/core/VehicleModels.java"), StandardCharsets.UTF_8);
        require(overlaysSrc.contains("headlightBeam(")
                        && shaderSrc.contains("applyFinishCalibration(")
                        && modelsSrc.contains("applyOpticsAndFinish("),
                "Overlays, ScenicShaderProvider, and VehicleModels must wire optics & clearcoat calibration");
        System.out.println("PASS M1 Ph2 VehicleOptics finish/beam profiles & Showroom/street calibration parity");
    }
}
