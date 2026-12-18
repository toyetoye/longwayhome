package com.sprocky.longwayhome.core;

public interface JourneyPlatform {
   JourneyPlatform.Snapshot snapshot();

   String load();

   void save(String var1);

   void report(String var1);

   default String city() {
      return "";
   }

   default String load(String city) {
      return this.load();
   }

   default void save(String city, String serialized) {
      this.save(serialized);
   }

   default OwnerState ownerState() {
      return OwnerState.defaults();
   }

   default Grants grants() {
      return Grants.free(Entitlements.DEFAULT_STARTER_CITY);
   }

   public static final class Snapshot {
      public static final int TOURER = 0;
      public static final int COMPACT = 1;
      public static final int TRAIL_SUV = 2;
      public static final int DANFO = 3;
      public static final int NYC_CAB = 9;
      public final boolean charging;
      public final boolean mediaActive;
      public final boolean paused;
      public final boolean previewSignals;
      public final boolean cinematic;
      public final boolean scenic;
      public final boolean fares;
      public final int batteryPercent;
      public final int weatherMode;
      public final int carModel;
      public final float timeHours;
      public final int carColor;
      public final String carPlate;
      public final int epochDay;
      public final int month;
      public final int dayOfMonth;
      public final OwnerState ownerState;

      public JourneyPlatform.Snapshot fares(boolean on) {
         return new JourneyPlatform.Snapshot(this, this.scenic, on);
      }

      public JourneyPlatform.Snapshot scenic(boolean allowed) {
         return new JourneyPlatform.Snapshot(this, allowed, this.fares);
      }

      public JourneyPlatform.Snapshot withOwnerState(OwnerState state) {
         return new JourneyPlatform.Snapshot(this, state);
      }

      private Snapshot(JourneyPlatform.Snapshot other, OwnerState state) {
         this.charging = other.charging;
         this.batteryPercent = other.batteryPercent;
         this.mediaActive = other.mediaActive;
         this.timeHours = other.timeHours;
         this.weatherMode = other.weatherMode;
         this.paused = other.paused;
         this.previewSignals = other.previewSignals;
         this.cinematic = other.cinematic;
         this.carModel = other.carModel;
         this.carColor = other.carColor;
         this.carPlate = other.carPlate;
         this.epochDay = other.epochDay;
         this.month = other.month;
         this.dayOfMonth = other.dayOfMonth;
         this.scenic = other.scenic;
         this.fares = other.fares;
         this.ownerState = state == null ? other.ownerState : state;
      }

      private Snapshot(JourneyPlatform.Snapshot other, boolean scenic, boolean fares) {
         this.charging = other.charging;
         this.batteryPercent = other.batteryPercent;
         this.mediaActive = other.mediaActive;
         this.timeHours = other.timeHours;
         this.weatherMode = other.weatherMode;
         this.paused = other.paused;
         this.previewSignals = other.previewSignals;
         this.cinematic = other.cinematic;
         this.carModel = other.carModel;
         this.carColor = other.carColor;
         this.carPlate = other.carPlate;
         this.epochDay = other.epochDay;
         this.month = other.month;
         this.dayOfMonth = other.dayOfMonth;
         this.scenic = scenic;
         this.fares = fares;
         this.ownerState = other.ownerState;
      }

      public JourneyPlatform.Snapshot dated(int epochDay, int month, int dayOfMonth) {
         return new JourneyPlatform.Snapshot(this, epochDay, month, dayOfMonth);
      }

      private Snapshot(JourneyPlatform.Snapshot other, int epochDay, int month, int dayOfMonth) {
         this.charging = other.charging;
         this.batteryPercent = other.batteryPercent;
         this.mediaActive = other.mediaActive;
         this.timeHours = other.timeHours;
         this.weatherMode = other.weatherMode;
         this.paused = other.paused;
         this.previewSignals = other.previewSignals;
         this.cinematic = other.cinematic;
         this.carModel = other.carModel;
         this.carColor = other.carColor;
         this.carPlate = other.carPlate;
         this.scenic = other.scenic;
         this.fares = other.fares;
         this.epochDay = epochDay < 0 ? -1 : epochDay;
         this.month = Math.max(1, Math.min(12, month));
         this.dayOfMonth = Math.max(1, Math.min(31, dayOfMonth));
         this.ownerState = other.ownerState;
      }

      public boolean marketDay() {
         return this.epochDay >= 0 && (Math.floorMod(this.epochDay + 4, 7) == 6 || this.epochDay % 4 == 0);
      }

      public boolean festive() {
         return this.epochDay >= 0 && (this.month == 12 || this.month == 1 && this.dayOfMonth <= 2);
      }

      public Snapshot(
         boolean charging, int batteryPercent, boolean mediaActive, float timeHours, int weatherMode, boolean paused, boolean previewSignals, boolean cinematic
      ) {
         this(charging, batteryPercent, mediaActive, timeHours, weatherMode, paused, previewSignals, cinematic, 0);
      }

      public Snapshot(
         boolean charging,
         int batteryPercent,
         boolean mediaActive,
         float timeHours,
         int weatherMode,
         boolean paused,
         boolean previewSignals,
         boolean cinematic,
         int carModel
      ) {
         this(charging, batteryPercent, mediaActive, timeHours, weatherMode, paused, previewSignals, cinematic, carModel, -1, "");
      }

      public Snapshot(
         boolean charging,
         int batteryPercent,
         boolean mediaActive,
         float timeHours,
         int weatherMode,
         boolean paused,
         boolean previewSignals,
         boolean cinematic,
         int carModel,
         int carColor,
         String carPlate
      ) {
         this.epochDay = -1;
         this.month = 1;
         this.dayOfMonth = 1;
         this.scenic = true;
         this.fares = true;
         this.carColor = carColor < 0 ? -1 : carColor & 16777215;
         this.carPlate = PlateArt.normalise(carPlate);
         this.charging = charging;
         this.batteryPercent = Math.max(0, Math.min(100, batteryPercent));
         this.mediaActive = mediaActive;
         this.timeHours = Float.isNaN(timeHours) ? 15.0F : (timeHours % 24.0F + 24.0F) % 24.0F;
         this.weatherMode = Math.max(0, Math.min(2, weatherMode));
         this.paused = paused;
         this.previewSignals = previewSignals;
         this.cinematic = cinematic;
         this.carModel = normalizeCarModel(carModel);
         this.ownerState = OwnerState.fromLegacy(this.carModel, this.carColor, this.carPlate);
      }

      public static int normalizeCarModel(int value) {
         return HeroFleet.isRoadworthyHero(value) ? value : 0;
      }
   }
}
