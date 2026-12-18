package com.sprocky.longwayhome.core;

/**
 * Pure-JDK sprung vehicle body suspension response (pitch, roll, heave).
 * Wheels remain unsprung on the road surface ({@link #axleContactOffsetM()} == 0.0)
 * while the sprung chassis tilts gently under braking, acceleration, cornering,
 * and road undulation without unbounded oscillation or overshoot.
 */
public final class BodyResponse {
    public static final double MAX_PITCH_DEG = 2.8;
    public static final double MAX_ROLL_DEG = 3.6;
    public static final double MAX_HEAVE_M = 0.020;
    public static final double MAX_STEP_S = 0.05;

    public enum Profile {
        SEDAN(0.45, 0.55, 9.5, 0.80, 0.010),
        SUV(0.55, 0.68, 8.5, 0.78, 0.012),
        HEAVY(0.62, 0.76, 7.2, 0.82, 0.014),
        LIGHT(0.35, 0.45, 11.0, 0.84, 0.008);

        public final double pitchGainDegPerMps2;
        public final double rollGainDegPerMps2;
        public final double omegaRadPerSec;
        public final double dampingRatio;
        public final double heaveAmpM;

        Profile(
                double pitchGainDegPerMps2,
                double rollGainDegPerMps2,
                double omegaRadPerSec,
                double dampingRatio,
                double heaveAmpM
        ) {
            this.pitchGainDegPerMps2 = pitchGainDegPerMps2;
            this.rollGainDegPerMps2 = rollGainDegPerMps2;
            this.omegaRadPerSec = omegaRadPerSec;
            this.dampingRatio = dampingRatio;
            this.heaveAmpM = heaveAmpM;
        }

        public static Profile forModel(int modelIndex) {
            switch (modelIndex) {
                case TrafficSimulation.DANFO:
                case TrafficSimulation.VAN:
                case 2: // trail SUV
                    return SUV;
                case TrafficSimulation.BUS:
                case TrafficSimulation.LORRY:
                case TrafficSimulation.BOX_TRUCK:
                    return HEAVY;
                case TrafficSimulation.KEKE:
                case TrafficSimulation.RIDER:
                    return LIGHT;
                default:
                    return SEDAN;
            }
        }
    }

    public static final class State {
        private double pitchDeg;
        private double pitchVelDeg;
        private double rollDeg;
        private double rollVelDeg;
        private double heaveM;

        public void reset() {
            this.pitchDeg = 0.0;
            this.pitchVelDeg = 0.0;
            this.rollDeg = 0.0;
            this.rollVelDeg = 0.0;
            this.heaveM = 0.0;
        }

        public void step(
                double dt,
                double longAccelMps2,
                double lateralAccelMps2,
                double speedMps,
                double distanceM,
                Profile profile
        ) {
            if (!Double.isFinite(dt) || !(dt > 0.0)) {
                return;
            }
            Profile p = profile == null ? Profile.SEDAN : profile;
            double safeLong = Double.isFinite(longAccelMps2) ? clamp(longAccelMps2, -8.0, 6.0) : 0.0;
            double safeLat = Double.isFinite(lateralAccelMps2) ? clamp(lateralAccelMps2, -7.0, 7.0) : 0.0;
            double safeSpeed = Double.isFinite(speedMps) ? speedMps : 0.0;
            double safeDist = Double.isFinite(distanceM) ? distanceM : 0.0;

            double targetPitch = clamp(-safeLong * p.pitchGainDegPerMps2, -MAX_PITCH_DEG, MAX_PITCH_DEG);
            double targetRoll = clamp(safeLat * p.rollGainDegPerMps2, -MAX_ROLL_DEG, MAX_ROLL_DEG);

            double omega = p.omegaRadPerSec;
            double omegaSq = omega * omega;
            double twoZetaOmega = 2.0 * p.dampingRatio * omega;

            double remaining = Math.min(dt, 1.0);
            int steps = Math.max(1, (int) Math.ceil(remaining / MAX_STEP_S));
            double h = remaining / steps;
            for (int i = 0; i < steps; i++) {
                double pAcc = omegaSq * (targetPitch - this.pitchDeg) - twoZetaOmega * this.pitchVelDeg;
                this.pitchVelDeg += pAcc * h;
                this.pitchDeg += this.pitchVelDeg * h;

                double rAcc = omegaSq * (targetRoll - this.rollDeg) - twoZetaOmega * this.rollVelDeg;
                this.rollVelDeg += rAcc * h;
                this.rollDeg += this.rollVelDeg * h;
            }

            if (this.pitchDeg > MAX_PITCH_DEG) {
                this.pitchDeg = MAX_PITCH_DEG;
                if (this.pitchVelDeg > 0.0) {
                    this.pitchVelDeg = 0.0;
                }
            } else if (this.pitchDeg < -MAX_PITCH_DEG) {
                this.pitchDeg = -MAX_PITCH_DEG;
                if (this.pitchVelDeg < 0.0) {
                    this.pitchVelDeg = 0.0;
                }
            }

            if (this.rollDeg > MAX_ROLL_DEG) {
                this.rollDeg = MAX_ROLL_DEG;
                if (this.rollVelDeg > 0.0) {
                    this.rollVelDeg = 0.0;
                }
            } else if (this.rollDeg < -MAX_ROLL_DEG) {
                this.rollDeg = -MAX_ROLL_DEG;
                if (this.rollVelDeg < 0.0) {
                    this.rollVelDeg = 0.0;
                }
            }

            double speedScale = clamp(Math.abs(safeSpeed) / 8.0, 0.0, 1.0);
            this.heaveM = clamp(Math.sin(safeDist * 2.7) * p.heaveAmpM * speedScale, -MAX_HEAVE_M, MAX_HEAVE_M);
        }

        public double pitchDeg() {
            return this.pitchDeg;
        }

        public double rollDeg() {
            return this.rollDeg;
        }

        public double heaveM() {
            return this.heaveM;
        }
    }

    public static double axleContactOffsetM() {
        return 0.0;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private BodyResponse() {
    }
}
