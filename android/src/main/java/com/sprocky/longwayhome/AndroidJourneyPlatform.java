package com.sprocky.longwayhome;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import androidx.core.app.NotificationCompat;
import com.sprocky.longwayhome.core.CityWeather;
import com.sprocky.longwayhome.core.JourneyPlatform;
import com.sprocky.longwayhome.core.PlateArt;
import java.time.LocalDate;
import java.util.Calendar;
import java.util.concurrent.ConcurrentHashMap;

/* loaded from: classes4.dex */
final class AndroidJourneyPlatform implements JourneyPlatform {
    static final String PREFERENCES = "journey";
    private final AudioManager audio;
    private final String builtCity;
    private final Context context;
    private volatile JourneyPlatform.Snapshot current;
    private final Runnable invalidate;
    private volatile String latestState;
    private volatile boolean plugged;
    private final SharedPreferences preferences;
    private boolean registered;
    private volatile int battery = 50;
    private volatile long sampledAt = -2000;
    private String lastReport = "";
    private final SharedPreferences.OnSharedPreferenceChangeListener preferenceListener = new SharedPreferences.OnSharedPreferenceChangeListener() { // from class: com.sprocky.longwayhome.AndroidJourneyPlatform$$ExternalSyntheticLambda0
        @Override // android.content.SharedPreferences.OnSharedPreferenceChangeListener
        public final void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String str) {
            AndroidJourneyPlatform.this.lambda$new$0(sharedPreferences, str);
        }
    };
    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() { // from class: com.sprocky.longwayhome.AndroidJourneyPlatform.1
        @Override // android.content.BroadcastReceiver
        public void onReceive(Context context, Intent intent) {
            AndroidJourneyPlatform.this.acceptBattery(intent);
        }
    };
    private final ConcurrentHashMap<String, String> cityStates = new ConcurrentHashMap<>();

    AndroidJourneyPlatform(Context context, Runnable runnable) {
        this.builtCity = context.getString(R.string.journey_city);
        this.invalidate = runnable;
        this.context = context.getApplicationContext();
        this.preferences = this.context.getSharedPreferences(PREFERENCES, 0);
        this.audio = (AudioManager) this.context.getSystemService("audio");
        this.latestState = this.preferences.getString("state", "");
        this.preferences.registerOnSharedPreferenceChangeListener(this.preferenceListener);
        IntentFilter intentFilter = new IntentFilter("android.intent.action.BATTERY_CHANGED");
        Intent registerReceiver = Build.VERSION.SDK_INT >= 33 ? this.context.registerReceiver(this.batteryReceiver, intentFilter, 4) : this.context.registerReceiver(this.batteryReceiver, intentFilter);
        this.registered = true;
        acceptBattery(registerReceiver);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void acceptBattery(Intent intent) {
        if (intent == null) {
            return;
        }
        int intExtra = intent.getIntExtra("scale", 100);
        this.battery = Math.max(0, Math.min(100, intExtra > 0 ? Math.round((intent.getIntExtra("level", 50) * 100.0f) / intExtra) : 50));
        this.plugged = intent.getIntExtra("plugged", 0) != 0;
        this.sampledAt = -2000L;
        requestFrame();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0(SharedPreferences sharedPreferences, String str) {
        if (str == null || !(str.startsWith("state") || NotificationCompat.CATEGORY_STATUS.equals(str))) {
            this.sampledAt = -2000L;
            requestFrame();
        }
    }

    private void requestFrame() {
        if (this.invalidate != null) {
            this.invalidate.run();
        }
    }

    static int selectedCar(SharedPreferences sharedPreferences) {
        return JourneyPlatform.Snapshot.normalizeCarModel(sharedPreferences.getInt("car_model", 0));
    }

    static int selectedColor(SharedPreferences sharedPreferences) {
        try {
            int i = sharedPreferences.getInt("car_color", -1);
            if (i < 0) {
                return -1;
            }
            return 16777215 & i;
        } catch (ClassCastException e) {
            return -1;
        }
    }

    static String selectedPlate(SharedPreferences sharedPreferences) {
        try {
            return PlateArt.normalise(sharedPreferences.getString("car_plate", ""));
        } catch (ClassCastException e) {
            return "";
        }
    }

    @Override // com.sprocky.longwayhome.core.JourneyPlatform
    public String city() {
        try {
            return this.preferences.getString("city", this.builtCity);
        } catch (ClassCastException e) {
            return this.builtCity;
        }
    }

    void close() {
        this.preferences.unregisterOnSharedPreferenceChangeListener(this.preferenceListener);
        if (this.registered) {
            this.context.unregisterReceiver(this.batteryReceiver);
            this.registered = false;
        }
        if (this.latestState == null || this.latestState.isEmpty()) {
            return;
        }
        this.preferences.edit().putString("state", this.latestState).commit();
    }

    @Override // com.sprocky.longwayhome.core.JourneyPlatform
    public String load() {
        return this.latestState == null ? "" : this.latestState;
    }

    @Override // com.sprocky.longwayhome.core.JourneyPlatform
    public String load(String str) {
        String str2 = this.cityStates.get(str);
        if (str2 == null) {
            str2 = this.preferences.getString("state_" + str, null);
            if (str2 == null) {
                str2 = str.equals(this.builtCity) ? load() : "";
            }
            this.cityStates.put(str, str2);
        }
        return str2;
    }

    @Override // com.sprocky.longwayhome.core.JourneyPlatform
    public synchronized void report(String str) {
        if (str != null) {
            if (!str.equals(this.lastReport)) {
                this.lastReport = str;
                this.preferences.edit().putString(NotificationCompat.CATEGORY_STATUS, str).apply();
            }
        }
    }

    @Override // com.sprocky.longwayhome.core.JourneyPlatform
    public void save(String str) {
        if (str == null || str.isEmpty()) {
            return;
        }
        this.latestState = str;
        this.preferences.edit().putString("state", str).apply();
    }

    @Override // com.sprocky.longwayhome.core.JourneyPlatform
    public void save(String str, String str2) {
        if (str2 == null || str2.isEmpty()) {
            return;
        }
        this.cityStates.put(str, str2);
        this.preferences.edit().putString("state_" + str, str2).apply();
    }

    @Override // com.sprocky.longwayhome.core.JourneyPlatform
    public JourneyPlatform.Snapshot snapshot() {
        boolean z;
        long elapsedRealtime = SystemClock.elapsedRealtime();
        JourneyPlatform.Snapshot snapshot = this.current;
        if (snapshot != null && elapsedRealtime - this.sampledAt < 1000) {
            return snapshot;
        }
        int i = this.preferences.getInt("charging_mode", 0);
        int i2 = this.preferences.getInt("media_mode", 0);
        boolean z2 = i == 0 ? this.plugged : i == 1;
        int i3 = i == 0 ? this.battery : this.preferences.getInt("test_battery", 55);
        if (i2 != 0 || this.audio == null) {
            if (i2 == 1) {
                z = true;
            }
            z = false;
        } else {
            try {
                z = this.audio.isMusicActive();
            } catch (RuntimeException e) {
                Log.w("LongWayHome", "Media activity unavailable", e);
            }
        }
        Calendar calendar = Calendar.getInstance();
        int weather = this.preferences.getInt("weather", 0);
        if (this.preferences.getBoolean("weather_live", false)) {
            weather = CityWeather.cachedOrFetch(this.city(), weather);
        }
        this.current = new JourneyPlatform.Snapshot(z2, i3, z, this.preferences.getBoolean("follow_time", true) ? calendar.get(11) + (calendar.get(12) / 60.0f) : this.preferences.getFloat("time_hours", 16.0f), weather, this.preferences.getBoolean("paused", false), (i == 0 && i2 == 0) ? false : true, this.preferences.getBoolean("cinematic", true), selectedCar(this.preferences), selectedColor(this.preferences), selectedPlate(this.preferences)).dated((int) LocalDate.now().toEpochDay(), calendar.get(2) + 1, calendar.get(5)).scenic(this.preferences.getBoolean("scenic", true)).fares(this.preferences.getBoolean("fares", true));
        this.sampledAt = elapsedRealtime;
        return this.current;
    }
}
