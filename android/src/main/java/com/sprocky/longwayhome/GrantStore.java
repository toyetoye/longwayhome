package com.sprocky.longwayhome;

import android.content.Context;
import android.content.SharedPreferences;
import com.sprocky.longwayhome.core.Entitlements;
import com.sprocky.longwayhome.core.Grants;
import com.sprocky.longwayhome.core.Trial;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Production commercial grant store backed by {@link Grants#STORE_NAME}
 * ({@code lwh_grants_v1}).
 *
 * <p>The live wallpaper reads this store strictly read-only. Only the companion
 * app's Play Billing reconciliation writes verified SKUs here. Legacy
 * {@code journey} keys ({@code pro_pass} / {@code owned_skus}) are never read
 * or migrated into production grants.
 */
final class GrantStore {
    private GrantStore() {
    }

    static Grants readGrants(Context context, boolean previewUnlockAll, Trial trial) {
        if (context == null) {
            return Grants.of(Entitlements.DEFAULT_STARTER_CITY, Collections.emptySet(), previewUnlockAll, trial, 0L);
        }
        SharedPreferences grantsPrefs = context.getApplicationContext().getSharedPreferences(Grants.STORE_NAME, 0);
        String starterCity;
        try {
            starterCity = grantsPrefs.getString(Grants.KEY_STARTER_CITY, Entitlements.DEFAULT_STARTER_CITY);
        } catch (ClassCastException e) {
            starterCity = Entitlements.DEFAULT_STARTER_CITY;
        }
        Set<String> verified = Collections.emptySet();
        try {
            Set<String> stored = grantsPrefs.getStringSet(Grants.KEY_VERIFIED_SKUS, null);
            if (stored != null && !stored.isEmpty()) {
                Set<String> filtered = new HashSet<>();
                for (String sku : stored) {
                    if (Entitlements.isKnownSku(sku)) {
                        filtered.add(sku);
                    }
                }
                verified = filtered;
            }
        } catch (ClassCastException ignored) {
        }
        long verifiedAtMs = 0L;
        try {
            verifiedAtMs = grantsPrefs.getLong(Grants.KEY_LAST_VERIFIED_MS, 0L);
        } catch (ClassCastException ignored) {
        }
        return Grants.fromRawPreferences(
                starterCity,
                verified,
                false,
                null,
                previewUnlockAll,
                trial == null ? Trial.NONE : trial,
                verifiedAtMs
        );
    }

    static void writeVerifiedGrants(Context context, Set<String> verifiedSkus, long verifiedAtMs) {
        if (context == null) {
            return;
        }
        Set<String> sanitized = new HashSet<>();
        if (verifiedSkus != null) {
            for (String sku : verifiedSkus) {
                if (Entitlements.isKnownSku(sku)) {
                    sanitized.add(sku);
                }
            }
        }
        context.getApplicationContext()
                .getSharedPreferences(Grants.STORE_NAME, 0)
                .edit()
                .putStringSet(Grants.KEY_VERIFIED_SKUS, sanitized)
                .putLong(Grants.KEY_LAST_VERIFIED_MS, Math.max(0L, verifiedAtMs))
                .commit();
    }

    static void setStarterCity(Context context, String starterCity) {
        if (context == null) {
            return;
        }
        String normalized = Entitlements.normalizeStarterCity(starterCity);
        context.getApplicationContext()
                .getSharedPreferences(Grants.STORE_NAME, 0)
                .edit()
                .putString(Grants.KEY_STARTER_CITY, normalized)
                .apply();
    }
}
