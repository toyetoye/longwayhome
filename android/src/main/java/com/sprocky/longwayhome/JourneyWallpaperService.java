package com.sprocky.longwayhome;

import android.app.WallpaperManager;
import android.os.Build;
import android.service.wallpaper.WallpaperService;
import android.util.Log;
import android.view.SurfaceHolder;
import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.badlogic.gdx.backends.android.AndroidGraphics;
import com.badlogic.gdx.backends.android.AndroidLiveWallpaper;
import com.badlogic.gdx.backends.android.AndroidLiveWallpaperService;
import com.badlogic.gdx.backends.android.AndroidWallpaperListener;
import com.sprocky.longwayhome.core.CityHost;
import com.sprocky.longwayhome.core.PresentationEvents;

/* loaded from: classes4.dex */
public final class JourneyWallpaperService extends AndroidLiveWallpaperService {
    private AndroidJourneyPlatform platform;
    private ObservedJourney observedJourney;
    private volatile boolean stopping;

    private final class JourneyWallpaperEngine extends AndroidLiveWallpaperService.AndroidWallpaperEngine {
        private boolean creatingSurface;
        private boolean destroyed;
        private int pendingFormat;
        private int pendingHeight;
        private boolean pendingResize;
        private int pendingWidth;
        private boolean ready;
        private boolean surfaceExists;
        private boolean visibilityKnown;
        private boolean wantedVisible;

        private JourneyWallpaperEngine() {
            super();
        }

        private void applyVisibility() {
            boolean shouldShow = this.wantedVisible && isVisible() && usable();
            if (shouldShow) {
                super.onVisibilityChanged(true);
            } else {
                if (JourneyWallpaperService.this.linkedEngine == this && (JourneyWallpaperService.this.app instanceof JourneyLiveWallpaper)) {
                    ((JourneyLiveWallpaper) JourneyWallpaperService.this.app).onSurfaceUnavailable();
                }
                if (this.engineIsVisible || usable()) {
                    super.onVisibilityChanged(false);
                }
            }
        }

        private void record(String str) {
            try {
                SurfaceHolder surfaceHolder = getSurfaceHolder();
                boolean z = true;
                boolean z2 = (surfaceHolder == null || surfaceHolder.getSurface() == null || !surfaceHolder.getSurface().isValid()) ? false : true;
                int i = -1;
                if (Build.VERSION.SDK_INT >= 30 && getDisplayContext() != null && getDisplayContext().getDisplay() != null) {
                    i = getDisplayContext().getDisplay().getDisplayId();
                }
                JourneyWallpaperService journeyWallpaperService = JourneyWallpaperService.this;
                StringBuilder append = new StringBuilder().append("Engine ").append(Integer.toHexString(System.identityHashCode(this))).append(" display=").append(i).append(" preview=").append(isPreview()).append(" ").append(str).append(" surface=").append(z2).append(" linked=");
                if (JourneyWallpaperService.this.linkedEngine != this) {
                    z = false;
                }
                WallpaperDiagnostics.event(journeyWallpaperService, append.append(z).toString());
            } catch (RuntimeException e) {
                WallpaperDiagnostics.event(JourneyWallpaperService.this, str + " (display details unavailable)");
            }
        }

        private boolean usable() {
            SurfaceHolder surfaceHolder = getSurfaceHolder();
            return (JourneyWallpaperService.this.stopping || this.destroyed || !this.surfaceExists || this.creatingSurface || !this.ready || JourneyWallpaperService.this.view == null || JourneyWallpaperService.this.app == null || JourneyWallpaperService.this.app.getGraphics() == null || surfaceHolder == null || surfaceHolder.getSurface() == null || !surfaceHolder.getSurface().isValid()) ? false : true;
        }

        @Override // com.badlogic.gdx.backends.android.AndroidLiveWallpaperService.AndroidWallpaperEngine, android.service.wallpaper.WallpaperService.Engine
        public void onDestroy() {
            if (this.destroyed) {
                return;
            }
            if (this.surfaceExists) {
                onSurfaceDestroyed(getSurfaceHolder());
            }
            this.destroyed = true;
            record("engine destroyed");
            super.onDestroy();
        }

