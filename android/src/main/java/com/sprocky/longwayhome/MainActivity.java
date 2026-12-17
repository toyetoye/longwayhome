package com.sprocky.longwayhome;

import android.app.Activity;
import android.app.WallpaperManager;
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
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Locale;

/** Ordinary native settings UI; the 3D renderer runs only in the wallpaper service. */
public final class MainActivity extends Activity {
    private final int ink = Color.rgb(38, 59, 48), muted = Color.rgb(94, 107, 91);
    private final int green = Color.rgb(75, 104, 71), paper = Color.rgb(246, 244, 235);
    private SharedPreferences preferences;
    private LinearLayout content;
    private TextView status;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable statusUpdate = new Runnable() {
        @Override public void run() {
            if (status != null) status.setText(preferences.getString("status", "Ready for the first journey."));
            handler.postDelayed(this, 1500);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        WallpaperDiagnostics.install(this);
        preferences = getSharedPreferences(AndroidJourneyPlatform.PREFERENCES, MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(paper);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(28), dp(24), dp(30));
        scroll.addView(content);
        setContentView(scroll);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            int top, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                top = bars.top; bottom = bars.bottom;
            } else { top = insets.getSystemWindowInsetTop(); bottom = insets.getSystemWindowInsetBottom(); }
            content.setPadding(dp(24), dp(24) + top, dp(24), dp(24) + bottom);
            return insets;
        });
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        label("THE LONG WAY HOME", 12, muted, 0);
        label("A little world.\nA continuing journey.", 30, ink, 8);
        label("Watch a changing world of town streets, countryside, rivers and woodland. Your car waits at the lights and stops for fuel when you plug in your phone.", 16, muted, 14);
        Button preview = new Button(this);
        preview.setText("Preview & set wallpaper");
        preview.setAllCaps(false);
        preview.setTextSize(16);
        preview.setTextColor(Color.WHITE);
        preview.setBackgroundTintList(ColorStateList.valueOf(green));
        LinearLayout.LayoutParams previewLayout = new LinearLayout.LayoutParams(-1, dp(56));
        previewLayout.topMargin = dp(24);
        content.addView(preview, previewLayout);
        preview.setOnClickListener(view -> openWallpaper());
        status = label("Ready for the first journey.", 13, muted, 10);

        section("Your car");
        choose("Vehicle model", "car_model", new String[]{"Tourer", "Compact", "Trail SUV"}, 0);
        label("A classic tourer, a small hatchback or a taller SUV. Your choice updates the wallpaper and is saved on this device.", 13, muted, 4);

        section("Atmosphere");
        toggle("Follow the time on your phone", "follow_time", true);
        slider("Chosen time", "time_hours", 95,
                Math.round(preferences.getFloat("time_hours", 16f) * 4f), true);
        choose("Weather mood", "weather", new String[]{"Clear skies", "Overcast", "Rain"}, 0);
        label("Weather is chosen here in this build. Live weather is a later addition.", 12, muted, 4);

        section("Camera & motion");
        toggle("Gentle close-ups at stops", "cinematic", true);
        toggle("Pause the journey", "paused", false);
        label("The view follows the shape of the wallpaper surface. Rotation depends on your launcher’s orientation settings.", 12, muted, 8);

        section("Phone signals");
        choose("Power connection", "charging_mode",
                new String[]{"Follow my phone", "Try a refuelling stop", "Try driving unplugged"}, 0);
        slider("Test battery level", "test_battery", 100, preferences.getInt("test_battery", 55), false);
        label("The test battery level is used only when trying a power state. Full charge finishes refuelling.", 12, muted, 4);
        choose("Media cue", "media_mode",
                new String[]{"Follow media playback", "Try the music cue", "Keep the cue quiet"}, 0);
        label("The wallpaper stays silent. Videos and other media may also trigger the cue.", 12, muted, 4);

        section("Early preview · 0.3.0");
        label("Your journey is saved on this device, ready to continue when you return.", 13, muted, 0);
        label("Look for people waiting at crossings, leaves moving in the breeze and water beside the road. Districts change as the journey continues.", 13, muted, 12);
        label("To try it: open the wallpaper preview, watch a traffic light, then use a test power state or plug in your phone.", 13, muted, 12);

        section("Help with a display problem");
        label("If the wallpaper disappears after folding or unfolding, copy this report and paste it into our chat. It includes your phone model, app version and recent display events. Nothing is sent automatically.", 13, muted, 0);
        Button copyDiagnostics = new Button(this);
        copyDiagnostics.setText("Copy diagnostics");
        copyDiagnostics.setAllCaps(false);
        copyDiagnostics.setTextSize(15);
        copyDiagnostics.setTextColor(ink);
        LinearLayout.LayoutParams diagnosticsLayout = new LinearLayout.LayoutParams(-1, dp(52));
        diagnosticsLayout.topMargin = dp(12);
        content.addView(copyDiagnostics, diagnosticsLayout);
        copyDiagnostics.setOnClickListener(view -> {
            try {
                ClipboardManager clipboard = (ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                if (clipboard == null) {
                    Toast.makeText(this, "Clipboard is unavailable on this device.", Toast.LENGTH_LONG).show();
                    return;
                }
                clipboard.setPrimaryClip(ClipData.newPlainText("The Long Way Home diagnostics", WallpaperDiagnostics.describe(this)));
                Toast.makeText(this, "Diagnostics copied. You can paste the report into our chat.", Toast.LENGTH_LONG).show();
            } catch (RuntimeException unavailable) {
                Toast.makeText(this, "Clipboard is unavailable on this device.", Toast.LENGTH_LONG).show();
            }
        });
    }

    private void openWallpaper() {
        Intent specific = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
        specific.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                new ComponentName(this, JourneyWallpaperService.class));
        try { startActivity(specific); }
        catch (ActivityNotFoundException unavailable) {
            try { startActivity(new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)); }
            catch (ActivityNotFoundException error) {
                Toast.makeText(this, "Open your device’s Wallpaper settings and choose The Long Way Home.", Toast.LENGTH_LONG).show();
            }
        }
    }

    private TextView label(String text, int sp, int color, int marginTop) {
        TextView view = new TextView(this);
        view.setText(text); view.setTextColor(color); view.setTextSize(sp);
        view.setLineSpacing(dp(3), 1);
        if (sp >= 24) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
        layout.topMargin = dp(marginTop);
        content.addView(view, layout);
        return view;
    }

    private void section(String title) {
        TextView heading = label(title, 18, ink, 28);
        heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    private void toggle(String title, String key, boolean defaultValue) {
        Switch control = new Switch(this);
        control.setTag(key);
        control.setText(title); control.setTextSize(15); control.setTextColor(ink);
        control.setMinHeight(dp(52)); control.setChecked(preferences.getBoolean(key, defaultValue));
        control.setOnCheckedChangeListener((view, checked) -> preferences.edit().putBoolean(key, checked).apply());
        content.addView(control, new LinearLayout.LayoutParams(-1, -2));
    }

    private void choose(String title, String key, String[] options, int fallback) {
        label(title, 13, muted, 14);
        Spinner spinner = new Spinner(this);
        spinner.setTag(key);
        spinner.setContentDescription(title);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        int selected = preferences.getInt(key, fallback);
        spinner.setSelection(selected >= 0 && selected < options.length ? selected : fallback);
        spinner.setMinimumHeight(dp(48));
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                preferences.edit().putInt(key, position).apply();
                if (view instanceof TextView) ((TextView) view).setTextColor(ink);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        content.addView(spinner, new LinearLayout.LayoutParams(-1, dp(48)));
    }

    private void slider(String title, String key, int maximum, int value, boolean time) {
        TextView caption = label(title + " · " + formatValue(value, time), 13, muted, 14);
        SeekBar slider = new SeekBar(this);
        slider.setMax(maximum); slider.setProgress(value); slider.setContentDescription(title);
        slider.setProgressTintList(ColorStateList.valueOf(green));
        slider.setThumbTintList(ColorStateList.valueOf(green));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar view, int progress, boolean fromUser) {
                caption.setText(title + " · " + formatValue(progress, time));
                if (time) {
                    preferences.edit().putFloat(key, progress / 4f).apply();
                    if (fromUser) {
                        Switch followTime = content.findViewWithTag("follow_time");
                        if (followTime != null) followTime.setChecked(false);
                    }
                }
                else preferences.edit().putInt(key, progress).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar view) { }
            @Override public void onStopTrackingTouch(SeekBar view) { }
        });
        content.addView(slider, new LinearLayout.LayoutParams(-1, dp(48)));
    }

    private String formatValue(int value, boolean time) {
        return time ? String.format(Locale.getDefault(), "%02d:%02d", value / 4, (value % 4) * 15) : value + "%";
    }
    private int dp(int value) { return Math.round(getResources().getDisplayMetrics().density * value); }
    @Override protected void onResume() { super.onResume(); handler.post(statusUpdate); }
    @Override protected void onPause() { handler.removeCallbacks(statusUpdate); super.onPause(); }
}
