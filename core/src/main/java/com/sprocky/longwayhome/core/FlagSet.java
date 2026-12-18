package com.sprocky.longwayhome.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;

/**
 * Immutable pure-JDK feature flag snapshot for staged v1.0 rollouts.
 * Unknown flags fail closed ({@code false}); Phase 2 sponsor/exhibit flags are forbidden in v1.0.
 */
public final class FlagSet {
    public static final String WEATHER_LIVE = "weather.live";
    public static final String ROUTE_SCHEMA_V2 = "route.schema_v2";
    public static final String MOTION_METRIC_V2 = "motion.metric_v2";
    public static final String RENDER_RIGID_V2 = "render.rigid_v2";
    public static final String RENDER_SHADOW_4TAP = "render.shadow_4tap";
    public static final String MOMENTS_LAGOS = "moments.lagos";
    public static final String MOMENTS_NYC = "moments.nyc";
    public static final String ATELIER_CARGO = "atelier.cargo";
    public static final String ATELIER_PLATES = "atelier.plates";
    public static final String ATELIER_OPTICS = "atelier.optics";
    public static final String CORNER_SIGN = "corner.sign";
    public static final String CORNER_HOME = "corner.home";
    public static final String SHARE_POSTCARDS = "share.postcards";
    public static final String CAMERA_DIRECTOR = "camera.director";
    public static final String CITY_LIVING_YEAR = "city.living_year";
    public static final String TRIAL_LOT = "trial.lot";
    public static final String HERO_DANFO = "hero.danfo";
    public static final String HERO_CAB = "hero.cab";
    public static final String WINDOWS_HOTKEYS = "windows.hotkeys";
    public static final String WINDOWS_DIORAMA = "windows.diorama";

    private static final String[] KNOWN_KEYS = {
        ATELIER_CARGO,
        ATELIER_OPTICS,
        ATELIER_PLATES,
        CAMERA_DIRECTOR,
        CITY_LIVING_YEAR,
        CORNER_HOME,
        CORNER_SIGN,
        HERO_CAB,
        HERO_DANFO,
        MOMENTS_LAGOS,
        MOMENTS_NYC,
        MOTION_METRIC_V2,
        RENDER_RIGID_V2,
        RENDER_SHADOW_4TAP,
        ROUTE_SCHEMA_V2,
        SHARE_POSTCARDS,
        TRIAL_LOT,
        WEATHER_LIVE,
        WINDOWS_DIORAMA,
        WINDOWS_HOTKEYS
    };

    private static final FlagSet DEFAULTS = new FlagSet(Collections.emptyMap());
    private static final FlagSet RELEASE_V1 = buildReleaseV1();

    private final Map<String, Boolean> values;

    private static FlagSet buildReleaseV1() {
        TreeMap<String, Boolean> map = new TreeMap<>();
        for (String key : KNOWN_KEYS) {
            map.put(key, WEATHER_LIVE.equals(key) ? Boolean.FALSE : Boolean.TRUE);
        }
        return new FlagSet(map);
    }

    private FlagSet(Map<String, Boolean> input) {
        TreeMap<String, Boolean> resolved = new TreeMap<>();
        for (String key : KNOWN_KEYS) {
            resolved.put(key, Boolean.FALSE);
        }
        if (input != null) {
            for (Map.Entry<String, Boolean> entry : input.entrySet()) {
                String key = entry.getKey();
                if (key == null) {
                    throw new IllegalArgumentException("Flag key must not be null");
                }
                rejectForbiddenKey(key);
                if (resolved.containsKey(key)) {
                    resolved.put(key, Boolean.TRUE.equals(entry.getValue()));
                }
            }
        }
        this.values = Collections.unmodifiableMap(resolved);
    }

    private static void rejectForbiddenKey(String key) {
        if (key.startsWith("sponsor.") || key.startsWith("exhibit.")) {
            throw new IllegalArgumentException("Phase 2 policy-gated flag forbidden in v1.0: " + key);
        }
    }

    public static FlagSet defaults() {
        return DEFAULTS;
    }

    public static FlagSet releaseV1() {
        if ("defaults".equalsIgnoreCase(System.getProperty("journey.flags"))) {
            return DEFAULTS;
        }
        return RELEASE_V1;
    }

    public static FlagSet fromMap(Map<String, Boolean> flags) {
        if (flags == null || flags.isEmpty()) {
            return DEFAULTS;
        }
        return new FlagSet(flags);
    }

    public static FlagSet fromProperties(Properties properties) {
        if (properties == null || properties.isEmpty()) {
            return DEFAULTS;
        }
        TreeMap<String, Boolean> parsed = new TreeMap<>();
        for (String name : properties.stringPropertyNames()) {
            rejectForbiddenKey(name);
            parsed.put(name, Boolean.parseBoolean(properties.getProperty(name, "false").trim()));
        }
        return new FlagSet(parsed);
    }

    public static Set<String> knownKeys() {
        return DEFAULTS.values.keySet();
    }

    /** Unknown flags fail closed. */
    public boolean isEnabled(String key) {
        if (key == null) {
            return false;
        }
        return Boolean.TRUE.equals(this.values.get(key));
    }

    public Map<String, Boolean> asMap() {
        return this.values;
    }

    public String canonicalHash() {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (Map.Entry<String, Boolean> entry : this.values.entrySet()) {
                String line = entry.getKey() + "=" + entry.getValue() + "\n";
                digest.update(line.getBytes(StandardCharsets.UTF_8));
            }
            byte[] bytes = digest.digest();
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                hex.append(Character.forDigit((b >>> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
