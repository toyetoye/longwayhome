package com.sprocky.longwayhome.core;

/**
 * Pure-JDK adaptive camera framing pipeline implementing M3:
 * {@code lock/home -> aspect -> offset -> bounded smooth}.
 *
 * <p>When {@link CameraInputs#visible()} is {@code false}, the director performs
 * zero interpolation steps so offscreen surfaces consume zero motion budget and
 * never drift. On lock-screen surfaces, {@code lockPowerScale <= 1.0} and
 * launcher parallax offset is suppressed cleanly.
 */
public final class CameraDirector {
    private static final float MAX_DT = 0.1F;
    private static final float DAMPING_HZ = 6.0F;
    private static final float MAX_PAN_X = 3.5F;

    private CameraPose current = CameraPose.IDENTITY;
    private boolean initialized;
    private int hiddenFramesSkipped;

    public CameraPose current() {
        return this.current;
    }

    public int hiddenFramesSkipped() {
        return this.hiddenFramesSkipped;
    }

    public void reset() {
        this.current = CameraPose.IDENTITY;
        this.initialized = false;
        this.hiddenFramesSkipped = 0;
    }

    public CameraPose update(CameraInputs inputs) {
        if (inputs == null) {
            return this.current;
        }
        if (!inputs.visible()) {
            this.hiddenFramesSkipped++;
            return this.current;
        }

        // Stage 1: lock / home / preview framing mode
        boolean lockSurface = inputs.keyguardLocked()
                || inputs.surfaceMode() == PresentationEvents.SurfaceMode.LOCK;
        boolean previewSurface = inputs.surfaceMode() == PresentationEvents.SurfaceMode.PREVIEW;

        float distScale = lockSurface ? 1.04F : (previewSurface ? 0.94F : 1.0F);
        float fovScale = lockSurface ? 0.96F : (previewSurface ? 0.98F : 1.0F);
        float heightY = 0.0F;
        float lockPowerScale = lockSurface ? 0.65F : (previewSurface ? 0.92F : 1.0F);
        float lookAheadScale = lockSurface ? 0.85F : (previewSurface ? 0.95F : 1.0F);

        // Stage 2: aspect ratio compensation (narrow portrait, foldable square, ultrawide desktop)
        float aspect = inputs.aspectRatio();
        if (aspect < 0.56F) {
            heightY += 0.50F;
            distScale *= 1.04F;
        } else if (aspect >= 0.85F && aspect <= 1.25F) {
            // Foldable unfolded or square form factor: pull out slightly for breathing room
            heightY += 0.35F;
            distScale *= 1.03F;
            fovScale *= 1.02F;
        } else if (aspect > 1.85F) {
            // Ultrawide desktop monitor: tighten vertical crop & widen forward composition
            distScale *= 0.96F;
            fovScale *= 0.97F;
            lookAheadScale *= 1.10F;
        }

        // Stage 3: launcher home-screen offset parallax (disabled on lock screens / single page)
        float panX = 0.0F;
        if (!lockSurface && inputs.xOffsetStep() > 0.0F) {
            float centered = (inputs.xOffset() - 0.5F) * 2.0F;
            panX = Math.max(-MAX_PAN_X, Math.min(MAX_PAN_X, centered * MAX_PAN_X));
        }

        CameraPose target = new CameraPose(
                panX,
                heightY,
                distScale,
                fovScale,
                lockPowerScale,
                lookAheadScale
        );

        // Stage 4: bounded exponential smoothing (snap cleanly on first visible frame)
        float dt = Math.max(0.0F, Math.min(MAX_DT, inputs.dtSeconds()));
        if (!this.initialized) {
            this.current = target;
            this.initialized = true;
            return this.current;
        }
        if (dt <= 0.0F) {
            return this.current;
        }
        float alpha = Math.max(0.0F, Math.min(1.0F, 1.0F - (float) Math.exp(-DAMPING_HZ * dt)));
        this.current = new CameraPose(
                lerp(this.current.panOffsetX(), target.panOffsetX(), alpha),
                lerp(this.current.heightOffsetY(), target.heightOffsetY(), alpha),
                lerp(this.current.distanceScale(), target.distanceScale(), alpha),
                lerp(this.current.fovScale(), target.fovScale(), alpha),
                lerp(this.current.lockPowerScale(), target.lockPowerScale(), alpha),
                lerp(this.current.lookAheadScale(), target.lookAheadScale(), alpha)
        );
        return this.current;
    }

    private static float lerp(float a, float b, float alpha) {
        return a + (b - a) * alpha;
    }
}
