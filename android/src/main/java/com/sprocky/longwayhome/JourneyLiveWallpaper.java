/*
 * Copyright 2010 Mario Zechner (contact@badlogicgames.com), Nathan Sweet (admin@esotericsoftware.com)
 * 
 * Modified by Elijah Cornell
 * 2013.01 Modified by Jaroslaw Wisniewski <j.wisniewski@appsisle.com>
 * 
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with the
 * License. You may obtain a copy of the License at
 * 
 * http://www.apache.org/licenses/LICENSE-2.0
 * 
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on an "AS IS"
 * BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the specific language
 * governing permissions and limitations under the License.
 */

// Adapted for asynchronous wallpaper resume in The Long Way Home 0.2.1.

package com.sprocky.longwayhome;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.android.AndroidLiveWallpaper;
import com.badlogic.gdx.backends.android.AndroidLiveWallpaperService;
import java.util.concurrent.atomic.AtomicLong;

/**
 * libGDX 1.14.2 wallpaper application with an asynchronous listener resume.
 *
 * The stock wallpaper backend calls graphics.resume() from Android's main
 * thread and waits for a GL frame. During a display/surface handoff, that frame
 * can require a surface callback still queued on the same main thread. Keep
 * the main thread free to deliver it, and notify the listener on the next real
 * GL frame instead.
 *
 * This is deliberately specific to the pinned wallpaper backend: its onPause
 * does not call graphics.pause(), so the graphics running flag remains true.
 * The first onSurfaceChanged initializes that flag and calls listener.create().
 * Recheck these assumptions before changing the libGDX version. The scene uses
 * its own capped frame timer and resets it in listener.resume().
 *
 * Input, audio, Gdx bindings and GLSurfaceView lifecycle still follow the stock
 * AndroidLiveWallpaper implementation (libGDX, Apache-2.0).
 */
class JourneyLiveWallpaper extends AndroidLiveWallpaper {
    private final AtomicLong resumeEpoch = new AtomicLong();
    private volatile boolean active;
    private volatile boolean destroyed;

    JourneyLiveWallpaper(AndroidLiveWallpaperService service) {
        super(service);
    }

    @Override public void onResume() {
        if (destroyed || !backendReady()) return;
        final long epoch = resumeEpoch.incrementAndGet();
        active = true;
        resumeInputAndSurface();

        if (firstResume) {
            // Initial create() belongs to AndroidGraphics.onSurfaceChanged().
            firstResume = false;
        } else {
            resumeAudio();
            enqueueResume(() -> {
                // A fold can be followed immediately by another fold, a lock,
                // or service teardown before this GL callback is processed.
                if (active && !destroyed && resumeEpoch.get() == epoch) {
                    ApplicationListener current = getApplicationListener();
                    if (current != null) current.resume();
                }
            });
        }
        requestFrame();
    }

    @Override public void onPause() {
        onSurfaceUnavailable();
        if (!destroyed && backendReady()) pauseBackend();
    }

    /**
     * Cancel deferred listener work when the linked surface disappears. The
     * service calls this only for the engine that owns the renderer's surface;
     * destruction of an inactive engine must not cancel the active one.
     * No GL wait or resource disposal is allowed at this point.
     */
    public void onSurfaceUnavailable() {
        active = false;
        resumeEpoch.incrementAndGet();
    }

    @Override public void onDestroy() {
        if (destroyed) return;
        destroyed = true;
        onSurfaceUnavailable();
        destroyBackend();
    }

    // Small backend boundaries make the scheduling contract testable without
    // pretending a plain JVM can exercise Android's EGL driver or Surface.
    protected boolean backendReady() {
        return input != null && audio != null && graphics != null && listener != null;
    }

    protected void resumeInputAndSurface() {
        Gdx.app = this;
        Gdx.input = input;
        Gdx.audio = audio;
        Gdx.files = files;
        Gdx.graphics = graphics;
        Gdx.net = net;
        input.onResume();
        graphics.onResumeGLSurfaceView();
    }

    protected void resumeAudio() { audio.resume(); }
    protected void enqueueResume(Runnable runnable) { postRunnable(runnable); }
    protected void requestFrame() { graphics.requestRendering(); }
    protected void pauseBackend() { super.onPause(); }
    protected void destroyBackend() { super.onDestroy(); }
}