        @Override // com.badlogic.gdx.backends.android.AndroidLiveWallpaperService.AndroidWallpaperEngine, android.service.wallpaper.WallpaperService.Engine
        public void onSurfaceChanged(SurfaceHolder surfaceHolder, int i, int i2, int i3) {
            if (JourneyWallpaperService.this.stopping || this.destroyed || !this.surfaceExists) {
                return;
            }
            this.pendingFormat = i;
            this.pendingWidth = i2;
            this.pendingHeight = i3;
            if (this.creatingSurface || JourneyWallpaperService.this.view == null || JourneyWallpaperService.this.app == null || JourneyWallpaperService.this.app.getGraphics() == null || i2 <= 0 || i3 <= 0) {
                this.pendingResize = true;
                this.ready = false;
                record("resize deferred " + i2 + "x" + i3);
                return;
            }
            this.pendingResize = false;
            super.onSurfaceChanged(surfaceHolder, i, i2, i3);
            this.ready = true;
            record("resized " + i2 + "x" + i3);
            if (!this.visibilityKnown) {
                this.wantedVisible = isVisible();
            }
            applyVisibility();
            if (usable() && JourneyWallpaperService.this.linkedEngine == this) {
                JourneyWallpaperService.requestFrameIfReady(
                        JourneyWallpaperService.this.app,
                        this.engineIsVisible && usable());
            }
        }

        @Override // com.badlogic.gdx.backends.android.AndroidLiveWallpaperService.AndroidWallpaperEngine, android.service.wallpaper.WallpaperService.Engine
        public void onSurfaceCreated(SurfaceHolder surfaceHolder) {
            if (JourneyWallpaperService.this.stopping || this.destroyed || this.surfaceExists) {
                return;
            }
            this.surfaceExists = true;
            this.ready = false;
            this.visibilityKnown = false;
            this.wantedVisible = isVisible();
            this.pendingResize = false;
            this.creatingSurface = true;
            record("surface created");
            try {
                super.onSurfaceCreated(surfaceHolder);
                this.creatingSurface = false;
                if (this.pendingResize) {
                    int i = this.pendingFormat;
                    int i2 = this.pendingWidth;
                    int i3 = this.pendingHeight;
                    this.pendingResize = false;
                    onSurfaceChanged(surfaceHolder, i, i2, i3);
                }
            } catch (Throwable th) {
                this.creatingSurface = false;
                throw th;
            }
        }

        @Override // com.badlogic.gdx.backends.android.AndroidLiveWallpaperService.AndroidWallpaperEngine, android.service.wallpaper.WallpaperService.Engine
        public void onSurfaceDestroyed(SurfaceHolder surfaceHolder) {
            if (this.surfaceExists) {
                record("surface destroyed");
                this.surfaceExists = false;
                this.ready = false;
                this.pendingResize = false;
                if (JourneyWallpaperService.this.linkedEngine == this && (JourneyWallpaperService.this.app instanceof JourneyLiveWallpaper)) {
                    ((JourneyLiveWallpaper) JourneyWallpaperService.this.app).onSurfaceUnavailable();
                }
                if (this.engineIsVisible) {
                    this.engineIsVisible = false;
                    JourneyWallpaperService.this.visibleEngines = Math.max(0, JourneyWallpaperService.this.visibleEngines - 1);
                }
                super.onSurfaceDestroyed(surfaceHolder);
            }
        }

        @Override // android.service.wallpaper.WallpaperService.Engine
        public void onSurfaceRedrawNeeded(SurfaceHolder surfaceHolder) {
            if (usable()) {
                super.onSurfaceRedrawNeeded(surfaceHolder);
                if (JourneyWallpaperService.this.linkedEngine == this) {
                    JourneyWallpaperService.requestFrameIfReady(
                            JourneyWallpaperService.this.app,
                            this.engineIsVisible && usable());
                }
            }
        }

        @Override // com.badlogic.gdx.backends.android.AndroidLiveWallpaperService.AndroidWallpaperEngine, android.service.wallpaper.WallpaperService.Engine
        public void onVisibilityChanged(boolean z) {
            if (JourneyWallpaperService.this.stopping || this.destroyed) {
                return;
            }
            this.visibilityKnown = true;
            this.wantedVisible = z;
            record("visibility " + z);
            ObservedJourney journey = this.observedJourney;
            if (journey != null) {
                PresentationEvents.State current = journey.presentationState.withVisibility(z);
                if (Build.VERSION.SDK_INT >= 34
                        && current.surfaceMode() != PresentationEvents.SurfaceMode.PREVIEW
                        && (getWallpaperFlags() & WallpaperManager.FLAG_LOCK) != 0) {
                    current = current.withSurfaceMode(PresentationEvents.SurfaceMode.LOCK);
                }
                journey.emitPresentation(current);
            }
            applyVisibility();
        }
    }

