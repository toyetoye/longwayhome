package com.sprocky.longwayhome.core;

import java.util.Map;

/**
 * Pure-JDK definition of roadworthy local hero keys (Lagos Danfo &amp; NYC
 * Medallion Cab) that operate across both cities with full swept traffic
 * footprints and non-EV {@link StopKind#PLUGGED_KERB} dwells without
 * altering fare counts or selling showroom-only models.
 */
public final class HeroFleet {
    public static final int TOURER = JourneyPlatform.Snapshot.TOURER;
    public static final int COMPACT = JourneyPlatform.Snapshot.COMPACT;
    public static final int TRAIL_SUV = JourneyPlatform.Snapshot.TRAIL_SUV;
    public static final int DANFO = TrafficSimulation.DANFO;
    public static final int NYC_CAB = TrafficSimulation.TAXI;

    public static final class Descriptor {
        private final String id;
        private final String title;
        private final int modelId;
        private final String flag;
        private final String homeCity;
        private final boolean roadworthy;
        private final boolean electric;
        private final StopKind stopKindWhenPlugged;
        private final double halfWidthM;
        private final double halfLengthM;
        private final boolean supportsRoofCargo;
        private final boolean showroomOnly;

        public Descriptor(
                String id,
                String title,
                int modelId,
                String flag,
                String homeCity,
                boolean roadworthy,
                boolean electric,
                StopKind stopKindWhenPlugged,
                double halfWidthM,
                double halfLengthM,
                boolean supportsRoofCargo,
                boolean showroomOnly
        ) {
            this.id = id;
            this.title = title;
            this.modelId = modelId;
            this.flag = flag;
            this.homeCity = homeCity;
            this.roadworthy = roadworthy;
            this.electric = electric;
            this.stopKindWhenPlugged = stopKindWhenPlugged;
            this.halfWidthM = halfWidthM;
            this.halfLengthM = halfLengthM;
            this.supportsRoofCargo = supportsRoofCargo;
            this.showroomOnly = showroomOnly;
        }

        public String id() {
            return this.id;
        }

        public String title() {
            return this.title;
        }

        public int modelId() {
            return this.modelId;
        }

        public String flag() {
            return this.flag;
        }

        public String homeCity() {
            return this.homeCity;
        }

        public boolean roadworthy() {
            return this.roadworthy;
        }

        public boolean electric() {
            return this.electric;
        }

        public StopKind stopKindWhenPlugged() {
            return this.stopKindWhenPlugged;
        }

        public double halfWidthM() {
            return this.halfWidthM;
        }

        public double halfLengthM() {
            return this.halfLengthM;
        }

        public boolean supportsRoofCargo() {
            return this.supportsRoofCargo;
        }

        public boolean showroomOnly() {
            return this.showroomOnly;
        }
    }

    private HeroFleet() {
    }

    public static boolean isRoadworthyHero(int modelId) {
        return modelId == TOURER
                || modelId == COMPACT
                || modelId == TRAIL_SUV
                || modelId == DANFO
                || modelId == NYC_CAB;
    }

    public static boolean isElectricVehicle(int modelId) {
        return modelId == TOURER || modelId == COMPACT || modelId == TRAIL_SUV;
    }

    public static StopKind pluggedStopKind(int modelId) {
        return isElectricVehicle(modelId) ? StopKind.CHARGE_BAY : StopKind.PLUGGED_KERB;
    }

    public static boolean isEnabledByFlags(int modelId, FlagSet flags) {
        if (modelId == DANFO) {
            return flags != null && flags.isEnabled(FlagSet.HERO_DANFO);
        }
        if (modelId == NYC_CAB) {
            return flags != null && flags.isEnabled(FlagSet.HERO_CAB);
        }
        return isRoadworthyHero(modelId);
    }

    public static int resolveRenderableModel(int requestedModel, FlagSet flags) {
        if (!isRoadworthyHero(requestedModel)) {
            return TOURER;
        }
        return isEnabledByFlags(requestedModel, flags) ? requestedModel : TOURER;
    }

    public static Descriptor parseDescriptor(String json) {
        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("Hero descriptor json must not be empty");
        }
        Map<String, Object> root = CorridorJson.parseObject(json);
        String id = CorridorJson.requiredNonEmptyString(root, "id");
        String title = CorridorJson.requiredNonEmptyString(root, "title");
        int modelId = CorridorJson.requiredInt(root, "modelId");
        String flag = CorridorJson.requiredNonEmptyString(root, "flag");
        String homeCity = CorridorJson.requiredNonEmptyString(root, "homeCity");
        boolean roadworthy = CorridorJson.requiredBoolean(root, "roadworthy");
        boolean electric = CorridorJson.requiredBoolean(root, "electric");
        StopKind stopKind = StopKind.valueOf(CorridorJson.requiredNonEmptyString(root, "stopKindWhenPlugged"));
        double halfWidthM = CorridorJson.requiredDouble(root, "halfWidthM");
        double halfLengthM = CorridorJson.requiredDouble(root, "halfLengthM");
        boolean supportsCargo = CorridorJson.requiredBoolean(root, "supportsRoofCargo");
        boolean showroomOnly = CorridorJson.requiredBoolean(root, "showroomOnly");
        if (!roadworthy || !isRoadworthyHero(modelId)) {
            throw new IllegalArgumentException("Model is not a roadworthy hero vehicle: " + modelId);
        }
        if (showroomOnly) {
            throw new IllegalArgumentException("Showroom-only hero models are forbidden in v1.0: " + id);
        }
        return new Descriptor(
                id, title, modelId, flag, homeCity, true, electric, stopKind, halfWidthM, halfLengthM, supportsCargo, false);
    }
}
