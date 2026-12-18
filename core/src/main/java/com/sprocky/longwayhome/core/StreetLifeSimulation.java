package com.sprocky.longwayhome.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

public final class StreetLifeSimulation {
   public static final int MAX_PEOPLE = 48;
   public static final double ACTIVE_RANGE = 650.0;
   public static final double RETIRE_RANGE = 720.0;
   private static final double CURB = 7.5;
   private static final double OUTER_WALK = 8.4;
   private static final double PERSON_GAP = 0.72;
   private static final double CROSS_MARGIN = 0.9;
   private static final double TWO_PI = Math.PI * 2;
   public static final double ROAD = 6.0;
   private final JourneySimulation world;
   private final ArrayList<StreetLifeSimulation.Person> people = new ArrayList<>();
   private final List<StreetLifeSimulation.Person> view = Collections.unmodifiableList(this.people);
   private final ArrayList<StreetLifeSimulation.Zone> zones = new ArrayList<>();
   private long nextId = 1L;
   private double lastSync = -1000.0;
   private final boolean staged;

   public static double warp(double x) {
      return RouteMotion.metricSlope(x, true);
   }

   public double metricLateral(StreetLifeSimulation.Person person) {
      return RouteMotion.toMetricX(person.x, this.world.profile().expressway);
   }

   public RouteMotion.MetricX metricPosition(StreetLifeSimulation.Person person) {
      return RouteMotion.MetricX.fromLogical(person.x, this.world.profile().expressway);
   }

   StreetLifeSimulation(JourneySimulation world) {
      this.world = world;
      this.staged = world.profile().expressway && world.profile().crossings();
      this.reset();
   }

   public List<StreetLifeSimulation.Person> people() {
      return this.view;
   }

   public int activeZoneCount() {
      return this.zones.size();
   }

   public static double hawkerSafeLateralM(double vehicleMetricLateralM, double vehicleWidthM, boolean rightSide) {
      return LagosMoments.hawkerSafeLateralMeters(vehicleMetricLateralM, vehicleWidthM, rightSide);
   }

   void reset() {
      this.people.clear();
      this.zones.clear();
      this.nextId = 1L;
      this.lastSync = -1000.0;
      this.sync();
   }

   private double variation(long id, int salt) {
      return JourneySimulation.noise(this.world.profile().seed + id * 131L + salt * 977L);
   }

   private StreetLifeSimulation.Zone zone(int id) {
      for (StreetLifeSimulation.Zone zone : this.zones) {
         if (zone.chunk.id == id) {
            return zone;
         }
      }

      return null;
   }

   private void sync() {
      double position = this.world.position();

      for (JourneySimulation.Chunk chunk : this.world.chunksNear(650.0, 650.0)) {
         double crossing = chunk.stopLine() + 3.0;
         if (chunk.terrain == JourneySimulation.Terrain.TOWN && !(Math.abs(crossing - position) > 650.0) && this.zone(chunk.id) == null) {
            StreetLifeSimulation.Zone zone = new StreetLifeSimulation.Zone(chunk);
            this.zones.add(zone);
            int count = (this.staged ? 9 : 4) + (int)(JourneySimulation.noise(chunk.seed + 201L) * 3.0);

            for (int i = 0; i < count && this.people.size() < 48; i++) {
               long id = this.nextId++;
               int side = i % 2 == 0 ? 1 : -1;
               double home = crossing - 14.0 - this.variation(id, 7) * 27.0;
               double z = i == 0 ? crossing + side * 0.36 - 0.7 : Math.max(chunk.start + 10.0, crossing - 8.0 - i * 7 + this.variation(id, 2) * 3.0);
               StreetLifeSimulation.Person person = new StreetLifeSimulation.Person(
                  id, chunk.id, (int)(this.variation(id, 3) * 6.0), 1.6 + this.variation(id, 4) * 0.4, crossing, side, side * 7.5, z, home
               );
               person.readyAt = this.world.time();
               person.walkingPhase = this.variation(id, 8) * (Math.PI * 2);
               this.people.add(person);
            }
         }
      }

      Iterator<StreetLifeSimulation.Zone> iterator = this.zones.iterator();

      while (iterator.hasNext()) {
         StreetLifeSimulation.Zone zone = iterator.next();
         if (!(Math.abs(zone.chunk.stopLine() + 3.0 - position) <= 720.0)) {
            for (int i = this.people.size() - 1; i >= 0; i--) {
               if (this.people.get(i).chunkId == zone.chunk.id) {
                  this.people.remove(i);
               }
            }

            iterator.remove();
         }
      }

      this.lastSync = this.world.time();
   }

