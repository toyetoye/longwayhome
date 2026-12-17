package com.sprocky.longwayhome;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import com.sprocky.longwayhome.core.JourneyPlatform;
import java.util.Calendar;

/** Small Android bridge. No network, location, recording or notification access. */
final class AndroidJourneyPlatform implements JourneyPlatform {
    static final String PREFERENCES = "journey";
    private final Context context;
    private final SharedPreferences preferences;
    private final AudioManager audio;
    private final Runnable invalidate;
    private volatile boolean plugged;
    private volatile int battery = 50;
    private volatile Snapshot current;
    private volatile long sampledAt = -2000;
    private volatile String latestState;
    private String lastReport = "";
    private boolean registered;
    private final SharedPreferences.OnSharedPreferenceChangeListener preferenceListener =
            (prefs, key) -> {
                if (!"state".equals(key) && !"status".equals(key)) {
                    sampledAt = -2000;
                    requestFrame();
                }
            };
    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context ignored, Intent intent) { acceptBattery(intent); }
    };

    AndroidJourneyPlatform(Context service, Runnable invalidate) {
        this.invalidate = invalidate;
        context = service.getApplicationContext();
        preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
        audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        latestState = preferences.getString("state", "");
        preferences.registerOnSharedPreferenceChangeListener(preferenceListener);
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent sticky;
        if (Build.VERSION.SDK_INT >= 33) {
            sticky = context.registerReceiver(batteryReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            sticky = context.registerReceiver(batteryReceiver, filter);
        }
        registered = true;
        acceptBattery(sticky);
    }

    private void acceptBattery(Intent intent) {
        if (intent == null) return;
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 50);
        battery = Math.max(0, Math.min(100, scale > 0 ? Math.round(level * 100f / scale) : 50));
        // Connection drives the station visit; full battery ends the fuelling animation.
        plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        sampledAt = -2000;
        requestFrame();
    }

    private void requestFrame() { if (invalidate != null) invalidate.run(); }

    @Override public Snapshot snapshot() {
        long now = SystemClock.elapsedRealtime();
        Snapshot result = current;
        if (result != null && now - sampledAt < 1000) return result;
        int chargingMode = preferences.getInt("charging_mode", 0);
        int mediaMode = preferences.getInt("media_mode", 0);
        boolean charging = chargingMode == 0 ? plugged : chargingMode == 1;
        int percent = chargingMode == 0 ? battery : preferences.getInt("test_battery", 55);
        boolean playing = false;
        if (mediaMode == 0 && audio != null) {
            try { playing = audio.isMusicActive(); } catch (RuntimeException error) {
                Log.w("LongWayHome", "Media activity unavailable", error);
            }
        } else if (mediaMode == 1) playing = true;
        Calendar clock = Calendar.getInstance();
        float hours = preferences.getBoolean("follow_time", true)
                ? clock.get(Calendar.HOUR_OF_DAY) + clock.get(Calendar.MINUTE) / 60f
                : preferences.getFloat("time_hours", 16f);
        current = new Snapshot(charging, percent, playing, hours,
                preferences.getInt("weather", 0), preferences.getBoolean("paused", false),
                chargingMode != 0 || mediaMode != 0, preferences.getBoolean("cinematic", true),
                selectedCar(preferences));
        sampledAt = now;
        return current;
    }

    static int selectedCar(SharedPreferences preferences) {
        return Snapshot.normalizeCarModel(preferences.getInt("car_model", Snapshot.TOURER));
    }

    @Override public String load() { return latestState == null ? "" : latestState; }

    @Override public void save(String serialized) {
        if (serialized == null || serialized.isEmpty()) return;
        latestState = serialized;
        preferences.edit().putString("state", serialized).apply();
    }

    @Override public synchronized void report(String message) {
        if (message == null || message.equals(lastReport)) return;
        lastReport = message;
        preferences.edit().putString("status", message).apply();
    }

    void close() {
        preferences.unregisterOnSharedPreferenceChangeListener(preferenceListener);
        if (registered) {
            context.unregisterReceiver(batteryReceiver);
            registered = false;
        }
        // Last immutable checkpoint remains available even after the GL surface has gone.
        if (latestState != null && !latestState.isEmpty()) {
            preferences.edit().putString("state", latestState).commit();
        }
    }
}
