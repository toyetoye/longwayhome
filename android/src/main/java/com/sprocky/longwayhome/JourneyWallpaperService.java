package com.sprocky.longwayhome;

import android.os.Build;
import android.service.wallpaper.WallpaperService;
import android.util.Log;
import android.view.SurfaceHolder;
import androidx.core.app.NotificationCompat;
import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.badlogic.gdx.backends.android.AndroidGraphics;
import com.badlogic.gdx.backends.android.AndroidLiveWallpaper;
import com.badlogic.gdx.backends.android.AndroidLiveWallpaperService;
import com.sprocky.longwayhome.core.CityHost;

/* loaded from: classes4.dex */
public final class JourneyWallpaperService extends AndroidLiveWallpaperService {
    private AndroidJourneyPlatform platform;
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
            if (usable()) {
                super.onVisibilityChanged(this.wantedVisible && isVisible());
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
                JourneyWallpaperService.requestFrameIfReady(JourneyWallpaperService.this.app);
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
                    JourneyWallpaperService.requestFrameIfReady(JourneyWallpaperService.this.app);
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
            applyVisibility();
        }
    }

    private final class ObservedJourney implements ApplicationListener {
        private final ApplicationListener delegate;
        private boolean firstFrame = true;

        ObservedJourney(ApplicationListener applicationListener) {
            this.delegate = applicationListener;
        }

        @Override // com.badlogic.gdx.ApplicationListener
        public void create() {
            WallpaperDiagnostics.event(JourneyWallpaperService.this, "Renderer create started");
            this.delegate.create();
            WallpaperDiagnostics.event(JourneyWallpaperService.this, "Renderer created");
        }

        @Override // com.badlogic.gdx.ApplicationListener
        public void dispose() {
            this.delegate.dispose();
        }

        @Override // com.badlogic.gdx.ApplicationListener
        public void pause() {
            this.delegate.pause();
        }

        @Override // com.badlogic.gdx.ApplicationListener
        public void render() {
            this.delegate.render();
            if (this.firstFrame) {
                this.firstFrame = false;
                WallpaperDiagnostics.event(JourneyWallpaperService.this, "Render completed " + Gdx.graphics.getWidth() + "x" + Gdx.graphics.getHeight());
            }
        }

        @Override // com.badlogic.gdx.ApplicationListener
        public void resize(int i, int i2) {
            this.firstFrame = true;
            this.delegate.resize(i, i2);
            WallpaperDiagnostics.event(JourneyWallpaperService.this, "Renderer resized " + i + "x" + i2);
        }

        @Override // com.badlogic.gdx.ApplicationListener
        public void resume() {
            this.firstFrame = true;
            this.delegate.resume();
            WallpaperDiagnostics.event(JourneyWallpaperService.this, "Renderer resumed on GL thread");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateApplication$0() {
        requestFrameIfReady(this.app);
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
            initialize(new ObservedJourney(new CityHost(this.platform, getString(R.string.journey_city))), androidApplicationConfiguration);
            requestFrameIfReady(this.app);
        } catch (LinkageError | RuntimeException e) {
            Log.e("LongWayHome", "Wallpaper initialization failed", e);
            WallpaperDiagnostics.capture(this, "Wallpaper initialization", e);
            getSharedPreferences("journey", 0).edit().putString(NotificationCompat.CATEGORY_STATUS, "Wallpaper startup failed: " + e.getClass().getSimpleName()).apply();
            throw e;
        }
    }

    @Override // com.badlogic.gdx.backends.android.AndroidLiveWallpaperService, android.service.wallpaper.WallpaperService
    public WallpaperService.Engine onCreateEngine() {
        return new JourneyWallpaperEngine();
    }

    @Override // com.badlogic.gdx.backends.android.AndroidLiveWallpaperService
    public void onDeepPauseApplication() {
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
