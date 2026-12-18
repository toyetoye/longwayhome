package com.sprocky.longwayhome.core;

/**
 * Pure-JDK optics and paint-finish calibration profiles ({@code M1} Phase 2):
 * {@code standard | matte | satin | clearcoat} paint responses and
 * {@code halogen | led | amber} headlight emitter &amp; ground-beam profiles.
 */
public final class VehicleOptics {
    public static final class FinishProfile {
        private final String id;
        private final float specularScale;
        private final float shininess;
        private final float clearcoatBoost;

        public FinishProfile(String id, float specularScale, float shininess, float clearcoatBoost) {
            this.id = id;
            this.specularScale = specularScale;
            this.shininess = shininess;
            this.clearcoatBoost = clearcoatBoost;
        }

        public String id() {
            return this.id;
        }

        public float specularScale() {
            return this.specularScale;
        }

        public float shininess() {
            return this.shininess;
        }

        public float clearcoatBoost() {
            return this.clearcoatBoost;
        }
    }

    public static final class OpticsProfile {
        private final String id;
        private final float emissiveR;
        private final float emissiveG;
        private final float emissiveB;
        private final float beamR;
        private final float beamG;
        private final float beamB;
        private final float beamReachM;
        private final float beamSpreadM;

        public OpticsProfile(
                String id,
                float emissiveR,
                float emissiveG,
                float emissiveB,
                float beamR,
                float beamG,
                float beamB,
                float beamReachM,
                float beamSpreadM
        ) {
            this.id = id;
            this.emissiveR = emissiveR;
            this.emissiveG = emissiveG;
            this.emissiveB = emissiveB;
            this.beamR = beamR;
            this.beamG = beamG;
            this.beamB = beamB;
            this.beamReachM = beamReachM;
            this.beamSpreadM = beamSpreadM;
        }

        public String id() {
            return this.id;
        }

        public float emissiveR() {
            return this.emissiveR;
        }

        public float emissiveG() {
            return this.emissiveG;
        }

        public float emissiveB() {
            return this.emissiveB;
        }

        public float beamR() {
            return this.beamR;
        }

        public float beamG() {
            return this.beamG;
        }

        public float beamB() {
            return this.beamB;
        }

        public float beamReachM() {
            return this.beamReachM;
        }

        public float beamSpreadM() {
            return this.beamSpreadM;
        }
    }

    public static final FinishProfile STANDARD = new FinishProfile(Compat.FINISH_STANDARD, 1.0F, 36.0F, 0.0F);
    public static final FinishProfile MATTE = new FinishProfile(Compat.FINISH_MATTE, 0.30F, 12.0F, 0.0F);
    public static final FinishProfile SATIN = new FinishProfile(Compat.FINISH_SATIN, 0.72F, 24.0F, 0.15F);
    public static final FinishProfile CLEARCOAT = new FinishProfile(Compat.FINISH_CLEARCOAT, 1.35F, 64.0F, 0.40F);

    public static final OpticsProfile HALOGEN = new OpticsProfile(
            Compat.OPTICS_HALOGEN, 0.74F, 0.63F, 0.41F, 1.0F, 0.88F, 0.64F, 8.5F, 4.6F);
    public static final OpticsProfile LED = new OpticsProfile(
            Compat.OPTICS_LED, 0.82F, 0.90F, 1.00F, 0.85F, 0.93F, 1.00F, 10.5F, 5.1F);
    public static final OpticsProfile AMBER = new OpticsProfile(
            Compat.OPTICS_AMBER, 0.96F, 0.56F, 0.12F, 1.00F, 0.66F, 0.18F, 9.0F, 4.8F);

    private VehicleOptics() {
    }

    public static FinishProfile forFinish(String rawId) {
        String id = Compat.normalizeFinish(rawId);
        return switch (id) {
            case Compat.FINISH_MATTE -> MATTE;
            case Compat.FINISH_SATIN -> SATIN;
            case Compat.FINISH_CLEARCOAT -> CLEARCOAT;
            default -> STANDARD;
        };
    }

    public static OpticsProfile forOptics(String rawId) {
        String id = Compat.normalizeOptics(rawId);
        return switch (id) {
            case Compat.OPTICS_LED -> LED;
            case Compat.OPTICS_AMBER -> AMBER;
            default -> HALOGEN;
        };
    }

    public static FinishProfile resolveFinish(String rawId, FlagSet flags) {
        if (flags == null || !flags.isEnabled(FlagSet.ATELIER_OPTICS)) {
            return STANDARD;
        }
        return forFinish(rawId);
    }

    public static OpticsProfile resolveOptics(String rawId, FlagSet flags) {
        if (flags == null || !flags.isEnabled(FlagSet.ATELIER_OPTICS)) {
            return HALOGEN;
        }
        return forOptics(rawId);
    }
}
