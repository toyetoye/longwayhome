package com.sprocky.longwayhome.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure-JDK planner for NYC signature moments ({@code M5}):
 * - Bounded steam stack billboards ({@code <= 18}, {@code <= 12%} screen coverage)
 * - Sidewalk subway grate warm pools ({@code <= 4}, night/dusk gated)
 * - Stationary brownstone stoop trio ({@code walkingPhase == 0.0F})
 * - Street sweeper explicitly locked off until physical collision verification.
 */
public final class NycMoments {
    public static final int MAX_STEAM_BILLBOARDS = 18;
    public static final float MAX_STEAM_COVERAGE = 0.12F;
    public static final int MAX_GRATE_POOLS = 4;
    public static final float GRATE_NIGHT_THRESHOLD = 0.25F;
    public static final float SIDEWALK_MIN_LATERAL_M = 11.8F;
    public static final float STOOP_LATERAL_M = 14.4F;
    public static final boolean STREET_SWEEPER_ENABLED = false;

    public static final class SteamPuff {
        public final float x;
        public final float y;
        public final float z;
        public final float size;
        public final float alpha;

        public SteamPuff(float x, float y, float z, float size, float alpha) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.size = size;
            this.alpha = alpha;
        }
    }

    public static final class GratePool {
        public final float x;
        public final float y;
        public final float z;
        public final float size;
        public final float strength;

        public GratePool(float x, float y, float z, float size, float strength) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.size = size;
            this.strength = strength;
        }
    }

    public static final class StoopFigure {
        public final float x;
        public final float z;
        public final float yawDeg;
        public final float walkingPhase;

        public StoopFigure(float x, float z, float yawDeg) {
            this.x = x;
            this.z = z;
            this.yawDeg = yawDeg;
            this.walkingPhase = 0.0F;
        }
    }

    private NycMoments() {
    }

    public static float estimateScreenCoverage(List<SteamPuff> puffs) {
        if (puffs == null || puffs.isEmpty()) {
            return 0.0F;
        }
        float sum = 0.0F;
        for (SteamPuff puff : puffs) {
            float area = (puff.size * puff.size) / 900.0F;
            sum += Math.max(0.0F, Math.min(0.015F, area * puff.alpha));
        }
        return Math.min(1.0F, sum);
    }

    public static List<SteamPuff> planSteamPuffs(
            List<JourneySimulation.Chunk> chunks,
            double originZ,
            double timeSeconds,
            FlagSet flags
    ) {
        if (flags == null || !flags.isEnabled(FlagSet.MOMENTS_NYC) || chunks == null || chunks.isEmpty()) {
            return Collections.emptyList();
        }
        List<SteamPuff> raw = new ArrayList<>(MAX_STEAM_BILLBOARDS);
        for (int ci = 0; ci < chunks.size() && raw.size() < MAX_STEAM_BILLBOARDS; ci++) {
            JourneySimulation.Chunk c = chunks.get(ci);
            if (c.terrain == JourneySimulation.Terrain.BRIDGE) {
                continue;
            }
            float baseZ = (float) (c.start - originZ + c.length * 0.45);
            float side = (c.id & 1) == 0 ? 12.2F : -12.2F;
            for (int k = 0; k < 4 && raw.size() < MAX_STEAM_BILLBOARDS; k++) {
                float phase = (float) ((timeSeconds * 0.45 + k * 0.25 + (c.id & 3) * 0.1) % 1.0);
                float y = 0.45F + phase * 3.1F;
                float size = 1.15F + phase * 1.10F;
                float alpha = (1.0F - phase) * 0.32F;
                raw.add(new SteamPuff(side, y, baseZ + (k - 1.5F) * 0.55F, size, alpha));
            }
        }
        // Trim strictly to satisfy both billboard count <= 18 and estimated screen coverage <= 12%.
        while (!raw.isEmpty() && (raw.size() > MAX_STEAM_BILLBOARDS || estimateScreenCoverage(raw) > MAX_STEAM_COVERAGE)) {
            raw.remove(raw.size() - 1);
        }
        return Collections.unmodifiableList(raw);
    }

    public static List<GratePool> planSubwayGrates(
            List<JourneySimulation.Chunk> chunks,
            double originZ,
            float nightFactor,
            FlagSet flags
    ) {
        if (flags == null || !flags.isEnabled(FlagSet.MOMENTS_NYC) || nightFactor < GRATE_NIGHT_THRESHOLD || chunks == null) {
            return Collections.emptyList();
        }
        List<GratePool> pools = new ArrayList<>(MAX_GRATE_POOLS);
        for (int i = 0; i < chunks.size() && pools.size() < MAX_GRATE_POOLS; i++) {
            JourneySimulation.Chunk c = chunks.get(i);
            if (c.terrain == JourneySimulation.Terrain.BRIDGE) {
                continue;
            }
            float z = (float) (c.start - originZ + c.length * 0.38);
            float side = (c.id & 1) == 0 ? 12.1F : -12.1F;
            pools.add(new GratePool(side, 0.04F, z, 3.2F, Math.min(0.65F, nightFactor * 0.72F)));
        }
        return Collections.unmodifiableList(pools);
    }

    public static List<StoopFigure> planStoopTrio(
            JourneySimulation.Chunk chunk,
            double originZ,
            FlagSet flags
    ) {
        if (flags == null || !flags.isEnabled(FlagSet.MOMENTS_NYC) || chunk == null
                || chunk.terrain == JourneySimulation.Terrain.BRIDGE) {
            return Collections.emptyList();
        }
        float zCenter = (float) (chunk.start - originZ + chunk.length * 0.55);
        float side = (chunk.id & 1) == 0 ? STOOP_LATERAL_M : -STOOP_LATERAL_M;
        List<StoopFigure> trio = new ArrayList<>(3);
        trio.add(new StoopFigure(side, zCenter - 0.65F, side > 0 ? -75.0F : 75.0F));
        trio.add(new StoopFigure(side + (side > 0 ? 0.28F : -0.28F), zCenter, side > 0 ? -90.0F : 90.0F));
        trio.add(new StoopFigure(side, zCenter + 0.65F, side > 0 ? -105.0F : 105.0F));
        return Collections.unmodifiableList(trio);
    }

    public static List<MomentPlan> plan(
            List<JourneySimulation.Chunk> chunks,
            float nightFactor,
            FlagSet flags
    ) {
        if (flags == null || !flags.isEnabled(FlagSet.MOMENTS_NYC) || chunks == null || chunks.isEmpty()) {
            return Collections.emptyList();
        }
        List<MomentPlan> out = new ArrayList<>();
        JourneySimulation.Chunk heroChunk = chunks.get(chunks.size() / 2);
        if (heroChunk.terrain != JourneySimulation.Terrain.BRIDGE) {
            out.add(new MomentPlan(
                    "nyc_stoop_trio_" + heroChunk.id,
                    "nyc",
                    heroChunk.id,
                    heroChunk.length * 0.55,
                    heroChunk.start + heroChunk.length * 0.55,
                    MomentPlan.Layer.NARRATIVE,
                    MomentPlan.Kind.NYC_STOOP_TRIO,
                    70,
                    -1,
                    "",
                    false
            ));
        }
        for (int i = 0; i < chunks.size() && i < 2; i++) {
            JourneySimulation.Chunk c = chunks.get(i);
            if (c.terrain == JourneySimulation.Terrain.BRIDGE) {
                continue;
            }
            out.add(new MomentPlan(
                    "nyc_steam_" + c.id,
                    "nyc",
                    c.id,
                    c.length * 0.45,
                    c.start + c.length * 0.45,
                    MomentPlan.Layer.AMBIENT,
                    MomentPlan.Kind.NYC_STEAM_VENT,
                    55 - i,
                    -1,
                    "",
                    false
            ));
            if (nightFactor >= GRATE_NIGHT_THRESHOLD) {
                out.add(new MomentPlan(
                        "nyc_grate_" + c.id,
                        "nyc",
                        c.id,
                        c.length * 0.38,
                        c.start + c.length * 0.38,
                        MomentPlan.Layer.AMBIENT,
                        MomentPlan.Kind.NYC_SUBWAY_GRATE,
                        45 - i,
                        -1,
                        "",
                        false
                ));
            }
        }
        return Collections.unmodifiableList(out);
    }
}
