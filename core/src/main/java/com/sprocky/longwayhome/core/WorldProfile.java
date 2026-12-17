package com.sprocky.longwayhome.core;

/** Data contract for a route's identity and art palette. New cities can supply another
 * profile without changing the car, charging, camera or traffic simulation. */
public final class WorldProfile {
    public static final WorldProfile RIVERSIDE = new WorldProfile(
            "riverside", "Riverside", 927341L, "81966f", "485257", "a86f59", "d8cbb7");
    public final String id, title, grassColor, roadColor, roofColor, wallColor;
    public final long seed;

    public WorldProfile(String id, String title, long seed, String grassColor,
                        String roadColor, String roofColor, String wallColor) {
        if (id == null || !id.matches("[a-z0-9_]+")) throw new IllegalArgumentException("Stable profile id required");
        if (title == null || title.isEmpty()) throw new IllegalArgumentException("Profile title required");
        this.id = id; this.title = title; this.seed = seed;
        this.grassColor = color(grassColor); this.roadColor = color(roadColor);
        this.roofColor = color(roofColor); this.wallColor = color(wallColor);
    }
    private static String color(String value) {
        if (value == null || !value.matches("[0-9a-fA-F]{6}")) throw new IllegalArgumentException("RGB color required");
        return value;
    }
}
