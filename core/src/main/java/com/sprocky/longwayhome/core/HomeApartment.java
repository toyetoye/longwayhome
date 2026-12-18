package com.sprocky.longwayhome.core;

import java.util.Map;

/**
 * Pure-JDK verified residential corner-apartment anchor ({@code M2} Phase 2 —
 * Someone's Waiting at Home): lights a warm lived-in upper-floor apartment
 * window above the personalized corner shop at dusk/night or when returning home.
 * Disables cleanly when the anchor is absent or {@link FlagSet#CORNER_HOME} is off.
 */
public final class HomeApartment {
    public static final class AnchorSpec {
        private final String slotId;
        private final String city;
        private final float stationM;
        private final float lateralOffsetM;
        private final float elevationM;
        private final int floor;
        private final int bay;
        private final int warmKelvin;

        public AnchorSpec(
                String slotId,
                String city,
                float stationM,
                float lateralOffsetM,
                float elevationM,
                int floor,
                int bay,
                int warmKelvin
        ) {
            this.slotId = slotId;
            this.city = city;
            this.stationM = stationM;
            this.lateralOffsetM = lateralOffsetM;
            this.elevationM = elevationM;
            this.floor = floor;
            this.bay = bay;
            this.warmKelvin = warmKelvin;
        }

        public String slotId() {
            return this.slotId;
        }

        public String city() {
            return this.city;
        }

        public float stationM() {
            return this.stationM;
        }

        public float lateralOffsetM() {
            return this.lateralOffsetM;
        }

        public float elevationM() {
            return this.elevationM;
        }

        public int floor() {
            return this.floor;
        }

        public int bay() {
            return this.bay;
        }

        public int warmKelvin() {
            return this.warmKelvin;
        }
    }

    public static final class WindowState {
        private final boolean lit;
        private final float warmGlowStrength;
        private final boolean silhouettePresent;
        private final String disabledReason;

        public WindowState(boolean lit, float warmGlowStrength, boolean silhouettePresent, String disabledReason) {
            this.lit = lit;
            this.warmGlowStrength = warmGlowStrength;
            this.silhouettePresent = silhouettePresent;
            this.disabledReason = disabledReason == null ? "" : disabledReason;
        }

        public boolean lit() {
            return this.lit;
        }

        public float warmGlowStrength() {
            return this.warmGlowStrength;
        }

        public boolean silhouettePresent() {
            return this.silhouettePresent;
        }

        public String disabledReason() {
            return this.disabledReason;
        }
    }

    private HomeApartment() {
    }

    public static AnchorSpec parseAnchor(String anchorsJson) {
        if (anchorsJson == null || anchorsJson.trim().isEmpty()) {
            return null;
        }
        try {
            Map<String, Object> root = CorridorJson.parseObject(anchorsJson);
            Map<String, Object> home = CorridorJson.optionalObject(root, "homeApartment");
            if (home == null) {
                return null;
            }
            String slotId = CorridorJson.requiredNonEmptyString(home, "slotId");
            String city = CorridorJson.requiredNonEmptyString(home, "city");
            float stationM = (float) CorridorJson.requiredDouble(home, "stationM");
            float lateralOffsetM = (float) CorridorJson.requiredDouble(home, "lateralOffsetM");
            float elevationM = (float) CorridorJson.requiredDouble(home, "elevationM");
            int floor = CorridorJson.optionalInt(home, "floor", 1);
            int bay = CorridorJson.optionalInt(home, "bay", 1);
            int warmKelvin = CorridorJson.optionalInt(home, "warmKelvin", 2700);
            if (!Float.isFinite(stationM) || !Float.isFinite(elevationM) || elevationM < 2.0F) {
                return null;
            }
            return new AnchorSpec(slotId, city, stationM, lateralOffsetM, elevationM, floor, bay, warmKelvin);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    public static WindowState evaluate(
            AnchorSpec anchor,
            boolean homeWindowEnabled,
            boolean cornerEntitled,
            float timeHours,
            boolean charging,
            FlagSet flags
    ) {
        if (flags == null || !flags.isEnabled(FlagSet.CORNER_HOME)) {
            return new WindowState(false, 0.0F, false, "flag_off");
        }
        if (anchor == null) {
            return new WindowState(false, 0.0F, false, "missing_anchor");
        }
        if (!cornerEntitled || !homeWindowEnabled) {
            return new WindowState(false, 0.0F, false, "owner_disabled");
        }
        float hour = Float.isFinite(timeHours) ? ((timeHours % 24.0F) + 24.0F) % 24.0F : 16.0F;
        boolean eveningOrNight = hour >= 18.0F || hour < 6.0F;
        if (!eveningOrNight && !charging) {
            return new WindowState(false, 0.0F, false, "daylight_idle");
        }
        float baseGlow = eveningOrNight ? (charging ? 0.95F : 0.78F) : 0.45F;
        return new WindowState(true, baseGlow, eveningOrNight || charging, "");
    }
}
