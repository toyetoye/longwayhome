package com.sprocky.longwayhome.core;

/**
 * Pure-JDK distance-driven 2-bone pedestrian gait solver and singularity-free
 * orthonormal 3D limb basis builder.
 *
 * <p>Stance foot travel sweeps linearly opposite body displacement across the
 * stride so world-space stance foot drift stays within sub-millimetre tolerance
 * and limb orientations never flip at vertical {@code (0, -1, 0)}.
 */
public final class GaitPose {
    public static final double STRIDE_LENGTH_M = 1.20;
    public static final double STEP_LENGTH_M = 0.60;
    public static final double HALF_STEP_M = 0.30;
    public static final double PHASE_PER_METER = (2.0 * Math.PI) / STRIDE_LENGTH_M;
    public static final double SWING_LIFT_M = 0.09;
    private static final double TWO_PI = Math.PI * 2.0;

    public double hipY;
    public final double[] kneeY = new double[2];
    public final double[] kneeZ = new double[2];
    public final double[] footY = new double[2];
    public final double[] footZ = new double[2];
    public final boolean[] stance = new boolean[2];

    /**
     * Builds a singularity-free right-handed orthonormal basis {@code [X, Y, Z]}
     * in {@code out3x3} (columns at {@code [0..2], [3..5], [6..8]}) where column {@code Y}
     * points along {@code (dx, dy, dz)}. Zero heap allocations.
     */
    public static boolean buildLimbBasis(float dx, float dy, float dz, float[] out3x3) {
        double lenSq = (double) dx * dx + (double) dy * dy + (double) dz * dz;
        if (!(lenSq > 1.0e-8)) {
            return false;
        }
        double invLen = 1.0 / Math.sqrt(lenSq);
        double yx = dx * invLen;
        double yy = dy * invLen;
        double yz = dz * invLen;

        // Keep reference fixed on +X across all sagittal/vertical orientations including (0, -1, 0)
        double rx;
        double ry = 0.0;
        double rz;
        if (Math.abs(yx) < 0.9) {
            rx = 1.0;
            rz = 0.0;
        } else {
            rx = 0.0;
            rz = 1.0;
        }

        // Z = normalize(ref x Y)
        double zx = ry * yz - rz * yy;
        double zy = rz * yx - rx * yz;
        double zz = rx * yy - ry * yx;
        double zLen = Math.sqrt(zx * zx + zy * zy + zz * zz);
        if (!(zLen > 1.0e-8)) {
            return false;
        }
        double invZ = 1.0 / zLen;
        zx *= invZ;
        zy *= invZ;
        zz *= invZ;

        // X = Y x Z (right-handed, unit length)
        double xx = yy * zz - yz * zy;
        double xy = yz * zx - yx * zz;
        double xz = yx * zy - yy * zx;

        out3x3[0] = (float) xx;
        out3x3[1] = (float) xy;
        out3x3[2] = (float) xz;
        out3x3[3] = (float) yx;
        out3x3[4] = (float) yy;
        out3x3[5] = (float) yz;
        out3x3[6] = (float) zx;
        out3x3[7] = (float) zy;
        out3x3[8] = (float) zz;
        return true;
    }

    /**
     * Evaluates hip, knees, feet, and stance contact flags in local walker metres
     * (+Z forward, +Y up) for gait cycle {@code phaseRad}. Zero heap allocations.
     */
    public void evaluate(double phaseRad, double motion01, double thighLen, double shinLen) {
        double motion = clamp(motion01, 0.0, 1.0);
        double wrapped = phaseRad % TWO_PI;
        if (wrapped < 0.0) {
            wrapped += TWO_PI;
        }
        double u = wrapped / TWO_PI;

        double maxReach = Math.max(0.1, thighLen + shinLen - 0.008);
        double halfStep = HALF_STEP_M * motion;
        double maxHip = Math.sqrt(Math.max(0.04, maxReach * maxReach - halfStep * halfStep));
        double bob = 0.025 * motion * Math.abs(Math.sin(u * TWO_PI));
        this.hipY = Math.min(maxReach - 0.004, maxHip - 0.015 * motion + bob);

        double minReach = Math.abs(thighLen - shinLen) + 0.008;
        for (int k = 0; k < 2; k++) {
            double phi = u + 0.5 * k;
            if (phi >= 1.0) {
                phi -= 1.0;
            }
            if (phi <= 0.5) {
                this.stance[k] = true;
                this.footY[k] = 0.0;
                this.footZ[k] = (HALF_STEP_M - STEP_LENGTH_M * (phi * 2.0)) * motion;
            } else {
                this.stance[k] = false;
                double w = (phi - 0.5) * 2.0;
                double quintic = w * w * w * (10.0 + w * (-15.0 + 6.0 * w));
                this.footZ[k] = (-HALF_STEP_M + STEP_LENGTH_M * quintic) * motion;
                this.footY[k] = SWING_LIFT_M * Math.sin(Math.PI * w) * motion;
            }

            double dy = this.footY[k] - this.hipY;
            double dz = this.footZ[k];
            double rawDist = Math.hypot(dy, dz);
            double d = clamp(rawDist, minReach, maxReach - 0.001);
            double uy = dy / d;
            double uz = dz / d;
            double a = (thighLen * thighLen - shinLen * shinLen + d * d) / (2.0 * d);
            double h = Math.sqrt(Math.max(0.0, thighLen * thighLen - a * a));
            // Forward-bending knee normal: (py = uz, pz = -uy) where -uy > 0 points +Z
            this.kneeY[k] = this.hipY + a * uy + h * uz;
            this.kneeZ[k] = a * uz - h * uy;
        }
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
