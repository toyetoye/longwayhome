package com.sprocky.longwayhome.core;

public final class JourneyDirector {
   public static final int VERSION = 1;
   private final long seed;

   JourneyDirector(long seed) {
      this.seed = seed;
   }

   JourneyDirector.State initial() {
      return new JourneyDirector.State(JourneyDirector.Region.TOWN, null, null, 0, 1, 0, -1, 0);
   }

   JourneyDirector.State afterLegacy(JourneyDirector.Region region) {
      return new JourneyDirector.State(region, null, null, 0, 1, 0, -1, region == JourneyDirector.Region.TOWN ? 0 : 1);
   }

   static JourneyDirector.Region legacyRegion(JourneySimulation.Terrain terrain) {
      switch (terrain) {
         case TOWN:
            return JourneyDirector.Region.TOWN;
         case BRIDGE:
            return JourneyDirector.Region.RIVERSIDE;
         case TUNNEL:
            return JourneyDirector.Region.HILLS;
         default:
            return JourneyDirector.Region.COUNTRY;
      }
   }

   private double sample(long salt) {
      long n = this.seed ^ salt;
      n = (n ^ n >>> 30) * -4658895280553007687L;
      n = (n ^ n >>> 27) * -7723592293110705685L;
      return ((n ^ n >>> 31) >>> 11) * 1.110223E-16F;
   }

   private JourneyDirector.Region choose(JourneyDirector.State previous, int id) {
      JourneyDirector.Region[] candidates;
      switch (previous.region) {
         case TOWN:
            return JourneyDirector.Region.SUBURB;
         case SUBURB:
            return previous.recent == JourneyDirector.Region.TOWN ? JourneyDirector.Region.COUNTRY : JourneyDirector.Region.TOWN;
         case COUNTRY:
            if (previous.ruralRuns >= 5) {
               return JourneyDirector.Region.SUBURB;
            }

            candidates = new JourneyDirector.Region[]{
               JourneyDirector.Region.SUBURB, JourneyDirector.Region.RIVERSIDE, JourneyDirector.Region.WOODLAND, JourneyDirector.Region.HILLS
            };
            break;
         case RIVERSIDE:
            candidates = new JourneyDirector.Region[]{JourneyDirector.Region.COUNTRY, JourneyDirector.Region.WOODLAND};
            break;
         case WOODLAND:
         default:
            candidates = new JourneyDirector.Region[]{JourneyDirector.Region.COUNTRY, JourneyDirector.Region.RIVERSIDE, JourneyDirector.Region.HILLS};
            break;
         case HILLS:
            candidates = new JourneyDirector.Region[]{JourneyDirector.Region.COUNTRY, JourneyDirector.Region.WOODLAND};
      }

      if (previous.ruralRuns >= 5) {
         return JourneyDirector.Region.COUNTRY;
      } else {
         double total = 0.0;

         for (JourneyDirector.Region candidate : candidates) {
            total += weight(candidate, previous);
         }

         double pick = this.sample(id * 7146057691288625177L + previous.run * -7046029254386353131L) * total;

         for (JourneyDirector.Region candidate : candidates) {
            pick -= weight(candidate, previous);
            if (pick < 0.0) {
               return candidate;
            }
         }

         return candidates[candidates.length - 1];
      }
   }

   private static double weight(JourneyDirector.Region region, JourneyDirector.State previous) {
      double weight = region == JourneyDirector.Region.SUBURB ? 0.8 : 1.0;
      if (region == previous.recent) {
         weight *= 0.12;
      }

      if (region == previous.older) {
         weight *= 0.4;
      }

      return weight;
   }

   JourneyDirector.Step next(JourneyDirector.State previous, int id) {
      JourneyDirector.State state;
      if (previous.offset + 1 < previous.length) {
         state = new JourneyDirector.State(
            previous.region, previous.recent, previous.older, previous.run, previous.length, previous.offset + 1, previous.structureAt, previous.ruralRuns
         );
      } else {
         JourneyDirector.Region region = this.choose(previous, id);
         int minimum;
         int choices;
         switch (region) {
            case TOWN:
               minimum = 2;
               choices = 3;
               break;
            case SUBURB:
               minimum = 2;
               choices = 2;
               break;
            case COUNTRY:
               minimum = 2;
               choices = 3;
               break;
            case RIVERSIDE:
            case HILLS:
               minimum = 3;
               choices = 3;
               break;
            case WOODLAND:
            default:
               minimum = 2;
               choices = 4;
         }

         int run = previous.run + 1;
         long salt = id * -3335678366873096957L + run * -7723592293110705685L;
         int length = minimum + (int)(this.sample(salt + 11L) * choices);
         int structure = -1;
         if ((region == JourneyDirector.Region.RIVERSIDE || region == JourneyDirector.Region.HILLS) && this.sample(salt + 29L) < 0.82) {
            structure = 1 + (int)(this.sample(salt + 43L) * (length - 2));
         }

         state = new JourneyDirector.State(
            region, previous.region, previous.recent, run, length, 0, structure, region == JourneyDirector.Region.TOWN ? 0 : previous.ruralRuns + 1
         );
      }

      JourneySimulation.Terrain terrain = state.region == JourneyDirector.Region.TOWN ? JourneySimulation.Terrain.TOWN : JourneySimulation.Terrain.COUNTRY;
      if (state.offset == state.structureAt) {
         terrain = state.region == JourneyDirector.Region.RIVERSIDE ? JourneySimulation.Terrain.BRIDGE : JourneySimulation.Terrain.TUNNEL;
      }

      double length = 146.0 + Math.floor(this.sample(id * -7046029254386353131L + 101L) * 88.0);
      return new JourneyDirector.Step(state, terrain, length);
   }

   static double settlement(JourneyDirector.Region region) {
      switch (region) {
         case TOWN:
            return 1.0;
         case SUBURB:
            return 0.46;
         case COUNTRY:
            return 0.09;
         case RIVERSIDE:
            return 0.05;
         case WOODLAND:
            return 0.015;
         default:
            return 0.025;
      }
   }

   static double woodland(JourneyDirector.Region region) {
      switch (region) {
         case TOWN:
            return 0.1;
         case SUBURB:
            return 0.3;
         case COUNTRY:
            return 0.22;
         case RIVERSIDE:
            return 0.56;
         case WOODLAND:
            return 1.0;
         default:
            return 0.67;
      }
   }

   public static enum Region {
      TOWN,
      SUBURB,
      COUNTRY,
      RIVERSIDE,
      WOODLAND,
      HILLS;
   }

   static final class State {
      final JourneyDirector.Region region;
      final JourneyDirector.Region recent;
      final JourneyDirector.Region older;
      final int run;
      final int length;
      final int offset;
      final int structureAt;
      final int ruralRuns;

      State(
         JourneyDirector.Region region,
         JourneyDirector.Region recent,
         JourneyDirector.Region older,
         int run,
         int length,
         int offset,
         int structureAt,
         int ruralRuns
      ) {
         this.region = region;
         this.recent = recent;
         this.older = older;
         this.run = run;
         this.length = length;
         this.offset = offset;
         this.structureAt = structureAt;
         this.ruralRuns = ruralRuns;
      }
   }

   static final class Step {
      final JourneyDirector.State state;
      final JourneySimulation.Terrain terrain;
      final double length;

      Step(JourneyDirector.State state, JourneySimulation.Terrain terrain, double length) {
         this.state = state;
         this.terrain = terrain;
         this.length = length;
      }
   }
}
