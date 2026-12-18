package com.sprocky.longwayhome.core;

/**
 * Pure-JDK immutable camera directive output produced by {@link CameraDirector}.
 */
public final class CameraPose {
    public static final CameraPose IDENTITY = new CameraPose(0.0F, 0.0F, 1.0F, 1.0F, 1.0F, 1.0F);

    private final float panOffsetX;
    private final float heightOffsetY;
    private final float distanceScale;
    private final float fovScale;
    private final float lockPowerScale;
    private final float lookAheadScale;

    public CameraPose(
            float panOffsetX,
            float heightOffsetY,
            float distanceScale,
            float fovScale,
            float lockPowerScale,
            float lookAheadScale
    ) {
        this.panOffsetX = clampFinite(panOffsetX, -5.0F, 5.0F, 0.0F);
        this.heightOffsetY = clampFinite(heightOffsetY, -3.0F, 3.0F, 0.0F);
        this.distanceScale = clampFinite(distanceScale, 0.75F, 1.30F, 1.0F);
        this.fovScale = clampFinite(fovScale, 0.85F, 1.20F, 1.0F);
        this.lockPowerScale = clampFinite(lockPowerScale, 0.25F, 1.0F, 1.0F);
        this.lookAheadScale = clampFinite(lookAheadScale, 0.65F, 1.25F, 1.0F);
    }

    private static float clampFinite(float value, float min, float max, float fallback) {
        if (!Float.isFinite(value)) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }

    public float panOffsetX() {
        return this.panOffsetX;
    }

    public float heightOffsetY() {
        return this.heightOffsetY;
    }

    public float distanceScale() {
        return this.distanceScale;
    }

    public float fovScale() {
        return this.fovScale;
    }

    public float lockPowerScale() {
        return this.lockPowerScale;
    }

    public float lookAheadScale() {
        return this.lookAheadScale;
    }

    public boolean isFinite() {
        return Float.isFinite(this.panOffsetX)
                && Float.isFinite(this.heightOffsetY)
                && Float.isFinite(this.distanceScale)
                && Float.isFinite(this.fovScale)
                && Float.isFinite(this.lockPowerScale)
                && Float.isFinite(this.lookAheadScale);
    }
}