    private final class ObservedJourney implements ApplicationListener, AndroidWallpaperListener {
        private final ApplicationListener delegate;
        private boolean firstFrame = true;
        private volatile boolean paused;
        private volatile PresentationEvents.State presentationState = PresentationEvents.State.DEFAULT;

        ObservedJourney(ApplicationListener applicationListener) {
            this.delegate = applicationListener;
        }

        private void emitPresentation(PresentationEvents.State next) {
            boolean locked = AndroidJourneyPlatform.isKeyguardLocked(JourneyWallpaperService.this);
            PresentationEvents.State resolved = next.withKeyguardLocked(locked);
            if (Build.VERSION.SDK_INT >= 34) {
                WallpaperService.Engine engine = JourneyWallpaperService.this.linkedEngine;
                if (engine != null
                        && resolved.surfaceMode() != PresentationEvents.SurfaceMode.PREVIEW
                        && (engine.getWallpaperFlags() & WallpaperManager.FLAG_LOCK) != 0) {
                    resolved = resolved.withSurfaceMode(PresentationEvents.SurfaceMode.LOCK);
                }
            }
            this.presentationState = resolved;
            if (this.delegate instanceof PresentationEvents.Receiver) {
                ((PresentationEvents.Receiver) this.delegate).onPresentationEvent(resolved);
            }
        }

        @Override // com.badlogic.gdx.ApplicationListener
        public void create() {
            this.paused = false;
            WallpaperDiagnostics.event(JourneyWallpaperService.this, "Renderer create started");
            this.delegate.create();
            emitPresentation(this.presentationState);
            WallpaperDiagnostics.event(JourneyWallpaperService.this, "Renderer created");
        }

        @Override // com.badlogic.gdx.ApplicationListener
        public void dispose() {
            this.delegate.dispose();
        }

        @Override // com.badlogic.gdx.ApplicationListener
        public void pause() {
            this.paused = true;
            emitPresentation(this.presentationState.withVisibility(false));
            this.delegate.pause();
        }

        @Override // com.badlogic.gdx.ApplicationListener
        public void render() {
            if (this.paused || JourneyWallpaperService.this.stopping || !JourneyWallpaperService.this.isHostActive()) {
                return;
            }
            this.delegate.render();
            if (this.firstFrame) {
                this.firstFrame = false;
                WallpaperDiagnostics.event(JourneyWallpaperService.this, "Render completed " + Gdx.graphics.getWidth() + "x" + Gdx.graphics.getHeight());
            }
        }

        @Override // com.badlogic.gdx.ApplicationListener
        public void resize(int i, int i2) {
            this.firstFrame = true;
            emitPresentation(this.presentationState.withViewport(i, i2));
            this.delegate.resize(i, i2);
            WallpaperDiagnostics.event(JourneyWallpaperService.this, "Renderer resized " + i + "x" + i2);
        }

        @Override // com.badlogic.gdx.ApplicationListener
        public void resume() {
            this.paused = false;
            this.firstFrame = true;
            emitPresentation(this.presentationState.withVisibility(true));
            this.delegate.resume();
            WallpaperDiagnostics.event(JourneyWallpaperService.this, "Renderer resumed on GL thread");
        }

        @Override // com.badlogic.gdx.backends.android.AndroidWallpaperListener
        public void offsetChange(float xOffset, float yOffset, float xOffsetStep, float yOffsetStep, int xPixelOffset, int yPixelOffset) {
            emitPresentation(this.presentationState.withOffsets(xOffset, yOffset, xOffsetStep, yOffsetStep));
        }

        @Override // com.badlogic.gdx.backends.android.AndroidWallpaperListener
        public void previewStateChange(boolean isPreview) {
            emitPresentation(this.presentationState.withSurfaceMode(
                    isPreview ? PresentationEvents.SurfaceMode.PREVIEW : PresentationEvents.SurfaceMode.HOME));
        }

        @Override // com.badlogic.gdx.backends.android.AndroidWallpaperListener
        public void iconDropped(int x, int y) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateApplication$0() {
        requestFrameIfVisible();
    }

    private boolean isHostActive() {
        return !(this.app instanceof JourneyLiveWallpaper) || ((JourneyLiveWallpaper) this.app).isActive();
    }

    private void requestFrameIfVisible() {
        boolean visibleReady = !this.stopping
                && this.visibleEngines > 0
                && isHostActive()
                && (this.linkedEngine instanceof JourneyWallpaperEngine)
                && ((JourneyWallpaperEngine) this.linkedEngine).usable();
        requestFrameIfReady(this.app, visibleReady);
    }