   public boolean blocksMain(JourneySimulation.Chunk chunk) {
      for (StreetLifeSimulation.Person person : this.people) {
         if (person.chunkId == chunk.id && person.state == StreetLifeSimulation.State.CROSSING) {
            return true;
         }
      }

      return false;
   }

   public double distanceLimit(double centerZ, int direction, double laneX) {
      return this.distanceLimit(centerZ, direction, laneX, 2.55);
   }

   public double distanceLimit(double centerZ, int direction, double laneX, double reach) {
      if (Math.abs(laneX) > 6.2) {
         return Double.POSITIVE_INFINITY;
      } else {
         double result = Double.POSITIVE_INFINITY;

         for (StreetLifeSimulation.Person person : this.people) {
            if (person.state == StreetLifeSimulation.State.CROSSING) {
               double ahead = (person.z - centerZ) * direction;
               if (!(ahead < -reach - 0.9)) {
                  result = Math.min(result, Math.max(0.0, ahead - reach - 0.9));
               }
            }
         }

         return result;
      }
   }

   private boolean laneCanStop(double centerZ, double speed, int direction, double crossingZ, double reach) {
      double ahead = (crossingZ - centerZ) * direction;
      return Math.abs(ahead) <= reach + 0.9 ? false : ahead <= 0.0 || ahead > reach + 0.9 + 1.2 + speed * speed / 8.0;
   }

   private boolean canStart(StreetLifeSimulation.Person person, StreetLifeSimulation.Zone zone) {
      if (this.world.profile().expressway && !this.staged) {
         return false;
      } else {
         double cycle = this.world.cycle(zone.chunk);
         if (this.staged) {
            if (cycle < 0.0 || cycle > 2.5 || cycle + 12.8 / person.cruise > 10.6) {
               return false;
            }
         } else if (cycle < 0.0 || cycle > 1.0 || cycle + 15.0 / person.cruise > 11.0 || this.blocksMain(zone.chunk)) {
            return false;
         }

         if (Math.abs(this.world.lateral()) < 6.2 && !this.laneCanStop(this.world.position(), this.world.speed(), 1, person.z, 2.55)) {
            return false;
         } else {
            for (TrafficSimulation.Vehicle car : this.world.traffic()) {
               if (car.kind == 0 && !this.laneCanStop(car.z, car.speed, -1, person.z, car.halfLength())) {
                  return false;
               }

               if (car.kind == 3 && !this.laneCanStop(car.z, car.speed, 1, person.z, car.halfLength())) {
                  return false;
               }

               if (car.crossing() && Math.abs(car.z - person.z) < 1.5 && Math.abs(car.x) < 7.5 + car.halfLength() + 0.4) {
                  return false;
               }
            }

            return true;
         }
      }
   }

   private boolean carAt(double x, double z) {
      if (this.world.isMotionMetricV2()) {
         boolean expressway = this.world.profile().expressway;
         double metricX = RouteMotion.toMetricX(x, expressway);
         if (Math.abs(this.world.metricLateral() - metricX) < 1.40 && Math.abs(this.world.position() - z) < 2.95) {
            return true;
         }
         for (TrafficSimulation.Vehicle car : this.world.traffic()) {
            double halfX = !car.crossing() ? (car.halfWidth() + 0.45) : (car.halfLength() + 0.4);
            double halfZ = !car.crossing() ? (car.halfLength() + 0.4) : 1.5;
            double carM = RouteMotion.toMetricX(car.lateral(), expressway);
            if (Math.abs(carM - metricX) < halfX && Math.abs(car.z - z) < halfZ) {
               return true;
            }
         }
         return false;
      }
      if (Math.abs(this.world.lateral() - x) < 1.5 && Math.abs(this.world.position() - z) < 2.9499999999999997) {
         return true;
      } else {
         for (TrafficSimulation.Vehicle car : this.world.traffic()) {
            double halfX = !car.crossing() ? 1.5 : car.halfLength() + 0.4;
            double halfZ = !car.crossing() ? car.halfLength() + 0.4 : 1.5;
            if (Math.abs(car.x - x) < halfX && Math.abs(car.z - z) < halfZ) {
               return true;
            }
         }

         return false;
      }
   }

