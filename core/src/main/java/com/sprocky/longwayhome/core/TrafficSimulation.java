package com.sprocky.longwayhome.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TrafficSimulation {
   public static final double ROAD_RANGE = 500.0;
   public static final double CROSS_RANGE = 320.0;
   public static final int MAX_VEHICLES = 150;
   public static final int MODELS = 12;
   public static final int DANFO = 3;
   public static final int VAN = 4;
   public static final int BUS = 5;
   public static final int LORRY = 6;
   public static final int KEKE = 7;
   public static final int RIDER = 8;
   public static final int TAXI = 9;
   public static final int BOX_TRUCK = 10;
   public static final int POLICE = 11;
   private static final double[] HALF_WIDTH = new double[]{0.95, 0.95, 0.95, 0.9, 0.95, 1.25, 1.23, 0.65, 0.35, 0.95, 1.2, 0.95};
   private static final double[] HALF = new double[]{2.55, 2.55, 2.55, 2.55, 2.7, 5.9, 4.9, 1.4, 1.05, 2.55, 3.7, 2.55};

   public static double halfWidthForModel(int model) {
      int idx = Math.max(0, Math.min(HALF_WIDTH.length - 1, model));
      return HALF_WIDTH[idx];
   }

   public static double halfLengthForModel(int model) {
      int idx = Math.max(0, Math.min(HALF.length - 1, model));
      return HALF[idx];
   }
   static final double[] LANES = new double[]{1.04, 2.6, 4.87};
   private static final double GAP = 2.4;
   private static final double ACCEL = 2.1;
   private static final double BRAKE = 4.0;
   private static final double SLIDE = 1.05;
   private static final double PATROL_SPEED = 11.8;
   private static final String[] COLORS = new String[]{
      "eceae4",
      "e6e7e3",
      "f1efe8",
      "dfe1de",
      "b9bdbf",
      "a7adb0",
      "c6c9c8",
      "6f7578",
      "4f5558",
      "858a8b",
      "1d2023",
      "282b2e",
      "15181b",
      "27405e",
      "3e6a93",
      "7fa3bd",
      "9c2b25",
      "7a1f24",
      "3f5b4a",
      "6f8468",
      "c9b68f",
      "b5633a",
      "6a4a36",
      "3c7f83",
      "d9b23c"
   };
   private final JourneySimulation world;
   private final ArrayList<TrafficSimulation.Vehicle> cars = new ArrayList<>();
   private final List<TrafficSimulation.Vehicle> readOnlyCars = Collections.unmodifiableList(this.cars);
   private final Map<Integer, TrafficSimulation.Junction> junctions = new HashMap<>();
   private final boolean lanes;
   private final boolean cabs;
   private double demand = 1.0;
   private long nextId = 1L;
   private double nextRoad;
   private double nextSlow;
   private double nextFast;
   private double nextPatrol;
   private double lastSync = -1000.0;
   private final double[] oldCoordinates = new double[150];
   private final double[] qEval = new double[3];

   public static double expresswayX(double x) {
      return RouteMotion.toMetricX(x, true);
   }

   public static double expresswaySlope(double x) {
      return RouteMotion.metricSlope(x, true);
   }

   public double metricLateral(TrafficSimulation.Vehicle car) {
      return RouteMotion.toMetricX(car.lateral(), this.lanes);
   }

   public double metricTargetLateral(TrafficSimulation.Vehicle car) {
      return RouteMotion.toMetricX(car.x, this.lanes);
   }

   public double metricDriftVelocity(TrafficSimulation.Vehicle car) {
      return RouteMotion.metricVelocity(car.lateral(), car.drift(), this.lanes);
   }

   public RouteMotion.MetricX metricPosition(TrafficSimulation.Vehicle car) {
      return RouteMotion.MetricX.fromLogical(car.lateral(), this.lanes);
   }

   void setDemand(double value) {
      this.demand = JourneySimulation.clamp(value, 0.3, 2.4);
   }

   double demand() {
      return this.demand;
   }

   public static double demandAt(double hours, int epochDay) {
      int weekday = epochDay < 0 ? 3 : Math.floorMod(epochDay + 4, 7);
      return demandAt(hours) * (weekday == 0 ? 0.55 : (weekday == 6 ? 0.82 : 1.0));
   }

   public static double demandAt(double hours, int epochDay, String cityId) {
      double h = (hours % 24.0 + 24.0) % 24.0;
      int weekday = epochDay < 0 ? 3 : Math.floorMod(epochDay + 4, 7);
      if ("lagos".equals(cityId)) {
         double day = JourneySimulation.clamp((h - 4.0) / 1.8, 0.0, 1.0) * JourneySimulation.clamp((23.5 - h) / 2.5, 0.0, 1.0);
         double morning = Math.exp(-Math.pow((h - 6.75) / 1.35, 2.0));
         double evening = Math.exp(-Math.pow((h - 18.75) / 1.95, 2.0));
         double curve = 0.42 + 0.95 * day + 1.05 * Math.max(morning, evening);
         double dayScale = weekday == 0 ? (h < 11.5 ? 0.5 : 0.78) : (weekday == 6 ? 0.94 : 1.0);
         return curve * dayScale;
      } else if ("nyc".equals(cityId)) {
         double day = JourneySimulation.clamp((h - 5.0) / 2.0, 0.0, 1.0) * JourneySimulation.clamp((24.0 - h) / 2.5, 0.0, 1.0);
         double morning = Math.exp(-Math.pow((h - 8.5) / 1.25, 2.0));
         double midday = 0.32 * Math.exp(-Math.pow((h - 12.75) / 1.6, 2.0));
         double evening = Math.exp(-Math.pow((h - 17.75) / 1.6, 2.0));
         double nightHour = h < 2.0 ? h + 24.0 : h;
         double nightlife = 0.55 * Math.exp(-Math.pow((nightHour - 22.0) / 2.1, 2.0));
         double curve = 0.45 + 0.8 * day + 0.92 * Math.max(morning, evening) + midday + nightlife;
         double dayScale = weekday == 0 ? 0.75 : (weekday == 6 ? 0.9 : 1.0);
         return curve * dayScale;
      } else {
         return demandAt(hours, epochDay);
      }
   }

   public static double demandAt(double hours) {
      double h = (hours % 24.0 + 24.0) % 24.0;
      double day = JourneySimulation.clamp((h - 4.5) / 2.0, 0.0, 1.0) * JourneySimulation.clamp((23.5 - h) / 3.0, 0.0, 1.0);
      double morning = Math.exp(-Math.pow((h - 7.75) / 1.3, 2.0));
      double evening = Math.exp(-Math.pow((h - 18.0) / 1.7, 2.0));
      return 0.4 + 0.85 * day + 0.95 * Math.max(morning, evening);
   }

   TrafficSimulation(JourneySimulation world) {
      this.world = world;
      this.lanes = world.profile().expressway;
      this.cabs = "nyc".equals(world.profile().id);
      this.reset();
   }

   private boolean pullsUp(TrafficSimulation.Vehicle car) {
      if (!this.lanes) {
         return false;
      } else {
         return this.cabs ? car.modelIndex == 9 || car.modelIndex == 5 && car.kind == 0 : car.modelIndex == 3;
      }
   }

   public List<TrafficSimulation.Vehicle> vehicles() {
      return this.readOnlyCars;
   }

   public int activeJunctionCount() {
      return this.junctions.size();
   }

   void reset() {
      this.cars.clear();
      this.junctions.clear();
      this.nextId = 1L;
      this.nextRoad = this.world.time() + 8.0;
      this.lastSync = -1000.0;
      if (this.lanes) {
         this.nextSlow = this.world.time() + 9.0;
         this.nextFast = this.world.time() + 5.0;
         this.nextPatrol = this.world.time() + 22.0;

         for (int k = 0; k < 18; k++) {
            this.spawnLane(0, this.world.position() + 40.0 + k * 26 + JourneySimulation.noise(this.nextId * 5L) * 20.0, false);
         }

         for (int k = 0; k < 11; k++) {
            this.spawnLane(3, this.world.position() - 90.0 + k * 47 + JourneySimulation.noise(this.nextId * 11L) * 30.0, k % 3 == 1);
         }
      } else {
         this.spawnRoad(this.world.position() + 125.0);
         this.spawnRoad(this.world.position() + 310.0);
      }

      this.syncJunctions(true);
   }

   private void spawnLane(int kind, double z, boolean fast) {
      if (this.cars.size() < 138) {
         long id = this.nextId;
         double pick = JourneySimulation.noise(id * 41L + this.world.profile().seed);
         double lanePick = JourneySimulation.noise(id * 59L + 7L);
         double vary = JourneySimulation.noise(id * 17L + this.world.profile().seed);
         int model;
         int lane;
         double cruise;
         if (this.cabs) {
            double type = JourneySimulation.noise(id * 71L + 3L);
            if (kind == 0) {
               if (pick < 0.38) {
                  model = Math.floorMod(id, 3);
                  cruise = 8.1 + vary * 1.4;
                  lane = lanePick < 0.4 ? 0 : (lanePick < 0.8 ? 1 : 2);
               } else if (pick < 0.7) {
                  model = 9;
                  cruise = 7.8 + vary * 1.6;
                  lane = lanePick < 0.25 ? 0 : (lanePick < 0.55 ? 1 : 2);
               } else if (pick < 0.8) {
                  model = 4;
                  cruise = 7.4 + vary * 1.4;
                  lane = lanePick < 0.5 ? 1 : 2;
               } else if (pick < 0.86) {
                  model = 5;
                  cruise = 6.5 + vary;
                  lane = 2;
               } else if (pick < 0.94) {
                  model = 10;
                  cruise = 6.4 + vary * 1.2;
                  lane = lanePick < 0.4 ? 1 : 2;
               } else {
                  model = 8;
                  cruise = 7.2 + vary * 1.6;
                  lane = 2;
               }
            } else if (fast) {
               lane = 0;
               cruise = 9.1 + vary * 1.3;
               model = type < 0.07 ? 5 : (type < 0.15 ? 10 : (type < 0.45 ? 9 : Math.floorMod(id, 3)));
            } else {
               lane = 2;
               cruise = 5.3 + vary * 1.6;
               model = type < 0.44 ? 9 : (type < 0.54 ? 4 : (type < 0.67 ? 8 : Math.floorMod(id, 3)));
            }
         } else if (kind == 0) {
            if (pick < 0.52) {
               model = Math.floorMod(id, 3);
               cruise = 8.1 + vary * 1.4;
               lane = lanePick < 0.45 ? 0 : (lanePick < 0.85 ? 1 : 2);
            } else if (pick < 0.76) {
               model = 3;
               cruise = 7.0 + vary * 1.5;
               lane = lanePick < 0.3 ? 1 : 2;
            } else if (pick < 0.85) {
               model = 4;
               cruise = 7.5 + vary * 1.5;
               lane = lanePick < 0.5 ? 1 : 2;
            } else if (pick < 0.91) {
               model = 5;
               cruise = 6.5 + vary;
               lane = 2;
            } else if (pick < 0.93) {
               model = 6;
               cruise = 6.0 + vary;
               lane = lanePick < 0.25 ? 1 : 2;
            } else {
               model = 8;
               cruise = 7.4 + vary * 1.6;
               lane = 2;
            }
         } else {
            double type = JourneySimulation.noise(id * 71L + 3L);
            if (fast) {
               lane = 0;
               cruise = 9.1 + vary * 1.3;
               model = type < 0.08 ? 4 : (type < 0.15 ? 5 : (type < 0.21 ? 6 : Math.floorMod(id, 3)));
            } else {
               lane = 2;
               cruise = 5.3 + vary * 1.6;
               model = type < 0.4 ? 3 : (type < 0.54 ? 4 : (type < 0.7 ? 8 : Math.floorMod(id, 3)));
            }
         }

         if (this.demand > 1.0) {
            cruise *= 1.0 - 0.1 * Math.min(1.2, this.demand - 1.0);
         }

         double x = (kind == 0 ? -1 : 1) * LANES[lane];
         JourneySimulation.Chunk here = this.world.chunkAt(Math.max(0.0, z));
         if (!(z < 1.0) && (here.terrain != JourneySimulation.Terrain.TOWN || !(Math.abs(z - (here.stopLine() + 10.0)) < 40.0))) {
            boolean metricV2 = this.world.isMotionMetricV2();
            double spawnM = RouteMotion.toMetricX(x, this.lanes);
            double spawnMin = spawnM - HALF_WIDTH[model];
            double spawnMax = spawnM + HALF_WIDTH[model];
            for (TrafficSimulation.Vehicle car : this.cars) {
               boolean sameBand = metricV2
                     ? RouteMotion.sweptIntervalsOverlap(spawnMin, spawnMax, car.sweptMinMetric(this.lanes), car.sweptMaxMetric(this.lanes), 0.35)
                     : car.occupies(x);
               if (car.kind == kind && sameBand && Math.abs(car.z - z) < HALF[model] + car.halfLength() + 9.0) {
                  return;
               }
            }

            this.nextId++;
            this.cars.add(new TrafficSimulation.Vehicle(id, kind, -1, model, cruise, x, z, cruise, 0.0, -1));
         }
      }
   }

   private boolean spawnPatrol(double z) {
      if (this.cars.size() >= 146) {
         return false;
      } else {
         double x = -LANES[0];
         JourneySimulation.Chunk here = this.world.chunkAt(Math.max(0.0, z));
         if (here.terrain == JourneySimulation.Terrain.TOWN && Math.abs(z - (here.stopLine() + 10.0)) < 60.0) {
            return false;
         } else {
            boolean metricV2 = this.world.isMotionMetricV2();
            double patrolM = RouteMotion.toMetricX(x, this.lanes);
            double patrolMin = patrolM - HALF_WIDTH[11];
            double patrolMax = patrolM + HALF_WIDTH[11];
            for (TrafficSimulation.Vehicle car : this.cars) {
               boolean sameBand = metricV2
                     ? RouteMotion.sweptIntervalsOverlap(patrolMin, patrolMax, car.sweptMinMetric(this.lanes), car.sweptMaxMetric(this.lanes), 0.35)
                     : car.occupies(x);
               if (car.kind == 0 && sameBand && car.z > z - 60.0 && car.z < z + 16.0) {
                  return false;
               }
            }

            this.cars.add(new TrafficSimulation.Vehicle(this.nextId++, 0, -1, 11, 11.8, x, z, 11.8, 0.0, -1));
            return true;
         }
      }
   }

   private boolean sweptOverlap(TrafficSimulation.Vehicle a, TrafficSimulation.Vehicle b, double margin) {
      return RouteMotion.sweptIntervalsOverlap(
            a.sweptMinMetric(this.lanes),
            a.sweptMaxMetric(this.lanes),
            b.sweptMinMetric(this.lanes),
            b.sweptMaxMetric(this.lanes),
            margin
      );
   }

   private boolean sweptOverlapAtTarget(
         TrafficSimulation.Vehicle car,
         double targetLogicalX,
         TrafficSimulation.Vehicle other,
         double margin
   ) {
      double curM = RouteMotion.toMetricX(car.lateral(), this.lanes);
      double targetM = RouteMotion.toMetricX(targetLogicalX, this.lanes);
      double hw = car.halfWidth();
      return RouteMotion.sweptIntervalsOverlap(
            Math.min(curM, targetM) - hw,
            Math.max(curM, targetM) + hw,
            other.sweptMinMetric(this.lanes),
            other.sweptMaxMetric(this.lanes),
            margin
      );
   }

   private boolean laneFree(TrafficSimulation.Vehicle car, double x) {
      boolean metricV2 = this.world.isMotionMetricV2();
      for (TrafficSimulation.Vehicle other : this.cars) {
         if (other != car && other.kind == car.kind
               && (metricV2 ? this.sweptOverlapAtTarget(car, x, other, 0.35) : other.occupies(x))) {
            double reach = car.halfLength() + other.halfLength() + 2.4 + 1.0;
            double ahead = car.kind == 0 ? car.z - other.z : other.z - car.z;
            if (ahead >= 0.0) {
               if (ahead < reach + Math.max(0.0, car.speed * car.speed - other.speed * other.speed) / 6.5 + car.speed * 0.3) {
                  return false;
               }
            } else if (-ahead < reach + Math.max(0.0, other.speed * other.speed - car.speed * car.speed) / 6.5 + other.speed * 0.5) {
               return false;
            }
         }
      }

      return true;
   }

   private void giveWay(double dt) {
      boolean metricV2 = this.world.isMotionMetricV2();
      for (TrafficSimulation.Vehicle car : this.cars) {
         if (metricV2 && car.isBlending()) {
            car.blendElapsed += dt;
            RouteMotion.evalQuintic(car.blendFromMetric, car.blendToMetric, car.blendDuration, car.blendElapsed, this.qEval);
            double curMetric = this.qEval[0];
            car.slide = RouteMotion.toLogicalX(curMetric, this.lanes) - car.x;
            car.metricLatVel = this.qEval[1];
            car.trajectoryYawDeg = RouteMotion.trajectoryYawDeg(this.qEval[1], car.speed, 18.0);
            if (car.blendElapsed >= car.blendDuration) {
               car.slide = 0.0;
               car.from = Double.NaN;
               car.blendFromMetric = Double.NaN;
               car.blendToMetric = Double.NaN;
               car.blendDuration = 0.0;
               car.blendElapsed = 0.0;
               car.metricLatVel = 0.0;
               car.trajectoryYawDeg = 0.0;
            }
         } else if (car.slide != 0.0) {
            if (Math.abs(car.slide) <= 1.05 * dt) {
               car.slide = 0.0;
               car.from = Double.NaN;
            } else {
               car.slide = car.slide - Math.signum(car.slide) * 1.05 * dt;
            }
         }
      }

      for (int p = 0; p < this.cars.size(); p++) {
         TrafficSimulation.Vehicle patrol = this.cars.get(p);
         if (patrol.modelIndex == 11 && patrol.kind == 0) {
            for (int i = 0; i < this.cars.size(); i++) {
               TrafficSimulation.Vehicle carx = this.cars.get(i);
               if (carx.kind == 0 && carx.modelIndex != 11 && carx.slide == 0.0 && !carx.isBlending()
                     && !(carx.speed < 3.0) && !(Math.abs(carx.x - patrol.x) > 0.4)) {
                  double lead = patrol.z - carx.z;
                  if (!(lead <= 0.0) && !(lead > 95.0) && this.laneFree(carx, -LANES[1])) {
                     carx.from = carx.x;
                     if (metricV2) {
                        double fromM = RouteMotion.toMetricX(carx.x, this.lanes);
                        double toM = RouteMotion.toMetricX(-LANES[1], this.lanes);
                        carx.blendFromMetric = fromM;
                        carx.blendToMetric = toM;
                        carx.blendDuration = Math.max(1.8, Math.abs(toM - fromM) / 1.45);
                        carx.blendElapsed = 0.0;
                        carx.slide = carx.x + LANES[1];
                        carx.x = -LANES[1];
                     } else {
                        carx.slide = carx.x + LANES[1];
                        carx.x = -LANES[1];
                     }
                  }
               }
            }
         }
      }
   }

   boolean kerbLaneClear(double behind, double ahead) {
      if (!this.lanes) {
         return true;
      } else {
         for (TrafficSimulation.Vehicle car : this.cars) {
            if (car.kind == 3
               && car.x > 3.5
               && car.z > this.world.position() - behind - car.halfLength()
               && car.z < this.world.position() + ahead + car.halfLength()) {
               return false;
            }
         }

         return true;
      }
   }

   double kerbGap(double position, double lateral, boolean atKerb) {
      if (!this.lanes) {
         return Double.POSITIVE_INFINITY;
      } else {
         double gap = Double.POSITIVE_INFINITY;

         for (TrafficSimulation.Vehicle car : this.cars) {
            if (car.kind == 3 && !(car.x < 3.5)) {
               double rel = car.z - position;
               double reach = 2.55 + car.halfLength();
               if (!(rel <= -(reach + 0.3))) {
                  if (atKerb) {
                     boolean alongside = rel < reach + 1.5;
                     boolean slowAhead = rel < reach + 11.0 && car.speed < 5.2;
                     if (alongside || slowAhead) {
                        gap = Math.min(gap, Math.max(0.0, (lateral - 6.9) / 0.9));
                     }
                  } else if (rel > 0.0) {
                     gap = Math.min(gap, Math.max(0.0, rel - reach - 1.2));
                  }
               }
            }
         }

         return gap;
      }
   }

   boolean kerbLaneSlow(double from, double to) {
      if (!this.lanes) {
         return false;
      } else {
         for (TrafficSimulation.Vehicle car : this.cars) {
            if (car.kind == 3 && car.x > 3.5 && car.speed < 3.2 && car.z + car.halfLength() > from && car.z - car.halfLength() < to) {
               return true;
            }
         }

         return false;
      }
   }

   private TrafficSimulation.Vehicle vehicle(int kind, int chunkId, double x, double z) {
      long id = this.nextId++;
      int model = Math.floorMod(id + chunkId, 3);
      if (this.lanes && kind != 0) {
         double type = JourneySimulation.noise(id * 83L + 5L);
         if (this.cabs) {
            if (type < 0.32) {
               model = 9;
            } else if (type < 0.44) {
               model = 8;
            }
         } else if (type < 0.36) {
            model = 7;
         } else if (type < 0.54) {
            model = 8;
         } else if (type < 0.64) {
            model = 3;
         }
      }

      double speed = kind == 0 ? 8.1 + JourneySimulation.noise(id * 17L + this.world.profile().seed) * 1.4 : 6.5;
      return new TrafficSimulation.Vehicle(id, kind, chunkId, model, speed, x, z, speed, 0.0, -1);
   }

   private void spawnRoad(double z) {
      if (this.cars.size() < 150) {
         this.cars.add(this.vehicle(0, -1, -2.6, z));
      }
   }

   private void spawnCross(TrafficSimulation.Junction junction, int kind, boolean initial) {
      if (this.cars.size() < 150) {
         int direction = kind == 1 ? 1 : -1;
         double from = initial ? (kind == 1 ? 45 : 78) : 320.0;
         double x = -direction * from;

         for (TrafficSimulation.Vehicle car : this.cars) {
            if (car.kind == kind && car.chunkId == junction.chunk.id && Math.abs(car.x - x) < 15.0) {
               return;
            }
         }

         this.cars.add(this.vehicle(kind, junction.chunk.id, x, junction.chunk.stopLine() + 10.0 - direction * 2.6));
      }
   }

   private void syncJunctions(boolean initial) {
      double now = this.world.time();
      double p = this.world.position();

      for (JourneySimulation.Chunk c : this.world.chunksNear(500.0, 500.0)) {
         if (c.terrain == JourneySimulation.Terrain.TOWN && !(Math.abs(c.stopLine() + 10.0 - p) > 500.0) && !this.junctions.containsKey(c.id)) {
            TrafficSimulation.Junction j = new TrafficSimulation.Junction(
               c, now + 20.0 + JourneySimulation.noise(c.seed) * 7.0, now + 25.0 + JourneySimulation.noise(c.seed + 17L) * 8.0
            );
            this.junctions.put(c.id, j);
            this.spawnCross(j, 1, initial);
            this.spawnCross(j, 2, initial);
         }
      }

      Iterator<TrafficSimulation.Junction> iterator = this.junctions.values().iterator();

      while (iterator.hasNext()) {
         TrafficSimulation.Junction j = iterator.next();
         if (Math.abs(j.chunk.stopLine() + 10.0 - p) > 580.0) {
            iterator.remove();
         }
      }

      this.cars.removeIf(car -> car.crossing() && !this.junctions.containsKey(car.chunkId));
      this.lastSync = now;
   }

   boolean hasCrossing(int id) {
      for (TrafficSimulation.Vehicle car : this.cars) {
         if (car.crossing() && car.chunkId == id && Math.abs(car.x) < 28.0) {
            return true;
         }
      }

      return false;
   }

   boolean blocksMain(JourneySimulation.Chunk chunk) {
      for (TrafficSimulation.Vehicle car : this.cars) {
         if (car.crossing() && car.chunkId == chunk.id && car.committed == chunk.id && Math.abs(car.x) < 13.8) {
            return true;
         }
      }

      return false;
   }

   private boolean mainClear(JourneySimulation.Chunk chunk) {
      double center = chunk.stopLine() + 10.0;
      if (Math.abs(this.world.lateral()) < 7.0 && Math.abs(this.world.position() - center) < 11.3) {
         return false;
      } else {
         for (TrafficSimulation.Vehicle car : this.cars) {
            if (!car.crossing()) {
               double reach = 11.3 + car.halfLength() - 2.55;
               if (Math.abs(car.z - center) < reach) {
                  return false;
               }

               if (this.lanes && car.committed == chunk.id && (car.kind == 3 ? car.z < center + reach : car.z > center - reach)) {
                  return false;
               }
            }
         }

         return true;
      }
   }

   void advance(double dt) {
      double now = this.world.time();
      double hero = this.world.position();
      if (now - this.lastSync >= 0.5) {
         this.syncJunctions(false);
      }

      if (this.lanes) {
         int oncoming = 0;
         int slow = 0;
         int quick = 0;

         for (TrafficSimulation.Vehicle car : this.cars) {
            if (car.kind == 0) {
               oncoming++;
            } else if (car.kind == 3) {
               if (car.x > 3.5) {
                  slow++;
               } else {
                  quick++;
               }
            }
         }

         if (now >= this.nextRoad) {
            if (oncoming < 32.0 * this.demand) {
               this.spawnLane(0, hero + 500.0, false);
            }

            this.nextRoad = now + (0.5 + JourneySimulation.noise(this.nextId * 29L + this.world.profile().seed) * 1.2) / this.demand;
         }

         if (now >= this.nextSlow) {
            if (slow < 12.0 * this.demand) {
               this.spawnLane(3, this.world.speed() > 7.0 ? hero + 500.0 - 40.0 : hero - 150.0, false);
            }

            this.nextSlow = now + (1.5 + JourneySimulation.noise(this.nextId * 31L + 5L) * 3.0) / this.demand;
         }

         if (now >= this.nextFast) {
            if (quick < 8.0 * this.demand) {
               this.spawnLane(3, hero - 150.0, true);
            }

            this.nextFast = now + (1.5 + JourneySimulation.noise(this.nextId * 37L + 9L) * 3.0) / this.demand;
         }

         if (now >= this.nextPatrol) {
            int patrols = 0;
            boolean justSent = false;

            for (TrafficSimulation.Vehicle carx : this.cars) {
               if (carx.modelIndex == 11) {
                  patrols++;
                  justSent |= carx.z > hero + 500.0 - 45.0;
               }
            }

            boolean sent = patrols < 3 && this.spawnPatrol(hero + 500.0);
            this.nextPatrol = !sent && patrols < 3
               ? now + 3.0
               : (
                  sent && !justSent && JourneySimulation.noise(this.nextId * 43L + 11L) < 0.4
                     ? now + 1.9
                     : now + 70.0 + JourneySimulation.noise(this.nextId * 47L + 13L) * 100.0
               );
         }

         this.giveWay(dt);
      } else if (now >= this.nextRoad) {
         this.spawnRoad(hero + 500.0);
         this.nextRoad = now + 12.0 + JourneySimulation.noise(this.nextId * 29L + this.world.profile().seed) * 5.0;
      }

      for (TrafficSimulation.Junction j : this.junctions.values()) {
         if (now >= j.nextEast) {
            this.spawnCross(j, 1, false);
            j.nextEast = now + 33.0 + JourneySimulation.noise(j.chunk.seed + this.nextId * 7L) * 7.0;
         }

         if (now >= j.nextWest) {
            this.spawnCross(j, 2, false);
            j.nextWest = now + 35.0 + JourneySimulation.noise(j.chunk.seed + this.nextId * 13L) * 7.0;
         }
      }

      for (int i = 0; i < this.cars.size(); i++) {
         TrafficSimulation.Vehicle c = this.cars.get(i);
         this.oldCoordinates[i] = c.kind == 0 ? -c.z : (c.kind == 3 ? c.z : c.x * (c.kind == 1 ? 1 : -1));
      }

      for (int i = 0; i < this.cars.size(); i++) {
         TrafficSimulation.Vehicle carxx = this.cars.get(i);
         double target = carxx.kind < 2 ? carxx.cruise * this.world.pace(carxx.z) : carxx.cruise;
         double distanceLimit = Double.POSITIVE_INFINITY;
         if (carxx.kind == 3) {
            distanceLimit = this.world.streetLife().distanceLimit(carxx.z, 1, carxx.x, carxx.halfLength());
            JourneySimulation.Chunk signal = this.world.signalAhead(carxx.z, 1, carxx.committed);
            if (signal != null) {
               double gap = signal.stopLine() - (carxx.z + carxx.stopReach()) - 0.8;
               JourneySimulation.Phase phase = this.world.phase(signal);
               boolean blocked = this.blocksMain(signal) || this.world.streetLife().blocksMain(signal);
               if (phase == JourneySimulation.Phase.AMBER && gap < carxx.speed * carxx.speed / 8.0 + 1.0 && !blocked) {
                  carxx.committed = signal.id;
               } else if (phase != JourneySimulation.Phase.GREEN || blocked) {
                  distanceLimit = Math.min(distanceLimit, Math.max(0.0, gap));
               }
            }

            double lateral = this.world.lateral();
            double behind = hero - carxx.z;
            boolean leaving = this.world.service() == JourneySimulation.Service.DEPARTING && lateral > 3.2;
            if (carxx.x > 3.5 && behind > 2.55 + carxx.halfLength() + 0.3 && (leaving || lateral > 3.2 && lateral < 7.5)) {
               distanceLimit = Math.min(distanceLimit, Math.max(0.0, behind - 2.55 - carxx.halfLength() - 2.4));
            }
         } else if (carxx.kind == 0) {
            distanceLimit = this.world.streetLife().distanceLimit(carxx.z, -1, carxx.x, carxx.halfLength());
            JourneySimulation.Chunk signalx = this.world.signalAhead(carxx.z, -1, carxx.committed);
            if (signalx != null) {
               double gap = carxx.z - carxx.stopReach() - (signalx.stopLine() + 19.0) - 0.8;
               JourneySimulation.Phase phase = this.world.phase(signalx);
               boolean blocked = this.blocksMain(signalx) || this.world.streetLife().blocksMain(signalx);
               if (phase == JourneySimulation.Phase.AMBER && gap < carxx.speed * carxx.speed / 8.0 + 1.0 && !blocked) {
                  carxx.committed = signalx.id;
               } else if (phase != JourneySimulation.Phase.GREEN || blocked) {
                  distanceLimit = Math.min(distanceLimit, Math.max(0.0, gap));
               }
            }
         } else {
            TrafficSimulation.Junction junction = this.junctions.get(carxx.chunkId);
            if (junction != null && carxx.committed != carxx.chunkId) {
               int direction = carxx.kind == 1 ? 1 : -1;
               double gap = -13.350000000000001 - carxx.x * direction;
               double cycle = this.world.cycle(junction.chunk);
               boolean green = cycle >= 4.0 && cycle < 6.5 && this.mainClear(junction.chunk);
               boolean amber = cycle >= 6.5 && cycle < 7.1 && this.mainClear(junction.chunk);
               if ((!green || !(gap <= 0.03)) && (!amber || !(gap < carxx.speed * carxx.speed / 8.0 + 0.3))) {
                  if (!green) {
                     distanceLimit = Math.max(0.0, gap);
                  }
               } else {
                  carxx.committed = carxx.chunkId;
               }

               if (gap < -0.02 && green) {
                  carxx.committed = carxx.chunkId;
               }
            }
         }

         if (this.pullsUp(carxx) && !carxx.crossing() && Math.abs(carxx.x) > 3.5) {
            int directionx = carxx.kind == 3 ? 1 : -1;
            JourneySimulation.Chunk at = this.world.chunkAt(Math.max(0.0, carxx.z));
            double stop = JourneySimulation.busStop(at, directionx);
            if (!Double.isNaN(stop) && carxx.served != at.id) {
               double gapx = directionx > 0 ? stop - carxx.z : carxx.z - stop;
               if (!(gapx < -1.0) && !(JourneySimulation.noise(carxx.id * 7L + at.id * 13L) > (carxx.modelIndex == 5 ? 0.85 : (this.cabs ? 0.5 : 0.68)))) {
                  distanceLimit = Math.min(distanceLimit, Math.max(0.0, gapx));
                  if (gapx < 0.5 && carxx.speed < 0.2) {
                     if (carxx.dwell <= 0.0) {
                        carxx.dwell = 5.0 + JourneySimulation.noise(carxx.id * 11L + at.id) * 7.0;
                     }

                     carxx.dwell -= dt;
                     if (carxx.dwell <= 0.0) {
                        carxx.dwell = 0.0;
                        carxx.served = at.id;
                     }
                  }
               } else {
                  carxx.served = at.id;
               }
            }
         }

         if (this.lanes && !carxx.crossing()) {
            int directionx = carxx.kind == 3 ? 1 : -1;
            JourneySimulation.Chunk box = this.world.signalAhead(carxx.z, directionx, -1);
            if (box != null && this.blocksMain(box)) {
               double gapx = directionx > 0
                  ? box.stopLine() - (carxx.z + carxx.stopReach()) - 0.8
                  : carxx.z - carxx.stopReach() - (box.stopLine() + 19.0) - 0.8;
               if (gapx >= 0.0) {
                  distanceLimit = Math.min(distanceLimit, gapx);
               }
            }
         }

         for (int j = 0; j < this.cars.size(); j++) {
            if (i != j) {
               TrafficSimulation.Vehicle other = this.cars.get(j);
               boolean metricOverlap = this.world.isMotionMetricV2()
                     ? (!this.lanes || carxx.crossing() || this.sweptOverlap(carxx, other, 0.35))
                     : (!this.lanes || carxx.crossing() || other.occupies(carxx.x));
               if (other.kind == carxx.kind
                  && (!carxx.crossing() || other.chunkId == carxx.chunkId)
                  && metricOverlap) {
                  double ahead = this.oldCoordinates[j] - this.oldCoordinates[i];
                  if (ahead > 0.0) {
                     distanceLimit = Math.min(distanceLimit, Math.max(0.0, ahead - (carxx.halfLength() + other.halfLength()) - 2.4));
                  }
               }
            }
         }

         if (Double.isFinite(distanceLimit)) {
            target = Math.min(target, Math.sqrt(6.5 * Math.max(0.0, distanceLimit - 0.012)));
         }

         double previous = carxx.speed;
         carxx.speed = Math.max(0.0, carxx.speed + JourneySimulation.clamp(target - carxx.speed, -4.0 * dt, 2.1 * dt));
         double move = (previous + carxx.speed) * 0.5 * dt;
         if (move > distanceLimit) {
            move = Math.max(0.0, distanceLimit);
            carxx.speed = 0.0;
         }

         carxx.braking = carxx.speed < previous - 1.0E-5 || carxx.speed < 0.05;
         carxx.distance += move;
         if (carxx.kind == 0) {
            carxx.z -= move;
         } else if (carxx.kind == 3) {
            carxx.z += move;
         } else {
            carxx.x = carxx.x + move * (carxx.kind == 1 ? 1 : -1);
         }

         double longAccel = dt > 1.0E-6 ? (carxx.speed - previous) / dt : 0.0;
         double curLatVel = carxx.isBlending()
            ? carxx.metricLatVel
            : (carxx.drift() == 0.0 ? 0.0 : RouteMotion.metricVelocity(carxx.lateral(), carxx.drift(), this.lanes));
         double latAccel = dt > 1.0E-6 ? (curLatVel - carxx.prevLatVel) / dt : 0.0;
         carxx.prevLatVel = curLatVel;
         double dirSign = carxx.kind == 3 ? 1.0 : (carxx.kind == 0 ? -1.0 : 0.0);
         double curve = !carxx.crossing() && carxx.z >= 0.0 ? this.world.curvature(carxx.z) : 0.0;
         carxx.longitudinalAccel = longAccel;
         carxx.lateralAccel = dirSign * carxx.speed * carxx.speed * curve + dirSign * latAccel;
         carxx.bodyResponse.step(dt, longAccel, carxx.lateralAccel, carxx.speed, carxx.distance, BodyResponse.Profile.forModel(carxx.modelIndex));
      }

      Iterator<TrafficSimulation.Vehicle> iterator = this.cars.iterator();

      while (iterator.hasNext()) {
         TrafficSimulation.Vehicle carxxx = iterator.next();
         boolean gone = carxxx.kind == 0
            ? carxxx.z < hero - 500.0
            : (
               carxxx.kind == 3
                  ? carxxx.z > hero + 500.0 + 20.0 || carxxx.z < hero - 330.0
                  : Math.abs(carxxx.z - hero) > 580.0 || carxxx.x * (carxxx.kind == 1 ? 1 : -1) > 320.0
            );
         if (gone) {
            iterator.remove();
         }
      }
   }

   String toJsonFields() {
      StringBuilder out = new StringBuilder(4096);
      out.append("\"trafficVersion\":1,\"trafficNextId\":")
         .append(this.nextId)
         .append(",\"trafficNextRoad\":")
         .append(this.nextRoad)
         .append(",\"trafficLastSync\":")
         .append(this.lastSync);
      if (this.lanes) {
         out.append(",\"trafficNextSlow\":")
            .append(this.nextSlow)
            .append(",\"trafficNextFast\":")
            .append(this.nextFast)
            .append(",\"trafficNextPatrol\":")
            .append(this.nextPatrol);
      }

      out.append(",\"trafficVehicles\":[");

      for (int i = 0; i < this.cars.size(); i++) {
         TrafficSimulation.Vehicle c = this.cars.get(i);
         if (i > 0) {
            out.append(',');
         }

         out.append("{\"vId\":")
            .append(c.id)
            .append(",\"vKind\":")
            .append(c.kind)
            .append(",\"vChunk\":")
            .append(c.chunkId)
            .append(",\"vModel\":")
            .append(c.modelIndex)
            .append(",\"vCruise\":")
            .append(c.cruise)
            .append(",\"vX\":")
            .append(c.x)
            .append(",\"vZ\":")
            .append(c.z)
            .append(",\"vSpeed\":")
            .append(c.speed)
            .append(",\"vDistance\":")
            .append(c.distance)
            .append(",\"vCommitted\":")
            .append(c.committed);
         if (c.slide != 0.0) {
            out.append(",\"vSlide\":").append(c.slide).append(",\"vFrom\":").append(c.from);
         }

         if (this.pullsUp(c)) {
            out.append(",\"vServed\":").append(c.served).append(",\"vDwell\":").append(c.dwell);
         }

         out.append('}');
      }

      out.append("],\"trafficJunctions\":[");
      boolean comma = false;
      ArrayList<Integer> ids = new ArrayList<>(this.junctions.keySet());
      Collections.sort(ids);

      for (Integer id : ids) {
         TrafficSimulation.Junction j = this.junctions.get(id);
         if (comma) {
            out.append(',');
         }

         comma = true;
         out.append("{\"jId\":")
            .append(j.chunk.id)
            .append(",\"jZ\":")
            .append(j.chunk.start)
            .append(",\"jEast\":")
            .append(j.nextEast)
            .append(",\"jWest\":")
            .append(j.nextWest)
            .append('}');
      }

      return out.append(']').toString();
   }

   boolean restore(String json) {
      if (JourneySimulation.number(json, "trafficVersion", -1.0) != 1.0) {
         return false;
      } else {
         ArrayList<TrafficSimulation.Vehicle> restored = new ArrayList<>();
         Map<Integer, TrafficSimulation.Junction> restoredJunctions = new HashMap<>();
         Matcher entries = Pattern.compile(Pattern.quote("{\"vId\":") + "[^{}]+" + Pattern.quote("}")).matcher(json);
         long highest = 0L;

         while (entries.find()) {
            if (restored.size() >= 150) {
               return false;
            }

            String e = entries.group();
            long id = (long)JourneySimulation.number(e, "vId", -1.0);
            int kind = (int)JourneySimulation.number(e, "vKind", -1.0);
            int chunk = (int)JourneySimulation.number(e, "vChunk", -1.0);
            double x = JourneySimulation.number(e, "vX", Double.NaN);
            double z = JourneySimulation.number(e, "vZ", Double.NaN);
            double cruise = JourneySimulation.number(e, "vCruise", -1.0);
            double distance = JourneySimulation.number(e, "vDistance", -1.0);
            if (id < 1L
               || kind < 0
               || kind > (this.lanes ? 3 : 2)
               || !Double.isFinite(x)
               || !Double.isFinite(z)
               || Math.abs(z - this.world.position()) > 600.0
               || Math.abs(x) > 330.0
               || cruise < 1.0
               || cruise > 12.0
               || distance < 0.0) {
               return false;
            }

            for (TrafficSimulation.Vehicle c : restored) {
               if (c.id == id) {
                  return false;
               }
            }

            highest = Math.max(highest, id);
            restored.add(
               new TrafficSimulation.Vehicle(
                  id,
                  kind,
                  chunk,
                  (int)JourneySimulation.clamp(JourneySimulation.number(e, "vModel", 0.0), 0.0, this.lanes ? 11.0 : 2.0),
                  cruise,
                  x,
                  z,
                  JourneySimulation.clamp(JourneySimulation.number(e, "vSpeed", 0.0), 0.0, cruise * 1.6),
                  distance,
                  (int)JourneySimulation.number(e, "vCommitted", -1.0)
               )
            );
            TrafficSimulation.Vehicle last = restored.get(restored.size() - 1);
            last.served = (int)JourneySimulation.number(e, "vServed", -1.0);
            last.dwell = JourneySimulation.clamp(JourneySimulation.number(e, "vDwell", 0.0), 0.0, 12.0);
            double slide = JourneySimulation.number(e, "vSlide", 0.0);
            double from = JourneySimulation.number(e, "vFrom", Double.NaN);
            if (this.lanes && kind == 0 && slide > 0.0 && slide <= LANES[1] - LANES[0] + 1.0E-9 && from == -LANES[0] && x == -LANES[1]) {
               last.slide = slide;
               last.from = from;
            }
         }

         entries = Pattern.compile(Pattern.quote("{\"jId\":") + "[^{}]+" + Pattern.quote("}")).matcher(json);

         while (entries.find()) {
            if (restoredJunctions.size() > 16) {
               return false;
            }

            String ex = entries.group();
            int idx = (int)JourneySimulation.number(ex, "jId", -1.0);
            double at = JourneySimulation.number(ex, "jZ", -1.0);
            if (!(at < 0.0) && !(Math.abs(at + 62.0 - this.world.position()) > 600.0)) {
               JourneySimulation.Chunk chunkx = this.world.chunkAt(at + 0.01);
               if (chunkx.id == idx && chunkx.terrain == JourneySimulation.Terrain.TOWN) {
                  restoredJunctions.put(
                     idx,
                     new TrafficSimulation.Junction(
                        chunkx,
                        JourneySimulation.number(ex, "jEast", this.world.time() + 20.0),
                        JourneySimulation.number(ex, "jWest", this.world.time() + 25.0)
                     )
                  );
                  continue;
               }

               return false;
            }

            return false;
         }

         for (TrafficSimulation.Vehicle car : restored) {
            if (car.crossing() && !restoredJunctions.containsKey(car.chunkId)) {
               return false;
            }
         }

         this.cars.clear();
         this.cars.addAll(restored);
         this.junctions.clear();
         this.junctions.putAll(restoredJunctions);
         this.nextId = Math.max(highest + 1L, (long)JourneySimulation.number(json, "trafficNextId", highest + 1L));
         this.nextRoad = Math.max(this.world.time(), JourneySimulation.number(json, "trafficNextRoad", this.world.time() + 12.0));
         this.lastSync = JourneySimulation.number(json, "trafficLastSync", this.world.time() - 1.0);
         this.nextSlow = Math.max(this.world.time(), JourneySimulation.number(json, "trafficNextSlow", this.world.time() + 6.0));
         this.nextFast = Math.max(this.world.time(), JourneySimulation.number(json, "trafficNextFast", this.world.time() + 3.0));
         this.nextPatrol = Math.max(this.world.time(), JourneySimulation.number(json, "trafficNextPatrol", this.world.time() + 30.0));
         return true;
      }
   }

   private static final class Junction {
      final JourneySimulation.Chunk chunk;
      double nextEast;
      double nextWest;

      Junction(JourneySimulation.Chunk chunk, double nextEast, double nextWest) {
         this.chunk = chunk;
         this.nextEast = nextEast;
         this.nextWest = nextWest;
      }
   }

   public static final class Vehicle {
      public final long id;
      public final int kind;
      public final int chunkId;
      public final int modelIndex;
      public final String color;
      public final double yaw;
      public final double cruise;
      public double x;
      public double z;
      public double speed;
      public double distance;
      public boolean braking;
      private int committed = -1;
      private int served = -1;
      private double dwell;
      private double slide;
      private double from = Double.NaN;
      private double blendFromMetric = Double.NaN;
      private double blendToMetric = Double.NaN;
      private double blendDuration;
      private double blendElapsed;
      private double metricLatVel;
      private double trajectoryYawDeg;
      private double longitudinalAccel;
      private double lateralAccel;
      private double prevLatVel;
      private final BodyResponse.State bodyResponse = new BodyResponse.State();

      public double lateral() {
         return this.x + this.slide;
      }

      public double drift() {
         return this.slide == 0.0 ? 0.0 : -Math.signum(this.slide) * 1.05;
      }

      public double metricLateralVelocity() {
         return this.metricLatVel;
      }

      public double trajectoryYawDeg() {
         return this.trajectoryYawDeg;
      }

      public double longitudinalAccel() {
         return this.longitudinalAccel;
      }

      public double lateralAccel() {
         return this.lateralAccel;
      }

      public double pitchDeg() {
         return this.bodyResponse.pitchDeg();
      }

      public double rollDeg() {
         return this.bodyResponse.rollDeg();
      }

      public double heaveM() {
         return this.bodyResponse.heaveM();
      }

      public boolean isBlending() {
         return Double.isFinite(this.blendFromMetric) && Double.isFinite(this.blendToMetric) && this.blendDuration > 0.0;
      }

      double sweptMinMetric(boolean expressway) {
         double hw = this.halfWidth();
         if (this.isBlending()) {
            return Math.min(this.blendFromMetric, this.blendToMetric) - hw;
         }
         double mLat = RouteMotion.toMetricX(this.lateral(), expressway);
         double mTarget = RouteMotion.toMetricX(this.x, expressway);
         double minM = Math.min(mLat, mTarget);
         if (Double.isFinite(this.from)) {
            minM = Math.min(minM, RouteMotion.toMetricX(this.from, expressway));
         }
         return minM - hw;
      }

      double sweptMaxMetric(boolean expressway) {
         double hw = this.halfWidth();
         if (this.isBlending()) {
            return Math.max(this.blendFromMetric, this.blendToMetric) + hw;
         }
         double mLat = RouteMotion.toMetricX(this.lateral(), expressway);
         double mTarget = RouteMotion.toMetricX(this.x, expressway);
         double maxM = Math.max(mLat, mTarget);
         if (Double.isFinite(this.from)) {
            maxM = Math.max(maxM, RouteMotion.toMetricX(this.from, expressway));
         }
         return maxM + hw;
      }

      public boolean police() {
         return this.modelIndex == 11;
      }

      private boolean occupies(double lane) {
         return Math.abs(this.x - lane) <= 0.4 || this.slide != 0.0 && Math.abs(this.from - lane) <= 0.4;
      }

      public boolean dwelling() {
         return this.dwell > 0.0;
      }

      private Vehicle(long id, int kind, int chunkId, int modelIndex, double cruise, double x, double z, double speed, double distance, int committed) {
         this.id = id;
         this.kind = kind;
         this.chunkId = chunkId;
         this.modelIndex = modelIndex;
         this.cruise = cruise;
         this.x = x;
         this.z = z;
         this.speed = speed;
         this.distance = distance;
         this.committed = committed;
         this.yaw = kind == 0 ? 180.0 : (kind == 1 ? 90.0 : (kind == 2 ? -90.0 : 0.0));
         this.color = TrafficSimulation.COLORS[Math.min(
            TrafficSimulation.COLORS.length - 1, (int)(JourneySimulation.noise(id * 7919L + 53L) * TrafficSimulation.COLORS.length)
         )];
      }

      public boolean crossing() {
         return this.kind == 1 || this.kind == 2;
      }

      public boolean enteredJunction() {
         return this.crossing() && this.committed == this.chunkId;
      }

      public double halfLength() {
         return TrafficSimulation.HALF[this.modelIndex];
      }

      public double halfWidth() {
         return TrafficSimulation.HALF_WIDTH[this.modelIndex];
      }

      double stopReach() {
         return Math.max(TrafficSimulation.HALF[this.modelIndex], 2.55);
      }
   }
}
