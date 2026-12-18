package com.sprocky.longwayhome.core;

/**
 * Pure-JDK compatibility and entitlement resolver mapping requested {@link OwnerState}
 * plus verified {@link Grants} and {@link RoofMount} geometry into an effective renderable
 * configuration.
 */
public final class Compat {
    public static final String CARGO_NONE = "none";
    public static final String CARGO_LUGGAGE = "luggage";
    public static final String CARGO_BASKET = "basket";
    public static final String CARGO_SURF = "surf";

    public static final String PLATE_PLAIN = "plain";
    public static final String PLATE_LAGOS = "lagos";
    public static final String PLATE_NYC = "nyc";

    public static final String FINISH_STANDARD = "standard";
    public static final String FINISH_MATTE = "matte";
    public static final String FINISH_SATIN = "satin";
    public static final String FINISH_CLEARCOAT = "clearcoat";

    public static final String OPTICS_HALOGEN = "halogen";
    public static final String OPTICS_LED = "led";
    public static final String OPTICS_AMBER = "amber";

    private Compat() {
    }

    public static String normalizeCargo(String raw) {
        if (raw == null) {
            return CARGO_NONE;
        }
        return switch (raw) {
            case CARGO_LUGGAGE, CARGO_BASKET, CARGO_SURF -> raw;
            default -> CARGO_NONE;
        };
    }

    public static String normalizePlateStyle(String raw) {
        if (raw == null) {
            return PLATE_PLAIN;
        }
        return switch (raw) {
            case PLATE_LAGOS, PLATE_NYC -> raw;
            default -> PLATE_PLAIN;
        };
    }

    public static String normalizeFinish(String raw) {
        if (raw == null) {
            return FINISH_STANDARD;
        }
        return switch (raw) {
            case FINISH_MATTE, FINISH_SATIN, FINISH_CLEARCOAT -> raw;
            default -> FINISH_STANDARD;
        };
    }

    public static String normalizeOptics(String raw) {
        if (raw == null) {
            return OPTICS_HALOGEN;
        }
        return switch (raw) {
            case OPTICS_LED, OPTICS_AMBER -> raw;
            default -> OPTICS_HALOGEN;
        };
    }

    public static OwnerState resolveEffective(OwnerState requested, Grants grants, long nowEpochMs) {
        OwnerState base = requested == null ? OwnerState.defaults() : requested;
        Grants safeGrants = grants == null ? Grants.free(Entitlements.DEFAULT_STARTER_CITY) : grants;

        int effectiveModel = Entitlements.isCarAllowed(base.carModel(), safeGrants, nowEpochMs)
                ? base.carModel()
                : 0;
        boolean atelierUnlocked = Entitlements.hasFeature(Entitlements.Feature.ATELIER, safeGrants);
        boolean cornerUnlocked = Entitlements.hasFeature(Entitlements.Feature.CORNER, safeGrants);

        int effectiveColor = atelierUnlocked ? base.carColor() : -1;
        String effectivePlate = atelierUnlocked ? base.carPlate() : "";
        String effectivePlateStyle = atelierUnlocked ? base.plateStyle() : PLATE_PLAIN;
        String effectiveFinish = atelierUnlocked ? base.paintFinish() : FINISH_STANDARD;
        String effectiveOptics = atelierUnlocked ? base.headlightOptics() : OPTICS_HALOGEN;
        String effectiveCargo = (atelierUnlocked && RoofMount.supportsRoofCargo(effectiveModel))
                ? base.roofCargo()
                : CARGO_NONE;

        String effectiveCornerText = cornerUnlocked ? base.cornerSignText() : "";
        boolean effectiveHomeWindow = cornerUnlocked && base.homeWindowEnabled();

        return base.toBuilder()
                .carModel(effectiveModel)
                .carColor(effectiveColor)
                .carPlate(effectivePlate)
                .plateStyle(effectivePlateStyle)
                .roofCargo(effectiveCargo)
                .paintFinish(effectiveFinish)
                .headlightOptics(effectiveOptics)
                .cornerSignText(effectiveCornerText)
                .homeWindowEnabled(effectiveHomeWindow)
                .build();
    }
}
