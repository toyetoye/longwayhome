package verification;

import com.sprocky.longwayhome.core.Compat;
import com.sprocky.longwayhome.core.Entitlements;
import com.sprocky.longwayhome.core.FlagSet;
import com.sprocky.longwayhome.core.Grants;
import com.sprocky.longwayhome.core.JourneyPlatform;
import com.sprocky.longwayhome.core.JourneySimulation;
import com.sprocky.longwayhome.core.MomentDirector;
import com.sprocky.longwayhome.core.OwnerState;
import com.sprocky.longwayhome.core.Trial;
import com.sprocky.longwayhome.core.TrialPolicy;
import com.sprocky.longwayhome.core.WorldProfile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;

/**
 * G16 / Claude-11 / PR #30 verification suite covering {@link TrialPolicy},
 * monotonic high-water-mark rollback immunity, immediate logic expiry &amp; safe
 * boundary model revert, {@code TrialStore} grant-isolation, and {@code TRIAL_LOT} gating.
 */
public final class TrialsVerification {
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
        verifyTwentyFourHourActivationAndRollbackImmunity();
        verifySafeBoundarySwapAndCompatRevert();
        verifyMomentLotFlagAndTrialStoreIsolation();
        System.out.println("TrialsVerification: ALL PASSED");
    }

    private static void verifyTwentyFourHourActivationAndRollbackImmunity() {
        long t0 = 1_700_000_000_000L;
        Grants free = Grants.free("lagos");
        Trial started = TrialPolicy.startTrial(2, t0, free);
        require(started != Trial.NONE && started.carModel() == 2,
                "Eligible free user must activate 24h Trail SUV trial");
        require(started.expiresEpochMs() - started.startedEpochMs() == TrialPolicy.TRIAL_DURATION_MS,
                "Trial duration must equal exactly 24h");

        // Mid-trial active check and Pro Grants bypass check
        Grants withTrial = Grants.of("lagos", Collections.emptySet(), false, started, 0L);
        require(Entitlements.isCarAllowed(2, withTrial, t0 + 1_000L), "Active trial grants model 2");
        require(!Entitlements.isCarAllowed(1, withTrial, t0 + 1_000L), "Trial must only unlock its chosen model");

        // Advance past expiry, then roll clock backwards by 12 hours -> highWater keeps trial expired!
        TrialPolicy.Evaluation expiredEval = TrialPolicy.evaluate(started, t0 + TrialPolicy.TRIAL_DURATION_MS + 5_000L);
        require(!expiredEval.active() && expiredEval.revertRequired(), "Expired trial must immediately require revert");
        Trial rolledBackClock = expiredEval.updatedTrial();
        TrialPolicy.Evaluation rollbackEval = TrialPolicy.evaluate(rolledBackClock, t0 + 60_000L);
        require(!rollbackEval.active() && rollbackEval.revertRequired(),
                "Monotonic highWaterEpochMs must defeat device clock rollback");

        // Pro Pass users never receive a trial overriding grants
        Grants pro = Grants.of("lagos", Collections.singleton(Entitlements.SKU_PRO_PASS), false, Trial.NONE, t0);
        require(TrialPolicy.startTrial(2, t0, pro) == Trial.NONE,
                "Pro Pass user must not start redundant trial");
        System.out.println("PASS 24h TrialPolicy activation, immediate expiry & clock-rollback immunity");
    }

    private static void verifySafeBoundarySwapAndCompatRevert() {
        long t0 = 1_700_000_000_000L;
        Trial trial = TrialPolicy.startTrial(2, t0, Grants.free("lagos"));
        OwnerState req = new OwnerState.Builder().carModel(2).trialRevision(1).build();

        Grants active = Grants.of("lagos", Collections.emptySet(), false, trial, 0L);
        OwnerState duringTrial = Compat.resolveEffective(req, active, t0 + 10_000L);
        require(duringTrial.carModel() == 2, "Active trial preserves model 2");

        TrialPolicy.Evaluation expired = TrialPolicy.evaluate(trial, t0 + TrialPolicy.TRIAL_DURATION_MS + 1L);
        Grants afterExpiry = Grants.of("lagos", Collections.emptySet(), false, expired.updatedTrial(), 0L);
        OwnerState reverted = Compat.resolveEffective(req, afterExpiry, t0 + TrialPolicy.TRIAL_DURATION_MS + 1L);
        require(reverted.carModel() == 0, "Expired trial reverts effective model cleanly to 0 without altering grants");
        require(Entitlements.resolveTrialSafeCarModel(2, afterExpiry, t0 + TrialPolicy.TRIAL_DURATION_MS + 1L) == 0,
                "resolveTrialSafeCarModel reverts expired model to 0");

        JourneySimulation sim = new JourneySimulation(WorldProfile.LAGOS);
        sim.advance(0.1, false, 80);
        require(sim.isAtSafeModelSwapBoundary(), "Driving cleanly on lane reports safe swap boundary");
        System.out.println("PASS Trial expiry safe boundary swap & Compat revert without grant mutation");
    }

    private static void verifyMomentLotFlagAndTrialStoreIsolation() throws IOException {
        require(!FlagSet.defaults().isEnabled(FlagSet.TRIAL_LOT),
                "TRIAL_LOT flag must default false");
        require(!MomentDirector.lotHasEligibleTrialPrompt(Grants.free("lagos"), Trial.NONE, 1_000L, FlagSet.defaults()),
                "Lot prompt must stay disabled when TRIAL_LOT is false");
        FlagSet enabled = FlagSet.fromMap(Collections.singletonMap(FlagSet.TRIAL_LOT, Boolean.TRUE));
        require(MomentDirector.lotHasEligibleTrialPrompt(Grants.free("lagos"), Trial.NONE, 1_000L, enabled),
                "Lot prompt enabled cleanly when TRIAL_LOT is opt-in true for free user");

        String trialStoreSrc = Files.readString(
                resolveFile("android/src/main/java/com/sprocky/longwayhome/TrialStore.java"), StandardCharsets.UTF_8);
        require(trialStoreSrc.contains("\"lwh_trial_v1\"")
                        && trialStoreSrc.contains("trialRevision")
                        && !trialStoreSrc.contains("GrantStore")
                        && !trialStoreSrc.contains("Grants.STORE_NAME")
                        && !trialStoreSrc.contains("putStringSet"),
                "TrialStore must stay strictly isolated from GrantStore/lwh_grants_v1 and never mutate commercial grants");

        String mainSrc = Files.readString(
                resolveFile("android/src/main/java/com/sprocky/longwayhome/MainActivity.java"), StandardCharsets.UTF_8);
        require(mainSrc.contains("TrialStore.activateFromCompanion") && mainSrc.contains("Try Trail SUV free for 24h"),
                "MainActivity must expose explicit 24h companion trial activation button");
        System.out.println("PASS TRIAL_LOT gating, TrialStore isolation & MainActivity companion activation");
    }
}
