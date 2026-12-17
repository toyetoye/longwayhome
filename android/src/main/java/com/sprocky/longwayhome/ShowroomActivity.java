package com.sprocky.longwayhome;

import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.core.view.ViewCompat;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.sprocky.longwayhome.core.PlateArt;
import com.sprocky.longwayhome.core.ShowroomApplication;
import java.util.ArrayList;

/* loaded from: classes4.dex */
public final class ShowroomActivity extends AndroidApplication {
    private TextView colorName;
    private volatile int model;
    private SharedPreferences preferences;
    static final String[] MODEL_NAMES = {"Tourer", "Compact", "Trail SUV"};
    static final int[] COLORS = {-1, 14277078, 9080723, 1908514, 8003356, 12071467, 15039269, 14923068, 3104080, 2051983, 2308445, 5975418, 13218442};
    static final String[] COLOR_NAMES = {"Original", "Pearl white", "Silver", "Black", "Wine", "Red", "Orange", "Yellow", "Green", "Blue", "Navy", "Purple", "Sand"};
    private final int ink = Color.rgb(38, 59, 48);
    private final int muted = Color.rgb(94, Input.Keys.BUTTON_THUMBR, 91);
    private final int green = Color.rgb(75, 104, 71);
    private final int paper = Color.rgb(246, 244, 235);
    private volatile int color = -1;
    private volatile String plate = "";
    private final ArrayList<Button> modelButtons = new ArrayList<>();
    private final ArrayList<View> swatches = new ArrayList<>();

    private int dp(int i) {
        return Math.round(getResources().getDisplayMetrics().density * i);
    }

