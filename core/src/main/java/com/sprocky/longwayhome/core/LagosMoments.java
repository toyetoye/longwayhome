package com.sprocky.longwayhome.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure-JDK planner for Lagos signature cultural moments ({@code M4}):
 * - Slow-traffic hawker elevation with swept-envelope lateral safety clearance ({@code >= 0.75 m})
 * - {@code Up NEPA!} low-battery blackout -> charging restoration cheer ({@code 0} extra draws)
 * - Late-night {@code Mai Suya} corner stand gated by its own independent toggle.
 */
public final class LagosMoments {
    public static final String MAI_SUYA_PROPERTY = "journey.moments.lagos.maiSuya";
    public static final double HAWKER_MIN_CLEARANCE_M = 0.75;
    public static final double HAWKER_MAX_TRAFFIC_SPEED_MPS = 4.5;
    public static final int UP_NEPA_TRIGGER_BATTERY_PCT = 15;
    public static final int UP_NEPA_RESET_BATTERY_PCT = 25;
    public static final float UP_NEPA_OUTAGE_EMISSIVE_SCALE = 0.15F;
    public static final float UP_NEPA_CHEER_DURATION_S = 4.0F;

    private LagosMoments() {
    }

    public static boolean isMaiSuyaWindow(float timeHours) {
        return timeHours >= 20.0F || timeHours < 5.0F;
    }

    public static boolean isMaiSuyaEnabled(FlagSet flags, boolean maiSuyaFlag) {
        return flags != null && flags.isEnabled(FlagSet.MOMENTS_LAGOS) && maiSuyaFlag;
    }

    public static boolean canHawkerApproach(double trafficSpeedMps) {
        return Double.isFinite(trafficSpeedMps)
                && trafficSpeedMps >= 0.0
                && trafficSpeedMps <= HAWKER_MAX_TRAFFIC_SPEED_MPS;
    }

    /**
     * Computes a metric roadside lateral offset guaranteed to keep at least
     * {@link #HAWKER_MIN_CLEARANCE_M} ({@code 0.75 m}) clear of a vehicle's swept body half-width.
     */
    public static double hawkerSafeLateralMeters(double vehicleMetricLateralM, double vehicleWidthM, boolean rightSide) {
        double halfWidth = Math.max(0.9, Math.abs(vehicleWidthM) * 0.5);
        double offset = halfWidth + HAWKER_MIN_CLEARANCE_M;
        double candidate = rightSide ? vehicleMetricLateralM + offset : vehicleMetricLateralM - offset;
        // Clamp onto kerb/shoulder margin so hawkers never clip outward off sidewalks.
        if (candidate > 0.0) {
            return Math.min(13.8, candidate);
        }
        return Math.max(-13.8, candidate);
    }

    public static final class UpNepaStateMachine {
        public enum Phase {
            IDLE,
            BLACKOUT,
            RESTORED_CHEER
        }

        private Phase phase = Phase.IDLE;
        private boolean triggeredThisCycle;
        private float cheerRemainingS;

        public Phase phase() {
            return this.phase;
        }

        public float windowEmissiveScale() {
            return this.phase == Phase.BLACKOUT ? UP_NEPA_OUTAGE_EMISSIVE_SCALE : 1.0F;
        }

        public int extraDrawCalls() {
            return 0;
        }

        public boolean cheerBubbleActive() {
            return this.phase == Phase.RESTORED_CHEER && this.cheerRemainingS > 0.0F;
        }

        public void resetCycle() {
            this.phase = Phase.IDLE;
            this.triggeredThisCycle = false;
            this.cheerRemainingS = 0.0F;
        }

        public void update(boolean enabled, boolean optOut, int batteryPct, boolean charging, float dt) {
            if (!enabled || optOut) {
                resetCycle();
                return;
            }
            if (batteryPct >= UP_NEPA_RESET_BATTERY_PCT && !charging && this.phase == Phase.IDLE) {
                this.triggeredThisCycle = false;
            }
            switch (this.phase) {
                case IDLE:
                    if (!this.triggeredThisCycle && !charging && batteryPct <= UP_NEPA_TRIGGER_BATTERY_PCT) {
                        this.phase = Phase.BLACKOUT;
                        this.triggeredThisCycle = true;
                        this.cheerRemainingS = 0.0F;
                    }
                    break;
                case BLACKOUT:
                    if (charging) {
                        this.phase = Phase.RESTORED_CHEER;
                        this.cheerRemainingS = UP_NEPA_CHEER_DURATION_S;
                    }
                    break;
                case RESTORED_CHEER:
                    this.cheerRemainingS = Math.max(0.0F, this.cheerRemainingS - Math.max(0.0F, dt));
                    if (this.cheerRemainingS <= 0.0F) {
                        this.phase = Phase.IDLE;
                        if (batteryPct >= UP_NEPA_RESET_BATTERY_PCT) {
                            this.triggeredThisCycle = false;
                        }
                    }
                    break;
            }
        }
    }

    public static List<MomentPlan> plan(
            List<JourneySimulation.Chunk> chunks,
            float timeHours,
            int batteryPct,
            boolean charging,
            boolean upNepaActive,
            boolean maiSuyaEnabled,
            FlagSet flags
    ) {
        if (flags == null || !flags.isEnabled(FlagSet.MOMENTS_LAGOS) || chunks == null || chunks.isEmpty()) {
            return Collections.emptyList();
        }
        List<MomentPlan> out = new ArrayList<>();
        JourneySimulation.Chunk anchor = chunks.get(chunks.size() / 2);
        if (upNepaActive || (!charging && batteryPct <= UP_NEPA_TRIGGER_BATTERY_PCT)) {
            out.add(new MomentPlan(
                    "lagos_up_nepa_" + anchor.id,
                    "lagos",
                    anchor.id,
                    anchor.length * 0.5,
                    anchor.start + anchor.length * 0.5,
                    MomentPlan.Layer.NARRATIVE,
                    MomentPlan.Kind.LAGOS_UP_NEPA,
                    100,
                    -1,
                    "up_nepa",
                    false
            ));
        } else if (isMaiSuyaEnabled(flags, maiSuyaEnabled) && isMaiSuyaWindow(timeHours)) {
            out.add(new MomentPlan(
                    "lagos_mai_suya_" + anchor.id,
                    "lagos",
                    anchor.id,
                    anchor.length * 0.45,
                    anchor.start + anchor.length * 0.45,
                    MomentPlan.Layer.NARRATIVE,
                    MomentPlan.Kind.LAGOS_MAI_SUYA,
                    80,
                    -1,
                    "mai_suya",
                    false
            ));
        }
        for (int i = 0; i < chunks.size() && i < 2; i++) {
            JourneySimulation.Chunk c = chunks.get(i);
            out.add(new MomentPlan(
                    "lagos_hawker_" + c.id,
                    "lagos",
                    c.id,
                    c.length * 0.4,
                    c.start + c.length * 0.4,
                    MomentPlan.Layer.AMBIENT,
                    MomentPlan.Kind.LAGOS_HAWKER,
                    50 - i,
                    -1,
                    "hawk",
                    false
            ));
        }
        return Collections.unmodifiableList(out);
    }
}
