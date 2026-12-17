package com.sprocky.longwayhome;

import android.util.Log;
import android.view.SurfaceHolder;
import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.badlogic.gdx.backends.android.AndroidGraphics;
import com.badlogic.gdx.backends.android.AndroidLiveWallpaper;
import com.badlogic.gdx.backends.android.AndroidLiveWallpaperService;
import com.sprocky.longwayhome.core.JourneyApplication;

/** The system picker and applied wallpaper share libGDX's wallpaper surface lifecycle. */
public final class JourneyWallpaperService extends AndroidLiveWallpaperService {
    private AndroidJourneyPlatform platform;
    private volatile boolean stopping;

    @Override public void onCreate() {
        WallpaperDiagnostics.install(this);
        super.onCreate();
        WallpaperDiagnostics.event(this, "Wallpaper service created");
    }

    @Override public Engine onCreateEngine() {
        return new JourneyWallpaperEngine();
    }

    @Override public void onCreateApplication() {
        try {
            // The backend has only constructed an empty application at this point.
            // Use its normal GL/surface machinery with a non-blocking resume path.
            app = new JourneyLiveWallpaper(this);
            // The battery receiver's initial sticky value arrives during bridge
            // construction. libGDX has created app here, but not its graphics yet.
            platform = new AndroidJourneyPlatform(this, () -> requestFrameIfReady(app));
            platform.report("Preparing 3D wallpaper");
            AndroidApplicationConfiguration configuration = new AndroidApplicationConfiguration();
            configuration.useAccelerometer = false;
            configuration.useCompass = false;
            configuration.useGyroscope = false;
            configuration.useWakelock = false;
            configuration.disableAudio = true;
            configuration.getTouchEventsForLiveWallpaper = false;
            // Probe before creating the GL thread. Keep the established 16-bit
            // surface path on devices without a matching 24-bit configuration.
            configuration.depth = WallpaperDepthSupport.preferredDepth();
            Log.i("LongWayHome", "Requested wallpaper depth: " + configuration.depth);
            configuration.stencil = 0;
            configuration.numSamples = 0;
            configuration.useGL30 = false;
            initialize(new ObservedJourney(new JourneyApplication(platform)), configuration);
            requestFrameIfReady(app);
        } catch (RuntimeException | LinkageError error) {
            Log.e("LongWayHome", "Wallpaper initialization failed", error);
            WallpaperDiagnostics.capture(this, "Wallpaper initialization", error);
            getSharedPreferences(AndroidJourneyPlatform.PREFERENCES, MODE_PRIVATE).edit()
                    .putString("status", "Wallpaper startup failed: " + error.getClass().getSimpleName()).apply();
            throw error;
        }
    }

    static void requestFrameIfReady(AndroidLiveWallpaper current) {
        // Capture both references: readiness can change during service teardown.
        Graphics graphics = current == null ? null : current.getGraphics();
        if (graphics != null) graphics.requestRendering();
    }

    @Override public void onDeepPauseApplication() {
        // A later wallpaper surface may reuse this application after EGL context loss.
        // Retain the managed-resource registries so libGDX can reupload those resources.
        // The registries are cleared after the renderer really stops in onDestroy().
    }

    /**
     * Keep the backend's single active surface, but do not resume it before the
     * new holder has received a real size. Samsung can deliver surface callbacks
     * while GLSurfaceView itself is still being constructed. Buffer that resize
     * instead of forwarding it to a null shared view.
     */
    private final class JourneyWallpaperEngine extends AndroidWallpaperEngine {
        private boolean surfaceExists, creatingSurface, ready, destroyed;
        private boolean visibilityKnown, wantedVisible, pendingResize;
        private int pendingFormat, pendingWidth, pendingHeight;

        private boolean usable() {
            SurfaceHolder holder = getSurfaceHolder();
            return !stopping && !destroyed && surfaceExists && !creatingSurface
                    && ready && view != null && app != null && app.getGraphics() != null
                    && holder != null && holder.getSurface() != null && holder.getSurface().isValid();
        }

        private void record(String event) {
            try {
                SurfaceHolder holder = getSurfaceHolder();
                boolean valid = holder != null && holder.getSurface() != null && holder.getSurface().isValid();
                int display = -1;
                if (android.os.Build.VERSION.SDK_INT >= 30 && getDisplayContext() != null
                        && getDisplayContext().getDisplay() != null)
                    display = getDisplayContext().getDisplay().getDisplayId();
                WallpaperDiagnostics.event(JourneyWallpaperService.this,
                        "Engine " + Integer.toHexString(System.identityHashCode(this))
                        + " display=" + display + " preview=" + isPreview()
                        + " " + event + " surface=" + valid + " linked=" + (linkedEngine == this));
            } catch (RuntimeException ignored) {
                WallpaperDiagnostics.event(JourneyWallpaperService.this, event + " (display details unavailable)");
            }
        }

