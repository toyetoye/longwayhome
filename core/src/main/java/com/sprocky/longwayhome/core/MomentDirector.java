package com.sprocky.longwayhome.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure-JDK coordinator lifting the existing procedural roadside event chooser and
 * planning visible city moments across Lagos and NYC before passing candidates through
 * {@link MomentArbiter}.
 */
public final class MomentDirector {
    public static final int[] EVENT_HOSTS = new int[]{1, 10, 3, 14, 9, 2, 11};
    public static final int LEGACY_EVENTS = 6;
    private static final String[] LEGACY_BUBBLES = {"party", "match", "work", "hawk", "deal", "fun"};
    private static final MomentPlan.Kind[] LEGACY_KINDS = {
            MomentPlan.Kind.LEGACY_PARTY,
            MomentPlan.Kind.LEGACY_MATCH,
            MomentPlan.Kind.LEGACY_ROADWORKS,
            MomentPlan.Kind.LEGACY_FAIR,
            MomentPlan.Kind.LEGACY_CARLOT,
            MomentPlan.Kind.LEGACY_FUNFAIR
    };

    public static int legacyEventTurn(int chunkId, long visit, long seed) {
        int lap = Math.floorMod(chunkId, JourneySimulation.EXPRESSWAY_LAP);
        int first = (int) Math.floorMod(visit + seed, (long) EVENT_HOSTS.length);
        return lap == EVENT_HOSTS[first] ? 0 : (lap == EVENT_HOSTS[(first + 3) % EVENT_HOSTS.length] ? 1 : -1);
    }

    public static int legacyEventKind(int chunkId, long visit, long seed, int forcedEvent) {
        if (forcedEvent >= 0) {
            return forcedEvent % LEGACY_EVENTS;
        }
        int turn = legacyEventTurn(chunkId, visit, seed);
        return (int) Math.floorMod(visit * 5L + seed + (long) Math.max(0, turn) * 3L, (long) LEGACY_EVENTS);
    }

    public static String legacyBubbleTag(int kind) {
        int idx = Math.floorMod(kind, LEGACY_BUBBLES.length);
        return LEGACY_BUBBLES[idx];
    }

    public static MomentPlan.Kind legacyKindForIndex(int kind) {
        int idx = Math.floorMod(kind, LEGACY_KINDS.length);
        return LEGACY_KINDS[idx];
    }

    public List<MomentPlan> planVisible(
            String cityId,
            boolean packBacked,
            long profileSeed,
            int forcedEvent,
            List<JourneySimulation.Chunk> chunks,
            float timeHours,
            float nightFactor,
            int batteryPct,
            boolean charging,
            boolean upNepaActive,
            boolean maiSuyaEnabled,
            FlagSet flags
    ) {
        List<MomentPlan> candidates = new ArrayList<>();
        if (!packBacked && chunks != null) {
            for (JourneySimulation.Chunk c : chunks) {
                int visit = Math.max(0, c.id >= 0 ? c.id / JourneySimulation.EXPRESSWAY_LAP : 0);
                int turn = legacyEventTurn(c.id, visit, profileSeed);
                if (turn >= 0) {
                    int kindIdx = legacyEventKind(c.id, visit, profileSeed, forcedEvent);
                    double localZ = c.length * 0.5;
                    candidates.add(new MomentPlan(
                            "legacy_" + c.id,
                            cityId,
                            c.id,
                            localZ,
                            c.start + localZ,
                            MomentPlan.Layer.NARRATIVE,
                            legacyKindForIndex(kindIdx),
                            40 - Math.min(20, Math.abs(c.id)),
                            kindIdx,
                            legacyBubbleTag(kindIdx),
                            false
                    ));
                }
            }
        }
        if ("lagos".equals(cityId)) {
            candidates.addAll(LagosMoments.plan(chunks, timeHours, batteryPct, charging, upNepaActive, maiSuyaEnabled, flags));
        } else if ("nyc".equals(cityId)) {
            candidates.addAll(NycMoments.plan(chunks, nightFactor, flags));
        }
        return MomentArbiter.arbitrate(candidates, MomentArbiter.DEFAULT_MAX_AMBIENT);
    }

    public static boolean lotHasEligibleTrialPrompt(Grants grants, Trial trial, long nowEpochMs, FlagSet flags) {
        if (flags == null || !flags.isEnabled(FlagSet.TRIAL_LOT) || grants == null || grants.hasPro()) {
            return false;
        }
        return trial == null || !trial.isActive(nowEpochMs);
    }
}
