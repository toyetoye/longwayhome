package com.sprocky.longwayhome;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.android.AndroidLiveWallpaper;
import com.badlogic.gdx.backends.android.AndroidLiveWallpaperService;
import java.util.concurrent.atomic.AtomicLong;

/* loaded from: classes4.dex */
class JourneyLiveWallpaper extends AndroidLiveWallpaper {
    private volatile boolean active;
    private volatile boolean destroyed;
    private final AtomicLong resumeEpoch;

    JourneyLiveWallpaper(AndroidLiveWallpaperService androidLiveWallpaperService) {
        super(androidLiveWallpaperService);
        this.resumeEpoch = new AtomicLong();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onResume$0(long j) {
        ApplicationListener applicationListener;
        if (!this.active || this.destroyed || this.resumeEpoch.get() != j || (applicationListener = getApplicationListener()) == null) {
            return;
        }
        applicationListener.resume();
    }

    protected boolean backendReady() {
        return (this.input == null || this.audio == null || this.graphics == null || this.listener == null) ? false : true;
    }

    protected void destroyBackend() {
        super.onDestroy();
    }

    protected void enqueueResume(Runnable runnable) {
        postRunnable(runnable);
    }

    @Override // com.badlogic.gdx.backends.android.AndroidLiveWallpaper
    public void onDestroy() {
        if (this.destroyed) {
            return;
        }
        this.destroyed = true;
        onSurfaceUnavailable();
        destroyBackend();
    }

    @Override // com.badlogic.gdx.backends.android.AndroidLiveWallpaper
    public void onPause() {
        onSurfaceUnavailable();
        if (this.destroyed || !backendReady()) {
            return;
        }
        pauseBackend();
    }

    @Override // com.badlogic.gdx.backends.android.AndroidLiveWallpaper
    public void onResume() {
        if (this.destroyed || !backendReady()) {
            return;
        }
        final long incrementAndGet = this.resumeEpoch.incrementAndGet();
        this.active = true;
        resumeInputAndSurface();
        if (this.firstResume) {
            this.firstResume = false;
        } else {
            resumeAudio();
            enqueueResume(new Runnable() { // from class: com.sprocky.longwayhome.JourneyLiveWallpaper$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    JourneyLiveWallpaper.this.lambda$onResume$0(incrementAndGet);
                }
            });
        }
        requestFrame();
    }

    boolean isActive() {
        return this.active && !this.destroyed;
    }

    public void onSurfaceUnavailable() {
        this.active = false;
        this.resumeEpoch.incrementAndGet();
        stopContinuousRendering();
    }

    protected void pauseBackend() {
        super.onPause();
    }

    protected void stopContinuousRendering() {
        if (this.graphics != null) {
            this.graphics.setContinuousRendering(false);
        }
    }

    protected void requestFrame() {
        if (this.active && !this.destroyed && this.graphics != null) {
            this.graphics.requestRendering();
        }
    }

    protected void resumeAudio() {
        this.audio.resume();
    }

    protected void resumeInputAndSurface() {
        Gdx.app = this;
        Gdx.input = this.input;
        Gdx.audio = this.audio;
        Gdx.files = this.files;
        Gdx.graphics = this.graphics;
        Gdx.net = this.net;
        this.input.onResume();
        this.graphics.onResumeGLSurfaceView();
    }
}