        @Override public void onSurfaceCreated(SurfaceHolder holder) {
            if (stopping || destroyed || surfaceExists) return;
            surfaceExists = true;
            ready = false;
            visibilityKnown = false;
            wantedVisible = isVisible();
            pendingResize = false;
            creatingSurface = true;
            record("surface created");
            try {
                super.onSurfaceCreated(holder);
            } finally {
                creatingSurface = false;
            }
            if (pendingResize) {
                int format = pendingFormat, width = pendingWidth, height = pendingHeight;
                pendingResize = false;
                onSurfaceChanged(holder, format, width, height);
            }
        }

        @Override public void onSurfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            if (stopping || destroyed || !surfaceExists) return;
            pendingFormat = format;
            pendingWidth = width;
            pendingHeight = height;
            if (creatingSurface || view == null || app == null
                    || app.getGraphics() == null || width <= 0 || height <= 0) {
                pendingResize = true;
                ready = false;
                record("resize deferred " + width + "x" + height);
                return;
            }
            pendingResize = false;
            super.onSurfaceChanged(holder, format, width, height);
            ready = true;
            record("resized " + width + "x" + height);
            if (!visibilityKnown) wantedVisible = isVisible();
            applyVisibility();
            if (usable() && linkedEngine == this) requestFrameIfReady(app);
        }

        @Override public void onVisibilityChanged(boolean visible) {
            if (stopping || destroyed) return;
            visibilityKnown = true;
            wantedVisible = visible;
            record("visibility " + visible);
            applyVisibility();
        }

        private void applyVisibility() {
            if (!usable()) return;
            // Preserve Android's authoritative visibility check, including its
            // synthetic true notifications for engines that are actually hidden.
            super.onVisibilityChanged(wantedVisible && isVisible());
        }

        @Override public void onSurfaceRedrawNeeded(SurfaceHolder holder) {
            if (!usable()) return;
            super.onSurfaceRedrawNeeded(holder);
            if (linkedEngine == this) requestFrameIfReady(app);
        }

        @Override public void onSurfaceDestroyed(SurfaceHolder holder) {
            if (!surfaceExists) return;
            record("surface destroyed");
            surfaceExists = false;
            ready = false;
            pendingResize = false;
            if (linkedEngine == this && app instanceof JourneyLiveWallpaper)
                ((JourneyLiveWallpaper) app).onSurfaceUnavailable();
            // A destroyed holder may never receive a matching visibility=false.
            // Do not block in app.onPause after losing its surface, and do not
            // let stale visibility suppress resume when this engine is reused.
            if (engineIsVisible) {
                engineIsVisible = false;
                visibleEngines = Math.max(0, visibleEngines - 1);
            }
            super.onSurfaceDestroyed(holder);
        }

        @Override public void onDestroy() {
            if (destroyed) return;
            if (surfaceExists) onSurfaceDestroyed(getSurfaceHolder());
            destroyed = true;
            record("engine destroyed");
            super.onDestroy();
        }
    }

    private final class ObservedJourney implements ApplicationListener {
        private final JourneyApplication delegate;
        private boolean firstFrame = true;
        ObservedJourney(JourneyApplication delegate) { this.delegate = delegate; }
        @Override public void create() {
            WallpaperDiagnostics.event(JourneyWallpaperService.this, "Renderer create started");
            delegate.create();
            WallpaperDiagnostics.event(JourneyWallpaperService.this, "Renderer created");
        }
        @Override public void resize(int width, int height) {
            firstFrame = true;
            delegate.resize(width, height);
            WallpaperDiagnostics.event(JourneyWallpaperService.this, "Renderer resized " + width + "x" + height);
        }
        @Override public void render() {
            delegate.render();
            if (firstFrame) {
                firstFrame = false;
                WallpaperDiagnostics.event(JourneyWallpaperService.this,
                        "Render completed " + Gdx.graphics.getWidth() + "x" + Gdx.graphics.getHeight());
            }
        }
        @Override public void pause() { delegate.pause(); }
        @Override public void resume() {
            firstFrame = true;
            delegate.resume();
            WallpaperDiagnostics.event(JourneyWallpaperService.this, "Renderer resumed on GL thread");
        }
        @Override public void dispose() { delegate.dispose(); }
    }

    @Override public void onDestroy() {
        stopping = true;
        WallpaperDiagnostics.event(this, "Wallpaper service stopping");
        AndroidLiveWallpaper previous = app;
        Graphics previousGraphics = previous == null ? null : previous.getGraphics();
        try {
            super.onDestroy();
        } finally {
            try {
                if (previousGraphics instanceof AndroidGraphics) {
                    ((AndroidGraphics) previousGraphics).clearManagedCaches();
                }
            } finally {
                if (platform != null) {
                    platform.close();
                    platform = null;
                }
            }
        }
    }
}
