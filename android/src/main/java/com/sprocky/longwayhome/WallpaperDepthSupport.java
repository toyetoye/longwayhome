package com.sprocky.longwayhome;

import com.badlogic.gdx.backends.android.surfaceview.GdxEglConfigChooser;
import java.util.Arrays;
import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.egl.EGLContext;
import javax.microedition.khronos.egl.EGLDisplay;

/** Optional depth upgrade selected before the wallpaper's GL thread is created. */
final class WallpaperDepthSupport {
    private WallpaperDepthSupport() { }

    static int preferredDepth() {
        try {
            return preferredDepth(new EglProbe());
        } catch (RuntimeException | LinkageError unavailable) {
            return 16;
        }
    }

    /** Kept separate so display ownership/failure handling can be checked on the JVM. */
    interface Probe {
        boolean isInitialized();
        boolean initialize();
        boolean supports24();
        void terminate();
    }

    static int preferredDepth(Probe probe) {
        boolean ownedInitialization = false;
        try {
            // eglInitialize is not a portable reference count. In particular,
            // never terminate an already initialized display owned by another
            // renderer in this process.
            if (!probe.isInitialized()) {
                if (!probe.initialize()) return 16;
                ownedInitialization = true;
            }
            return probe.supports24() ? 24 : 16;
        } catch (RuntimeException | LinkageError unavailable) {
            return 16;
        } finally {
            if (ownedInitialization) {
                try { probe.terminate(); }
                catch (RuntimeException | LinkageError ignored) { /* preserve safe fallback */ }
            }
        }
    }

    private static final class EglProbe implements Probe {
        private final EGL10 egl = (EGL10) EGLContext.getEGL();
        private final EGLDisplay display = egl.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY);

        @Override public boolean isInitialized() {
            boolean ready = egl.eglQueryString(display, EGL10.EGL_VERSION) != null;
            if (!ready) egl.eglGetError(); // consume the expected EGL_NOT_INITIALIZED
            return ready;
        }

        @Override public boolean initialize() {
            return display != EGL10.EGL_NO_DISPLAY && egl.eglInitialize(display, new int[2]);
        }

        @Override public boolean supports24() {
            // libGDX requires GLES2 and accepts RGBA8888 (or RGB565 fallback).
            // Explicitly require a window surface; a pbuffer-only configuration
            // must not cause us to demand depth24 from the wallpaper surface.
            int[] attributes = {
                    EGL10.EGL_RED_SIZE, 4, EGL10.EGL_GREEN_SIZE, 4, EGL10.EGL_BLUE_SIZE, 4,
                    EGL10.EGL_RENDERABLE_TYPE, 4, EGL10.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT,
                    EGL10.EGL_NONE};
            int[] count = new int[1];
            if (!egl.eglChooseConfig(display, attributes, null, 0, count)
                    || count[0] < 1 || count[0] > 4096) return false;
            EGLConfig[] configurations = new EGLConfig[count[0]];
            if (!egl.eglChooseConfig(display, attributes, configurations,
                    configurations.length, count) || count[0] < 1) return false;
            configurations = Arrays.copyOf(configurations, Math.min(configurations.length, count[0]));
            // Use the actual chooser's colour/depth/stencil rules rather than
            // approximating capability from a GLES version or device model.
            return new GdxEglConfigChooser(8, 8, 8, 8, 24, 0, 0)
                    .chooseConfig(egl, display, configurations) != null;
        }

        @Override public void terminate() { egl.eglTerminate(display); }
    }
}
