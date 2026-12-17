package com.sprocky.longwayhome;

import android.app.Activity;
import android.content.SharedPreferences;
import android.widget.Toast;
import com.sprocky.longwayhome.core.Entitlements;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Play Billing entitlement adapter for Model A (Freemium + Pro Pass / City Packs).
 *
 * <p>Keep {@link #PREVIEW_UNLOCK_ALL} set to {@code true} during local device QA before Play Console
 * SKUs ({@code lwh_pro_pass}, {@code lwh_city_*}) are published. Before shipping a release
 * {@code .aab}, add {@code com.android.billingclient:billing} in {@code android/build.gradle},
 * wire {@code BillingClient} flows inside {@link #launchProUpgrade(Activity, Runnable)} and
 * {@link #restorePurchases(Activity, Runnable)}, and flip {@link #PREVIEW_UNLOCK_ALL} to
 * {@code false}.
 */
final class PlayBillingBridge {
    static final boolean PREVIEW_UNLOCK_ALL = true;

    private static final String KEY_PRO_PASS = "pro_pass";
    private static final String KEY_STARTER_CITY = "starter_city";
    private static final String KEY_OWNED_SKUS = "owned_skus";

    private final SharedPreferences preferences;

    PlayBillingBridge(SharedPreferences preferences) {
        this.preferences = preferences;
    }

    boolean isProPass() {
        return this.preferences.getBoolean(KEY_PRO_PASS, false);
    }

    String starterCity() {
        try {
            return Entitlements.normalizeStarterCity(
                    this.preferences.getString(KEY_STARTER_CITY, Entitlements.DEFAULT_STARTER_CITY));
        } catch (ClassCastException e) {
            return Entitlements.DEFAULT_STARTER_CITY;
        }
    }

    Set<String> ownedSkus() {
        try {
            Set<String> stored = this.preferences.getStringSet(KEY_OWNED_SKUS, null);
            return stored == null ? Collections.emptySet() : new HashSet<>(stored);
        } catch (ClassCastException e) {
            return Collections.emptySet();
        }
    }

    boolean isCityUnlocked(String cityId) {
        return Entitlements.isCityUnlocked(cityId, starterCity(), isProPass(), ownedSkus(), PREVIEW_UNLOCK_ALL);
    }

    boolean isCarUnlocked(int carModel) {
        return Entitlements.isCarUnlocked(carModel, isProPass(), PREVIEW_UNLOCK_ALL);
    }

    boolean isLiveWeatherUnlocked() {
        return Entitlements.isLiveWeatherUnlocked(isProPass(), PREVIEW_UNLOCK_ALL);
    }

    String tierSummary() {
        return Entitlements.tierSummary(starterCity(), isProPass(), ownedSkus(), PREVIEW_UNLOCK_ALL);
    }

    void launchProUpgrade(Activity activity, Runnable onUpdated) {
        if (PREVIEW_UNLOCK_ALL) {
            boolean next = !isProPass();
            Set<String> updated = new HashSet<>(ownedSkus());
            if (next) {
                updated.add(Entitlements.SKU_PRO_PASS);
            } else {
                updated.remove(Entitlements.SKU_PRO_PASS);
            }
            this.preferences.edit()
                    .putBoolean(KEY_PRO_PASS, next)
                    .putStringSet(KEY_OWNED_SKUS, updated)
                    .apply();
            Toast.makeText(
                    activity,
                    next
                            ? "Preview Pro Pass activated locally (Play Store billing connects in the Play Console release build)."
                            : "Preview Pro Pass toggled off (all features remain unlocked in preview QA).",
                    Toast.LENGTH_LONG
            ).show();
        } else {
            Toast.makeText(
                    activity,
                    "Google Play Billing connects after Play Console SKU setup (see docs/RELEASE_CHECKLIST.md).",
                    Toast.LENGTH_LONG
            ).show();
        }
        if (onUpdated != null) {
            onUpdated.run();
        }
    }

    void restorePurchases(Activity activity, Runnable onUpdated) {
        Toast.makeText(activity, tierSummary(), Toast.LENGTH_SHORT).show();
        if (onUpdated != null) {
            onUpdated.run();
        }
    }
}