   private void move(StreetLifeSimulation.Person person, double targetX, double targetZ, double dt, boolean queue) {
      double dx = targetX - person.x;
      double dz = targetZ - person.z;
      double distance = Math.hypot(dx, dz);
      double pace = this.staged && person.state == StreetLifeSimulation.State.CROSSING ? warp(person.x + Math.signum(dx) * Math.min(distance, 0.01)) : 1.0;
      double step = Math.min(distance, person.cruise * dt / pace);
      if (distance < 1.0E-9) {
         person.speed = 0.0;
         person.lastMetricStep = 0.0;
      } else {
         if (queue && Math.abs(dx) < 1.0E-6) {
            int direction = dz >= 0.0 ? 1 : -1;

            for (StreetLifeSimulation.Person other : this.people) {
               if (other != person && !(Math.abs(other.x - person.x) > 0.55)) {
                  double ahead = (other.z - person.z) * direction;
                  if (ahead > 0.0) {
                     step = Math.min(step, Math.max(0.0, ahead - 0.72));
                  }
               }
            }
         }

         double x = person.x + dx * step / distance;
         double z = person.z + dz * step / distance;
         if (this.carAt(x, z)) {
            step = 0.0;
         }

         if (step <= 1.0E-9) {
            person.speed = 0.0;
            person.lastMetricStep = 0.0;
            return;
         }

         double oldX = person.x;
         double oldZ = person.z;
         person.x += dx * step / distance;
         person.z += dz * step / distance;
         person.heading = Math.toDegrees(Math.atan2(dx, dz));
         person.speed = step / dt;
         boolean expressway = this.world.profile().expressway;
         double dMetricX = RouteMotion.toMetricX(person.x, expressway) - RouteMotion.toMetricX(oldX, expressway);
         double metricStep = Math.hypot(dMetricX, person.z - oldZ);
         person.lastMetricStep = metricStep;
         person.metricDistance += metricStep;
         person.walkingPhase = (person.walkingPhase + metricStep * GaitPose.PHASE_PER_METER) % (Math.PI * 2);
      }
   }

