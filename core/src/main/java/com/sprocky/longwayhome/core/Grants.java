package com.sprocky.longwayhome.core;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Pure-JDK immutable commercial grant snapshot stored under the production
 * {@code lwh_grants_v1} namespace. Legacy preview keys ({@code pro_pass} and
 * {@code owned_skus}) are strictly ignored so development toggles never migrate
 * into commercial entitlements.
 */
public final class Grants {
    public static final String STORE_NAME = "lwh_grants_v1";
    public static final String KEY_VERIFIED_SKUS = "verified_skus_v1";
    public static final String KEY_STARTER_CITY = "starter_city_v1";
    public static final String KEY_LAST_VERIFIED_MS = "last_verified_ms_v1";
    public static final String KEY_LEGACY_PRO_PASS = "pro_pass";
    public static final String KEY_LEGACY_OWNED_SKUS = "owned_skus";

    private final String starterCity;
    private final Set<String> verifiedSkus;
    private final boolean previewUnlockAll;
    private final Trial trial;
    private final long lastVerifiedEpochMs;

    private Grants(
            String starterCity,
            Set<String> verifiedSkus,
            boolean previewUnlockAll,
            Trial trial,
            long lastVerifiedEpochMs
    ) {
        this.starterCity = Entitlements.normalizeStarterCity(starterCity);
        if (verifiedSkus == null || verifiedSkus.isEmpty()) {
            this.verifiedSkus = Collections.emptySet();
        } else {
            LinkedHashSet<String> copy = new LinkedHashSet<>();
            for (String sku : verifiedSkus) {
                if (sku != null && !sku.isEmpty()) {
                    copy.add(sku);
                }
            }
            this.verifiedSkus = Collections.unmodifiableSet(copy);
        }
        this.previewUnlockAll = previewUnlockAll;
        this.trial = trial == null ? Trial.NONE : trial;
        this.lastVerifiedEpochMs = Math.max(0L, lastVerifiedEpochMs);
    }

    public static Grants free(String starterCity) {
        return new Grants(starterCity, Collections.emptySet(), false, Trial.NONE, 0L);
    }

    public static Grants of(
            String starterCity,
            Set<String> verifiedSkus,
            boolean previewUnlockAll,
            Trial trial,
            long lastVerifiedEpochMs
    ) {
        return new Grants(starterCity, verifiedSkus, previewUnlockAll, trial, lastVerifiedEpochMs);
    }

    /**
     * Constructs a production grant snapshot while explicitly discarding any legacy
     * {@code pro_pass} or {@code owned_skus} preference values.
     */
    public static Grants fromRawPreferences(
            String starterCity,
            Set<String> verifiedSkusV1,
            boolean legacyProPassIgnored,
            Set<String> legacyOwnedSkusIgnored,
            boolean previewUnlockAll,
            Trial trial,
            long lastVerifiedEpochMs
    ) {
        return new Grants(starterCity, verifiedSkusV1, previewUnlockAll, trial, lastVerifiedEpochMs);
    }

    public String starterCity() {
        return this.starterCity;
    }

    public Set<String> verifiedSkus() {
        return this.verifiedSkus;
    }

    public boolean previewUnlockAll() {
        return this.previewUnlockAll;
    }

    public Trial trial() {
        return this.trial;
    }

    public long lastVerifiedEpochMs() {
        return this.lastVerifiedEpochMs;
    }

    public boolean hasPro() {
        return this.previewUnlockAll || this.verifiedSkus.contains(Entitlements.SKU_PRO_PASS);
    }

    public boolean hasSku(String sku) {
        return sku != null && !sku.isEmpty() && this.verifiedSkus.contains(sku);
    }

    public Grants withVerifiedSkus(Set<String> nextSkus, long verifiedAtMs) {
        return new Grants(this.starterCity, nextSkus, this.previewUnlockAll, this.trial, verifiedAtMs);
    }

    public Grants withTrial(Trial nextTrial) {
        return new Grants(this.starterCity, this.verifiedSkus, this.previewUnlockAll, nextTrial, this.lastVerifiedEpochMs);
    }
}
