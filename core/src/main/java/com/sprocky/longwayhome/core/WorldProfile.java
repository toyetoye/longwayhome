package com.sprocky.longwayhome.core;

public final class WorldProfile {
   public static final WorldProfile RIVERSIDE = new WorldProfile("riverside", "Riverside", 927341L, "81966f", "485257", "a86f59", "d8cbb7");
   public static final WorldProfile LAGOS = new WorldProfile("lagos", "Lagos", 614204L, "a59b78", "3f4144", "8e5a3c", "e2d2a6", "lagos", true);
   public static final WorldProfile NYC = new WorldProfile("nyc", "New York", 836117L, "8d8e86", "3b3d41", "5a5148", "cfc8ba", "nyc", true);
   public static final WorldProfile SOCCER = new WorldProfile("soccer", "Football match", 451907L, "7d9a68", "485257", "8e5a3c", "e2d2a6");
   public static final WorldProfile TENNIS = new WorldProfile("tennis", "Tennis match", 290463L, "7d9a68", "485257", "8e5a3c", "e2d2a6");
   public final String id;
   public final String title;
   public final String grassColor;
   public final String roadColor;
   public final String roofColor;
   public final String wallColor;
   public final String kit;
   public final long seed;
   public final boolean expressway;

   public static WorldProfile byId(String id) {
      return LAGOS.id.equals(id) ? LAGOS : (NYC.id.equals(id) ? NYC : (SOCCER.id.equals(id) ? SOCCER : (TENNIS.id.equals(id) ? TENNIS : RIVERSIDE)));
   }

   public boolean crossings() {
      return "nyc".equals(this.id);
   }

   public int match() {
      return "soccer".equals(this.id) ? 0 : ("tennis".equals(this.id) ? 1 : -1);
   }

   public WorldProfile(String id, String title, long seed, String grassColor, String roadColor, String roofColor, String wallColor) {
      this(id, title, seed, grassColor, roadColor, roofColor, wallColor, null, false);
   }

   public WorldProfile(String id, String title, long seed, String grassColor, String roadColor, String roofColor, String wallColor, String kit) {
      this(id, title, seed, grassColor, roadColor, roofColor, wallColor, kit, false);
   }

   public WorldProfile(
      String id, String title, long seed, String grassColor, String roadColor, String roofColor, String wallColor, String kit, boolean expressway
   ) {
      this.expressway = expressway;
      if (kit != null && !kit.matches("[a-z0-9_]+")) {
         throw new IllegalArgumentException("Kit folder name required");
      } else {
         this.kit = kit;
         if (id == null || !id.matches("[a-z0-9_]+")) {
            throw new IllegalArgumentException("Stable profile id required");
         } else if (title != null && !title.isEmpty()) {
            this.id = id;
            this.title = title;
            this.seed = seed;
            this.grassColor = color(grassColor);
            this.roadColor = color(roadColor);
            this.roofColor = color(roofColor);
            this.wallColor = color(wallColor);
         } else {
            throw new IllegalArgumentException("Profile title required");
         }
      }
   }

   private static String color(String value) {
      if (value != null && value.matches("[0-9a-fA-F]{6}")) {
         return value;
      } else {
         throw new IllegalArgumentException("RGB color required");
      }
   }
}
