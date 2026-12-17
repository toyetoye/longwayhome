package com.sprocky.longwayhome.core;

/** Small thread-safe boundary between the renderer and Android/desktop. */
public interface JourneyPlatform {
    Snapshot snapshot();
    String load();
    void save(String serialized);
    void report(String message);

    final class Snapshot {
        public static final int TOURER = 0, COMPACT = 1, TRAIL_SUV = 2;
        public final boolean charging, mediaActive, paused, previewSignals, cinematic;
        public final int batteryPercent, weatherMode, carModel;
        public final float timeHours;
        public Snapshot(boolean charging, int batteryPercent, boolean mediaActive, float timeHours,
                        int weatherMode, boolean paused, boolean previewSignals, boolean cinematic) {
            this(charging, batteryPercent, mediaActive, timeHours, weatherMode, paused,
                    previewSignals, cinematic, TOURER);
        }
        public Snapshot(boolean charging, int batteryPercent, boolean mediaActive, float timeHours,
                        int weatherMode, boolean paused, boolean previewSignals, boolean cinematic,
                        int carModel) {
            this.charging = charging;
            this.batteryPercent = Math.max(0, Math.min(100, batteryPercent));
            this.mediaActive = mediaActive;
            this.timeHours = Float.isNaN(timeHours) ? 15f : ((timeHours % 24f) + 24f) % 24f;
            this.weatherMode = Math.max(0, Math.min(2, weatherMode));
            this.paused = paused;
            this.previewSignals = previewSignals;
            this.cinematic = cinematic;
            this.carModel = normalizeCarModel(carModel);
        }

        /** Stable stored identifiers; unknown values safely select the original tourer. */
        public static int normalizeCarModel(int value) {
            return value >= TOURER && value <= TRAIL_SUV ? value : TOURER;
        }
    }
}