    private void heading(LinearLayout linearLayout, String str) {
        text(linearLayout, str.toUpperCase(), 12, this.green, 14).setLetterSpacing(0.08f);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$0(int i, View view) {
        this.model = i;
        this.preferences.edit().putInt("car_model", i).apply();
        refresh();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$1(int i, View view) {
        this.color = COLORS[i];
        this.preferences.edit().putInt("car_color", COLORS[i]).apply();
        refresh();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$2(View view) {
        finish();
    }

    private void refresh() {
        int i = 0;
        while (true) {
            if (i >= this.modelButtons.size()) {
                break;
            }
            Button button = this.modelButtons.get(i);
            boolean z = i == this.model;
            button.setBackgroundTintList(ColorStateList.valueOf(z ? this.green : Color.rgb(226, 223, 211)));
            button.setTextColor(z ? -1 : this.ink);
            i++;
        }
        for (int i2 = 0; i2 < this.swatches.size(); i2++) {
            boolean z2 = COLORS[i2] == this.color;
            GradientDrawable gradientDrawable = new GradientDrawable();
            gradientDrawable.setCornerRadius(dp(10));
            if (COLORS[i2] < 0) {
                gradientDrawable.setColors(new int[]{Color.rgb(231, 164, 60), Color.rgb(Input.Keys.PRINT_SCREEN, Input.Keys.NUMPAD_2, Input.Keys.BUTTON_MODE)});
            } else {
                gradientDrawable.setColor(COLORS[i2] | ViewCompat.MEASURED_STATE_MASK);
            }
            gradientDrawable.setStroke(dp(z2 ? 3 : 1), z2 ? this.ink : Color.rgb(Input.Keys.F20, Input.Keys.F18, 176));
            this.swatches.get(i2).setBackground(gradientDrawable);
            if (z2 && this.colorName != null) {
                this.colorName.setText(COLOR_NAMES[i2]);
            }
        }
    }

    private LinearLayout row(LinearLayout linearLayout) {
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = dp(4);
        linearLayout.addView(linearLayout2, layoutParams);
        return linearLayout2;
    }

    private TextView text(LinearLayout linearLayout, String str, int i, int i2, int i3) {
        TextView textView = new TextView(this);
        textView.setText(str);
        textView.setTextSize(i);
        textView.setTextColor(i2);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = dp(i3);
        linearLayout.addView(textView, layoutParams);
        return textView;
    }

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        int i;
        int i2;
        super.onCreate(bundle);
        int i3 = 0;
        this.preferences = getSharedPreferences("journey", 0);
        this.model = AndroidJourneyPlatform.selectedCar(this.preferences);
        this.color = AndroidJourneyPlatform.selectedColor(this.preferences);
        this.plate = AndroidJourneyPlatform.selectedPlate(this.preferences);
        AndroidApplicationConfiguration androidApplicationConfiguration = new AndroidApplicationConfiguration();
        androidApplicationConfiguration.useAccelerometer = false;
        androidApplicationConfiguration.useCompass = false;
        androidApplicationConfiguration.useGyroscope = false;
        androidApplicationConfiguration.useImmersiveMode = false;
        androidApplicationConfiguration.useGL30 = false;
        androidApplicationConfiguration.numSamples = 2;
        View initializeForView = initializeForView(new ShowroomApplication(new ShowroomApplication.Selection() { // from class: com.sprocky.longwayhome.ShowroomActivity.1
            @Override // com.sprocky.longwayhome.core.ShowroomApplication.Selection
            public int color() {
                return ShowroomActivity.this.color;
            }

            @Override // com.sprocky.longwayhome.core.ShowroomApplication.Selection
            public int model() {
                return ShowroomActivity.this.model;
            }

            @Override // com.sprocky.longwayhome.core.ShowroomApplication.Selection
            public String plate() {
                return ShowroomActivity.this.plate;
            }
        }), androidApplicationConfiguration);
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setBackgroundColor(this.paper);
        linearLayout.setFitsSystemWindows(true);
        float f = 1.0f;
        linearLayout.addView(initializeForView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        ScrollView scrollView = new ScrollView(this);
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(1);
        linearLayout2.setPadding(dp(20), dp(14), dp(20), dp(20));
        scrollView.addView(linearLayout2);
        linearLayout.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.15f));
        heading(linearLayout2, "Model");
        LinearLayout row = row(linearLayout2);
        for (int i4 = 0; i4 < MODEL_NAMES.length; i4++) {
            final int i5 = i4;
            Button button = new Button(this);
            button.setText(MODEL_NAMES[i4]);
            button.setAllCaps(false);
            button.setTextSize(15.0f);
            button.setOnClickListener(new View.OnClickListener() { // from class: com.sprocky.longwayhome.ShowroomActivity$$ExternalSyntheticLambda0
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    ShowroomActivity.this.lambda$onCreate$0(i5, view);
                }
            });
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, dp(48), 1.0f);
            if (i4 > 0) {
                layoutParams.leftMargin = dp(8);
            }
            row.addView(button, layoutParams);
            this.modelButtons.add(button);
        }
        heading(linearLayout2, "Colour");
        this.colorName = text(linearLayout2, "", 13, this.muted, 0);
        int i6 = 0;
        LinearLayout linearLayout3 = null;
        while (true) {
            i = 40;
            i2 = 3;
            if (i6 >= COLORS.length) {
                break;
            }
            if (i6 % 7 == 0) {
                linearLayout3 = row(linearLayout2);
            }
            final int i7 = i6;
            View view = new View(this);
            view.setContentDescription(COLOR_NAMES[i6]);
            view.setOnClickListener(new View.OnClickListener() { // from class: com.sprocky.longwayhome.ShowroomActivity$$ExternalSyntheticLambda1
                @Override // android.view.View.OnClickListener
                public final void onClick(View view2) {
                    ShowroomActivity.this.lambda$onCreate$1(i7, view2);
                }
            });
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(i3, dp(40), f);
            layoutParams2.setMargins(dp(3), dp(4), dp(3), dp(4));
            linearLayout3.addView(view, layoutParams2);
            this.swatches.add(view);
            i6++;
            i3 = 0;
            f = 1.0f;
        }
        int length = COLORS.length;
        while (length % 7 != 0) {
            LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(0, dp(i), 1.0f);
            layoutParams3.setMargins(dp(i2), dp(4), dp(i2), dp(4));
            linearLayout3.addView(new View(this), layoutParams3);
            length++;
            i = 40;
            i2 = 3;
        }
        heading(linearLayout2, "Number plate");
        EditText editText = new EditText(this);
        editText.setText(this.plate);
        editText.setHint("UP TO 8 CHARACTERS");
        editText.setSingleLine(true);
        editText.setTextSize(20.0f);
        editText.setTypeface(Typeface.MONOSPACE, 1);
        editText.setTextColor(this.ink);
        editText.setGravity(17);
        editText.setInputType(528385);
        editText.setFilters(new InputFilter[]{new InputFilter.AllCaps(), new InputFilter.LengthFilter(8)});
        editText.addTextChangedListener(new TextWatcher() { // from class: com.sprocky.longwayhome.ShowroomActivity.2
            @Override // android.text.TextWatcher
            public void afterTextChanged(Editable editable) {
                ShowroomActivity.this.plate = PlateArt.normalise(editable.toString());
                ShowroomActivity.this.preferences.edit().putString("car_plate", ShowroomActivity.this.plate).apply();
            }

            @Override // android.text.TextWatcher
            public void beforeTextChanged(CharSequence charSequence, int i8, int i9, int i10) {
            }

            @Override // android.text.TextWatcher
            public void onTextChanged(CharSequence charSequence, int i8, int i9, int i10) {
            }
        });
        linearLayout2.addView(editText, new LinearLayout.LayoutParams(-1, dp(56)));
        text(linearLayout2, "Letters, numbers, spaces and dashes. Leave it empty for a blank plate. Drag the car to turn it.", 13, this.muted, 4);
        Button button2 = new Button(this);
        button2.setText("Done");
        button2.setAllCaps(false);
        button2.setTextSize(16.0f);
        button2.setTextColor(-1);
        button2.setBackgroundTintList(ColorStateList.valueOf(this.green));
        button2.setOnClickListener(new View.OnClickListener() { // from class: com.sprocky.longwayhome.ShowroomActivity$$ExternalSyntheticLambda2
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                ShowroomActivity.this.lambda$onCreate$2(view2);
            }
        });
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(-1, dp(54));
        layoutParams4.topMargin = dp(18);
        linearLayout2.addView(button2, layoutParams4);
        setContentView(linearLayout);
        refresh();
    }
}