   void advance(double dt) {
      if (dt > 0.0 && Double.isFinite(dt)) {
         if (this.world.time() - this.lastSync >= 0.5) {
            this.sync();
         }

         for (StreetLifeSimulation.Person person : this.people) {
            StreetLifeSimulation.Zone zone = this.zone(person.chunkId);
            if (zone != null) {
               if (person.state == StreetLifeSimulation.State.WAITING) {
                  person.speed = 0.0;
                  person.lastMetricStep = 0.0;
                  if (this.world.time() < person.readyAt) {
                     continue;
                  }

                  if (person.towardCrosswalk) {
                     if (!this.canStart(person, zone)) {
                        continue;
                     }

                     person.state = StreetLifeSimulation.State.CROSSING;
                     person.crossingStarted = this.world.time();
                     person.heading = person.side > 0 ? -90.0 : 90.0;
                  } else {
                     person.state = StreetLifeSimulation.State.WALKING;
                     person.towardCrosswalk = true;
                  }
               }

               if (person.state != StreetLifeSimulation.State.CROSSING) {
                  double lane = person.side * (person.towardCrosswalk ? 7.5 : 8.4);
                  double destination = person.towardCrosswalk ? person.curbZ() : person.homeZ;
                  if (Math.abs(person.x - lane) > 1.0E-7) {
                     this.move(person, lane, person.z, dt, false);
                  } else {
                     this.move(person, lane, destination, dt, true);
                  }

                  if (Math.abs(person.x - lane) < 1.0E-7 && Math.abs(person.z - destination) < 1.0E-7) {
                     person.state = StreetLifeSimulation.State.WAITING;
                     person.speed = 0.0;
                     person.readyAt = person.towardCrosswalk
                        ? this.world.time()
                        : this.world.time() + 9.0 + this.variation(person.id, 60 + person.visits) * 45.0;
                  }
               } else {
                  this.move(person, this.staged && !person.halfway ? 0.0 : -person.side * 7.5, person.z, dt, false);
                  if (this.staged && !person.halfway) {
                     if (Math.abs(person.x) < 1.0E-7) {
                        person.x = 0.0;
                        person.halfway = true;
                        person.state = StreetLifeSimulation.State.WAITING;
                        person.speed = 0.0;
                        person.readyAt = this.world.time();
                     }
                  } else if (Math.abs(person.x + person.side * 7.5) < 1.0E-7) {
                     person.side = -person.side;
                     person.towardCrosswalk = false;
                     person.halfway = false;
                     person.visits++;
                     person.homeZ = person.crossingZ - 14.0 - this.variation(person.id, 7 + person.visits) * 27.0;
                     person.state = StreetLifeSimulation.State.WALKING;
                  }
               }
            }
         }
      }
   }

   String toJsonFields() {
      StringBuilder out = new StringBuilder(4096);
      out.append("\"streetVersion\":1,\"streetNextId\":").append(this.nextId).append(",\"streetLastSync\":").append(this.lastSync).append(",\"streetZones\":[");

      for (int i = 0; i < this.zones.size(); i++) {
         if (i > 0) {
            out.append(',');
         }

         JourneySimulation.Chunk chunk = this.zones.get(i).chunk;
         out.append("{\"sId\":").append(chunk.id).append(",\"sStart\":").append(chunk.start).append('}');
      }

      out.append("],\"streetPeople\":[");

      for (int i = 0; i < this.people.size(); i++) {
         if (i > 0) {
            out.append(',');
         }

         StreetLifeSimulation.Person p = this.people.get(i);
         out.append("{\"pId\":")
            .append(p.id)
            .append(",\"pChunk\":")
            .append(p.chunkId)
            .append(",\"pStyle\":")
            .append(p.style)
            .append(",\"pCruise\":")
            .append(p.cruise)
            .append(",\"pX\":")
            .append(p.x)
            .append(",\"pZ\":")
            .append(p.z)
            .append(",\"pHeading\":")
            .append(p.heading)
            .append(",\"pPhase\":")
            .append(p.walkingPhase)
            .append(",\"pSpeed\":")
            .append(p.speed)
            .append(",\"pState\":")
            .append(p.state.ordinal())
            .append(",\"pSide\":")
            .append(p.side)
            .append(",\"pHome\":")
            .append(p.homeZ)
            .append(",\"pReady\":")
            .append(p.readyAt)
            .append(",\"pStarted\":")
            .append(p.crossingStarted)
            .append(",\"pVisits\":")
            .append(p.visits)
            .append(",\"pToward\":")
            .append(p.towardCrosswalk ? 1 : 0);
         if (this.staged) {
            out.append(",\"pHalf\":").append(p.halfway ? 1 : 0);
         }

         out.append('}');
      }

      return out.append(']').toString();
   }

   private static List<String> entries(String json, String field, String firstKey, int maximum) {
      int begin = json.indexOf("\"" + field + "\":[");
      if (begin < 0) {
         return null;
      } else {
         begin += field.length() + 4;
         int end = json.indexOf(93, begin);
         if (end >= 0 && end - begin <= 40000) {
            ArrayList<String> result = new ArrayList<>();
            int at = begin;

            while (at < end) {
               if (json.charAt(at) == '{' && json.startsWith("{\"" + firstKey + "\":", at)) {
                  int close = json.indexOf(125, at + 1);
                  if (close >= 0 && close < end && (json.indexOf(123, at + 1) < 0 || json.indexOf(123, at + 1) >= close)) {
                     if (result.size() >= maximum) {
                        return null;
                     }

                     result.add(json.substring(at, close + 1));
                     at = close + 1;
                     if (at >= end || json.charAt(at++) == ',' && at != end) {
                        continue;
                     }

                     return null;
                  }

                  return null;
               }

               return null;
            }

            return result;
         } else {
            return null;
         }
      }
   }

