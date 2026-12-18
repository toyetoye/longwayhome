package com.sprocky.longwayhome;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import com.sprocky.longwayhome.core.CityWeather;
import com.sprocky.longwayhome.core.Compat;
import com.sprocky.longwayhome.core.Entitlements;
import com.sprocky.longwayhome.core.FlagSet;
import com.sprocky.longwayhome.core.Grants;
import com.sprocky.longwayhome.core.JourneyPlatform;
import com.sprocky.longwayhome.core.OwnerState;
import com.sprocky.longwayhome.core.PlateArt;
import com.sprocky.longwayhome.core.Trial;
import java.time.LocalDate;
import java.util.Calendar;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/* loaded from: classes4.dex */
final class AndroidJourneyPlatform implements JourneyPlatform {
    static final String PREFERENCES = "journey";
    static final String PROGRESS_PREFERENCES = "journey_progress";
    private final AudioManager audio;
    private final String builtCity;
    private final Context context;
    private volatile JourneyPlatform.Snapshot current;
    private final Runnable invalidate;
    private volatile String latestState;
    private volatile boolean plugged;
    private final SharedPreferences preferences;
    private final SharedPreferences progressPreferences;
    private boolean registered;
    private volatile int battery = 50;
    private volatile boolean batteryInitialized;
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
        this.progressPreferences = this.context.getSharedPreferences(PROGRESS_PREFERENCES, 0);
        this.audio = (AudioManager) this.context.getSystemService("audio");
        migrateProgressIfNeeded();
        this.latestState = this.progressPreferences.getString("state", "");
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
        int nextBattery = Math.max(0, Math.min(100, intExtra > 0 ? Math.round((intent.getIntExtra("level", 50) * 100.0f) / intExtra) : 50));
        boolean nextPlugged = intent.getIntExtra("plugged", 0) != 0;
        if (this.batteryInitialized && nextBattery == this.battery && nextPlugged == this.plugged) {
            return;
        }
        this.battery = nextBattery;
        this.plugged = nextPlugged;
        this.batteryInitialized = true;
        this.sampledAt = -2000L;
        requestFrame();
    }

    private void migrateProgressIfNeeded() {
        if (this.progressPreferences.getBoolean("migrated_v1", false)) {
            return;
        }
        SharedPreferences.Editor target = this.progressPreferences.edit();
        String legacyState = this.preferences.getString("state", null);
        if (legacyState != null && !legacyState.isEmpty() && this.progressPreferences.getString("state", null) == null) {
            target.putString("state", legacyState);
        }
        Map<String, ?> all = this.preferences.getAll();
        if (all != null) {
            for (Map.Entry<String, ?> entry : all.entrySet()) {
                String key = entry.getKey();
                if (key != null && key.startsWith("state_") && entry.getValue() instanceof String) {
                    String val = (String) entry.getValue();
                    if (!val.isEmpty() && this.progressPreferences.getString(key, null) == null) {
                        target.putString(key, val);
                    }
                }
            }
        }
        target.putBoolean("migrated_v1", true).apply();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0(SharedPreferences sharedPreferences, String str) {
        if (str == null || !(str.startsWith("state") || "status".equals(str))) {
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

    static boolean isKeyguardLocked(Context context) {
        if (context == null) {
            return false;
        }
        try {
            KeyguardManager km = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
            return km != null && km.isKeyguardLocked();
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    static OwnerState loadRequestedOwnerState(SharedPreferences sharedPreferences) {
        if (sharedPreferences == null) {
            return OwnerState.defaults();
        }
        try {
            String raw = sharedPreferences.getString("owner_state_v1", null);
            if (raw != null && !raw.isEmpty()) {
                return OwnerState.fromJson(raw);
            }
        } catch (ClassCastException ignored) {
        }
        return OwnerState.fromLegacy(
                selectedCar(sharedPreferences),
                selectedColor(sharedPreferences),
                selectedPlate(sharedPreferences)
        );
    }

    @Override // com.sprocky.longwayhome.core.JourneyPlatform
    public Grants grants() {
        Trial activeTrial = TrialStore.readAndAdvance(this.context, System.currentTimeMillis());
        return GrantStore.readGrants(this.context, BuildConfig.PREVIEW_UNLOCK_ALL, activeTrial);
    }

    @Override // com.sprocky.longwayhome.core.JourneyPlatform
    public OwnerState ownerState() {
        Grants activeGrants = grants();
        OwnerState requested = loadRequestedOwnerState(this.preferences);
        return Compat.resolveEffective(requested, activeGrants, System.currentTimeMillis());
    }

    @Override // com.sprocky.longwayhome.core.JourneyPlatform
    public String city() {
        Grants activeGrants = grants();
        String chosen;
        try {
            chosen = this.preferences.getString("city", activeGrants.starterCity());
        } catch (ClassCastException e) {
            chosen = activeGrants.starterCity();
        }
        if ("space".equals(this.builtCity)) {
            return this.builtCity;
        }
        return Entitlements.canEnterCity(chosen, activeGrants) ? chosen : activeGrants.starterCity();
    }

    void close() {
        this.preferences.unregisterOnSharedPreferenceChangeListener(this.preferenceListener);
        if (this.registered) {
            try {
                this.context.unregisterReceiver(this.batteryReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            this.registered = false;
        }
        SharedPreferences.Editor editor = this.progressPreferences.edit();
        boolean dirty = false;
        String latest = this.latestState;
        if (latest != null && !latest.isEmpty()) {
            editor.putString("state", latest);
            dirty = true;
        }
        for (Map.Entry<String, String> entry : this.cityStates.entrySet()) {
            String city = entry.getKey();
            String state = entry.getValue();
            if (city != null && !city.isEmpty() && state != null && !state.isEmpty()) {
                editor.putString("state_" + city, state);
                dirty = true;
            }
        }
        if (dirty) {
            editor.commit();
        }
    }

    @Override // com.sprocky.longwayhome.core.JourneyPlatform
    public String load() {
        return this.latestState == null ? "" : this.latestState;
    }

    @Override // com.sprocky.longwayhome.core.JourneyPlatform
    public String load(String str) {
        String str2 = this.cityStates.get(str);
        if (str2 == null) {
            str2 = this.progressPreferences.getString("state_" + str, null);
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
                this.progressPreferences.edit().putString("status", str).apply();
            }
        }
    }

    @Override // com.sprocky.longwayhome.core.JourneyPlatform
    public void save(String str) {
        if (str == null || str.isEmpty()) {
            return;
        }
        this.latestState = str;
        this.progressPreferences.edit().putString("state", str).apply();
    }

    @Override // com.sprocky.longwayhome.core.JourneyPlatform
    public void save(String str, String str2) {
        if (str2 == null || str2.isEmpty()) {
            return;
        }
        this.cityStates.put(str, str2);
        this.progressPreferences.edit().putString("state_" + str, str2).apply();
    }

    @Override // com.sprocky.longwayhome.core.JourneyPlatform
    public JourneyPlatform.Snapshot snapshot() {
        long elapsedRealtime = SystemClock.elapsedRealtime();
        JourneyPlatform.Snapshot snapshot = this.current;
        if (snapshot != null && elapsedRealtime - this.sampledAt < 1000) {
            return snapshot;
        }
        int i = this.preferences.getInt("charging_mode", 0);
        int i2 = this.preferences.getInt("media_mode", 0);
        boolean z2 = i == 0 ? this.plugged : i == 1;
        int i3 = i == 0 ? this.battery : this.preferences.getInt("test_battery", 55);
        boolean mediaActive = false;
        if (i2 == 1) {
            mediaActive = true;
        } else if (i2 == 0 && this.audio != null) {
            try {
                mediaActive = this.audio.isMusicActive();
            } catch (RuntimeException e) {
                Log.w("LongWayHome", "Media activity unavailable", e);
            }
        }
        Calendar calendar = Calendar.getInstance();
        int epochDay = (int) LocalDate.now().toEpochDay();
        int month = calendar.get(2) + 1;
        int dayOfMonth = calendar.get(5);
        CityWeather.Policy weatherPolicy = this.preferences.getBoolean("weather_seasonal", true)
                ? CityWeather.Policy.SEASONAL
                : CityWeather.Policy.MANUAL;
        int weather = CityWeather.resolve(weatherPolicy, this.city(), this.preferences.getInt("weather", 0), month, epochDay, FlagSet.defaults());
        OwnerState effective = this.ownerState();
        this.current = new JourneyPlatform.Snapshot(
                z2,
                i3,
                mediaActive,
                this.preferences.getBoolean("follow_time", true) ? calendar.get(11) + (calendar.get(12) / 60.0f) : this.preferences.getFloat("time_hours", 16.0f),
                weather,
                this.preferences.getBoolean("paused", false),
                (i == 0 && i2 == 0) ? false : true,
                this.preferences.getBoolean("cinematic", true),
                effective.carModel(),
                effective.carColor(),
                effective.carPlate()
        ).dated(epochDay, month, dayOfMonth)
                .scenic(this.preferences.getBoolean("scenic", true))
                .fares(this.preferences.getBoolean("fares", true))
                .withOwnerState(effective);
        this.sampledAt = elapsedRealtime;
        return this.current;
    }
}