    static void requestFrameIfReady(AndroidLiveWallpaper androidLiveWallpaper, boolean visibleReady) {
        if (visibleReady && (!(androidLiveWallpaper instanceof JourneyLiveWallpaper)
                || ((JourneyLiveWallpaper) androidLiveWallpaper).isActive())) {
            requestFrameIfReady(androidLiveWallpaper);
        }
    }

    static void requestFrameIfReady(AndroidLiveWallpaper androidLiveWallpaper) {
        Graphics graphics = androidLiveWallpaper == null ? null : androidLiveWallpaper.getGraphics();
        if (graphics != null) {
            graphics.requestRendering();
        }
    }

    @Override // com.badlogic.gdx.backends.android.AndroidLiveWallpaperService, android.service.wallpaper.WallpaperService, android.app.Service
    public void onCreate() {
        WallpaperDiagnostics.install(this);
        super.onCreate();
        WallpaperDiagnostics.event(this, "Wallpaper service created");
    }

    @Override // com.badlogic.gdx.backends.android.AndroidLiveWallpaperService
    public void onCreateApplication() {
        try {
            this.app = new JourneyLiveWallpaper(this);
            this.platform = new AndroidJourneyPlatform(this, new Runnable() { // from class: com.sprocky.longwayhome.JourneyWallpaperService$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    JourneyWallpaperService.this.lambda$onCreateApplication$0();
                }
            });
            this.platform.report("Preparing 3D wallpaper");
            AndroidApplicationConfiguration androidApplicationConfiguration = new AndroidApplicationConfiguration();
            androidApplicationConfiguration.useAccelerometer = false;
            androidApplicationConfiguration.useCompass = false;
            androidApplicationConfiguration.useGyroscope = false;
            androidApplicationConfiguration.useWakelock = false;
            androidApplicationConfiguration.disableAudio = true;
            androidApplicationConfiguration.getTouchEventsForLiveWallpaper = false;
            androidApplicationConfiguration.depth = WallpaperDepthSupport.preferredDepth();
            Log.i("LongWayHome", "Requested wallpaper depth: " + androidApplicationConfiguration.depth);
            androidApplicationConfiguration.stencil = 0;
            androidApplicationConfiguration.numSamples = 0;
            androidApplicationConfiguration.useGL30 = false;
            this.observedJourney = new ObservedJourney(new CityHost(this.platform, getString(R.string.journey_city)));
            initialize(this.observedJourney, androidApplicationConfiguration);
            requestFrameIfVisible();
        } catch (LinkageError | RuntimeException e) {
            Log.e("LongWayHome", "Wallpaper initialization failed", e);
            WallpaperDiagnostics.capture(this, "Wallpaper initialization", e);
            getSharedPreferences("journey", 0).edit().putString("status", "Wallpaper startup failed: " + e.getClass().getSimpleName()).apply();
            throw e;
        }
    }

    @Override // com.badlogic.gdx.backends.android.AndroidLiveWallpaperService, android.service.wallpaper.WallpaperService
    public WallpaperService.Engine onCreateEngine() {
        return new JourneyWallpaperEngine();
    }

    @Override // com.badlogic.gdx.backends.android.AndroidLiveWallpaperService
    public void onDeepPauseApplication() {
        if (this.app instanceof JourneyLiveWallpaper) {
            ((JourneyLiveWallpaper) this.app).onSurfaceUnavailable();
        }
    }

    @Override // com.badlogic.gdx.backends.android.AndroidLiveWallpaperService, android.service.wallpaper.WallpaperService, android.app.Service
    public void onDestroy() {
        this.stopping = true;
        WallpaperDiagnostics.event(this, "Wallpaper service stopping");
        AndroidLiveWallpaper androidLiveWallpaper = this.app;
        Graphics graphics = androidLiveWallpaper == null ? null : androidLiveWallpaper.getGraphics();
        try {
            super.onDestroy();
            try {
                if (graphics instanceof AndroidGraphics) {
                    ((AndroidGraphics) graphics).clearManagedCaches();
                }
            } finally {
                if (this.platform != null) {
                    this.platform.close();
                    this.platform = null;
                }
            }
        } catch (Throwable th) {
            try {
                if (graphics instanceof AndroidGraphics) {
                    ((AndroidGraphics) graphics).clearManagedCaches();
                }
                if (this.platform != null) {
                    this.platform.close();
                    this.platform = null;
                }
                throw th;
            } finally {
                if (this.platform != null) {
                    this.platform.close();
                    this.platform = null;
                }
            }
        }
    }
}
