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

    private Entitlements() {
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
}
