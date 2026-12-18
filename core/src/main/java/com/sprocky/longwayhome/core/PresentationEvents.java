package com.sprocky.longwayhome.core;

/**
 * Pure-JDK presentation event model decoupled from Android WallpaperEngine and
 * LWJGL desktop APIs so {@link CityHost} forwards launcher offsets, preview/lock/home
 * transitions, visibility, and viewport changes to active scenes cleanly.
 */
public final class PresentationEvents {
    public enum SurfaceMode {
        HOME,
        LOCK,
        PREVIEW,
        DESKTOP_WALLPAPER,
        DESKTOP_WINDOW
    }

    public static final class State {
        public static final State DEFAULT = new State(0.5F, 0.5F, 0.0F, 0.0F, SurfaceMode.HOME, true, 0, 0, false);

        private final float xOffset;
        private final float yOffset;
        private final float xOffsetStep;
        private final float yOffsetStep;
        private final SurfaceMode surfaceMode;
        private final boolean visible;
        private final int width;
        private final int height;
        private final boolean keyguardLocked;

        public State(
                float xOffset,
                float yOffset,
                float xOffsetStep,
                float yOffsetStep,
                SurfaceMode surfaceMode,
                boolean visible,
                int width,
                int height
        ) {
            this(xOffset, yOffset, xOffsetStep, yOffsetStep, surfaceMode, visible, width, height, false);
        }

        public State(
                float xOffset,
                float yOffset,
                float xOffsetStep,
                float yOffsetStep,
                SurfaceMode surfaceMode,
                boolean visible,
                int width,
                int height,
                boolean keyguardLocked
        ) {
            this.xOffset = clamp01(xOffset);
            this.yOffset = clamp01(yOffset);
            this.xOffsetStep = Float.isFinite(xOffsetStep) ? xOffsetStep : 0.0F;
            this.yOffsetStep = Float.isFinite(yOffsetStep) ? yOffsetStep : 0.0F;
            this.surfaceMode = surfaceMode == null ? SurfaceMode.HOME : surfaceMode;
            this.visible = visible;
            this.width = Math.max(0, width);
            this.height = Math.max(0, height);
            this.keyguardLocked = keyguardLocked;
        }

        private static float clamp01(float v) {
            return Float.isFinite(v) ? Math.max(0.0F, Math.min(1.0F, v)) : 0.5F;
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

        public float yOffsetStep() {
            return this.yOffsetStep;
        }

        public SurfaceMode surfaceMode() {
            return this.surfaceMode;
        }

        public boolean visible() {
            return this.visible;
        }

        public int width() {
            return this.width;
        }

        public int height() {
            return this.height;
        }

        public boolean keyguardLocked() {
            return this.keyguardLocked;
        }

        public State withOffsets(float xOffset, float yOffset, float xOffsetStep, float yOffsetStep) {
            return new State(xOffset, yOffset, xOffsetStep, yOffsetStep, this.surfaceMode, this.visible, this.width, this.height, this.keyguardLocked);
        }

        public State withSurfaceMode(SurfaceMode mode) {
            return new State(this.xOffset, this.yOffset, this.xOffsetStep, this.yOffsetStep, mode, this.visible, this.width, this.height, this.keyguardLocked);
        }

        public State withVisibility(boolean visible) {
            return new State(this.xOffset, this.yOffset, this.xOffsetStep, this.yOffsetStep, this.surfaceMode, visible, this.width, this.height, this.keyguardLocked);
        }

        public State withViewport(int width, int height) {
            return new State(this.xOffset, this.yOffset, this.xOffsetStep, this.yOffsetStep, this.surfaceMode, this.visible, width, height, this.keyguardLocked);
        }

        public State withKeyguardLocked(boolean locked) {
            return new State(this.xOffset, this.yOffset, this.xOffsetStep, this.yOffsetStep, this.surfaceMode, this.visible, this.width, this.height, locked);
        }
    }

    public interface Receiver {
        void onPresentationEvent(PresentationEvents.State state);
    }

    private PresentationEvents() {
    }
}
