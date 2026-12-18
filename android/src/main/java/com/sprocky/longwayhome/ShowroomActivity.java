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
import com.badlogic.gdx.Input;
import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.sprocky.longwayhome.core.Compat;
import com.sprocky.longwayhome.core.Entitlements;
import com.sprocky.longwayhome.core.Grants;
import com.sprocky.longwayhome.core.OwnerState;
import com.sprocky.longwayhome.core.PlateArt;
import com.sprocky.longwayhome.core.RoofMount;
import com.sprocky.longwayhome.core.ShowroomApplication;
import com.sprocky.longwayhome.core.Trial;
import java.io.IOException;
import java.util.ArrayList;

/* loaded from: classes4.dex */
public final class ShowroomActivity extends AndroidApplication {
    private TextView colorName;
    private volatile int model;
    private SharedPreferences preferences;
    static final String[] MODEL_NAMES = {"Tourer", "Compact", "Trail SUV"};
    static final String[] PLATE_STYLE_IDS = {Compat.PLATE_PLAIN, Compat.PLATE_LAGOS, Compat.PLATE_NYC};
    static final String[] PLATE_STYLE_NAMES = {"Classic", "Lagos", "NYC"};
    static final String[] CARGO_IDS = {Compat.CARGO_NONE, Compat.CARGO_LUGGAGE, Compat.CARGO_BASKET, Compat.CARGO_SURF};
    static final String[] CARGO_NAMES = {"None", "Roof Box", "Basket", "Surf"};
    static final String[] FINISH_IDS = {Compat.FINISH_STANDARD, Compat.FINISH_MATTE, Compat.FINISH_SATIN, Compat.FINISH_CLEARCOAT};
    static final String[] FINISH_NAMES = {"Standard", "Matte", "Satin", "Clearcoat"};
    static final String[] OPTICS_IDS = {Compat.OPTICS_HALOGEN, Compat.OPTICS_LED, Compat.OPTICS_AMBER};
    static final String[] OPTICS_NAMES = {"Halogen", "LED", "Amber"};
    static final int[] COLORS = {-1, 14277078, 9080723, 1908514, 8003356, 12071467, 15039269, 14923068, 3104080, 2051983, 2308445, 5975418, 13218442};
    static final String[] COLOR_NAMES = {"Original", "Pearl white", "Silver", "Black", "Wine", "Red", "Orange", "Yellow", "Green", "Blue", "Navy", "Purple", "Sand"};
    private final int ink = Color.rgb(38, 59, 48);
    private final int muted = Color.rgb(94, Input.Keys.BUTTON_THUMBR, 91);
    private final int green = Color.rgb(75, 104, 71);
    private final int paper = Color.rgb(246, 244, 235);
    private volatile int color = -1;
    private volatile String plate = "";
    private volatile String plateStyle = Compat.PLATE_PLAIN;
    private volatile String roofCargo = Compat.CARGO_NONE;
    private volatile String paintFinish = Compat.FINISH_STANDARD;
    private volatile String headlightOptics = Compat.OPTICS_HALOGEN;
    private Grants activeGrants;
    private final ArrayList<Button> modelButtons = new ArrayList<>();
    private final ArrayList<View> swatches = new ArrayList<>();
    private final ArrayList<Button> plateStyleButtons = new ArrayList<>();
    private final ArrayList<Button> cargoButtons = new ArrayList<>();
    private final ArrayList<Button> finishButtons = new ArrayList<>();
    private final ArrayList<Button> opticsButtons = new ArrayList<>();

    private int dp(int i) {
        return Math.round(getResources().getDisplayMetrics().density * i);
    }