   boolean restore(String json) {
      if (JourneySimulation.number(json, "streetVersion", -1.0) != 1.0) {
         return false;
      } else {
         List<String> zoneEntries = entries(json, "streetZones", "sId", 16);
         List<String> personEntries = entries(json, "streetPeople", "pId", 48);
         if (zoneEntries != null && personEntries != null) {
            ArrayList<StreetLifeSimulation.Zone> restoredZones = new ArrayList<>();
            ArrayList<StreetLifeSimulation.Person> restoredPeople = new ArrayList<>();

            for (String e : zoneEntries) {
               int id = (int)JourneySimulation.number(e, "sId", -1.0);
               double start = JourneySimulation.number(e, "sStart", -1.0);
               if (id >= 0 && !(start < 0.0) && !(Math.abs(start + 55.0 - this.world.position()) > 730.0)) {
                  JourneySimulation.Chunk chunk = this.world.chunkAt(start + 0.01);
                  if (chunk.id == id && chunk.terrain == JourneySimulation.Terrain.TOWN && chunk.start == start) {
                     for (StreetLifeSimulation.Zone old : restoredZones) {
                        if (old.chunk.id == id) {
                           return false;
                        }
                     }

                     restoredZones.add(new StreetLifeSimulation.Zone(chunk));
                     continue;
                  }

                  return false;
               }

               return false;
            }

            long highest = 0L;

            for (String e : personEntries) {
               long id = (long)JourneySimulation.number(e, "pId", -1.0);
               int chunkId = (int)JourneySimulation.number(e, "pChunk", -1.0);
               StreetLifeSimulation.Zone found = null;

               for (StreetLifeSimulation.Zone candidate : restoredZones) {
                  if (candidate.chunk.id == chunkId) {
                     found = candidate;
                  }
               }

               if (found != null && id >= 1L) {
                  for (StreetLifeSimulation.Person oldx : restoredPeople) {
                     if (oldx.id == id) {
                        return false;
                     }
                  }

                  double crossing = found.chunk.stopLine() + 3.0;
                  double x = JourneySimulation.number(e, "pX", Double.NaN);
                  double z = JourneySimulation.number(e, "pZ", Double.NaN);
                  double cruise = JourneySimulation.number(e, "pCruise", -1.0);
                  double home = JourneySimulation.number(e, "pHome", -1.0);
                  int side = (int)JourneySimulation.number(e, "pSide", 0.0);
                  int state = (int)JourneySimulation.number(e, "pState", -1.0);
                  int style = (int)JourneySimulation.number(e, "pStyle", -1.0);
                  if (Double.isFinite(x)
                     && Double.isFinite(z)
                     && !(Math.abs(x) > 8.41)
                     && !(z < found.chunk.start + 8.0)
                     && !(z > crossing + 0.4)
                     && !(home < crossing - 42.0)
                     && !(home > crossing - 13.0)
                     && !(cruise < 1.6)
                     && !(cruise > 2.0)
                     && Math.abs(side) == 1
                     && state >= 0
                     && state < StreetLifeSimulation.State.values().length
                     && style >= 0
                     && style <= 5) {
                     StreetLifeSimulation.Person p = new StreetLifeSimulation.Person(id, chunkId, style, cruise, crossing, side, x, z, home);
                     p.state = StreetLifeSimulation.State.values()[state];
                     p.towardCrosswalk = JourneySimulation.number(e, "pToward", 1.0) == 1.0;
                     boolean half = this.staged && JourneySimulation.number(e, "pHalf", 0.0) == 1.0;
                     if (half) {
                        if (p.state == StreetLifeSimulation.State.WALKING || !p.towardCrosswalk) {
                           return false;
                        }

                        if (p.state == StreetLifeSimulation.State.WAITING && Math.abs(x) > 1.0E-6
                           || p.state == StreetLifeSimulation.State.CROSSING && x * side > 1.0E-6) {
                           return false;
                        }

                        if (Math.abs(z - (crossing + side * 0.36)) > 0.001) {
                           return false;
                        }
                     } else if (this.staged && p.state == StreetLifeSimulation.State.CROSSING && x * side < -1.0E-6) {
                        return false;
                     }

                     p.halfway = half;
                     if (half || p.state == StreetLifeSimulation.State.CROSSING || !(Math.abs(x) < 7.49) && !(x * side < 0.0)) {
                        if (p.state != StreetLifeSimulation.State.CROSSING || !(Math.abs(z - (crossing + side * 0.36)) > 0.001) && !(Math.abs(x) > 7.51)) {
                           p.heading = JourneySimulation.number(e, "pHeading", 0.0);
                           p.walkingPhase = JourneySimulation.number(e, "pPhase", 0.0);
                           p.speed = JourneySimulation.number(e, "pSpeed", 0.0);
                           p.readyAt = JourneySimulation.number(e, "pReady", this.world.time());
                           p.crossingStarted = JourneySimulation.number(e, "pStarted", this.world.time());
                           p.visits = (int)JourneySimulation.number(e, "pVisits", 0.0);
                           if (!(p.speed < 0.0)
                              && !(p.speed > cruise + 0.001)
                              && !(p.walkingPhase < 0.0)
                              && !(p.walkingPhase >= Math.PI * 2)
                              && p.visits >= 0
                              && p.visits <= 100000000) {
                              highest = Math.max(highest, id);
                              restoredPeople.add(p);
                              continue;
                           }

                           return false;
                        }

                        return false;
                     }

                     return false;
                  }

                  return false;
               }

               return false;
            }

            this.zones.clear();
            this.zones.addAll(restoredZones);
            this.people.clear();
            this.people.addAll(restoredPeople);
            this.nextId = Math.max(highest + 1L, (long)JourneySimulation.number(json, "streetNextId", highest + 1L));
            this.lastSync = JourneySimulation.number(json, "streetLastSync", this.world.time() - 1.0);
            return true;
         } else {
            return false;
         }
      }
   }

