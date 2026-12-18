package verification;

import com.sprocky.longwayhome.core.Compat;
import com.sprocky.longwayhome.core.Entitlements;
import com.sprocky.longwayhome.core.FlagSet;
import com.sprocky.longwayhome.core.Grants;
import com.sprocky.longwayhome.core.HeroFleet;
import com.sprocky.longwayhome.core.JourneySimulation;
import com.sprocky.longwayhome.core.OwnerState;
import com.sprocky.longwayhome.core.StopKind;
import com.sprocky.longwayhome.core.TrafficSimulation;
import com.sprocky.longwayhome.core.Trial;
import com.sprocky.longwayhome.core.WorldProfile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * G17 / Gemini-01 / PR #32 verification suite covering {@link HeroFleet}
 * roadworthy local keys ({@code Danfo = 3}, {@code NYC Cab = 9}), {@code Keke}
 * rejection, cross-city availability, swept footprint parity, non-EV
 * {@link StopKind#PLUGGED_KERB} dwells without fare mutation, and flag isolation.
 */
public final class HeroFleetVerification {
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
        verifyDescriptorsAndRoadworthyPolicy();
        verifyNonEvPluggedKerbDwellWithoutFareMutation();
        verifyCrossCityCompatAndFlagIsolation();
        System.out.println("HeroFleetVerification: ALL PASSED");
    }

    private static void verifyDescriptorsAndRoadworthyPolicy() throws IOException {
        HeroFleet.Descriptor danfo = HeroFleet.parseDescriptor(
                Files.readString(resolveFile("assets/proprietary/garage/local/danfo.json"), StandardCharsets.UTF_8));
        HeroFleet.Descriptor cab = HeroFleet.parseDescriptor(
                Files.readString(resolveFile("assets/proprietary/garage/local/nyc_cab.json"), StandardCharsets.UTF_8));

        require(danfo.modelId() == HeroFleet.DANFO && danfo.roadworthy() && !danfo.electric() && !danfo.showroomOnly(),
                "Danfo descriptor must be roadworthy, non-EV, and not showroom-only");
        require(cab.modelId() == HeroFleet.NYC_CAB && cab.roadworthy() && !cab.electric() && !cab.showroomOnly(),
                "NYC Cab descriptor must be roadworthy, non-EV, and not showroom-only");
        require(danfo.stopKindWhenPlugged() == StopKind.PLUGGED_KERB
                        && cab.stopKindWhenPlugged() == StopKind.PLUGGED_KERB,
                "Danfo & NYC Cab must map plugged dwellings to PLUGGED_KERB");

        require(Math.abs(TrafficSimulation.halfWidthForModel(HeroFleet.DANFO) - danfo.halfWidthM()) < 1.0E-6,
                "Danfo traffic half-width mismatch");
        require(Math.abs(TrafficSimulation.halfWidthForModel(HeroFleet.NYC_CAB) - cab.halfWidthM()) < 1.0E-6,
                "NYC Cab traffic half-width mismatch");

        require(HeroFleet.isRoadworthyHero(HeroFleet.DANFO) && HeroFleet.isRoadworthyHero(HeroFleet.NYC_CAB),
                "Danfo & NYC Cab must be roadworthy hero vehicles");
        require(!HeroFleet.isRoadworthyHero(TrafficSimulation.KEKE)
                        && !HeroFleet.isRoadworthyHero(TrafficSimulation.RIDER)
                        && !HeroFleet.isRoadworthyHero(TrafficSimulation.BUS),
                "Keke (7), Okada (8), and CityBus (5) must never enter HeroFleet");
        System.out.println("PASS HeroFleet descriptors, footprint parity & Keke rejection");
    }

    private static void verifyNonEvPluggedKerbDwellWithoutFareMutation() {
        for (WorldProfile profile : new WorldProfile[]{WorldProfile.LAGOS, WorldProfile.NYC}) {
            for (int heroModel : new int[]{HeroFleet.DANFO, HeroFleet.NYC_CAB}) {
                JourneySimulation sim = new JourneySimulation(profile);
                int fareBefore = sim.fare();
                for (int i = 0; i < 40; i++) {
                    sim.advance(0.1, false, 70, heroModel);
                }
                int fareBaseline = sim.fare();
                sim.advance(0.1, true, 70, heroModel);
                require(sim.activeStopKind() == StopKind.PLUGGED_KERB && !sim.activeStopKind().altersFareCount(),
                        heroModel + " plugged in " + profile.id + " must select PLUGGED_KERB without altering fares");
                for (int i = 0; i < 40; i++) {
                    sim.advance(0.1, true, 70, heroModel);
                }
                require(sim.fare() == fareBaseline && fareBaseline >= fareBefore,
                        "PLUGGED_KERB non-EV dwell must never alter fare state");
            }
        }
        System.out.println("PASS Non-EV PLUGGED_KERB dwell across Lagos & NYC with 0 fare mutation");
    }

    private static void verifyCrossCityCompatAndFlagIsolation() {
        Grants pro = Grants.of("nyc", Collections.singleton(Entitlements.SKU_PRO_PASS), false, Trial.NONE, 1L);
        for (int heroModel : new int[]{HeroFleet.DANFO, HeroFleet.NYC_CAB}) {
            OwnerState req = new OwnerState.Builder()
                    .carModel(heroModel)
                    .roofCargo(Compat.CARGO_BASKET)
                    .build();
            OwnerState eff = Compat.resolveEffective(req, pro, 100L);
            require(eff.carModel() == heroModel, "Pro Pass preserves hero model across cities: " + heroModel);
            require(Compat.CARGO_NONE.equals(eff.roofCargo()),
                    "Compat must strip roofCargo cleanly on hero model without RoofMount: " + heroModel);
        }

        FlagSet defaults = FlagSet.defaults();
        require(!defaults.isEnabled(FlagSet.HERO_DANFO) && !defaults.isEnabled(FlagSet.HERO_CAB),
                "HERO_DANFO and HERO_CAB flags must default false");
        require(HeroFleet.resolveRenderableModel(HeroFleet.DANFO, defaults) == HeroFleet.TOURER
                        && HeroFleet.resolveRenderableModel(HeroFleet.NYC_CAB, defaults) == HeroFleet.TOURER,
                "Disabled hero flags fall back cleanly to TOURER");
        Map<String, Boolean> flagMap = new HashMap<>();
        flagMap.put(FlagSet.HERO_DANFO, Boolean.TRUE);
        flagMap.put(FlagSet.HERO_CAB, Boolean.TRUE);
        FlagSet enabled = FlagSet.fromMap(flagMap);
        require(HeroFleet.resolveRenderableModel(HeroFleet.DANFO, enabled) == HeroFleet.DANFO
                        && HeroFleet.resolveRenderableModel(HeroFleet.NYC_CAB, enabled) == HeroFleet.NYC_CAB,
                "Enabled hero flags activate Danfo & NYC Cab cleanly");
        System.out.println("PASS Cross-city Compat cargo stripping & HERO_DANFO/HERO_CAB flag isolation");
    }
}
