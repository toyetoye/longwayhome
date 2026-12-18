package com.sprocky.longwayhome.core;

import java.util.Set;

/**
 * Pure-JDK Model A commercial entitlement rules (Freemium + Pro Pass / City Packs).
 * Kept free of libGDX imports so core verification runs on plain JDK.
 */
public final class Entitlements {
    public static final String SKU_PRO_PASS = "lwh_pro_pass";
    public static final String SKU_CITY_LAGOS = "lwh_city_lagos";
    public static final String SKU_CITY_NYC = "lwh_city_nyc";
    public static final String SKU_CITY_RIVERSIDE = "lwh_city_riverside";
    public static final String SKU_CITY_STADIUMS = "lwh_city_stadiums";
    public static final String DEFAULT_STARTER_CITY = "lagos";

    public enum Feature {
        ATELIER,
        CORNER,
        CAMERA_DIRECTOR,
        HERO_FLEET,
        POSTCARD_CLEAN,
        FULL_GARAGE,
        LIVE_WEATHER
    }

    private Entitlements() {
    }

    public static boolean isKnownSku(String sku) {
        return SKU_PRO_PASS.equals(sku)
                || SKU_CITY_LAGOS.equals(sku)
                || SKU_CITY_NYC.equals(sku)
                || SKU_CITY_RIVERSIDE.equals(sku)
                || SKU_CITY_STADIUMS.equals(sku);
    }

    public static String normalizeStarterCity(String cityId) {
        return "nyc".equals(cityId) ? "nyc" : DEFAULT_STARTER_CITY;
    }

    public static String skuForCity(String cityId) {
        if (cityId == null) {
            return "";
        }
        return switch (cityId) {
            case "lagos" -> SKU_CITY_LAGOS;
            case "nyc" -> SKU_CITY_NYC;
            case "riverside" -> SKU_CITY_RIVERSIDE;
            case "soccer", "tennis" -> SKU_CITY_STADIUMS;
            default -> "";
        };
    }

    public static boolean isCityUnlocked(
            String cityId,
            String starterCity,
            boolean proPass,
            Set<String> ownedSkus,
            boolean previewUnlockAll
    ) {
        if (previewUnlockAll || proPass) {
            return true;
        }
        if (cityId == null || cityId.isEmpty()) {
            return false;
        }
        if (normalizeStarterCity(starterCity).equals(cityId)) {
            return true;
        }
        if (ownedSkus != null) {
            if (ownedSkus.contains(SKU_PRO_PASS)) {
                return true;
            }
            String sku = skuForCity(cityId);
            return !sku.isEmpty() && ownedSkus.contains(sku);
        }
        return false;
    }

    public static boolean isCarUnlocked(int carModel, boolean proPass, boolean previewUnlockAll) {
        return carModel == 0 || proPass || previewUnlockAll;
    }

    public static boolean isLiveWeatherUnlocked(boolean proPass, boolean previewUnlockAll) {
        return proPass || previewUnlockAll;
    }

    public static boolean isShowroomCustomUnlocked(boolean proPass, boolean previewUnlockAll) {
        return proPass || previewUnlockAll;
    }

    public static String tierSummary(
            String starterCity,
            boolean proPass,
            Set<String> ownedSkus,
            boolean previewUnlockAll
    ) {
        boolean hasPro = proPass || (ownedSkus != null && ownedSkus.contains(SKU_PRO_PASS));
        if (previewUnlockAll && !hasPro) {
            return "Preview build · All cities & vehicles unlocked";
        }
        if (hasPro) {
            return "Pro Pass active · All cities, vehicles & live weather unlocked";
        }
        String normalized = normalizeStarterCity(starterCity);
        String starterLabel = "nyc".equals(normalized) ? "New York" : "Lagos";
        return "Free starter (" + starterLabel + ") · Upgrade for all cities, garage & live weather";
    }

    public static boolean canEnterCity(String cityId, Grants grants) {
        if (cityId == null || cityId.isEmpty() || grants == null) {
            return false;
        }
        if (grants.hasPro()) {
            return true;
        }
        if (normalizeStarterCity(grants.starterCity()).equals(cityId)) {
            return true;
        }
        String sku = skuForCity(cityId);
        return !sku.isEmpty() && grants.hasSku(sku);
    }

    public static ContentTier cityContentTier(String cityId, Grants grants) {
        if (cityId == null || cityId.isEmpty() || grants == null) {
            return ContentTier.INTRODUCTORY;
        }
        if (grants.hasPro()) {
            return ContentTier.EXPANDED;
        }
        String sku = skuForCity(cityId);
        return (!sku.isEmpty() && grants.hasSku(sku)) ? ContentTier.EXPANDED : ContentTier.INTRODUCTORY;
    }

    public static boolean isStarterPackPurchasable(String cityId, Grants grants) {
        if (cityId == null || cityId.isEmpty() || grants == null) {
            return false;
        }
        String sku = skuForCity(cityId);
        return !sku.isEmpty() && !grants.hasPro() && !grants.hasSku(sku);
    }

    public static boolean hasFeature(Feature feature, Grants grants) {
        return feature != null && grants != null && grants.hasPro();
    }

    public static boolean isCarAllowed(int carModel, Grants grants, long nowEpochMs) {
        if (carModel == 0) {
            return true;
        }
        return grants != null && (grants.hasPro() || grants.trial().grantsCarModel(carModel, nowEpochMs));
    }

    public static int resolveTrialSafeCarModel(int requestedModel, Grants grants, long nowEpochMs) {
        return isCarAllowed(requestedModel, grants, nowEpochMs) ? requestedModel : 0;
    }

    public static String tierSummary(Grants grants) {
        if (grants == null) {
            return tierSummary(DEFAULT_STARTER_CITY, false, null, false);
        }
        return tierSummary(grants.starterCity(), grants.hasPro(), grants.verifiedSkus(), grants.previewUnlockAll());
    }
}
