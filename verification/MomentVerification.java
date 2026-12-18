package verification;

import com.sprocky.longwayhome.core.FlagSet;
import com.sprocky.longwayhome.core.JourneySimulation;
import com.sprocky.longwayhome.core.LagosMoments;
import com.sprocky.longwayhome.core.MomentArbiter;
import com.sprocky.longwayhome.core.MomentDirector;
import com.sprocky.longwayhome.core.MomentPlan;
import com.sprocky.longwayhome.core.NycMoments;
import com.sprocky.longwayhome.core.StreetLifeSimulation;
import com.sprocky.longwayhome.core.WorldProfile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * G12/G04/G06 verification suite covering PR #21 ({@link MomentDirector} &amp;
 * {@link MomentArbiter}), PR #22 ({@link LagosMoments} M4), and PR #23 ({@link NycMoments} M5).
 */
public final class MomentVerification {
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
        verifyMomentDirectorLegacyAndArbiter();
        verifyLagosMomentsSafetyAndUpNepa();
        verifyNycMomentsBudgetsAndStoop();
        verifyProprietarySeparations();
        System.out.println("MomentVerification: ALL PASSED");
    }

    private static void verifyMomentDirectorLegacyAndArbiter() {
        JourneySimulation lagos = new JourneySimulation(WorldProfile.byId("lagos"));
        require(!lagos.allowsExternalHeroStopMutation(), "Hero-stop arbiter must reject external moment mutations");

        // Legacy event chooser determinism across sample chunk indices.
        for (int chunkId = 0; chunkId < 20; chunkId++) {
            int visit = chunkId / JourneySimulation.EXPRESSWAY_LAP;
            int t = MomentDirector.legacyEventTurn(chunkId, visit, 1);
            int k = MomentDirector.legacyEventKind(chunkId, visit, 1, -1);
            require(t >= -1 && t <= 1, "Legacy event turn in {-1,0,1}");
            require(k >= 0 && k < MomentDirector.LEGACY_EVENTS, "Legacy event kind in [0,5]");
        }

        // MomentArbiter enforces: (1) <= 1 NARRATIVE globally, (2) reject mutatesHeroStop, (3) <= maxAmbient AMBIENT.
        List<MomentPlan> candidates = Arrays.asList(
                new MomentPlan("bad_stop", "lagos", 1, 10, 10, MomentPlan.Layer.NARRATIVE, MomentPlan.Kind.LAGOS_UP_NEPA, 999, -1, "", true),
                new MomentPlan("nar_low", "lagos", 2, 10, 10, MomentPlan.Layer.NARRATIVE, MomentPlan.Kind.LAGOS_MAI_SUYA, 50, -1, "", false),
                new MomentPlan("nar_high", "lagos", 3, 10, 10, MomentPlan.Layer.NARRATIVE, MomentPlan.Kind.LAGOS_UP_NEPA, 100, -1, "", false),
                new MomentPlan("amb_1", "lagos", 1, 10, 10, MomentPlan.Layer.AMBIENT, MomentPlan.Kind.LAGOS_HAWKER, 40, -1, "", false),
                new MomentPlan("amb_2", "lagos", 2, 10, 10, MomentPlan.Layer.AMBIENT, MomentPlan.Kind.LAGOS_HAWKER, 30, -1, "", false),
                new MomentPlan("amb_3", "nyc", 3, 10, 10, MomentPlan.Layer.AMBIENT, MomentPlan.Kind.NYC_STEAM_VENT, 20, -1, "", false),
                new MomentPlan("amb_4", "nyc", 4, 10, 10, MomentPlan.Layer.AMBIENT, MomentPlan.Kind.NYC_SUBWAY_GRATE, 10, -1, "", false)
        );
        List<MomentPlan> resolved = MomentArbiter.arbitrate(candidates, MomentArbiter.DEFAULT_MAX_AMBIENT);
        int narrativeCount = 0;
        int ambientCount = 0;
        for (MomentPlan p : resolved) {
            require(!p.mutatesHeroStop(), "mutatesHeroStop candidate must never survive arbitration");
            if (p.layer() == MomentPlan.Layer.NARRATIVE) {
                narrativeCount++;
                require("nar_high".equals(p.id()), "Highest priority NARRATIVE must win arbitration");
            } else {
                ambientCount++;
            }
        }
        require(narrativeCount == 1, "Exactly 1 NARRATIVE moment allowed across visible chunks");
        require(ambientCount == MomentArbiter.DEFAULT_MAX_AMBIENT, "Ambient moments capped at DEFAULT_MAX_AMBIENT=3");
        System.out.println("PASS MomentDirector legacy chooser & MomentArbiter mutual-exclusion / zero-hero-mutation");
    }

    private static void verifyLagosMomentsSafetyAndUpNepa() {
        FlagSet offFlags = FlagSet.defaults();
        FlagSet lagosOn = FlagSet.fromMap(Collections.singletonMap(FlagSet.MOMENTS_LAGOS, Boolean.TRUE));

        // 1. Default flags keep M4 dormant.
        JourneySimulation sim = new JourneySimulation(WorldProfile.byId("lagos"));
        List<JourneySimulation.Chunk> chunks = sim.chunksNear(120.0, 220.0);
        require(LagosMoments.plan(chunks, 21.0F, 10, false, true, true, offFlags).isEmpty(),
                "LagosMoments must remain off when MOMENTS_LAGOS flag is false");

        // 2. Mai Suya requires its own independent flag even when MOMENTS_LAGOS is true.
        require(!LagosMoments.isMaiSuyaEnabled(lagosOn, false),
                "Mai Suya must remain disabled unless its independent toggle is true");
        require(LagosMoments.isMaiSuyaEnabled(lagosOn, true),
                "Mai Suya activates only when both MOMENTS_LAGOS and independent toggle are true");

        // 3. Hawker swept-envelope clearance & slow-traffic gate.
        require(LagosMoments.canHawkerApproach(3.0) && !LagosMoments.canHawkerApproach(8.0),
                "Hawker approach must be restricted to slow moving traffic");
        double carWidth = 2.04;
        double safeX = StreetLifeSimulation.hawkerSafeLateralM(2.38, carWidth, true);
        require(safeX - (2.38 + carWidth * 0.5) >= LagosMoments.HAWKER_MIN_CLEARANCE_M - 1.0E-6,
                "Hawker lateral offset must keep >= 0.75 m outside vehicle swept width");

        // 4. Up NEPA low-power blackout -> single-cycle gating -> plug-in cheer -> re-arm hysteresis.
        LagosMoments.UpNepaStateMachine nepa = new LagosMoments.UpNepaStateMachine();
        nepa.update(true, false, 14, false, 0.033F);
        require(nepa.phase() == LagosMoments.UpNepaStateMachine.Phase.BLACKOUT
                        && nepa.windowEmissiveScale() == LagosMoments.UP_NEPA_OUTAGE_EMISSIVE_SCALE
                        && nepa.extraDrawCalls() == 0,
                "Up NEPA! triggers low-power blackout at <=15% battery with 0 extra draw calls");
        nepa.update(true, false, 14, true, 0.033F);
        require(nepa.phase() == LagosMoments.UpNepaStateMachine.Phase.RESTORED_CHEER && nepa.cheerBubbleActive(),
                "Plug-in during blackout transitions to RESTORED_CHEER");
        nepa.update(true, false, 14, true, 5.0F);
        require(nepa.phase() == LagosMoments.UpNepaStateMachine.Phase.IDLE && !nepa.cheerBubbleActive(),
                "Cheer expires cleanly back to IDLE");
        // Unplugging at 16% (still below 25% re-arm hysteresis) or 14% in the SAME cycle does not loop immediately until battery >= 25%.
        nepa.update(true, false, 14, false, 0.033F);
        require(nepa.phase() == LagosMoments.UpNepaStateMachine.Phase.IDLE,
                "Up NEPA! must fire at most once per discharge cycle until battery recovers >= 25%");
        nepa.update(true, false, 30, false, 0.033F);
        nepa.update(true, false, 12, false, 0.033F);
        require(nepa.phase() == LagosMoments.UpNepaStateMachine.Phase.BLACKOUT,
                "After battery recovers >= 25%, subsequent discharge triggers normally");
        System.out.println("PASS Lagos M4 Hawker clearance, Up NEPA! low-power cycle, & Mai Suya isolation");
    }

    private static void verifyNycMomentsBudgetsAndStoop() {
        FlagSet offFlags = FlagSet.defaults();
        FlagSet nycOn = FlagSet.fromMap(Collections.singletonMap(FlagSet.MOMENTS_NYC, Boolean.TRUE));
        JourneySimulation sim = new JourneySimulation(WorldProfile.byId("nyc"));
        List<JourneySimulation.Chunk> chunks = sim.chunksNear(200.0, 400.0);

        require(NycMoments.planSteamPuffs(chunks, 0.0, 12.0, offFlags).isEmpty(),
                "NycMoments must stay inactive when MOMENTS_NYC flag is false");
        require(!NycMoments.STREET_SWEEPER_ENABLED,
                "Street sweeper must stay disabled until physical collision verified");

        List<NycMoments.SteamPuff> puffs = NycMoments.planSteamPuffs(chunks, 0.0, 12.0, nycOn);
        require(!puffs.isEmpty() && puffs.size() <= NycMoments.MAX_STEAM_BILLBOARDS,
                "NYC steam billboards bounded <= 18 (got " + puffs.size() + ")");
        require(NycMoments.estimateScreenCoverage(puffs) <= NycMoments.MAX_STEAM_COVERAGE,
                "NYC steam estimated screen coverage <= 12%");

        List<NycMoments.GratePool> grates = NycMoments.planSubwayGrates(chunks, 0.0, 0.8F, nycOn);
        require(!grates.isEmpty() && grates.size() <= NycMoments.MAX_GRATE_POOLS,
                "Subway grate pools bounded <= 4");
        require(NycMoments.planSubwayGrates(chunks, 0.0, 0.05F, nycOn).isEmpty(),
                "Subway grate pools stay off during bright daytime");

        JourneySimulation.Chunk nonBridge = chunks.stream()
                .filter(c -> c.terrain != JourneySimulation.Terrain.BRIDGE)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing non-bridge NYC chunk"));
        List<NycMoments.StoopFigure> trio = NycMoments.planStoopTrio(nonBridge, 0.0, nycOn);
        require(trio.size() == 3, "Stoop trio emits 3 figures");
        for (NycMoments.StoopFigure f : trio) {
            require(f.walkingPhase == 0.0F && Math.abs(f.x) >= 14.0F,
                    "Stoop trio figures must remain stationary (walkingPhase=0) on brownstone stoop");
        }
        System.out.println("PASS NYC M5 steam bounds (<=18, <=12%), grate pools, stationary stoop trio & sweeper off");
    }

    private static void verifyProprietarySeparations() throws IOException {
        Path lagosSpec = resolveFile("assets/proprietary/lagos/moments/moments.json");
        Path nycSpec = resolveFile("assets/proprietary/nyc/moments/moments.json");
        String lagosTxt = Files.readString(lagosSpec, StandardCharsets.UTF_8);
        String nycTxt = Files.readString(nycSpec, StandardCharsets.UTF_8);
        require(lagosTxt.contains("up_nepa") && lagosTxt.contains("mai_suya"),
                "Lagos proprietary moments.json present");
        require(nycTxt.contains("steam_stack") && nycTxt.contains("\"deferred_until_collision_verified\""),
                "NYC proprietary moments.json keeps sweeper deferred");
    }
}
