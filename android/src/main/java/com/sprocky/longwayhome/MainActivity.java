package com.sprocky.longwayhome;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowInsets;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.SpinnerAdapter;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import com.sprocky.longwayhome.core.CityHost;
import java.util.Locale;

/* loaded from: classes4.dex */
public final class MainActivity extends Activity {
    private PlayBillingBridge billing;
    private LinearLayout content;
    private SharedPreferences preferences;
    private TextView status;
    private TextView tierLabel;
    private final int ink = Color.rgb(38, 59, 48);
    private final int muted = Color.rgb(94, 107, 91);
    private final int green = Color.rgb(75, 104, 71);
    private final int paper = Color.rgb(246, 244, 235);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable statusUpdate = new Runnable() { // from class: com.sprocky.longwayhome.MainActivity.1
        @Override // java.lang.Runnable
        public void run() {
            if (MainActivity.this.status != null) {
                MainActivity.this.status.setText(MainActivity.this.preferences.getString("status", "Ready for the first journey."));
            }
            MainActivity.this.handler.postDelayed(this, 1500L);
        }
    };

    private void choose(String str, final String str2, String[] strArr, int i) {
        label(str, 13, this.muted, 14);
        Spinner spinner = new Spinner(this);
        spinner.setTag(str2);
        spinner.setContentDescription(str);
        ArrayAdapter arrayAdapter = new ArrayAdapter(this, android.R.layout.simple_spinner_item, strArr);
        arrayAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter((SpinnerAdapter) arrayAdapter);
        int i2 = this.preferences.getInt(str2, i);
        spinner.setSelection((i2 < 0 || i2 >= strArr.length) ? i : i2);
        spinner.setMinimumHeight(dp(48));
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() { // from class: com.sprocky.longwayhome.MainActivity.2
            @Override // android.widget.AdapterView.OnItemSelectedListener
            public void onItemSelected(AdapterView<?> adapterView, View view, int i3, long j) {
                MainActivity.this.preferences.edit().putInt(str2, i3).apply();
                if (view instanceof TextView) {
                    ((TextView) view).setTextColor(MainActivity.this.ink);
                }
            }

            @Override // android.widget.AdapterView.OnItemSelectedListener
            public void onNothingSelected(AdapterView<?> adapterView) {
            }
        });
        this.content.addView(spinner, new LinearLayout.LayoutParams(-1, dp(48)));
    }

    private void chooseCity() {
        String string;
        final String[] strArr = CityHost.CITIES;
        label("Scene", 13, this.muted, 14);
        Spinner spinner = new Spinner(this);
        spinner.setTag("city");
        spinner.setContentDescription("Scene");
        ArrayAdapter arrayAdapter = new ArrayAdapter(this, android.R.layout.simple_spinner_item, CityHost.TITLES);
        arrayAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter((SpinnerAdapter) arrayAdapter);
        try {
            string = this.preferences.getString("city", getString(R.string.journey_city));
        } catch (ClassCastException e) {
            string = getString(R.string.journey_city);
        }
        int i = 0;
        for (int i2 = 0; i2 < strArr.length; i2++) {
            if (strArr[i2].equals(string)) {
                i = i2;
            }
        }
        spinner.setSelection(i);
        spinner.setMinimumHeight(dp(48));
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() { // from class: com.sprocky.longwayhome.MainActivity.3
            @Override // android.widget.AdapterView.OnItemSelectedListener
            public void onItemSelected(AdapterView<?> adapterView, View view, int i3, long j) {
                MainActivity.this.preferences.edit().putString("city", strArr[i3]).apply();
                if (view instanceof TextView) {
                    ((TextView) view).setTextColor(MainActivity.this.ink);
                }
            }

            @Override // android.widget.AdapterView.OnItemSelectedListener
            public void onNothingSelected(AdapterView<?> adapterView) {
            }
        });
        this.content.addView(spinner, new LinearLayout.LayoutParams(-1, dp(48)));
    }

    private int dp(int i) {
        return Math.round(getResources().getDisplayMetrics().density * i);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public String formatValue(int i, boolean z) {
        return z ? String.format(Locale.getDefault(), "%02d:%02d", Integer.valueOf(i / 4), Integer.valueOf((i % 4) * 15)) : i + "%";
    }

    private TextView label(String str, int i, int i2, int i3) {
        TextView textView = new TextView(this);
        textView.setText(str);
        textView.setTextColor(i2);
        textView.setTextSize(i);
        textView.setLineSpacing(dp(3), 1.0f);
        if (i >= 24) {
            textView.setTypeface(Typeface.create("sans-serif-medium", 0));
        }
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = dp(i3);
        this.content.addView(textView, layoutParams);
        return textView;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ WindowInsets lambda$onCreate$0(View view, WindowInsets windowInsets) {
        int systemWindowInsetTop;
        int systemWindowInsetBottom;
        if (Build.VERSION.SDK_INT >= 30) {
            Insets insets = windowInsets.getInsets(WindowInsets.Type.systemBars());
            systemWindowInsetTop = insets.top;
            systemWindowInsetBottom = insets.bottom;
        } else {
            systemWindowInsetTop = windowInsets.getSystemWindowInsetTop();
            systemWindowInsetBottom = windowInsets.getSystemWindowInsetBottom();
        }
        this.content.setPadding(dp(24), dp(24) + systemWindowInsetTop, dp(24), dp(24) + systemWindowInsetBottom);
        return windowInsets;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$1(View view) {
        openWallpaper();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$2(View view) {
        startActivity(new Intent(this, (Class<?>) ShowroomActivity.class));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$3(View view) {
        try {
            ClipboardManager clipboardManager = (ClipboardManager) getSystemService("clipboard");
            if (clipboardManager == null) {
                Toast.makeText(this, "Clipboard is unavailable on this device.", 1).show();
            } else {
                clipboardManager.setPrimaryClip(ClipData.newPlainText("The Long Way Home diagnostics", WallpaperDiagnostics.describe(this)));
                Toast.makeText(this, "Diagnostics copied. You can paste the report into our chat.", 1).show();
            }
        } catch (RuntimeException e) {
            Toast.makeText(this, "Clipboard is unavailable on this device.", 1).show();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$toggle$4(String str, CompoundButton compoundButton, boolean z) {
        this.preferences.edit().putBoolean(str, z).apply();
    }

    private void openWallpaper() {
        Intent intent = new Intent("android.service.wallpaper.CHANGE_LIVE_WALLPAPER");
        intent.putExtra("android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT", new ComponentName(this, (Class<?>) JourneyWallpaperService.class));
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            try {
                startActivity(new Intent("android.service.wallpaper.LIVE_WALLPAPER_CHOOSER"));
            } catch (ActivityNotFoundException e2) {
                Toast.makeText(this, "Open your device’s Wallpaper settings and choose The Long Way Home.", 1).show();
            }
        }
    }

    private void section(String str) {
        label(str, 18, this.ink, 28).setTypeface(Typeface.create("sans-serif-medium", 0));
    }

    private void slider(final String str, final String str2, int i, int i2, final boolean z) {
        final TextView label = label(str + " · " + formatValue(i2, z), 13, this.muted, 14);
        SeekBar seekBar = new SeekBar(this);
        seekBar.setMax(i);
        seekBar.setProgress(i2);
        seekBar.setContentDescription(str);
        seekBar.setProgressTintList(ColorStateList.valueOf(this.green));
        seekBar.setThumbTintList(ColorStateList.valueOf(this.green));
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.sprocky.longwayhome.MainActivity.4
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar2, int i3, boolean z2) {
                Switch r0;
                label.setText(str + " · " + MainActivity.this.formatValue(i3, z));
                if (!z) {
                    MainActivity.this.preferences.edit().putInt(str2, i3).apply();
                    return;
                }
                MainActivity.this.preferences.edit().putFloat(str2, i3 / 4.0f).apply();
                if (!z2 || (r0 = (Switch) MainActivity.this.content.findViewWithTag("follow_time")) == null) {
                    return;
                }
                r0.setChecked(false);
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStartTrackingTouch(SeekBar seekBar2) {
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStopTrackingTouch(SeekBar seekBar2) {
            }
        });
        this.content.addView(seekBar, new LinearLayout.LayoutParams(-1, dp(48)));
    }

    private void toggle(String str, final String str2, boolean z) {
        Switch r0 = new Switch(this);
        r0.setTag(str2);
        r0.setText(str);
        r0.setTextSize(15.0f);
        r0.setTextColor(this.ink);
        r0.setMinHeight(dp(52));
        r0.setChecked(this.preferences.getBoolean(str2, z));
        r0.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.sprocky.longwayhome.MainActivity$$ExternalSyntheticLambda4
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public final void onCheckedChanged(CompoundButton compoundButton, boolean z2) {
                MainActivity.this.lambda$toggle$4(str2, compoundButton, z2);
            }
        });
        this.content.addView(r0, new LinearLayout.LayoutParams(-1, -2));
    }

    @Override // android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        WallpaperDiagnostics.install(this);
        this.preferences = getSharedPreferences("journey", 0);
        this.billing = new PlayBillingBridge(this.preferences);
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(this.paper);
        this.content = new LinearLayout(this);
        this.content.setOrientation(1);
        this.content.setPadding(dp(24), dp(28), dp(24), dp(30));
        scrollView.addView(this.content);
        setContentView(scrollView);
        scrollView.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() { // from class: com.sprocky.longwayhome.MainActivity$$ExternalSyntheticLambda0
            @Override // android.view.View.OnApplyWindowInsetsListener
            public final WindowInsets onApplyWindowInsets(View view, WindowInsets windowInsets) {
                WindowInsets lambda$onCreate$0;
                lambda$onCreate$0 = MainActivity.this.lambda$onCreate$0(view, windowInsets);
                return lambda$onCreate$0;
            }
        });
        getWindow().getDecorView().setSystemUiVisibility(8208);
        label("THE LONG WAY HOME", 12, this.muted, 0);
        label("A little world.\nA continuing journey.", 30, this.ink, 8);
        boolean equals = "space".equals(getString(R.string.journey_city));
        label(equals ? "Lift off from the pad, pass the Moon, every planet and the Sun, then watch the solar system and the galaxy from outside. Your craft docks at a space station for as long as your phone is plugged in." : "Follow living streets across Lagos (Third Mainland & Lekki-Ikoyi Bridges) and New York City (Midtown & Brooklyn Bridge). Traffic follows real rush-hour rhythms, your car pulls into EV charging stations while your phone is plugged in, and roadside billboards pulse gently when music plays.", 16, this.muted, 14);
        Button button = new Button(this);
        button.setText("Preview & set wallpaper");
        button.setAllCaps(false);
        button.setTextSize(16.0f);
        button.setTextColor(-1);
        button.setBackgroundTintList(ColorStateList.valueOf(this.green));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, dp(56));
        layoutParams.topMargin = dp(24);
        this.content.addView(button, layoutParams);
        button.setOnClickListener(new View.OnClickListener() { // from class: com.sprocky.longwayhome.MainActivity$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$onCreate$1(view);
            }
        });
        this.status = label("Ready for the first journey.", 13, this.muted, 10);
        if (!equals) {
            section("Destination");
            chooseCity();
            label("Each city keeps its own journey: come back to one and the drive carries on from where you left it.", 13, this.muted, 4);
        }
        section(equals ? "Your craft" : "Your car");
        if (equals) {
            label("The rocket, the craft and the stations wear the colour chosen for your car as their trim.", 13, this.muted, 4);
        } else {
            choose("Vehicle model", "car_model", new String[]{"Tourer", "Compact", "Trail SUV"}, 0);
            label("A classic tourer, a small hatchback or a taller SUV. Your choice updates the wallpaper and is saved on this device.", 13, this.muted, 4);
        }
        Button button2 = new Button(this);
        button2.setText(equals ? "Open the car showroom to choose the colour" : "Open the showroom: colour and number plate");
        button2.setAllCaps(false);
        button2.setTextSize(15.0f);
        button2.setTextColor(-1);
        button2.setBackgroundTintList(ColorStateList.valueOf(this.green));
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, dp(52));
        layoutParams2.topMargin = dp(12);
        this.content.addView(button2, layoutParams2);
        button2.setOnClickListener(new View.OnClickListener() { // from class: com.sprocky.longwayhome.MainActivity$$ExternalSyntheticLambda2
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$onCreate$2(view);
            }
        });
        section("Atmosphere");
        toggle("Follow the time on your phone", "follow_time", true);
        slider("Chosen time", "time_hours", 95, Math.round(this.preferences.getFloat("time_hours", 16.0f) * 4.0f), true);
        if (equals) {
            label("The time of day shows at the launch pad: a night launch is floodlit. There is no weather in space.", 12, this.muted, 4);
        } else {
            toggle("Follow live city weather (hourly, no GPS)", "weather_live", false);
            choose("Weather mood", "weather", new String[]{"Clear skies", "Overcast", "Rain"}, 0);
            label("Live weather fetches hourly city conditions over HTTPS without using GPS. Manual mood applies when live weather is off; Lagos shows Harmattan haze in Dec-Feb and NYC shows winter snow.", 12, this.muted, 4);
        }
        section("Camera & motion");
        if (!equals) {
            toggle("Gentle close-ups at stops", "cinematic", true);
            toggle("Look away at the airport and the harbour", "scenic", true);
            toggle("Work as a taxi: pick up and set down passengers", "fares", true);
        }
        toggle("Pause the journey", "paused", false);
        label("The view follows the shape of the wallpaper surface. Rotation depends on your launcher’s orientation settings.", 12, this.muted, 8);
        section("Phone signals");
        String[] strArr = new String[3];
        if (equals) {
            strArr[0] = "Follow my phone";
            strArr[1] = "Try docking at a station";
            strArr[2] = "Try flying unplugged";
        } else {
            strArr[0] = "Follow my phone";
            strArr[1] = "Try a station stop";
            strArr[2] = "Try driving unplugged";
        }
        choose("Power connection", "charging_mode", strArr, 0);
        slider("Test battery level", "test_battery", 100, this.preferences.getInt("test_battery", 55), false);
        label(equals ? "The test battery level is used only when trying a power state." : "The test battery level is used only when trying a power state. A full battery shows the car as ready to leave.", 12, this.muted, 4);
        if (!equals) {
            choose("Media cue", "media_mode", new String[]{"Follow media playback", "Try the music cue", "Keep the cue quiet"}, 0);
            label("The wallpaper stays silent. Videos and other media may also trigger the cue.", 12, this.muted, 4);
        }
        section("Pro Pass & City Packs");
        this.tierLabel = label(this.billing.tierSummary(), 14, this.ink, 6);
        label("Free includes your starter city, Tourer, real-time daylight, charging stops and music cues. Pro Pass unlocks all cities, the full garage, custom showroom plates and live hourly weather.", 13, this.muted, 6);
        Button upgradeButton = new Button(this);
        upgradeButton.setText("Unlock Pro Pass");
        upgradeButton.setAllCaps(false);
        upgradeButton.setTextSize(15.0f);
        upgradeButton.setTextColor(-1);
        upgradeButton.setBackgroundTintList(ColorStateList.valueOf(this.green));
        LinearLayout.LayoutParams upgradeParams = new LinearLayout.LayoutParams(-1, dp(52));
        upgradeParams.topMargin = dp(12);
        this.content.addView(upgradeButton, upgradeParams);
        upgradeButton.setOnClickListener(view -> this.billing.launchProUpgrade(this, this::refreshTier));
        Button restoreButton = new Button(this);
        restoreButton.setText("Restore purchases");
        restoreButton.setAllCaps(false);
        restoreButton.setTextSize(15.0f);
        restoreButton.setTextColor(this.ink);
        LinearLayout.LayoutParams restoreParams = new LinearLayout.LayoutParams(-1, dp(48));
        restoreParams.topMargin = dp(8);
        this.content.addView(restoreButton, restoreParams);
        restoreButton.setOnClickListener(view -> this.billing.restorePurchases(this, this::refreshTier));
        section("The Long Way Home · 1.0.0");
        label("Your journey is saved per city on this device, ready to continue whenever you return.", 13, this.muted, 0);
        label(equals ? "One tour takes about ten minutes: the launch, the Earth and Moon, the planets out to Neptune, back in past Venus and Mercury to the Sun, then the whole solar system, the Sun's own journey, the Milky Way and its neighbours, and home." : "Look for rush-hour surges, pedestrians with umbrellas in wet weather, Harmattan skies in Lagos, winter snow in New York, EV charging station stops, and subtle equalizer cues on roadside billboards.", 13, this.muted, 12);
        label(equals ? "To try it: open the wallpaper preview, then use a test power state or plug in your phone and watch the craft make for the next station." : "To try it: open the wallpaper preview, watch a traffic light, then use a test power state or plug in your phone.", 13, this.muted, 12);
        section("Help with a display problem");
        label("If the wallpaper disappears after folding or unfolding, copy this report and paste it into our chat. It includes your phone model, app version and recent display events. Nothing is sent automatically.", 13, this.muted, 0);
        Button button3 = new Button(this);
        button3.setText("Copy diagnostics");
        button3.setAllCaps(false);
        button3.setTextSize(15.0f);
        button3.setTextColor(this.ink);
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, dp(52));
        layoutParams3.topMargin = dp(12);
        this.content.addView(button3, layoutParams3);
        button3.setOnClickListener(new View.OnClickListener() { // from class: com.sprocky.longwayhome.MainActivity$$ExternalSyntheticLambda3
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$onCreate$3(view);
            }
        });
    }

    @Override // android.app.Activity
    protected void onPause() {
        this.handler.removeCallbacks(this.statusUpdate);
        super.onPause();
    }

    @Override // android.app.Activity
    protected void onResume() {
        int selectedCar;
        super.onResume();
        this.handler.post(this.statusUpdate);
        View findViewWithTag = this.content == null ? null : this.content.findViewWithTag("car_model");
        if (!(findViewWithTag instanceof Spinner) || ((Spinner) findViewWithTag).getSelectedItemPosition() == (selectedCar = AndroidJourneyPlatform.selectedCar(this.preferences))) {
            refreshTier();
            return;
        }
        ((Spinner) findViewWithTag).setSelection(selectedCar);
        refreshTier();
    }

    private void refreshTier() {
        if (this.tierLabel != null && this.billing != null) {
            this.tierLabel.setText(this.billing.tierSummary());
        }
    }
}