    private void heading(LinearLayout linearLayout, String str) {
        text(linearLayout, str.toUpperCase(), 12, this.green, 14).setLetterSpacing(0.08f);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$0(int i, View view) {
        if (this.activeGrants != null && !Entitlements.isCarAllowed(i, this.activeGrants, System.currentTimeMillis())) {
            return;
        }
        this.model = i;
        refresh();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$1(int i, View view) {
        this.color = COLORS[i];
        refresh();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$2(View view) {
        commitSelectionAndFinish();
    }

    private void commitSelectionAndFinish() {
        String normalizedPlate = PlateArt.normalise(this.plate);
        String resolvedStyle = Compat.normalizePlateStyle(this.plateStyle);
        String resolvedCargo = RoofMount.supportsRoofCargo(this.model)
                ? Compat.normalizeCargo(this.roofCargo)
                : Compat.CARGO_NONE;
        String resolvedFinish = Compat.normalizeFinish(this.paintFinish);
        String resolvedOptics = Compat.normalizeOptics(this.headlightOptics);
        OwnerState updated = AndroidJourneyPlatform.loadRequestedOwnerState(this.preferences)
                .toBuilder()
                .carModel(this.model)
                .carColor(this.color)
                .carPlate(normalizedPlate)
                .plateStyle(resolvedStyle)
                .roofCargo(resolvedCargo)
                .paintFinish(resolvedFinish)
                .headlightOptics(resolvedOptics)
                .build();
        this.preferences.edit()
                .putInt("car_model", this.model)
                .putInt("car_color", this.color)
                .putString("car_plate", normalizedPlate)
                .putString("plate_style", resolvedStyle)
                .putString("roof_cargo", resolvedCargo)
                .putString("paint_finish", resolvedFinish)
                .putString("headlight_optics", resolvedOptics)
                .putString("owner_state_v1", updated.toJson())
                .apply();
        try {
            PersonalAssetWriter.commitPlateDone(this, normalizedPlate, resolvedStyle, false);
        } catch (IOException ignored) {
        }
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
                gradientDrawable.setColor(COLORS[i2] | 0xFF000000);
            }
            gradientDrawable.setStroke(dp(z2 ? 3 : 1), z2 ? this.ink : Color.rgb(Input.Keys.F20, Input.Keys.F18, 176));
            this.swatches.get(i2).setBackground(gradientDrawable);
            if (z2 && this.colorName != null) {
                this.colorName.setText(COLOR_NAMES[i2]);
            }
        }
        for (int i3 = 0; i3 < this.plateStyleButtons.size(); i3++) {
            Button btn = this.plateStyleButtons.get(i3);
            boolean active = PLATE_STYLE_IDS[i3].equals(this.plateStyle);
            btn.setBackgroundTintList(ColorStateList.valueOf(active ? this.green : Color.rgb(226, 223, 211)));
            btn.setTextColor(active ? -1 : this.ink);
        }
        boolean cargoSupported = RoofMount.supportsRoofCargo(this.model);
        for (int i4 = 0; i4 < this.cargoButtons.size(); i4++) {
            Button btn = this.cargoButtons.get(i4);
            boolean active = cargoSupported
                    ? CARGO_IDS[i4].equals(this.roofCargo)
                    : Compat.CARGO_NONE.equals(CARGO_IDS[i4]);
            btn.setEnabled(cargoSupported || i4 == 0);
            btn.setBackgroundTintList(ColorStateList.valueOf(active ? this.green : Color.rgb(226, 223, 211)));
            btn.setTextColor(active ? -1 : this.ink);
        }
        for (int i5 = 0; i5 < this.finishButtons.size(); i5++) {
            Button btn = this.finishButtons.get(i5);
            boolean active = FINISH_IDS[i5].equals(this.paintFinish);
            btn.setBackgroundTintList(ColorStateList.valueOf(active ? this.green : Color.rgb(226, 223, 211)));
            btn.setTextColor(active ? -1 : this.ink);
        }
        for (int i6 = 0; i6 < this.opticsButtons.size(); i6++) {
            Button btn = this.opticsButtons.get(i6);
            boolean active = OPTICS_IDS[i6].equals(this.headlightOptics);
            btn.setBackgroundTintList(ColorStateList.valueOf(active ? this.green : Color.rgb(226, 223, 211)));
            btn.setTextColor(active ? -1 : this.ink);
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
        Trial activeTrial = TrialStore.readAndAdvance(this, System.currentTimeMillis());
        this.activeGrants = GrantStore.readGrants(this, BuildConfig.PREVIEW_UNLOCK_ALL, activeTrial);
        this.model = AndroidJourneyPlatform.selectedCar(this.preferences);
        this.color = AndroidJourneyPlatform.selectedColor(this.preferences);
        this.plate = AndroidJourneyPlatform.selectedPlate(this.preferences);
        OwnerState requestedOwner = AndroidJourneyPlatform.loadRequestedOwnerState(this.preferences);
        this.plateStyle = requestedOwner.plateStyle();
        this.roofCargo = requestedOwner.roofCargo();
        this.paintFinish = requestedOwner.paintFinish();
        this.headlightOptics = requestedOwner.headlightOptics();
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

            @Override // com.sprocky.longwayhome.core.ShowroomApplication.Selection
            public String plateStyle() {
                return ShowroomActivity.this.plateStyle;
            }

            @Override // com.sprocky.longwayhome.core.ShowroomApplication.Selection
            public String roofCargo() {
                return ShowroomActivity.this.roofCargo;
            }

            @Override // com.sprocky.longwayhome.core.ShowroomApplication.Selection
            public String paintFinish() {
                return ShowroomActivity.this.paintFinish;
            }

            @Override // com.sprocky.longwayhome.core.ShowroomApplication.Selection
            public String headlightOptics() {
                return ShowroomActivity.this.headlightOptics;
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
        heading(linearLayout2, "Plate style");
        LinearLayout plateStyleRow = row(linearLayout2);
        for (int p = 0; p < PLATE_STYLE_IDS.length; p++) {
            final String styleId = PLATE_STYLE_IDS[p];
            Button styleBtn = new Button(this);
            styleBtn.setText(PLATE_STYLE_NAMES[p]);
            styleBtn.setAllCaps(false);
            styleBtn.setTextSize(14.0f);
            styleBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ShowroomActivity.this.plateStyle = styleId;
                    ShowroomActivity.this.refresh();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1.0f);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            plateStyleRow.addView(styleBtn, lp);
            this.plateStyleButtons.add(styleBtn);
        }
        heading(linearLayout2, "Roof cargo");
        LinearLayout cargoRow = row(linearLayout2);
        for (int c = 0; c < CARGO_IDS.length; c++) {
            final String cargoId = CARGO_IDS[c];
            Button cargoBtn = new Button(this);
            cargoBtn.setText(CARGO_NAMES[c]);
            cargoBtn.setAllCaps(false);
            cargoBtn.setTextSize(13.0f);
            cargoBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ShowroomActivity.this.roofCargo = cargoId;
                    ShowroomActivity.this.refresh();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1.0f);
            lp.setMargins(dp(3), dp(4), dp(3), dp(4));
            cargoRow.addView(cargoBtn, lp);
            this.cargoButtons.add(cargoBtn);
        }
        heading(linearLayout2, "Paint finish");
        LinearLayout finishRow = row(linearLayout2);
        for (int fIdx = 0; fIdx < FINISH_IDS.length; fIdx++) {
            final String finishId = FINISH_IDS[fIdx];
            Button finishBtn = new Button(this);
            finishBtn.setText(FINISH_NAMES[fIdx]);
            finishBtn.setAllCaps(false);
            finishBtn.setTextSize(13.0f);
            finishBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ShowroomActivity.this.paintFinish = finishId;
                    ShowroomActivity.this.refresh();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1.0f);
            lp.setMargins(dp(3), dp(4), dp(3), dp(4));
            finishRow.addView(finishBtn, lp);
            this.finishButtons.add(finishBtn);
        }
        heading(linearLayout2, "Headlight optics");
        LinearLayout opticsRow = row(linearLayout2);
        for (int oIdx = 0; oIdx < OPTICS_IDS.length; oIdx++) {
            final String opticsId = OPTICS_IDS[oIdx];
            Button opticsBtn = new Button(this);
            opticsBtn.setText(OPTICS_NAMES[oIdx]);
            opticsBtn.setAllCaps(false);
            opticsBtn.setTextSize(13.0f);
            opticsBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ShowroomActivity.this.headlightOptics = opticsId;
                    ShowroomActivity.this.refresh();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1.0f);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            opticsRow.addView(opticsBtn, lp);
            this.opticsButtons.add(opticsBtn);
        }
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
