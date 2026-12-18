package com.sprocky.longwayhome.core;

/**
 * Pure-JDK authored roof cargo mounting envelopes keyed by vehicle model ID.
 * Vehicle models that do not carry roof racks ({@code null} mount) reject
 * roof cargo cleanly in {@link Compat}.
 */
public final class RoofMount {
    private static final RoofMount TOURER_MOUNT = new RoofMount(-0.18F, 0.02F, 0.62F, 0.92F);
    private static final RoofMount COMPACT_MOUNT = new RoofMount(-0.12F, 0.02F, 0.56F, 0.72F);
    private static final RoofMount TRAIL_SUV_MOUNT = new RoofMount(-0.22F, 0.03F, 0.68F, 1.05F);

    private final float centreZ;
    private final float heightOffset;
    private final float halfWidth;
    private final float halfLength;

    public RoofMount(float centreZ, float heightOffset, float halfWidth, float halfLength) {
        this.centreZ = centreZ;
        this.heightOffset = heightOffset;
        this.halfWidth = halfWidth;
        this.halfLength = halfLength;
    }

    public static RoofMount forModel(int modelId) {
        return switch (modelId) {
            case 0 -> TOURER_MOUNT;
            case 1 -> COMPACT_MOUNT;
            case 2 -> TRAIL_SUV_MOUNT;
            default -> null;
        };
    }

    public static boolean supportsRoofCargo(int modelId) {
        return forModel(modelId) != null;
    }

    public float centreZ() {
        return this.centreZ;
    }

    public float heightOffset() {
        return this.heightOffset;
    }

    public float halfWidth() {
        return this.halfWidth;
    }

    public float halfLength() {
        return this.halfLength;
    }
}
