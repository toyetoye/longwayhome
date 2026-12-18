package com.sprocky.longwayhome.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class JourneySimulation {
   public static final double FRONT = 2.55;
   public static final double CRUISE = 8.0;
   public static final double BRAKE = 4.0;
   public static final double ACCEL = 2.4;
   private final WorldProfile profile;
   private final JourneyDirector director;
   private final ArrayList<JourneySimulation.Chunk> chunks = new ArrayList<>();
   private final ArrayList<ChapterPlan.PlannedChunk> plannedChunks = new ArrayList<>();
   private ChapterPlan chapterPlan;
   private final TrafficSimulation traffic;
   private final StreetLifeSimulation streetLife;
   private static final double OUTER_LANE = 4.87;
   private double position = 18.0;
   private double speed = 5.0;
   private double acceleration;
   private double time;
   private double lateral = 2.6;
   private final double[] latEval = new double[3];
   private MapCorridor corridor;
   private double cameraZoom = 1.0;
   private double station = Double.NaN;
   private double startPosition;
   private double startLateral = 2.6;
   private JourneySimulation.Station legacyStation;
   private boolean charging;
   private boolean waiting;
   private JourneySimulation.Service service = JourneySimulation.Service.DRIVING;
   private int battery = 50;
   private int committed = -1;
   public static final double KERB = 7.6;
   public static final double KERB_DWELL = 6.5;
   public static final double LEAVE_DELAY = 9.5;
   public static final double FORECOURT = 15.5;
   public static final double VENUE_DWELL = 10.5;
   public static final int MALL = 1;
   public static final int HOTEL = 2;
   public static final double STREET_SPAN = 20.0;
   public static final double STREET_LENGTH = 60.0;
   public static final double STREET_PEAK = 0.015707963267948967;
   public static final int UNDER = 0;
   public static final int CLIMB = 1;
   public static final int TURN = 2;
   public static final double RISE = 7.4;
   public static final double TURN_RADIUS = 34.0;
   public static final double TURN_FROM = 40.0;
   public static final double TURN_EASE = 20.0;
   private int fare;
   private long fareCount;
   private boolean fares = true;
   private double fareStop = Double.NaN;
   private double kerbUntil;
   private double nextFare = 28.0;
   private double stopSince = Double.NaN;
   private double leaveAt = Double.NaN;
   private double retainedDistance = 1200.0;
   private double directorFrontier;
   public static final double FIXED_TICK = 1.0 / 120.0;
   private boolean motionMetricV2 = false;
   private double tickAccumulator = 0.0;
   private long canonicalTicks = 0L;
   private StopKind activeStopKind = StopKind.NONE;
   private double pluggedKerbStop = Double.NaN;
   private static final JourneySimulation.Terrain[] EXPRESSWAY_ROUTE = new JourneySimulation.Terrain[]{
      JourneySimulation.Terrain.TOWN,
      JourneySimulation.Terrain.COUNTRY,
      JourneySimulation.Terrain.TOWN,
      JourneySimulation.Terrain.COUNTRY,
      JourneySimulation.Terrain.TUNNEL,
      JourneySimulation.Terrain.COUNTRY,
      JourneySimulation.Terrain.BRIDGE,
      JourneySimulation.Terrain.BRIDGE,
      JourneySimulation.Terrain.BRIDGE,
      JourneySimulation.Terrain.COUNTRY,
      JourneySimulation.Terrain.TOWN,
      JourneySimulation.Terrain.COUNTRY,
      JourneySimulation.Terrain.BRIDGE,
      JourneySimulation.Terrain.COUNTRY,
      JourneySimulation.Terrain.TOWN,
      JourneySimulation.Terrain.COUNTRY
   };
   public static final int EXPRESSWAY_LAP = EXPRESSWAY_ROUTE.length;

   public int venue(JourneySimulation.Chunk c) {
      if (this.chapterPlan != null && this.chapterPlan.isPackBacked()) {
         return this.chapterPlan.venue(c);
      } else if (this.profile.expressway && c.id >= 1 && c.station() != null) {
         int lap = Math.floorMod(c.id, EXPRESSWAY_LAP);
         int site = lap == 2 ? 0 : (lap == 9 ? 1 : (lap == 14 ? 2 : -1));
         return site < 0 ? 0 : Math.floorMod(site + Math.floorDiv(c.id, EXPRESSWAY_LAP), 3);
      } else {
         return 0;
      }
   }

   public static double streetStart(JourneySimulation.Chunk c) {
      if (c.id >= 1 && c.terrain == JourneySimulation.Terrain.COUNTRY) {
         int lap = Math.floorMod(c.id, EXPRESSWAY_LAP);
         if (lap != 1 && lap != 3 && lap != 9 && lap != 11) {
            return Double.NaN;
         } else {
            double from = Math.ceil((c.start + 1.0) / 20.0) * 20.0;
            return from + 60.0 > c.start + c.length * 0.56 - 47.0 ? Double.NaN : from;
         }
      } else {
         return Double.NaN;
      }
   }

   public double streetFrom(JourneySimulation.Chunk c) {
      if (this.chapterPlan != null && this.chapterPlan.isPackBacked()) {
         return this.chapterPlan.streetFrom(c);
      }
      return this.profile.expressway ? streetStart(c) : Double.NaN;
   }

   public static int streetSide(JourneySimulation.Chunk c) {
      return noise(c.seed * 13L + 5L) < 0.5 ? 1 : -1;
   }

   public double bend(JourneySimulation.Chunk c) {
      if (this.profile.expressway && c.id >= 1 && Double.isNaN(streetStart(c))) {
         double radius;
         switch (Math.floorMod(c.id, EXPRESSWAY_LAP)) {
            case 1:
               radius = 300.0;
               break;
            case 2:
               radius = -340.0;
               break;
            case 3:
               radius = 280.0;
               break;
            case 4:
            case 5:
            case 6:
            case 7:
            case 8:
            case 12:
            case 13:
            default:
               return 0.0;
            case 9:
               radius = -300.0;
               break;
            case 10:
               radius = 320.0;
               break;
            case 11:
               radius = -280.0;
               break;
            case 14:
               radius = 340.0;
               break;
            case 15:
               return 0.0015625;
         }

         return (Math.floorMod(Math.floorDiv(c.id, EXPRESSWAY_LAP), 2) == 0 ? 1 : -1) / radius;
      } else {
         return 0.0;
      }
   }

   public int interchange(JourneySimulation.Chunk c) {
      if (this.profile.expressway && c.id >= 1 && c.terrain == JourneySimulation.Terrain.TUNNEL && Math.floorMod(c.id, EXPRESSWAY_LAP) == 4) {
         return Math.floorMod(Math.floorDiv(c.id, EXPRESSWAY_LAP), 2) == 0 ? 1 : 0;
      } else {
         return -1;
      }
   }

   public static double turnEnd() {
      return 113.40707511102649;
   }

   public double rise(JourneySimulation.Chunk c, double s) {
      if (this.chapterPlan != null && this.chapterPlan.isPackBacked()) {
         return this.chapterPlan.elevationAt(c, s);
      } else if (this.interchange(c) != 1) {
         return 0.0;
      } else {
         double u = (s - c.start) / c.length;
         return 7.4 * smooth(clamp((u - 0.08) / 0.34, 0.0, 1.0)) * smooth(clamp((0.92 - u) / 0.34, 0.0, 1.0));
      }
   }

   public double pace(double s) {
      if (this.profile.expressway && !(s < 0.0)) {
         JourneySimulation.Chunk c = this.chunkAt(s);
         double here = stretchPace(c);
         double z = s - c.start;
         if (z < 36.0 && c.id > 0) {
            double before = stretchPace(this.chunkAt(c.start - 1.0));
            here = before + (here - before) * smooth(z / 36.0);
         }

         double tight = Math.max(
            Math.abs(this.curvature(c, s)), Math.max(Math.abs(this.curvature(s + 22.0)), Math.abs(this.curvature(Math.max(0.0, s - 14.0))))
         );
         return here * clamp(1.0 - 22.0 * tight, 0.92, 1.0);
      } else {
         return 1.0;
      }
   }

   private static double stretchPace(JourneySimulation.Chunk c) {
      return c.terrain == JourneySimulation.Terrain.BRIDGE
         ? 1.45
         : (c.terrain == JourneySimulation.Terrain.TOWN ? 0.84 : (c.terrain == JourneySimulation.Terrain.TUNNEL ? 1.0 : 1.14));
   }

   public double curvature(JourneySimulation.Chunk c, double s) {
      if (this.chapterPlan != null && this.chapterPlan.isPackBacked()) {
         return this.chapterPlan.curvatureAt(c, s);
      } else if (this.interchange(c) == 2) {
         double z = s - c.start;
         double end = turnEnd();
         double w = z <= 40.0 || z >= end ? 0.0 : (z < 60.0 ? smooth((z - 40.0) / 20.0) : (z > end - 20.0 ? smooth((end - z) / 20.0) : 1.0));
         return w / 34.0;
      } else {
         double street = this.streetFrom(c);
         if (!Double.isNaN(street)) {
            double u = s - street;
            return !(u <= 0.0) && !(u >= 60.0) ? streetSide(c) * 0.015707963267948967 * (u < 20.0 ? u / 20.0 : (u > 40.0 ? (60.0 - u) / 20.0 : 1.0)) : 0.0;
         } else if (this.corridor != null) {
            return (c.terrain == JourneySimulation.Terrain.BRIDGE ? 0.45 : 1.0) * this.corridor.curvatureAt(s);
         } else {
            double peak = this.bend(c);
            if (peak == 0.0) {
               return 0.0;
            } else {
               double u = (s - c.start) / c.length;
               return peak * (u <= 0.0 || u >= 1.0 ? 0.0 : (u < 0.25 ? smooth(u / 0.25) : (u > 0.75 ? smooth((1.0 - u) / 0.25) : 1.0)));
            }
         }
      }
   }

   public double curvature(double s) {
      return s < 0.0 ? 0.0 : this.curvature(this.chunkAt(s), s);
   }

   public boolean venueStop(double spot) {
      if (!Double.isFinite(spot)) {
         return false;
      } else {
         JourneySimulation.Chunk c = this.chunkAt(spot);
         return this.venue(c) > 0 && Math.abs(c.station().position - spot) < 0.01;
      }
   }

   private double bay() {
      if (this.activeStopKind == StopKind.PLUGGED_KERB) {
         return KERB;
      }
      return this.venueStop(this.fareStop) ? 15.5 : 7.6;
   }

   public double kerbDwell() {
      return this.venueStop(this.fareStop) ? 10.5 : 6.5;
   }

   public void setFares(boolean on) {
      this.fares = on;
   }

   public int fare() {
      return this.fare;
   }

   public long fareCount() {
      return this.fareCount;
   }

   public double fareStop() {
      return this.fareStop;
   }

   public double kerbRemaining() {
      return this.service == JourneySimulation.Service.KERB_STOP ? Math.max(0.0, this.kerbUntil - this.time) : 0.0;
   }

   public double stoppedFor() {
      return this.service == JourneySimulation.Service.REFUELLING && Double.isFinite(this.stopSince) ? this.time - this.stopSince : Double.NaN;
   }

   public double leavingIn() {
      return this.service == JourneySimulation.Service.REFUELLING && Double.isFinite(this.leaveAt) ? Math.max(0.0, this.leaveAt - this.time) : Double.NaN;
   }

   public double fareSpot(JourneySimulation.Chunk c) {
      if (this.chapterPlan != null && this.chapterPlan.isPackBacked()) {
         return this.chapterPlan.fareSpot(c);
      } else if (this.profile.expressway && c.id >= 1) {
         JourneySimulation.Station s = c.station();
         if (this.venue(c) > 0) {
            return s.position;
         } else {
            double z;
            if (c.terrain == JourneySimulation.Terrain.COUNTRY) {
               if (EXPRESSWAY_ROUTE[Math.floorMod(c.id - 1, EXPRESSWAY_ROUTE.length)] != JourneySimulation.Terrain.TOWN) {
                  return Double.NaN;
               }

               z = c.start + 24.0;
               if (s != null && s.position - z < 55.0) {
                  return Double.NaN;
               }
            } else {
               if (c.terrain != JourneySimulation.Terrain.TOWN) {
                  return Double.NaN;
               }

               z = s == null ? c.stopLine() + 50.0 : s.position + 62.0;
            }

            double stop = busStop(c, 1);
            return !(z > c.end() - 32.0) && (!Double.isFinite(stop) || !(Math.abs(stop - z) < 17.0)) ? z : Double.NaN;
         }
      } else {
         return Double.NaN;
      }
   }

   private double nextFareSpot(double from, int nth) {
      this.ensure(from + 1700.0);

      for (JourneySimulation.Chunk c = this.chunkAt(from); c.start < from + 1600.0; ) {
         double spot = this.fareSpot(c);
         if (Double.isFinite(spot) && spot >= from) {
            if (--nth <= 0) {
               return spot;
            }
         }
         JourneySimulation.Chunk nxt = this.chunkAt(c.end() + 0.01);
         if (nxt.id == c.id) {
            break;
         }
         c = nxt;
      }

      return Double.NaN;
   }

   private double nextVenueSpot(double from) {
      this.ensure(from + 1700.0);

      for (JourneySimulation.Chunk c = this.chunkAt(from); c.start < from + 1500.0; ) {
         if (this.venue(c) > 0 && c.station().position >= from) {
            return c.station().position;
         }
         JourneySimulation.Chunk nxt = this.chunkAt(c.end() + 0.01);
         if (nxt.id == c.id) {
            break;
         }
         c = nxt;
      }

      return Double.NaN;
   }

   private void fares() {
      if (!this.fares && this.fare == 1) {
         this.fare = 0;
         this.fareStop = Double.NaN;
      }

      if (this.fare == 0) {
         if (this.fares && !this.charging && !this.activeStopKind.isActive() && !(this.time < this.nextFare)) {
            double spot = this.nextFareSpot(this.position + 80.0, 1);
            if (Double.isFinite(spot)) {
               this.fare = 1;
               this.fareStop = spot;
               this.fareCount++;
               this.activeStopKind = StopKind.FARE_KERB;
            } else {
               this.nextFare = this.time + 10.0;
            }
         }
      } else {
         double gap = this.fareStop - this.position;
         boolean missed = !Double.isFinite(this.fareStop) || gap < 22.0;
         JourneySimulation.Chunk here = this.chunkAt(this.position);
         if (!missed) {
            if (!(gap > 45.0)) {
               JourneySimulation.Chunk there = this.chunkAt(this.fareStop);
               if (here.terrain != JourneySimulation.Terrain.TOWN || !(this.position <= here.stopLine() + 20.0)) {
                  if (there.id == here.id || there.terrain != JourneySimulation.Terrain.TOWN || !(this.fareStop > there.stopLine() - 30.0)) {
                     if (this.traffic.kerbLaneClear(15.0, 14.0) && !this.traffic.kerbLaneSlow(this.position, this.fareStop + 10.0)) {
                        this.service = JourneySimulation.Service.KERB_APPROACH;
                        this.startPosition = this.position;
                        this.startLateral = this.lateral;
                        this.waiting = false;
                     }
                  }
               }
            }
         } else {
            if (this.fare == 1) {
               this.fare = 0;
               this.fareStop = Double.NaN;
               this.nextFare = this.time + 20.0;
            } else {
               this.fareStop = this.nextFareSpot(this.position + 60.0, 1);
            }
         }
      }
   }

   public JourneySimulation() {
      this(WorldProfile.RIVERSIDE);
   }

   public JourneySimulation(WorldProfile profile) {
      if (profile == null) {
         throw new IllegalArgumentException("World profile required");
      } else {
         this.profile = profile;
         this.director = new JourneyDirector(profile.seed);
         this.chapterPlan = new LegacyChapterPlan(profile, null);
         ChapterPlan.PlannedChunk initPlanned = this.chapterPlan.firstChunk();
         this.chunks.add(initPlanned.chunk);
         this.plannedChunks.add(initPlanned);
         this.ensure(1000.0);
         this.traffic = new TrafficSimulation(this);
         this.streetLife = new StreetLifeSimulation(this);
      }
   }

   public WorldProfile profile() {
      return this.profile;
   }

   public static double noise(long n) {
      long x = n * 6364136223846793005L + 1442695040888963407L;
      x ^= x >>> 21;
      x ^= x << 35;
      x ^= x >>> 4;
      return (x & 9007199254740991L) / 9.007199E15F;
   }

   private JourneySimulation.Chunk firstChunk() {
      return this.directorFrontier > 0.0
         ? new JourneySimulation.Chunk(0, 0.0, 174.0, JourneySimulation.Terrain.TOWN, this.profile.seed)
         : new JourneySimulation.Chunk(0, 0.0, 174.0, JourneySimulation.Terrain.TOWN, this.profile.seed, JourneyDirector.Region.TOWN, this.director.initial());
   }

   private JourneySimulation.Chunk following(JourneySimulation.Chunk previous, JourneySimulation.Terrain last2) {
      if (previous.end() < this.directorFrontier) {
         return this.legacyFollowing(previous, last2);
      } else {
         int id = previous.id + 1;
         JourneyDirector.State state = previous.directorState == null ? this.director.afterLegacy(previous.region) : previous.directorState;
         JourneyDirector.Step next = this.director.next(state, id);
         JourneySimulation.Terrain terrain = this.profile.expressway ? EXPRESSWAY_ROUTE[Math.floorMod(id, EXPRESSWAY_ROUTE.length)] : next.terrain;
         return new JourneySimulation.Chunk(id, previous.end(), next.length, terrain, this.profile.seed + id * 103L, next.state.region, next.state);
      }
   }

   public static double busStop(JourneySimulation.Chunk chunk, int direction) {
      if (chunk.terrain == JourneySimulation.Terrain.COUNTRY && chunk.id >= 0) {
         if (Math.floorMod(chunk.id, EXPRESSWAY_LAP) == 13) {
            return Double.NaN;
         } else {
            double street = streetStart(chunk);
            return direction > 0
               ? chunk.start + chunk.length - 38.0
               : (Double.isNaN(street) ? chunk.start + chunk.length * 0.3 : Math.max(chunk.start + chunk.length * 0.3, street + 60.0 + 18.0));
         }
      } else {
         return Double.NaN;
      }
   }

   private JourneySimulation.Chunk legacyFollowing(JourneySimulation.Chunk previous, JourneySimulation.Terrain last2) {
      int id = previous.id + 1;
      ArrayList<JourneySimulation.Terrain> pool = new ArrayList<>();

      for (JourneySimulation.Terrain t : JourneySimulation.Terrain.values()) {
         boolean structures = (previous.terrain == JourneySimulation.Terrain.BRIDGE || previous.terrain == JourneySimulation.Terrain.TUNNEL)
            && (t == JourneySimulation.Terrain.BRIDGE || t == JourneySimulation.Terrain.TUNNEL);
         if (t != previous.terrain && t != last2 && !structures) {
            pool.add(t);
         }
      }

      if (pool.isEmpty()) {
         pool.add(JourneySimulation.Terrain.COUNTRY);
      }

      JourneySimulation.Terrain tx = id == 1 ? JourneySimulation.Terrain.COUNTRY : pool.get((int)(noise(this.profile.seed + id * 19L) * pool.size()));
      double length = 135.0 + Math.floor(noise(this.profile.seed + id * 73L) * 95.0);
      return new JourneySimulation.Chunk(id, previous.end(), length, tx, this.profile.seed + id * 103L);
   }

   private double migrationFrontier(double at, double savedStation) {
      double horizon = at + 2400.0;
      if (savedStation >= at - 800.0 && savedStation <= at + 2000.0) {
         horizon = Math.max(horizon, savedStation + 200.0);
      }

      JourneySimulation.Chunk previous = new JourneySimulation.Chunk(0, 0.0, 174.0, JourneySimulation.Terrain.TOWN, this.profile.seed);
      JourneySimulation.Terrain before = null;

      while (previous.end() < horizon) {
         JourneySimulation.Chunk next = this.legacyFollowing(previous, before);
         before = previous.terrain;
         previous = next;
      }

      return previous.end();
   }

   public double directorFrontier() {
      return this.directorFrontier;
   }

   public boolean allowsExternalHeroStopMutation() {
      return false;
   }

   public void setChapterPlan(ChapterPlan plan) {
      this.chapterPlan = plan == null ? new LegacyChapterPlan(this.profile, this.corridor, this.directorFrontier) : plan;
      if (this.chapterPlan.isPackBacked()) {
         CityPack pack = ((PackChapterPlan) this.chapterPlan).pack();
         this.corridor = MapCorridor.fromCityPack(pack);
         this.chunks.clear();
         this.plannedChunks.clear();
         ChapterPlan.PlannedChunk first = this.chapterPlan.firstChunk();
         this.chunks.add(first.chunk);
         this.plannedChunks.add(first);
         this.position = Math.min(18.0, Math.max(0.0, pack.length() * 0.1));
         this.speed = Math.min(5.0, this.speed);
         this.acceleration = 0.0;
         this.lateral = 2.6;
         this.service = JourneySimulation.Service.DRIVING;
         this.waiting = false;
         this.committed = -1;
         this.station = Double.NaN;
         this.legacyStation = null;
         this.fare = 0;
         this.fareStop = Double.NaN;
         this.stopSince = Double.NaN;
         this.leaveAt = Double.NaN;
         this.ensure(this.position + 1000.0);
         this.traffic.reset();
         this.streetLife.reset();
      }
   }

   public ChapterPlan chapterPlan() {
      return this.chapterPlan;
   }

   public boolean isPackBacked() {
      return this.chapterPlan != null && this.chapterPlan.isPackBacked();
   }

   public boolean eventEligible(JourneySimulation.Chunk c) {
      return this.chapterPlan.eventEligible(c);
   }

   public boolean isChapterComplete() {
      if (!this.isPackBacked()) {
         return false;
      }
      CityPack pack = ((PackChapterPlan) this.chapterPlan).pack();
      return !pack.closed() && this.chapterPlan.nextChapter() != null && this.position >= pack.length() - 2.0;
   }

   public CityPack.NextChapter nextChapter() {
      return this.chapterPlan == null ? null : this.chapterPlan.nextChapter();
   }

   private void ensure(double until) {
      until = Math.min(until, this.position + 2400.0);

      while (this.chunks.get(this.chunks.size() - 1).end() < until) {
         if (this.chapterPlan != null && this.chapterPlan.isPackBacked()) {
            int size = this.plannedChunks.size();
            ChapterPlan.PlannedChunk prev = this.plannedChunks.get(size - 1);
            JourneySimulation.Terrain last2 = size > 1 ? this.plannedChunks.get(size - 2).terrain() : null;
            ChapterPlan.PlannedChunk next = this.chapterPlan.following(prev, last2);
            if (next == null) {
               break;
            }
            this.plannedChunks.add(next);
            this.chunks.add(next.chunk);
            while (this.chunks.size() > 3 && this.chunks.get(1).end() < this.position - this.retainedDistance) {
               this.chunks.remove(0);
               this.plannedChunks.remove(0);
            }
         } else {
            int size = this.chunks.size();
            this.chunks.add(this.following(this.chunks.get(size - 1), size > 1 ? this.chunks.get(size - 2).terrain : null));

            while (this.chunks.size() > 3 && this.chunks.get(1).end() < this.position - this.retainedDistance) {
               this.chunks.remove(0);
            }
         }
      }
   }

   private JourneySimulation.Chunk historicalChunk(double at) {
      if (this.chapterPlan != null && this.chapterPlan.isPackBacked()) {
         ChapterPlan.PlannedChunk prev = this.chapterPlan.firstChunk();
         JourneySimulation.Terrain before = null;
         while (prev.end() <= at) {
            ChapterPlan.PlannedChunk next = this.chapterPlan.following(prev, before);
            if (next == null) {
               break;
            }
            before = prev.terrain();
            prev = next;
         }
         return prev.chunk;
      }
      JourneySimulation.Chunk previous = this.firstChunk();
      JourneySimulation.Terrain before = null;

      while (previous.end() <= at) {
         JourneySimulation.Chunk next = this.following(previous, before);
         before = previous.terrain;
         previous = next;
      }

      return previous;
   }

   public JourneySimulation.Chunk chunkAt(double at) {
      if (at > this.position + 2400.0) {
         return this.historicalChunk(at);
      } else {
         this.ensure(at + 300.0);
         if (at < this.chunks.get(0).start) {
            return this.historicalChunk(at);
         } else {
            int low = 0;
            int high = this.chunks.size() - 1;

            while (low < high) {
               int middle = low + high >>> 1;
               if (at < this.chunks.get(middle).end()) {
                  high = middle;
               } else {
                  low = middle + 1;
               }
            }

            return this.chunks.get(low);
         }
      }
   }

   public List<JourneySimulation.Chunk> chunksNear(double before, double after) {
      before = Math.max(0.0, before);
      after = Math.max(0.0, after);
      this.retainedDistance = Math.max(this.retainedDistance, Math.min(3000.0, before + 250.0));
      this.ensure(this.position + after);
      ArrayList<JourneySimulation.Chunk> result = new ArrayList<>();
      double lower = this.position - before;
      double upper = this.position + after;
      if (this.chapterPlan != null && this.chapterPlan.isPackBacked()) {
         ChapterPlan.PlannedChunk cur = this.chapterPlan.firstChunk();
         JourneySimulation.Terrain last2 = null;
         while (cur != null && cur.start() < upper) {
            if (cur.end() > lower) {
               result.add(cur.chunk);
            }
            ChapterPlan.PlannedChunk next = this.chapterPlan.following(cur, last2);
            last2 = cur.terrain();
            cur = next;
         }
         return Collections.unmodifiableList(result);
      }

      if (lower < this.chunks.get(0).start) {
         JourneySimulation.Chunk previous = this.historicalChunk(Math.max(0.0, lower));
         JourneySimulation.Terrain last2 = previous.id == 0 ? null : this.historicalChunk(Math.max(0.0, previous.start - 0.01)).terrain;

         while (previous.start < this.chunks.get(0).start && previous.start < upper) {
            result.add(previous);
            JourneySimulation.Chunk next = this.following(previous, last2);
            last2 = previous.terrain;
            previous = next;
         }
      }

      for (JourneySimulation.Chunk c : this.chunks) {
         if (c.end() > lower && c.start < upper) {
            result.add(c);
         }
      }

      JourneySimulation.Chunk previous = this.chunks.get(this.chunks.size() - 1);
      JourneySimulation.Terrain last2 = this.chunks.size() > 1 ? this.chunks.get(this.chunks.size() - 2).terrain : null;

      while (previous.end() < upper) {
         JourneySimulation.Chunk next = this.following(previous, last2);
         last2 = previous.terrain;
         previous = next;
         if (next.end() > lower) {
            result.add(next);
         }
      }

      return Collections.unmodifiableList(result);
   }

   public List<JourneySimulation.Station> stationsNear(double before, double after) {
      ArrayList<JourneySimulation.Station> result = new ArrayList<>();
      double lower = this.position - Math.max(0.0, before);
      double upper = this.position + Math.max(0.0, after);

      for (JourneySimulation.Chunk c : this.chunksNear(before, after)) {
         JourneySimulation.Station s = c.station;
         if (s != null
            && s.position >= lower
            && s.position <= upper
            && (this.legacyStation == null || Math.abs(s.position - this.legacyStation.position) >= 35.0)) {
            result.add(s);
         }
      }

      if (this.legacyStation != null && this.legacyStation.position >= lower && this.legacyStation.position <= upper) {
         result.add(this.legacyStation);
      }

      return Collections.unmodifiableList(result);
   }

   public double settlementAt(double at) {
      return this.densityAt(at, true);
   }

   public double woodlandAt(double at) {
      return this.densityAt(at, false);
   }

   private double densityAt(double at, boolean settlement) {
      at = Math.max(0.0, at);
      JourneySimulation.Chunk chunk = this.chunkAt(at);
      double value = density(chunk, settlement);
      double width = 36.0;
      if (chunk.id > 0 && at - chunk.start < width) {
         double previous = density(this.chunkAt(chunk.start - 0.01), settlement);
         return previous + (value - previous) * smooth(0.5 + (at - chunk.start) / (2.0 * width));
      } else if (chunk.end() - at < width) {
         double next = density(this.chunkAt(chunk.end() + 0.01), settlement);
         return value + (next - value) * smooth(0.5 + (at - chunk.end()) / (2.0 * width));
      } else {
         return value;
      }
   }

   private static double density(JourneySimulation.Chunk chunk, boolean settlement) {
      return settlement ? JourneyDirector.settlement(chunk.region) : JourneyDirector.woodland(chunk.region);
   }

   public JourneySimulation.Chunk nextSignal() {
      return this.signalAhead(this.position, 1, this.committed);
   }

   JourneySimulation.Chunk signalAhead(double at, int direction, int alreadyCommitted) {
      this.ensure(Math.max(this.position, at) + 850.0);
      JourneySimulation.Chunk best = null;

      for (JourneySimulation.Chunk c : this.chunks) {
         if (c.terrain == JourneySimulation.Terrain.TOWN && c.id != alreadyCommitted) {
            double line = direction > 0 ? c.stopLine() : c.stopLine() + 19.0;
            if (direction > 0 && line >= at + 2.55 - 0.01 && (best == null || line < best.stopLine())) {
               best = c;
            }

            if (direction < 0 && line <= at - 2.55 + 0.01 && (best == null || line > best.stopLine() + 19.0)) {
               best = c;
            }
         }
      }

      return best;
   }

   public JourneySimulation.Phase phase(JourneySimulation.Chunk c) {
      double cycle = this.cycle(c);
      return cycle < 12.0 ? JourneySimulation.Phase.RED : (cycle < 25.0 ? JourneySimulation.Phase.GREEN : JourneySimulation.Phase.AMBER);
   }

   public double cycle(JourneySimulation.Chunk c) {
      double offset = c.id == 0 ? 0.0 : noise(c.seed + 71L) * 28.0;
      return (this.time + offset) % 28.0;
   }

   public boolean crossTraffic(JourneySimulation.Chunk c) {
      return this.traffic.hasCrossing(c.id);
   }

   public List<TrafficSimulation.Vehicle> traffic() {
      return this.traffic.vehicles();
   }

   public StreetLifeSimulation streetLife() {
      return this.streetLife;
   }

   public List<StreetLifeSimulation.Person> pedestrians() {
      return this.streetLife.people();
   }

   public int activeChunkCount() {
      return this.chunks.size();
   }

   public int activeJunctionCount() {
      return this.traffic.activeJunctionCount();
   }

   static double clamp(double v, double low, double high) {
      return Math.max(low, Math.min(high, v));
   }

   private static double smooth(double t) {
      t = clamp(t, 0.0, 1.0);
      return t * t * (3.0 - 2.0 * t);
   }

   private JourneySimulation.Station nextStation() {
      double minimum = this.position + Math.max(42.0, this.speed * this.speed / 8.0 + 25.0);

      for (JourneySimulation.Station s : this.stationsNear(0.0, 1600.0)) {
         if (s.position >= minimum) {
            return s;
         }
      }

      return null;
   }

   private void selectStation() {
      JourneySimulation.Station selected = this.nextStation();
      this.station = selected == null ? Double.NaN : selected.position;
      this.service = JourneySimulation.Service.SEEKING;
      this.waiting = false;
   }

   private boolean readyForApproach() {
      if (Double.isFinite(this.station) && !(this.station - this.position > (this.profile.expressway ? 60 : 44)) && !(this.station < this.position)) {
         JourneySimulation.Chunk here = this.chunkAt(this.position);
         JourneySimulation.Chunk there = this.chunkAt(this.station);
         if (here.id == there.id && (here.terrain == JourneySimulation.Terrain.TOWN || here.terrain == JourneySimulation.Terrain.COUNTRY)) {
            if (here.terrain == JourneySimulation.Terrain.TOWN && this.position <= here.stopLine() + 20.0) {
               return false;
            } else if (this.profile.expressway && (!this.traffic.kerbLaneClear(15.0, 14.0) || this.traffic.kerbLaneSlow(this.position, this.station + 10.0))) {
               if (this.station - this.position < 24.0) {
                  this.selectStation();
               }

               return false;
            } else {
               return true;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private void beginStop() {
      this.activeStopKind = StopKind.CHARGE_BAY;
      this.service = JourneySimulation.Service.APPROACH;
      this.startPosition = this.position;
      this.startLateral = this.lateral;
      this.waiting = false;
   }

   public void setMotionMetricV2(boolean enabled) {
      if (this.motionMetricV2 != enabled) {
         this.motionMetricV2 = enabled;
         this.tickAccumulator = 0.0;
      }
   }

   public boolean isMotionMetricV2() {
      return this.motionMetricV2;
   }

   public long canonicalTicks() {
      return this.canonicalTicks;
   }

   public StopKind activeStopKind() {
      return this.activeStopKind;
   }

   public boolean requestStop(StopKind kind, double targetPosition) {
      if (kind == null) {
         throw new IllegalArgumentException("StopKind required");
      }
      if (kind == StopKind.NONE) {
         this.clearStopRequest();
         return true;
      }
      if (!Double.isFinite(targetPosition) || targetPosition < this.position + 1.0) {
         return false;
      }
      if (kind == StopKind.FARE_KERB) {
         if (this.activeStopKind == StopKind.CHARGE_BAY || this.activeStopKind == StopKind.PLUGGED_KERB || this.charging) {
            return false;
         }
         this.activeStopKind = StopKind.FARE_KERB;
         this.fareStop = targetPosition;
         return true;
      }
      // CHARGE_BAY and PLUGGED_KERB cancel any unboarded FARE_KERB seeking cleanly
      if (this.fare == 1) {
         this.fare = 0;
      }
      if (kind == StopKind.CHARGE_BAY) {
         this.activeStopKind = StopKind.CHARGE_BAY;
         this.pluggedKerbStop = Double.NaN;
         this.fareStop = Double.NaN;
         this.station = targetPosition;
         this.service = JourneySimulation.Service.SEEKING;
         this.waiting = false;
         return true;
      }
      // PLUGGED_KERB: non-EV plug kerb pull-in; never touches fareCount or fare
      this.fare = 0;
      this.activeStopKind = StopKind.PLUGGED_KERB;
      this.station = Double.NaN;
      this.pluggedKerbStop = targetPosition;
      this.fareStop = targetPosition;
      this.service = JourneySimulation.Service.SEEKING;
      this.waiting = false;
      return true;
   }

   public void clearStopRequest() {
      this.activeStopKind = StopKind.NONE;
      this.pluggedKerbStop = Double.NaN;
   }

   public boolean isAtSafeModelSwapBoundary() {
      boolean stoppedOrWaiting = this.waiting || this.speed < 0.25;
      boolean alignedOnLane = this.service == JourneySimulation.Service.DRIVING
            && Math.abs(this.lateral - 2.6) < 0.2;
      return TrialPolicy.canSwapModelSafely(stoppedOrWaiting, alignedOnLane);
   }

   public void advance(double seconds, boolean plugged, int batteryPercent) {
      this.advance(seconds, plugged, batteryPercent, JourneyPlatform.Snapshot.TOURER);
   }

   public void advance(double seconds, boolean plugged, int batteryPercent, int heroCarModel) {
      if (plugged
            && !this.charging
            && this.activeStopKind == StopKind.NONE
            && this.fare != 2
            && HeroFleet.pluggedStopKind(heroCarModel) == StopKind.PLUGGED_KERB) {
         this.requestStop(StopKind.PLUGGED_KERB, this.position + 80.0);
      }
      this.battery = (int)clamp(batteryPercent, 0.0, 100.0);
      if (plugged && !this.charging && this.activeStopKind != StopKind.PLUGGED_KERB) {
         if ((this.service != JourneySimulation.Service.DEPARTING || !(Math.abs(this.lateral - 2.6) > 0.1))
            && this.fare != 2
            && this.service != JourneySimulation.Service.KERB_APPROACH
            && this.service != JourneySimulation.Service.KERB_STOP) {
            if (this.fare == 1) {
               this.fare = 0;
               this.fareStop = Double.NaN;
               this.nextFare = this.time + 40.0;
            }

            this.activeStopKind = StopKind.CHARGE_BAY;
            this.selectStation();
         } else {
            this.charging = true;
         }
      }

      boolean leaving = this.profile.expressway && !plugged && this.charging && this.service == JourneySimulation.Service.REFUELLING;
      if (leaving) {
         if (!Double.isFinite(this.leaveAt)) {
            this.leaveAt = this.time + 9.5;
         }
      } else if (plugged) {
         this.leaveAt = Double.NaN;
      }

      boolean held = leaving && (this.time < this.leaveAt || this.traffic.kerbLaneSlow(this.position - 3.0, this.position + 42.0));
      if (held) {
         plugged = true;
      }

      if (!plugged && this.charging) {
         if (this.activeStopKind == StopKind.PLUGGED_KERB) {
            if (this.service == JourneySimulation.Service.SEEKING) {
               this.service = JourneySimulation.Service.DRIVING;
               this.fareStop = Double.NaN;
               this.clearStopRequest();
            }
         } else if (this.service == JourneySimulation.Service.SEEKING) {
            this.service = JourneySimulation.Service.DRIVING;
            this.station = Double.NaN;
            if (this.activeStopKind == StopKind.CHARGE_BAY) {
               this.clearStopRequest();
            }
         } else if (this.service == JourneySimulation.Service.APPROACH || this.service == JourneySimulation.Service.REFUELLING) {
            this.service = JourneySimulation.Service.DEPARTING;
            this.startPosition = this.position;
            this.startLateral = this.lateral;
            this.stopSince = Double.NaN;
            this.leaveAt = Double.NaN;
         }
      }

      this.charging = plugged;
      if (!Double.isFinite(seconds) || seconds < 0.0) {
         seconds = 0.0;
      }

      double clamped = clamp(seconds, 0.0, 120.0);
      if (this.motionMetricV2) {
         this.tickAccumulator += clamped;
         while (this.tickAccumulator + 1.0E-12 >= FIXED_TICK) {
            this.tickAccumulator = Math.max(0.0, this.tickAccumulator - FIXED_TICK);
            this.canonicalTicks++;
            this.time = this.canonicalTicks * FIXED_TICK;
            if (!this.stepSimulation(FIXED_TICK)) {
               break;
            }
         }
      } else {
         double left = clamped;
         while (left > 1.0E-9) {
            double dt = Math.min(left, 0.008333333333333333);
            left -= dt;
            this.time += dt;
            if (!this.stepSimulation(dt)) {
               break;
            }
         }
      }
   }

   private boolean stepSimulation(double dt) {
      this.waiting = false;
      double target = this.profile.expressway
         ? 8.0 * this.pace(this.position) * (1.0 + 0.045 * Math.sin(this.time * 0.113) + 0.03 * Math.sin(this.time * 0.371 + 1.3))
         : 8.0;
      if (this.motionMetricV2) {
         double peakK = 0.0;
         for (int offsetIdx = 0; offsetIdx < 4; offsetIdx++) {
            double probeS = this.position + offsetIdx * 11.0;
            peakK = Math.max(peakK, Math.abs(this.curvature(probeS)));
         }
         target = RouteMotion.cornerSpeedLimit(peakK, 1.8, target);
      }

      double limit = Double.POSITIVE_INFINITY;
      if (this.chapterPlan != null && this.chapterPlan.isPackBacked()) {
         CityPack activePack = ((PackChapterPlan) this.chapterPlan).pack();
         if (!activePack.closed()) {
            if (this.position >= activePack.length() - 0.01) {
               this.speed = 0.0;
               this.acceleration = 0.0;
               return false;
            }
            limit = activePack.length();
         }
      }
      if (this.service == JourneySimulation.Service.REFUELLING) {
         target = 0.0;
         limit = this.position;
      } else if (this.service == JourneySimulation.Service.APPROACH) {
         double gap = this.station - this.position;
         target = Math.min(4.4, Math.sqrt(6.0 * Math.max(0.0, gap - 0.012)));
         limit = this.station;
         this.evaluateLateral(this.position, this.latEval);
         this.lateral = this.latEval[0];
      } else if (this.service == JourneySimulation.Service.DEPARTING) {
         target = 4.8;
         this.evaluateLateral(this.position, this.latEval);
         this.lateral = this.latEval[0];
         if (this.position - this.startPosition >= 24.0) {
            this.lateral = 2.6;
            this.service = JourneySimulation.Service.DRIVING;
            if (this.activeStopKind == StopKind.CHARGE_BAY || this.activeStopKind == StopKind.PLUGGED_KERB) {
               this.clearStopRequest();
            }
            if (this.charging && this.fare != 2 && this.activeStopKind != StopKind.PLUGGED_KERB) {
               this.selectStation();
            }
         }
      } else if (this.service == JourneySimulation.Service.KERB_APPROACH) {
         double gap = this.fareStop - this.position;
         target = Math.min(4.4, Math.sqrt(6.0 * Math.max(0.0, gap - 0.012)));
         limit = this.fareStop;
         this.evaluateLateral(this.position, this.latEval);
         this.lateral = this.latEval[0];
      } else if (this.service == JourneySimulation.Service.KERB_STOP) {
         target = 0.0;
         limit = this.position;
         boolean pluggedHold = this.activeStopKind == StopKind.PLUGGED_KERB && this.charging;
         boolean dwellReady = this.activeStopKind == StopKind.PLUGGED_KERB
               ? !pluggedHold
               : this.time >= this.kerbUntil;
         if (dwellReady && !this.traffic.kerbLaneSlow(this.position - 3.0, this.position + 42.0)) {
            this.service = JourneySimulation.Service.DEPARTING;
            this.startPosition = this.position;
            this.startLateral = this.lateral;
            if (this.fare == 1) {
               this.fare = 2;
               this.fareStop = this.nextFareSpot(this.position + 250.0, 2 + (int)(noise(this.fareCount * 31L + 7L) * 3.0));
               if (!Double.isFinite(this.fareStop)) {
                  this.fareStop = this.nextFareSpot(this.position + 250.0, 1);
               }

               double door = this.nextVenueSpot(this.position + 150.0);
               if (Double.isFinite(door) && noise(this.fareCount * 13L + 5L) < 0.55) {
                  this.fareStop = door;
               }
            } else {
               this.fare = 0;
               this.fareStop = Double.NaN;
               if (this.activeStopKind == StopKind.FARE_KERB) {
                  this.nextFare = this.time + 25.0 + noise(this.fareCount * 17L + 3L) * 55.0;
                  this.clearStopRequest();
               } else if (this.activeStopKind == StopKind.PLUGGED_KERB) {
                  this.pluggedKerbStop = Double.NaN;
               }
            }
         }
      } else {
         if (this.activeStopKind == StopKind.PLUGGED_KERB) {
            if (this.service == JourneySimulation.Service.SEEKING && Double.isFinite(this.pluggedKerbStop)) {
               double gap = this.pluggedKerbStop - this.position;
               if (gap <= 45.0 && gap >= 4.0 && this.traffic.kerbLaneClear(15.0, 14.0)
                     && !this.traffic.kerbLaneSlow(this.position, this.pluggedKerbStop + 10.0)) {
                  this.fareStop = this.pluggedKerbStop;
                  this.service = JourneySimulation.Service.KERB_APPROACH;
                  this.startPosition = this.position;
                  this.startLateral = this.lateral;
                  this.waiting = false;
               }
            }
         } else {
            if (this.service == JourneySimulation.Service.SEEKING && (!Double.isFinite(this.station) || this.station < this.position + 0.1)) {
               this.selectStation();
            }

            if (this.service == JourneySimulation.Service.SEEKING && this.readyForApproach()) {
               this.beginStop();
            } else if (this.service == JourneySimulation.Service.DRIVING && this.profile.expressway) {
               this.fares();
            }
         }

         JourneySimulation.Chunk signal = this.nextSignal();
         if (signal != null) {
            double gap = signal.stopLine() - this.front() - 0.8;
            JourneySimulation.Phase phase = this.phase(signal);
            boolean blocked = this.traffic.blocksMain(signal) || this.streetLife.blocksMain(signal);
            if (phase == JourneySimulation.Phase.AMBER && gap < this.speed * this.speed / 8.0 + 1.0 && !blocked) {
               this.committed = signal.id;
            } else if (phase != JourneySimulation.Phase.GREEN || blocked) {
               limit = Math.min(limit, signal.stopLine() - 2.55 - 0.8);
               target = Math.min(target, Math.sqrt(7.0 * Math.max(0.0, gap - 0.012)));
               this.waiting = gap < 0.04 && this.speed < 0.1;
            }
         }
      }

      if (this.profile.expressway
         && (
            this.service == JourneySimulation.Service.APPROACH
               || this.service == JourneySimulation.Service.DEPARTING
               || this.service == JourneySimulation.Service.KERB_APPROACH
         )
         && this.lateral > 3.0
         && this.lateral < 10.5) {
         double kerbGap = this.traffic.kerbGap(this.position, this.lateral, this.service == JourneySimulation.Service.DEPARTING && this.lateral > 6.9);
         if (Double.isFinite(kerbGap)) {
            limit = Math.min(limit, this.position + kerbGap);
            target = Math.min(target, Math.sqrt(7.0 * Math.max(0.0, kerbGap - 0.012)));
         }
      }

      double pedestrianGap = this.streetLife.distanceLimit(this.position, 1, this.lateral);
      if (Double.isFinite(pedestrianGap)) {
         limit = Math.min(limit, this.position + pedestrianGap);
         target = Math.min(target, Math.sqrt(7.0 * Math.max(0.0, pedestrianGap - 0.012)));
      }

      double old = this.speed;
      this.acceleration = clamp((target - this.speed) / dt, -4.0, 2.4);
      this.speed = Math.max(0.0, this.speed + this.acceleration * dt);
      double move = (old + this.speed) * 0.5 * dt;
      if (this.position + move > limit) {
         move = Math.max(0.0, limit - this.position);
         this.speed = 0.0;
      }

      this.position += move;
      if (limit - this.position < 0.025 && this.speed < 1.0E-6) {
         this.acceleration = 0.0;
         if (this.service == JourneySimulation.Service.APPROACH && this.station - this.position < 0.05) {
            this.service = JourneySimulation.Service.REFUELLING;
            this.lateral = 15.5;
            this.stopSince = this.time;
         } else if (this.service == JourneySimulation.Service.KERB_APPROACH && this.fareStop - this.position < 0.05) {
            this.service = JourneySimulation.Service.KERB_STOP;
            this.lateral = this.bay();
            this.kerbUntil = this.time + this.kerbDwell();
         } else if (this.service == JourneySimulation.Service.DRIVING || this.service == JourneySimulation.Service.SEEKING) {
            this.waiting = true;
         }
      }

      double desired = this.service == JourneySimulation.Service.REFUELLING
         ? 1.55
         : (
            this.service == JourneySimulation.Service.APPROACH
               ? 1.42
               : (
                  this.service == JourneySimulation.Service.KERB_STOP
                     ? 1.5
                     : (
                        this.service == JourneySimulation.Service.KERB_APPROACH
                           ? 1.4
                           : (this.service == JourneySimulation.Service.DEPARTING ? 1.25 : (this.waiting ? 1.32 : 1.0))
                     )
               )
         );
      this.cameraZoom = this.cameraZoom + (desired - this.cameraZoom) * (1.0 - Math.exp(-dt * 1.5));
      if (Double.isFinite(this.station) && this.position - this.station > 180.0) {
         this.station = Double.NaN;
      }

      if (this.legacyStation != null && this.position - this.legacyStation.position > 800.0) {
         this.legacyStation = null;
      }

      this.ensure(this.position + 900.0);
      this.traffic.advance(dt);
      this.streetLife.advance(dt);
      return true;
   }

   public double position() {
      return this.position;
   }

   public double speed() {
      return this.speed;
   }

   public double acceleration() {
      return this.acceleration;
   }

   public double time() {
      return this.time;
   }

   public double lateral() {
      return this.lateral;
   }

   public double metricLateral() {
      return RouteMotion.toMetricX(this.lateral, this.profile.expressway);
   }

   public RouteMotion.MetricX metricLateralPos() {
      return RouteMotion.MetricX.fromLogical(this.lateral, this.profile.expressway);
   }

   public double logicalFromMetricLateral(double metricMeters) {
      return RouteMotion.toLogicalX(metricMeters, this.profile.expressway);
   }

   public double metricLaneCenter(int laneIndex) {
      return RouteMotion.laneCenterMetric(laneIndex, this.profile.expressway);
   }

   public TrafficSimulation trafficSimulation() {
      return this.traffic;
   }

   public double zoom() {
      return this.cameraZoom;
   }

   public double front() {
      return this.position + 2.55;
   }

   public double station() {
      return this.station;
   }

   public boolean waiting() {
      return this.waiting;
   }

   public boolean charging() {
      return this.charging;
   }

   public int battery() {
      return this.battery;
   }

   public JourneySimulation.Service service() {
      return this.service;
   }

   private boolean bending() {
      return this.service == JourneySimulation.Service.APPROACH
         || this.service == JourneySimulation.Service.DEPARTING
         || this.service == JourneySimulation.Service.KERB_APPROACH;
   }

   private static void evalSmooth(double from, double to, double startPos, double length, double pos, double[] out) {
      double len = Math.max(0.001, length);
      double u = clamp((pos - startPos) / len, 0.0, 1.0);
      double diff = to - from;
      out[0] = from + diff * u * u * (3.0 - 2.0 * u);
      out[1] = diff * 6.0 * u * (1.0 - u) / len;
      out[2] = diff * 6.0 * (1.0 - 2.0 * u) / (len * len);
   }

   private void evalBand(double from, double to, double startPos, double length, double pos, double[] out) {
      if (this.motionMetricV2) {
         boolean expressway = this.profile.expressway;
         double fromM = RouteMotion.toMetricX(from, expressway);
         double toM = RouteMotion.toMetricX(to, expressway);
         RouteMotion.evalQuintic(fromM, toM, length, pos - startPos, out);
         out[0] = RouteMotion.toLogicalX(out[0], expressway);
      } else {
         evalSmooth(from, to, startPos, length, pos, out);
      }
   }

   private void evaluateLateral(double pos, double[] out) {
      if (!this.profile.expressway) {
         double length = this.service == JourneySimulation.Service.APPROACH
            ? Math.max(0.001, this.station - this.startPosition)
            : (this.service == JourneySimulation.Service.KERB_APPROACH ? Math.max(0.001, this.fareStop - this.startPosition) : 24.0);
         double target = this.service == JourneySimulation.Service.APPROACH
            ? 15.5
            : (this.service == JourneySimulation.Service.KERB_APPROACH ? this.bay() : 2.6);
         this.evalBand(this.startLateral, target, this.startPosition, length, pos, out);
         return;
      }

      if (this.service == JourneySimulation.Service.DEPARTING) {
         if (this.motionMetricV2) {
            this.evalBand(this.startLateral, 2.6, this.startPosition, 24.0, pos, out);
         } else {
            double exitLen = this.startLateral <= 8.0 ? 8.0 : 13.0;
            if (pos - this.startPosition < exitLen) {
               evalSmooth(this.startLateral, OUTER_LANE, this.startPosition, exitLen, pos, out);
            } else {
               evalSmooth(OUTER_LANE, 2.6, this.startPosition + exitLen, 24.0 - exitLen, pos, out);
            }
         }
         return;
      }

      boolean chargingStop = this.service == JourneySimulation.Service.APPROACH;
      double stopPos = chargingStop ? this.station : this.fareStop;
      double target = chargingStop ? 15.5 : this.bay();
      boolean wideApron = chargingStop || this.venueStop(this.fareStop);
      double total = Math.max(0.001, stopPos - this.startPosition);
      if (this.motionMetricV2 && !wideApron) {
         this.evalBand(this.startLateral, target, this.startPosition, total, pos, out);
         return;
      }
      double turnLen = wideApron ? Math.min(26.0, total * 0.6) : Math.min(9.5, total * 0.55);
      double split = stopPos - turnLen;
      if (pos < split) {
         this.evalBand(this.startLateral, OUTER_LANE, this.startPosition, Math.max(0.001, split - this.startPosition), pos, out);
      } else {
         this.evalBand(OUTER_LANE, target, split, turnLen, pos, out);
      }
   }

   private double pathSlope() {
      if (!this.bending()) {
         return 0.0;
      } else {
         this.evaluateLateral(this.position, this.latEval);
         if (this.motionMetricV2) {
            return this.latEval[1];
         }
         double scale = this.profile.expressway ? TrafficSimulation.expresswaySlope(this.lateral) : 1.0;
         return this.latEval[1] * scale;
      }
   }

   public double heading() {
      return Math.toDegrees(Math.atan(this.pathSlope()));
   }

   public double wheelSteering() {
      if (!this.bending()) {
         return 0.0;
      } else {
         this.evaluateLateral(this.position, this.latEval);
         double slope;
         double d2;
         if (this.motionMetricV2) {
            slope = this.latEval[1];
            d2 = this.latEval[2];
         } else {
            double scale = this.profile.expressway ? TrafficSimulation.expresswaySlope(this.lateral) : 1.0;
            slope = this.latEval[1] * scale;
            d2 = this.latEval[2] * scale;
         }
         double curvature = d2 / Math.pow(1.0 + slope * slope, 1.5);
         return clamp(Math.toDegrees(Math.atan(2.8 * curvature)), -28.0, 28.0);
      }
   }

   public double steering() {
      return this.heading();
   }

   public JourneySimulation.Terrain terrain() {
      return this.chunkAt(this.position).terrain;
   }

   public void setTrafficDemand(double demand) {
      this.traffic.setDemand(demand);
   }

   public void setCorridor(MapCorridor corridor) {
      this.corridor = corridor;
   }

   public MapCorridor corridor() {
      return this.corridor;
   }

   public double trafficDemand() {
      return this.traffic.demand();
   }

   public String status() {
      if (this.waiting) {
         return "Waiting at the red light";
      } else {
         boolean avenue = "nyc".equals(this.profile.id);
         if (this.profile.expressway) {
            if (this.service == JourneySimulation.Service.SEEKING) {
               return "Heading to the next charging station";
            }

            if (this.service == JourneySimulation.Service.REFUELLING) {
               return Double.isFinite(this.leaveAt)
                  ? "Unplugged · back to the car"
                  : (this.battery >= 100 ? "Fully charged · ready to leave" : "Charging at the roadside station");
            }

            if (this.service == JourneySimulation.Service.APPROACH) {
               return "Pulling into the charging station";
            }

            if (this.service == JourneySimulation.Service.KERB_APPROACH) {
               return this.fare == 1 ? "Pulling over for a passenger" : "Pulling over to set down";
            }

            if (this.service == JourneySimulation.Service.KERB_STOP) {
               return this.fare == 1 ? "Picking up a passenger" : "Setting down a passenger";
            }
         }

         if (this.service == JourneySimulation.Service.SEEKING) {
            return "Heading to the next roadside station";
         } else if (this.service == JourneySimulation.Service.REFUELLING) {
            return this.battery >= 100 ? "Full tank · ready to leave" : "Refuelling at the roadside station";
         } else if (this.service == JourneySimulation.Service.APPROACH) {
            return "Pulling into the petrol station";
         } else if (this.service == JourneySimulation.Service.DEPARTING) {
            return "Returning to the road";
         } else if (this.fare == 2) {
            return "On a fare";
         } else if (this.fare == 1) {
            return "On the way to a passenger";
         } else if (avenue) {
            String street = this.chapterPlan != null && this.chapterPlan.isPackBacked()
               ? this.chapterPlan.streetNameAt(this.position)
               : (this.corridor == null ? "" : this.corridor.streetNameAt(this.position));
            if (!street.isEmpty()) {
               return "Cruising · " + street;
            }
            return this.terrain() == JourneySimulation.Terrain.TOWN
               ? "Crosstown junction"
               : (
                  this.terrain() == JourneySimulation.Terrain.COUNTRY
                     ? "On the avenue"
                     : (this.terrain() == JourneySimulation.Terrain.BRIDGE ? "Crossing the river" : "Under the elevated line")
               );
         } else if (this.profile.expressway) {
            String street = this.chapterPlan != null && this.chapterPlan.isPackBacked()
               ? this.chapterPlan.streetNameAt(this.position)
               : (this.corridor == null ? "" : this.corridor.streetNameAt(this.position));
            if (!street.isEmpty()) {
               return "Cruising · " + street;
            }
            return this.terrain() == JourneySimulation.Terrain.TOWN
               ? "City junction"
               : (
                  this.terrain() == JourneySimulation.Terrain.COUNTRY
                     ? "On the expressway"
                     : (this.terrain() == JourneySimulation.Terrain.BRIDGE ? "Crossing the lagoon" : "Under the flyover")
               );
         } else {
            return this.terrain() == JourneySimulation.Terrain.TOWN
               ? "Town streets"
               : (
                  this.terrain() == JourneySimulation.Terrain.COUNTRY
                     ? "Open countryside"
                     : (this.terrain() == JourneySimulation.Terrain.BRIDGE ? "River crossing" : "Mountain tunnel")
               );
         }
      }
   }

   public String toJson() {
      return new StringBuilder(4096)
         .append("{\"version\":3,\"seed\":")
         .append(this.profile.seed)
         .append(",\"directorVersion\":")
         .append(1)
         .append(",\"directorFrontier\":")
         .append(this.directorFrontier)
         .append(",\"position\":")
         .append(this.position)
         .append(",\"speed\":")
         .append(this.speed)
         .append(",\"time\":")
         .append(this.time)
         .append(",\"lateral\":")
         .append(this.lateral)
         .append(",\"station\":")
         .append(Double.isNaN(this.station) ? -1.0 : this.station)
         .append(",\"startPosition\":")
         .append(this.startPosition)
         .append(",\"startLateral\":")
         .append(this.startLateral)
         .append(",\"zoom\":")
         .append(this.cameraZoom)
         .append(",\"service\":")
         .append(this.service.ordinal())
         .append(",\"charging\":")
         .append(this.charging ? 1 : 0)
         .append(",\"committed\":")
         .append(this.committed)
         .append(",\"legacyStation\":")
         .append(this.legacyStation == null ? -1.0 : this.legacyStation.position)
         .append(",\"fare\":")
         .append(this.fare)
         .append(",\"fareCount\":")
         .append(this.fareCount)
         .append(",\"fareStop\":")
         .append(Double.isNaN(this.fareStop) ? -1.0 : this.fareStop)
         .append(",\"kerbUntil\":")
         .append(this.kerbUntil)
         .append(",\"nextFare\":")
         .append(this.nextFare)
         .append(",\"stopSince\":")
         .append(Double.isNaN(this.stopSince) ? -1.0 : this.stopSince)
         .append(",\"leaveAt\":")
         .append(Double.isNaN(this.leaveAt) ? -1.0 : this.leaveAt)
         .append(',')
         .append(this.traffic.toJsonFields())
         .append(',')
         .append(this.streetLife.toJsonFields())
         .append('}')
         .toString();
   }

   static double number(String json, String key, double fallback) {
      Matcher m = Pattern.compile("\\\"" + key + "\\\"\\s*:\\s*(-?[0-9]+(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?)").matcher(json);
      if (!m.find()) {
         return fallback;
      } else {
         try {
            double v = Double.parseDouble(m.group(1));
            return Double.isFinite(v) ? v : fallback;
         } catch (NumberFormatException var7) {
            return fallback;
         }
      }
   }

   public boolean restore(String json) {
      if (json == null) {
         return false;
      } else {
         int version = (int)number(json, "version", -1.0);
         if (version != 1 && version != 2 && version != 3) {
            return false;
         } else {
            double p = number(json, "position", -1.0);
            double t = number(json, "time", -1.0);
            if (!(p < 0.0) && !(p > 1.0E7) && !(t < 0.0) && !(t > 1.0E9) && number(json, "seed", this.profile.seed) == this.profile.seed) {
               double frontier;
               if (version == 3) {
                  frontier = number(json, "directorFrontier", -1.0);
                  if (number(json, "directorVersion", -1.0) != 1.0 || frontier < 0.0 || frontier > p + 3000.0) {
                     return false;
                  }
               } else {
                  frontier = this.migrationFrontier(p, number(json, "station", -1.0));
               }

               this.directorFrontier = frontier;
               this.position = p;
               this.time = t;
               this.speed = clamp(number(json, "speed", 0.0), 0.0, 14.0);
               this.lateral = clamp(number(json, "lateral", 2.6), -4.0, 18.0);
               this.station = number(json, "station", -1.0);
               if (this.station < 0.0) {
                  this.station = Double.NaN;
               }

               this.startPosition = clamp(number(json, "startPosition", this.position), 0.0, this.position);
               this.startLateral = clamp(number(json, "startLateral", 2.6), -4.0, 18.0);
               this.cameraZoom = clamp(number(json, "zoom", 1.0), 1.0, 1.6);
               int v = (int)number(json, "service", 0.0);
               this.service = JourneySimulation.Service.values()[Math.max(0, Math.min(v, JourneySimulation.Service.values().length - 1))];
               this.charging = number(json, "charging", 0.0) == 1.0;
               this.committed = (int)number(json, "committed", -1.0);
               this.waiting = false;
               this.acceleration = 0.0;
               this.chunks.clear();
               this.chunks.add(this.firstChunk());
               this.ensure(this.position + 1000.0);
               double savedLegacy = number(json, "legacyStation", -1.0);
               if (version == 1
                  && Double.isFinite(this.station)
                  && (
                     this.service == JourneySimulation.Service.APPROACH
                        || this.service == JourneySimulation.Service.REFUELLING
                        || this.service == JourneySimulation.Service.DEPARTING
                  )) {
                  savedLegacy = this.station;
               }

               this.legacyStation = savedLegacy >= 0.0 && savedLegacy >= this.position - 800.0 && savedLegacy <= this.position + 200.0
                  ? new JourneySimulation.Station(-1, this.chunkAt(savedLegacy).id, savedLegacy, true)
                  : null;
               if ((this.service == JourneySimulation.Service.APPROACH || this.service == JourneySimulation.Service.REFUELLING)
                  && !Double.isFinite(this.station)) {
                  this.service = this.charging ? JourneySimulation.Service.SEEKING : JourneySimulation.Service.DRIVING;
               }

               if (this.service == JourneySimulation.Service.SEEKING && !Double.isFinite(this.station)) {
                  this.selectStation();
               }

               this.fare = (int)clamp(number(json, "fare", 0.0), 0.0, 2.0);
               this.fareCount = (long)clamp(number(json, "fareCount", 0.0), 0.0, 1.0E15);
               this.fareStop = number(json, "fareStop", -1.0);
               if (this.fareStop < this.position - 1.0 || this.fareStop > this.position + 4000.0) {
                  this.fareStop = Double.NaN;
               }

               this.kerbUntil = number(json, "kerbUntil", 0.0);
               if (!(this.kerbUntil >= 0.0) || this.kerbUntil > this.time + 10.5 + 1.0) {
                  this.kerbUntil = this.time;
               }

               this.nextFare = clamp(number(json, "nextFare", this.time + 28.0), 0.0, this.time + 200.0);
               this.stopSince = number(json, "stopSince", -1.0);
               if (this.stopSince < 0.0 || this.stopSince > this.time) {
                  this.stopSince = this.service == JourneySimulation.Service.REFUELLING ? this.time : Double.NaN;
               }

               this.leaveAt = number(json, "leaveAt", -1.0);
               if (this.leaveAt < 0.0 || this.leaveAt > this.time + 9.5 + 1.0) {
                  this.leaveAt = Double.NaN;
               }

               if (!this.profile.expressway) {
                  this.fare = 0;
                  this.fareStop = Double.NaN;
               }

               if (this.fare == 1 && !Double.isFinite(this.fareStop)) {
                  this.fare = 0;
               }

               if ((this.service == JourneySimulation.Service.KERB_APPROACH || this.service == JourneySimulation.Service.KERB_STOP)
                  && (this.fare == 0 || !Double.isFinite(this.fareStop))) {
                  this.service = JourneySimulation.Service.DRIVING;
                  this.lateral = 2.6;
               }

               if (!this.traffic.restore(json)) {
                  this.traffic.reset();
               }

               if (!this.streetLife.restore(json)) {
                  this.streetLife.reset();
               }

               return true;
            } else {
               return false;
            }
         }
      }
   }

   public static final class Chunk {
      public final int id;
      public final double start;
      public final double length;
      public final JourneySimulation.Terrain terrain;
      public final long seed;
      public final JourneyDirector.Region region;
      private final JourneyDirector.State directorState;
      private final JourneySimulation.Station station;

      Chunk(int id, double start, double length, JourneySimulation.Terrain terrain, long seed) {
         this(id, start, length, terrain, seed, JourneyDirector.legacyRegion(terrain), null);
      }

      Chunk(
         int id, double start, double length, JourneySimulation.Terrain terrain, long seed, JourneyDirector.Region region, JourneyDirector.State directorState
      ) {
         this.id = id;
         this.start = start;
         this.length = length;
         this.terrain = terrain;
         this.seed = seed;
         this.region = region;
         this.directorState = directorState;
         double stop = terrain == JourneySimulation.Terrain.TOWN ? start + 114.0 : start + length * 0.56;
         this.station = terrain != JourneySimulation.Terrain.TOWN && terrain != JourneySimulation.Terrain.COUNTRY
            ? null
            : new JourneySimulation.Station(id, id, stop, false);
      }

      public double end() {
         return this.start + this.length;
      }

      public double stopLine() {
         return this.start + 52.0;
      }

      public JourneySimulation.Station station() {
         return this.station;
      }
   }

   public static enum Phase {
      RED,
      GREEN,
      AMBER;
   }

   public static enum Service {
      DRIVING,
      SEEKING,
      APPROACH,
      REFUELLING,
      DEPARTING,
      KERB_APPROACH,
      KERB_STOP;
   }

   public static final class Station {
      public final int id;
      public final int chunkId;
      public final double position;
      public final boolean legacy;

      Station(int id, int chunkId, double position, boolean legacy) {
         this.id = id;
         this.chunkId = chunkId;
         this.position = position;
         this.legacy = legacy;
      }
   }

   public static enum Terrain {
      TOWN,
      COUNTRY,
      BRIDGE,
      TUNNEL;
   }
}
