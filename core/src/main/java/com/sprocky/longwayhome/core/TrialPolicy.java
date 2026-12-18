package com.sprocky.longwayhome.core;

/**
 * Pure-JDK policy for 24-hour model trials ({@code Claude-11} / The Lot Knows):
 * monotonic high-water-mark expiry immune to device clock rollback, explicit
 * companion activation without mutating commercial {@link Grants}, and safe
 * boundary revert back to the entitled starter model.
 */
public final class TrialPolicy {
    public static final long TRIAL_DURATION_MS = 24L * 60L * 60L * 1000L;

    public static final class Evaluation {
        private final Trial updatedTrial;
        private final boolean active;
        private final boolean revertRequired;

        public Evaluation(Trial updatedTrial, boolean active, boolean revertRequired) {
            this.updatedTrial = updatedTrial == null ? Trial.NONE : updatedTrial;
            this.active = active;
            this.revertRequired = revertRequired;
        }

        public Trial updatedTrial() {
            return this.updatedTrial;
        }

        public boolean active() {
            return this.active;
        }

        public boolean revertRequired() {
            return this.revertRequired;
        }
    }

    private TrialPolicy() {
    }

    public static boolean isEligibleModel(int carModel) {
        return carModel == 1 || carModel == 2 || carModel == 3 || carModel == 9;
    }

    public static Trial startTrial(int carModel, long nowEpochMs, Grants grants) {
        if (!isEligibleModel(carModel) || nowEpochMs <= 0L) {
            return Trial.NONE;
        }
        if (grants != null && grants.hasPro()) {
            return Trial.NONE;
        }
        return new Trial(carModel, nowEpochMs, nowEpochMs + TRIAL_DURATION_MS, nowEpochMs);
    }

    public static Evaluation evaluate(Trial trial, long nowEpochMs) {
        if (trial == null || trial.carModel() < 0) {
            return new Evaluation(Trial.NONE, false, false);
        }
        long clampedNow = Math.max(0L, nowEpochMs);
        Trial advanced = trial.advanceHighWater(clampedNow);
        boolean active = advanced.isActive(clampedNow);
        return new Evaluation(advanced, active, !active);
    }

    public static boolean canSwapModelSafely(boolean stoppedOrWaiting, boolean atChunkBoundary) {
        return stoppedOrWaiting || atChunkBoundary;
    }

    public static int safeEffectiveCarModel(
            int requestedModel,
            Grants grants,
            Trial trial,
            long nowEpochMs,
            boolean safeBoundary
    ) {
        if (Entitlements.isCarAllowed(requestedModel, grants, nowEpochMs)) {
            return requestedModel;
        }
        Evaluation eval = evaluate(trial, nowEpochMs);
        if (eval.active() && eval.updatedTrial().carModel() == requestedModel) {
            return requestedModel;
        }
        return safeBoundary ? 0 : 0;
    }
}
