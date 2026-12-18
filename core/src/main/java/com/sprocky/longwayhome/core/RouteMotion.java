package com.sprocky.longwayhome.core;

/**
 * Pure-JDK authoritative mapping between legacy logical road coordinates and
 * physical route-space metric lateral coordinates (metres right/left of road centerline).
 *
 * <p>Preserves exact IEEE-754 parity with legacy {@code expresswayX} / {@code expresswaySlope}
 * piecewise knots while preventing accidental double-warping via {@link MetricX}.
 */
public final class RouteMotion {
    public static final double LOGICAL_KNOT_INNER = 2.6;
    public static final double METRIC_KNOT_INNER = 5.95;
    public static final double SLOPE_INNER = 2.2884615384615383;

    public static final double LOGICAL_KNOT_EDGE = 6.0;
    public static final double METRIC_KNOT_EDGE = 11.3;
    public static final double SLOPE_OUTER = 1.5735294117647058;

    public static final double METRIC_SHIFT_BEYOND_EDGE = 5.3;

    public static final double LOGICAL_LANE_INNER = 1.04;
    public static final double LOGICAL_LANE_MIDDLE = 2.6;
    public static final double LOGICAL_LANE_OUTER = 4.87;

    public static final double METRIC_LANE_INNER = 2.38;
    public static final double METRIC_LANE_MIDDLE = 5.95;
    public static final double METRIC_LANE_OUTER = 9.521911764705882;
    public static final double METRIC_LANE_MIDPOINT = 4.165;

    public static final double METRIC_ROAD_EDGE = 11.3;
    public static final double METRIC_KERB_BAY = 12.9;
    public static final double METRIC_FORECOURT = 20.8;

    private RouteMotion() {
    }

    /**
     * Compile-time tagged lateral position in true route-space metres.
     * Prevents accidentally applying {@link #toMetricX(double, boolean)} twice.
     */
    public static final class MetricX {
        private final double meters;

        private MetricX(double meters) {
            if (!Double.isFinite(meters)) {
                throw new IllegalArgumentException("Metric lateral coordinate must be finite: " + meters);
            }
            this.meters = meters;
        }

        public static MetricX ofMeters(double meters) {
            return new MetricX(meters);
        }

        public static MetricX fromLogical(double logicalX, boolean expressway) {
            return new MetricX(toMetricX(logicalX, expressway));
        }

        public double meters() {
            return this.meters;
        }

        public double toLogical(boolean expressway) {
            return toLogicalX(this.meters, expressway);
        }

        @Override
        public String toString() {
            return "MetricX(" + this.meters + "m)";
        }
    }

    public static double toMetricX(double logicalX, boolean expressway) {
        if (!expressway) {
            return logicalX;
        }
        double a = Math.abs(logicalX);
        double r = a <= LOGICAL_KNOT_INNER
                ? a * SLOPE_INNER
                : (a <= LOGICAL_KNOT_EDGE
                ? METRIC_KNOT_INNER + (a - LOGICAL_KNOT_INNER) * SLOPE_OUTER
                : a + METRIC_SHIFT_BEYOND_EDGE);
        return logicalX < 0.0 ? -r : r;
    }

    public static double toLogicalX(double metricX, boolean expressway) {
        if (!expressway) {
            return metricX;
        }
        double a = Math.abs(metricX);
        double r = a <= METRIC_KNOT_INNER
                ? a / SLOPE_INNER
                : (a <= METRIC_KNOT_EDGE
                ? LOGICAL_KNOT_INNER + (a - METRIC_KNOT_INNER) / SLOPE_OUTER
                : a - METRIC_SHIFT_BEYOND_EDGE);
        return metricX < 0.0 ? -r : r;
    }

    public static double metricSlope(double logicalX, boolean expressway) {
        if (!expressway) {
            return 1.0;
        }
        double a = Math.abs(logicalX);
        return a <= LOGICAL_KNOT_INNER ? SLOPE_INNER : (a <= LOGICAL_KNOT_EDGE ? SLOPE_OUTER : 1.0);
    }

    public static double metricVelocity(double logicalX, double logicalVelocity, boolean expressway) {
        return logicalVelocity * metricSlope(logicalX, expressway);
    }

    public static double laneCenterLogical(int laneIndex, boolean expressway) {
        if (!expressway) {
            return LOGICAL_LANE_MIDDLE;
        }
        switch (laneIndex) {
            case 0:
                return LOGICAL_LANE_INNER;
            case 1:
                return LOGICAL_LANE_MIDDLE;
            case 2:
                return LOGICAL_LANE_OUTER;
            default:
                throw new IllegalArgumentException("Invalid lane index: " + laneIndex);
        }
    }

    public static double laneCenterMetric(int laneIndex, boolean expressway) {
        return toMetricX(laneCenterLogical(laneIndex, expressway), expressway);
    }

    public static double metricClearance(double metricA, double halfWidthA, double metricB, double halfWidthB) {
        return Math.abs(metricA - metricB) - (halfWidthA + halfWidthB);
    }

    public static boolean metricIntervalsOverlap(
            double metricA,
            double halfWidthA,
            double metricB,
            double halfWidthB,
            double margin
    ) {
        return metricClearance(metricA, halfWidthA, metricB, halfWidthB) < margin;
    }

    public static boolean sweptIntervalsOverlap(
            double minA,
            double maxA,
            double minB,
            double maxB,
            double margin
    ) {
        return minA < maxB + margin && minB < maxA + margin;
    }

    /**
     * Evaluates a C2 minimum-jerk quintic transition in metric metres.
     * {@code out[0] = pos(m)}, {@code out[1] = vel(m/s)}, {@code out[2] = acc(m/s^2)}.
     */
    public static void evalQuintic(
            double fromMetric,
            double toMetric,
            double duration,
            double elapsed,
            double[] out
    ) {
        double dur = Math.max(1.0e-6, duration);
        double u = Math.max(0.0, Math.min(1.0, elapsed / dur));
        double u2 = u * u;
        double u3 = u2 * u;
        double om = 1.0 - u;
        double delta = toMetric - fromMetric;

        double h = u3 * (10.0 + u * (-15.0 + 6.0 * u));
        double dh = 30.0 * u2 * om * om;
        double d2h = 60.0 * u * om * (1.0 - 2.0 * u);

        out[0] = fromMetric + delta * h;
        out[1] = (u <= 0.0 || u >= 1.0) ? 0.0 : (delta * dh / dur);
        out[2] = (u <= 0.0 || u >= 1.0) ? 0.0 : (delta * d2h / (dur * dur));
    }

    public static double trajectoryYawDeg(double metricLatVel, double longSpeed, double maxYawDeg) {
        if (!Double.isFinite(metricLatVel) || !Double.isFinite(longSpeed) || longSpeed <= 0.1) {
            return 0.0;
        }
        double deg = Math.toDegrees(Math.atan2(metricLatVel, longSpeed));
        double cap = Math.abs(maxYawDeg);
        return Math.max(-cap, Math.min(cap, deg));
    }

    public static double cornerSpeedLimit(double maxAbsCurvature, double maxLateralAccelMps2, double cruiseCap) {
        if (!Double.isFinite(maxAbsCurvature) || maxAbsCurvature <= 1.0e-6) {
            return cruiseCap;
        }
        double raw = Math.sqrt(Math.max(0.1, maxLateralAccelMps2) / maxAbsCurvature);
        return Math.min(cruiseCap, raw);
    }
}