   public static final class Person {
      public final long id;
      public final int chunkId;
      public final int style;
      public final double cruise;
      public double x;
      public double z;
      public double heading;
      public double walkingPhase;
      public double metricDistance;
      public double lastMetricStep;
      public double speed;
      public StreetLifeSimulation.State state;
      private final double crossingZ;
      private double homeZ;
      private double readyAt;
      private double crossingStarted;
      private int side;
      private int visits;
      private boolean towardCrosswalk;
      private boolean halfway;

      public boolean onMedian() {
         return this.state == StreetLifeSimulation.State.WAITING && this.halfway;
      }

      private Person(long id, int chunkId, int style, double cruise, double crossingZ, int side, double x, double z, double homeZ) {
         this.id = id;
         this.chunkId = chunkId;
         this.style = style;
         this.cruise = cruise;
         this.crossingZ = crossingZ;
         this.side = side;
         this.x = x;
         this.z = z;
         this.homeZ = homeZ;
         this.state = StreetLifeSimulation.State.WALKING;
         this.towardCrosswalk = true;
      }

      public double crosswalkZ() {
         return this.crossingZ;
      }

      public boolean waitingToCross() {
         return this.state == StreetLifeSimulation.State.WAITING && this.towardCrosswalk;
      }

      public double crossingStartedAt() {
         return this.crossingStarted;
      }

      private double curbZ() {
         return this.crossingZ + this.side * 0.36;
      }
   }

   public static enum State {
      WALKING,
      WAITING,
      CROSSING;
   }

   private static final class Zone {
      final JourneySimulation.Chunk chunk;

      Zone(JourneySimulation.Chunk chunk) {
         this.chunk = chunk;
      }
   }
}
