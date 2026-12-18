package com.sprocky.longwayhome;

import android.content.SharedPreferences;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.backends.android.AndroidLiveWallpaper;
import com.sprocky.longwayhome.core.JourneyPlatform;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Plain-JVM regression for the constructor-time sticky-battery redraw.
 * Uses the real libGDX AndroidLiveWallpaper constructor and the actual service
 * guard. Also exercises the stored-vehicle boundary and depth-probe ownership
 * policy. It does not claim Android surface, receiver, EGL driver or GPU runtime
 * coverage.
 */
public final class WallpaperStartupVerification {
    public static void main(String[] args) {
        AndroidLiveWallpaper starting = new AndroidLiveWallpaper(null);
        check(starting.getGraphics() == null, "real wallpaper app begins without graphics");

        boolean originalFailure = false;
        try {
            // The 0.1.0 callback, triggered synchronously by the sticky battery value.
            if (starting != null) starting.getGraphics().requestRendering();
        } catch (NullPointerException expected) {
            originalFailure = true;
        }
        check(originalFailure, "original early redraw NullPointerException reproduced");

        JourneyWallpaperService.requestFrameIfReady(null);
        JourneyWallpaperService.requestFrameIfReady(starting);
        System.out.println("PASS early redraw safely waits for graphics initialization");

        AtomicInteger redraws = new AtomicInteger();
        Graphics readyGraphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
                new Class<?>[]{Graphics.class}, (proxy, method, values) -> {
                    if (method.getName().equals("requestRendering")) {
                        redraws.incrementAndGet();
                        return null;
                    }
                    throw new AssertionError("Unexpected graphics call: " + method.getName());
                });
        AndroidLiveWallpaper ready = new AndroidLiveWallpaper(null) {
            @Override public Graphics getGraphics() { return readyGraphics; }
        };
        JourneyWallpaperService.requestFrameIfReady(ready);
        check(redraws.get() == 1, "post-initialization redraw is requested");
        JourneyWallpaperService.requestFrameIfReady(ready);
        check(redraws.get() == 2, "later battery/settings redraws still work");
        JourneyWallpaperService.requestFrameIfReady(ready, false);
        check(redraws.get() == 2, "hidden battery/settings broadcasts trigger zero redraws");
        JourneyWallpaperService.requestFrameIfReady(ready, true);
        check(redraws.get() == 3, "visible-gated redraws pass when engine is visible and usable");
        verifyVehicleSelection();
        verifyDepthPreference();
        System.out.println("Wallpaper startup verification passed");
    }

    private static void verifyVehicleSelection() {
        Map<String, Integer> stored = new HashMap<>();
        SharedPreferences preferences = memoryPreferences(stored);
        check(AndroidJourneyPlatform.selectedCar(preferences) == JourneyPlatform.Snapshot.TOURER,
                "upgrading an existing installation defaults to Tourer");
        for (int id = 0; id < 3; id++) {
            preferences.edit().putInt("car_model", id).apply();
            check(AndroidJourneyPlatform.selectedCar(preferences) == id,
                    "vehicle choice " + id + " survives a fresh preferences read");
        }
        preferences.edit().putInt("car_model", 99).apply();
        check(AndroidJourneyPlatform.selectedCar(preferences) == JourneyPlatform.Snapshot.TOURER,
                "unknown stored vehicle identifier safely selects Tourer");
        JourneyPlatform.Snapshot legacy = new JourneyPlatform.Snapshot(true, 90, true, 17,
                2, false, false, true);
        check(legacy.carModel == JourneyPlatform.Snapshot.TOURER,
                "old platform constructor remains compatible");
        JourneyPlatform.Snapshot selected = new JourneyPlatform.Snapshot(true, 90, true, 17,
                2, false, false, true, JourneyPlatform.Snapshot.TRAIL_SUV);
        check(selected.carModel == JourneyPlatform.Snapshot.TRAIL_SUV && selected.charging
                        && selected.mediaActive && selected.batteryPercent == 90
                        && selected.weatherMode == 2 && selected.cinematic,
                "vehicle selection preserves the device and atmosphere signals");
        JourneyPlatform.Snapshot corrupt = new JourneyPlatform.Snapshot(false, 50, false, 17,
                0, false, false, true, -1);
        check(corrupt.carModel == JourneyPlatform.Snapshot.TOURER,
                "negative vehicle identifier is safe at the renderer boundary");
    }

    private static SharedPreferences memoryPreferences(Map<String, Integer> values) {
        return (SharedPreferences) Proxy.newProxyInstance(SharedPreferences.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getInt"))
                        return values.getOrDefault((String) args[0], (Integer) args[1]);
                    if (method.getName().equals("edit")) {
                        Map<String, Integer> pending = new HashMap<>();
                        return Proxy.newProxyInstance(SharedPreferences.Editor.class.getClassLoader(),
                                new Class<?>[]{SharedPreferences.Editor.class}, (editor, operation, input) -> {
                                    if (operation.getName().equals("putInt")) {
                                        pending.put((String) input[0], (Integer) input[1]);
                                        return editor;
                                    }
                                    if (operation.getName().equals("apply")) {
                                        values.putAll(pending);
                                        return null;
                                    }
                                    throw new AssertionError("Unexpected preferences edit: " + operation.getName());
                                });
                    }
                    throw new AssertionError("Unexpected preferences call: " + method.getName());
                });
    }

    private static void verifyDepthPreference() {
        DepthProbe existing = new DepthProbe(true, true, true);
        check(WallpaperDepthSupport.preferredDepth(existing) == 24
                        && existing.initializations == 0 && existing.terminations == 0,
                "depth probe reuses an existing display without terminating its owner");

        DepthProbe available = new DepthProbe(false, true, true);
        check(WallpaperDepthSupport.preferredDepth(available) == 24
                        && available.initializations == 1 && available.terminations == 1,
                "supported depth24 probe balances its own display initialization");

        DepthProbe fallback = new DepthProbe(false, true, false);
        check(WallpaperDepthSupport.preferredDepth(fallback) == 16 && fallback.terminations == 1,
                "missing depth24 keeps the depth16 initialization path");

        DepthProbe failed = new DepthProbe(false, false, true);
        check(WallpaperDepthSupport.preferredDepth(failed) == 16
                        && failed.supportChecks == 0 && failed.terminations == 0,
                "failed EGL initialization does not terminate or inspect a foreign display");

        DepthProbe throwing = new DepthProbe(false, true, true);
        throwing.failSupport = true;
        check(WallpaperDepthSupport.preferredDepth(throwing) == 16 && throwing.terminations == 1,
                "driver exception falls back and releases only our initialization");

        DepthProbe foreignFailure = new DepthProbe(true, true, true);
        foreignFailure.failSupport = true;
        check(WallpaperDepthSupport.preferredDepth(foreignFailure) == 16
                        && foreignFailure.terminations == 0,
                "driver exception never tears down an existing display");
    }

    private static final class DepthProbe implements WallpaperDepthSupport.Probe {
        final boolean existing, initializes, supported;
        int initializations, terminations, supportChecks;
        boolean failSupport;
        DepthProbe(boolean existing, boolean initializes, boolean supported) {
            this.existing = existing; this.initializes = initializes; this.supported = supported;
        }
        @Override public boolean isInitialized() { return existing; }
        @Override public boolean initialize() { initializations++; return initializes; }
        @Override public boolean supports24() {
            supportChecks++;
            if (failSupport) throw new IllegalStateException("simulated driver probe failure");
            return supported;
        }
        @Override public void terminate() { terminations++; }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        System.out.println("PASS " + message);
    }
}
