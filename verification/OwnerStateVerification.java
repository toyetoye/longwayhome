package verification;

import com.sprocky.longwayhome.core.Compat;
import com.sprocky.longwayhome.core.Entitlements;
import com.sprocky.longwayhome.core.Grants;
import com.sprocky.longwayhome.core.OwnerState;
import com.sprocky.longwayhome.core.PlateArt;
import com.sprocky.longwayhome.core.RoofCargoKit;
import com.sprocky.longwayhome.core.RoofMount;
import com.sprocky.longwayhome.core.Trial;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;

/**
 * G09 pure-JDK verification suite for {@link OwnerState}, {@link Compat}, and
 * {@link RoofMount}: JSON round-trips, legacy migration, vehicle roof-cargo
 * compatibility, trial revocation fallback, and cached effective-appearance digests.
 */
public final class OwnerStateVerification {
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
        verifyJsonRoundTripAndLegacyMigration();
        verifyRoofMountCompatibility();
        verifyRoofCargoKitAndStatePlates();
        verifyCompatEntitlementAndTrialExpiry();
        verifyEffectiveAppearanceDigestStability();
        System.out.println("OwnerStateVerification: ALL PASSED");
    }

    private static void verifyRoofCargoKitAndStatePlates() throws IOException {
        String garageJson = Files.readString(
                resolveFile("assets/proprietary/garage/garage.json"), StandardCharsets.UTF_8);
        RoofCargoKit kit = RoofCargoKit.parse(garageJson);
        for (String cargoId : new String[]{Compat.CARGO_NONE, Compat.CARGO_LUGGAGE, Compat.CARGO_BASKET, Compat.CARGO_SURF}) {
            RoofCargoKit.CargoSpec spec = kit.forCargo(cargoId);
            require(spec != null, "Missing garage.json cargo spec: " + cargoId);
            for (int model = 0; model <= 2; model++) {
                require(kit.supports(cargoId, model), "Starter model " + model + " must support cargo " + cargoId);
            }
            require(Compat.CARGO_NONE.equals(cargoId) || !kit.supports(cargoId, 4),
                    "Minibus model 4 without roof rack must reject cargo " + cargoId);
        }

        for (String styleId : new String[]{Compat.PLATE_PLAIN, Compat.PLATE_LAGOS, Compat.PLATE_NYC}) {
            require(kit.forPlateStyle(styleId) != null, "Missing plate style preset: " + styleId);
            int[] normal = PlateArt.rasterStyledOpaque("LWH-99", styleId, false);
            int[] mirrored = PlateArt.rasterStyledOpaque("LWH-99", styleId, true);
            require(PlateArt.allPixelsOpaque(normal) && PlateArt.allPixelsOpaque(mirrored),
                    "Styled plate raster must guarantee alpha == 255 for style " + styleId);
            for (int y = 0; y < PlateArt.HEIGHT; y++) {
                for (int x = 0; x < PlateArt.WIDTH; x++) {
                    require(normal[y * PlateArt.WIDTH + x]
                                    == mirrored[y * PlateArt.WIDTH + (PlateArt.WIDTH - 1 - x)],
                            "Styled plate mirrored raster parity mismatch for style " + styleId);
                }
            }
        }
        System.out.println("PASS RoofCargoKit specs, model clearances & stylized Lagos/NYC state plate opacity");
    }

    private static void verifyJsonRoundTripAndLegacyMigration() {
        OwnerState src = new OwnerState.Builder()
                .carModel(2)
                .carColor(0x2F5D8A)
                .carPlate("lwh 420")
                .plateStyle(Compat.PLATE_LAGOS)
                .roofCargo(Compat.CARGO_BASKET)
                .paintFinish(Compat.FINISH_CLEARCOAT)
                .headlightOptics(Compat.OPTICS_LED)
                .cornerSignText("  Yaba   Motors ")
                .homeWindowEnabled(true)
                .trialRevision(4)
                .build();

        String json = src.toJson();
        OwnerState parsed = OwnerState.fromJson(json);
        require(src.equals(parsed), "JSON round-trip must preserve OwnerState equality");
        require(src.appearanceDigest().equals(parsed.appearanceDigest()),
                "JSON round-trip must preserve SHA-256 appearanceDigest");
        require("LWH 420".equals(parsed.carPlate()), "Plate must normalize to uppercase");
        require("Yaba Motors".equals(parsed.cornerSignText()), "Corner sign whitespace must normalize");

        // Idempotent migration from legacy carModel/carColor/carPlate triples.
        OwnerState migrated1 = OwnerState.fromLegacy(1, 0xAABBCC, "nyc-1");
        OwnerState migrated2 = OwnerState.fromJson(migrated1.toJson());
        require(migrated1.equals(migrated2) && migrated1.appearanceDigest().equals(migrated2.appearanceDigest()),
                "Legacy migration must be idempotent");
        require(OwnerState.fromJson("{corrupt").equals(OwnerState.defaults()),
                "Corrupt JSON must fall back cleanly to defaults");
        System.out.println("PASS OwnerState JSON round-trip & idempotent migration");
    }

    private static void verifyRoofMountCompatibility() {
        for (int model = 0; model <= 2; model++) {
            require(RoofMount.forModel(model) != null && RoofMount.supportsRoofCargo(model),
                    "Starter/garage model " + model + " must have authored RoofMount");
        }
        for (int unsupported : new int[]{3, 4, 5, 6, 7, 8, 10, 11}) {
            require(RoofMount.forModel(unsupported) == null && !RoofMount.supportsRoofCargo(unsupported),
                    "Model " + unsupported + " must return null RoofMount and reject roof cargo");
        }

        Grants pro = Grants.of("lagos", Collections.singleton(Entitlements.SKU_PRO_PASS), false, Trial.NONE, 1L);
        OwnerState busWithRequestedCargo = new OwnerState.Builder()
                .carModel(4) // minibus (no roof mount)
                .roofCargo(Compat.CARGO_SURF)
                .build();
        OwnerState effectiveBus = Compat.resolveEffective(busWithRequestedCargo, pro, 100L);
        require(effectiveBus.carModel() == 4, "Pro Pass retains requested model 4");
        require(Compat.CARGO_NONE.equals(effectiveBus.roofCargo()),
                "Compat must drop roof cargo on models without RoofMount");
        System.out.println("PASS RoofMount & incompatible-model cargo removal");
    }

    private static void verifyCompatEntitlementAndTrialExpiry() {
        long now = 1_000_000L;
        OwnerState requested = new OwnerState.Builder()
                .carModel(2)
                .carColor(0x112233)
                .carPlate("LAGOS 1")
                .plateStyle(Compat.PLATE_LAGOS)
                .roofCargo(Compat.CARGO_LUGGAGE)
                .paintFinish(Compat.FINISH_MATTE)
                .headlightOptics(Compat.OPTICS_AMBER)
                .cornerSignText("Uncle Ben's")
                .homeWindowEnabled(true)
                .trialRevision(1)
                .build();

        // Active 24h trial on model 2 unlocks model 2 only, not Atelier/Corner customization.
        Trial activeTrial = new Trial(2, now - 1000L, now + 60_000L, now);
        Grants trialOnly = Grants.free("lagos").withTrial(activeTrial);
        OwnerState duringTrial = Compat.resolveEffective(requested, trialOnly, now);
        require(duringTrial.carModel() == 2, "Active trial allows model 2");
        require(duringTrial.carColor() == -1 && duringTrial.carPlate().isEmpty()
                        && Compat.CARGO_NONE.equals(duringTrial.roofCargo())
                        && duringTrial.cornerSignText().isEmpty(),
                "Trial alone must not grant Pro Atelier/Corner customizations");

        // After trial expiry (even on identical requested OwnerState), effective model reverts to Tourer and digest changes.
        OwnerState afterTrial = Compat.resolveEffective(requested, trialOnly, now + 120_000L);
        require(afterTrial.carModel() == 0, "Expired trial reverts effective model cleanly to Tourer (0)");
        require(!afterTrial.appearanceDigest().equals(duringTrial.appearanceDigest()),
                "Effective appearanceDigest changes automatically when trial expires");

        // Pro Pass unlocks full Atelier, Corner, and compatible Trail SUV RoofMount.
        Grants pro = Grants.of("lagos", Collections.singleton(Entitlements.SKU_PRO_PASS), false, Trial.NONE, 1L);
        OwnerState withPro = Compat.resolveEffective(requested, pro, now);
        require(withPro.carModel() == 2 && withPro.carColor() == 0x112233
                        && "LAGOS 1".equals(withPro.carPlate())
                        && Compat.CARGO_LUGGAGE.equals(withPro.roofCargo())
                        && Compat.FINISH_MATTE.equals(withPro.paintFinish())
                        && Compat.OPTICS_AMBER.equals(withPro.headlightOptics())
                        && "Uncle Ben's".equals(withPro.cornerSignText())
                        && withPro.homeWindowEnabled(),
                "Pro Pass unlocks compatible cargo, plate, optics, clearcoat, and corner sign");
        System.out.println("PASS Compat entitlement gating & automatic trial-expiry digest invalidation");
    }

    private static void verifyEffectiveAppearanceDigestStability() {
        OwnerState a = new OwnerState.Builder().carModel(1).carColor(0xABCDEF).trialRevision(1).build();
        OwnerState b = new OwnerState.Builder().carModel(1).carColor(0xABCDEF).trialRevision(9).build();
        require(a.appearanceDigest().equals(b.appearanceDigest()),
                "trialRevision metadata change alone must not bust render appearanceDigest");
        OwnerState c = a.toBuilder().carColor(0x123456).build();
        require(!a.appearanceDigest().equals(c.appearanceDigest()),
                "Visual change must produce distinct SHA-256 appearanceDigest");
        System.out.println("PASS Cached appearanceDigest stability & change detection");
    }
}
