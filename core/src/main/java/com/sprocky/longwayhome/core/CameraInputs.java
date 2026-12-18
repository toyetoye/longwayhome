package com.sprocky.longwayhome.core;

/**
 * Pure-JDK immutable frame inputs consumed by {@link CameraDirector}.
 */
public final class CameraInputs {
    private final PresentationEvents.SurfaceMode surfaceMode;
    private final boolean keyguardLocked;
    private final boolean visible;
    private final int viewportWidth;
    private final int viewportHeight;
    private final float xOffset;
    private final float yOffset;
    private final float xOffsetStep;
    private final float dtSeconds;
    private final boolean cinematic;
    private final boolean goalClose;

    private CameraInputs(Builder b) {
        this.surfaceMode = b.surfaceMode == null ? PresentationEvents.SurfaceMode.HOME : b.surfaceMode;
        this.keyguardLocked = b.keyguardLocked;
        this.visible = b.visible;
        this.viewportWidth = Math.max(1, b.viewportWidth);
        this.viewportHeight = Math.max(1, b.viewportHeight);
        this.xOffset = clamp01(b.xOffset);
        this.yOffset = clamp01(b.yOffset);
        this.xOffsetStep = Float.isFinite(b.xOffsetStep) ? Math.max(0.0F, b.xOffsetStep) : 0.0F;
        this.dtSeconds = Float.isFinite(b.dtSeconds) ? Math.max(0.0F, b.dtSeconds) : 0.0F;
        this.cinematic = b.cinematic;
        this.goalClose = b.goalClose;
    }

    private static float clamp01(float v) {
        return Float.isFinite(v) ? Math.max(0.0F, Math.min(1.0F, v)) : 0.5F;
    }

    public static CameraInputs fromPresentation(
            PresentationEvents.State state,
            int viewportWidth,
            int viewportHeight,
            float dtSeconds,
            boolean cinematic,
            boolean goalClose
    ) {
        PresentationEvents.State s = state == null ? PresentationEvents.State.DEFAULT : state;
        return new Builder()
                .surfaceMode(s.surfaceMode())
                .keyguardLocked(s.keyguardLocked())
                .visible(s.visible())
                .viewportWidth(s.width() > 0 ? s.width() : viewportWidth)
                .viewportHeight(s.height() > 0 ? s.height() : viewportHeight)
                .xOffset(s.xOffset())
                .yOffset(s.yOffset())
                .xOffsetStep(s.xOffsetStep())
                .dtSeconds(dtSeconds)
                .cinematic(cinematic)
                .goalClose(goalClose)
                .build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public PresentationEvents.SurfaceMode surfaceMode() {
        return this.surfaceMode;
    }

    public boolean keyguardLocked() {
        return this.keyguardLocked;
    }

    public boolean visible() {
        return this.visible;
    }

    public int viewportWidth() {
        return this.viewportWidth;
    }

    public int viewportHeight() {
        return this.viewportHeight;
    }

    public float aspectRatio() {
        return (float) this.viewportWidth / (float) Math.max(1, this.viewportHeight);
    }

    public float xOffset() {
        return this.xOffset;
    }

    public float yOffset() {
        return this.yOffset;
    }

    public float xOffsetStep() {
        return this.xOffsetStep;
    }

    public float dtSeconds() {
        return this.dtSeconds;
    }

    public boolean cinematic() {
        return this.cinematic;
    }

    public boolean goalClose() {
        return this.goalClose;
    }

    public static final class Builder {
        private PresentationEvents.SurfaceMode surfaceMode = PresentationEvents.SurfaceMode.HOME;
        private boolean keyguardLocked;
        private boolean visible = true;
        private int viewportWidth = 1080;
        private int viewportHeight = 2400;
        private float xOffset = 0.5F;
        private float yOffset = 0.5F;
        private float xOffsetStep = 0.0F;
        private float dtSeconds = 1.0F / 60.0F;
        private boolean cinematic = true;
        private boolean goalClose = false;

        private Builder() {
        }

        public Builder surfaceMode(PresentationEvents.SurfaceMode surfaceMode) {
            this.surfaceMode = surfaceMode;
            return this;
        }

        public Builder keyguardLocked(boolean keyguardLocked) {
            this.keyguardLocked = keyguardLocked;
            return this;
        }

        public Builder visible(boolean visible) {
            this.visible = visible;
            return this;
        }

        public Builder viewportWidth(int viewportWidth) {
            this.viewportWidth = viewportWidth;
            return this;
        }

        public Builder viewportHeight(int viewportHeight) {
            this.viewportHeight = viewportHeight;
            return this;
        }

        public Builder xOffset(float xOffset) {
            this.xOffset = xOffset;
            return this;
        }

        public Builder yOffset(float yOffset) {
            this.yOffset = yOffset;
            return this;
        }

        public Builder xOffsetStep(float xOffsetStep) {
            this.xOffsetStep = xOffsetStep;
            return this;
        }

        public Builder dtSeconds(float dtSeconds) {
            this.dtSeconds = dtSeconds;
            return this;
        }

        public Builder cinematic(boolean cinematic) {
            this.cinematic = cinematic;
            return this;
        }

        public Builder goalClose(boolean goalClose) {
            this.goalClose = goalClose;
            return this;
        }

        public CameraInputs build() {
            return new CameraInputs(this);
        }
    }
}
