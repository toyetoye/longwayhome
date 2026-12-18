package com.sprocky.longwayhome.core;

import java.time.LocalDate;

/**
 * Pure-JDK 52-week DST-invariant street flora & tree canopy phenology
 * for Lagos and New York City.
 */
public final class StreetPhenology {
    public static final int WEEKS_PER_YEAR = 52;

    public static final class FloraState {
        private final int weekOfYear;
        private final String seasonName;
        private final float foliageR;
        private final float foliageG;
        private final float foliageB;
        private final float canopyDensity;
        private final float blossomFactor;
        private final float leafDropFactor;

        public FloraState(
                int weekOfYear,
                String seasonName,
                float foliageR,
                float foliageG,
                float foliageB,
                float canopyDensity,
                float blossomFactor,
                float leafDropFactor
        ) {
            this.weekOfYear = Math.max(1, Math.min(WEEKS_PER_YEAR, weekOfYear));
            this.seasonName = seasonName;
            this.foliageR = clamp01(foliageR);
            this.foliageG = clamp01(foliageG);
            this.foliageB = clamp01(foliageB);
            this.canopyDensity = clamp01(canopyDensity);
            this.blossomFactor = clamp01(blossomFactor);
            this.leafDropFactor = clamp01(leafDropFactor);
        }

        public int weekOfYear() {
            return this.weekOfYear;
        }

        public String seasonName() {
            return this.seasonName;
        }

        public float foliageR() {
            return this.foliageR;
        }

        public float foliageG() {
            return this.foliageG;
        }

        public float foliageB() {
            return this.foliageB;
        }

        public float canopyDensity() {
            return this.canopyDensity;
        }

        public float blossomFactor() {
            return this.blossomFactor;
        }

        public float leafDropFactor() {
            return this.leafDropFactor;
        }

        public boolean isFinite() {
            return Float.isFinite(this.foliageR)
                    && Float.isFinite(this.foliageG)
                    && Float.isFinite(this.foliageB)
                    && Float.isFinite(this.canopyDensity)
                    && Float.isFinite(this.blossomFactor)
                    && Float.isFinite(this.leafDropFactor);
        }
    }

    private StreetPhenology() {
    }

    /** DST-invariant 1..52 week index computed strictly from LocalDate day-of-year. */
    public static int weekForDate(LocalDate date) {
        if (date == null) {
            return 1;
        }
        int day = date.getDayOfYear();
        return Math.max(1, Math.min(WEEKS_PER_YEAR, ((day - 1) / 7) + 1));
    }

    public static FloraState forDate(String cityId, LocalDate date) {
        return forWeek(cityId, weekForDate(date));
    }

    public static FloraState forWeek(String cityId, int rawWeek) {
        int week = Math.max(1, Math.min(WEEKS_PER_YEAR, rawWeek));
        if ("nyc".equalsIgnoreCase(cityId)) {
            return nycWeek(week);
        }
        return lagosWeek(week);
    }

    private static FloraState lagosWeek(int week) {
        if (week <= 8 || week >= 48) {
            return new FloraState(week, "harmattan_dry", 0.36F, 0.45F, 0.24F, 0.78F, 0.05F, 0.20F);
        }
        if (week >= 18 && week <= 40) {
            return new FloraState(week, "wet_tropics", 0.16F, 0.52F, 0.22F, 1.00F, 0.12F, 0.04F);
        }
        return new FloraState(week, "coastal_green", 0.23F, 0.50F, 0.24F, 0.90F, 0.18F, 0.08F);
    }

    private static FloraState nycWeek(int week) {
        if (week <= 10 || week >= 49) {
            return new FloraState(week, "winter_dormant", 0.30F, 0.30F, 0.28F, 0.25F, 0.00F, 0.85F);
        }
        if (week >= 14 && week <= 18) {
            float peak = 1.0F - Math.abs(week - 16) / 3.0F;
            return new FloraState(week, "spring_blossom", 0.78F, 0.54F, 0.64F, 0.72F, Math.max(0.25F, peak), 0.10F);
        }
        if (week >= 19 && week <= 36) {
            return new FloraState(week, "summer_canopy", 0.18F, 0.49F, 0.21F, 1.00F, 0.06F, 0.03F);
        }
        if (week >= 37 && week <= 46) {
            float autumnProgress = (week - 36) / 10.0F;
            return new FloraState(
                    week,
                    "autumn_foliage",
                    0.76F,
                    Math.max(0.24F, 0.48F - 0.18F * autumnProgress),
                    0.14F,
                    Math.max(0.35F, 0.92F - 0.52F * autumnProgress),
                    0.00F,
                    Math.min(0.80F, 0.15F + 0.60F * autumnProgress)
            );
        }
        return new FloraState(week, "early_bud", 0.28F, 0.50F, 0.24F, 0.60F, 0.12F, 0.20F);
    }

    private static float clamp01(float v) {
        return Float.isFinite(v) ? Math.max(0.0F, Math.min(1.0F, v)) : 0.0F;
    }
}
