package com.sprocky.longwayhome.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Pure-JDK global visible-chunk arbiter enforcing:
 * 1) At most one {@link MomentPlan.Layer#NARRATIVE} moment active across all visible chunks.
 * 2) Bounded {@link MomentPlan.Layer#AMBIENT} accents ({@link #DEFAULT_MAX_AMBIENT}).
 * 3) Zero external hero-stop mutations ({@link MomentPlan#mutatesHeroStop()} candidates rejected).
 */
public final class MomentArbiter {
    public static final int DEFAULT_MAX_AMBIENT = 3;

    private static final Comparator<MomentPlan> BY_PRIORITY_THEN_CHUNK = (a, b) -> {
        int cmp = Integer.compare(b.priority(), a.priority());
        if (cmp != 0) {
            return cmp;
        }
        cmp = Integer.compare(a.chunkId(), b.chunkId());
        return cmp != 0 ? cmp : a.id().compareTo(b.id());
    };

    private MomentArbiter() {
    }

    public static List<MomentPlan> arbitrate(List<MomentPlan> candidates, int maxAmbient) {
        if (candidates == null || candidates.isEmpty()) {
            return Collections.emptyList();
        }
        MomentPlan bestNarrative = null;
        List<MomentPlan> ambientPool = new ArrayList<>();
        for (MomentPlan candidate : candidates) {
            if (candidate == null || candidate.mutatesHeroStop()) {
                continue;
            }
            if (candidate.layer() == MomentPlan.Layer.NARRATIVE) {
                if (bestNarrative == null || BY_PRIORITY_THEN_CHUNK.compare(candidate, bestNarrative) < 0) {
                    bestNarrative = candidate;
                }
            } else {
                ambientPool.add(candidate);
            }
        }
        ambientPool.sort(BY_PRIORITY_THEN_CHUNK);
        int ambientLimit = Math.max(0, maxAmbient);
        List<MomentPlan> resolved = new ArrayList<>(1 + Math.min(ambientLimit, ambientPool.size()));
        if (bestNarrative != null) {
            resolved.add(bestNarrative);
        }
        for (int i = 0; i < ambientPool.size() && i < ambientLimit; i++) {
            resolved.add(ambientPool.get(i));
        }
        return Collections.unmodifiableList(resolved);
    }
}
