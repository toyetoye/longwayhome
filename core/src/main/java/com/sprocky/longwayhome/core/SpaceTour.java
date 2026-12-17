package com.sprocky.longwayhome.core;

import java.util.Locale;

public final class SpaceTour {
   private static final SpaceTour.Stage[] STAGES = SpaceTour.Stage.values();
   private static final double[] LENGTH = new double[]{
      22.0, 30.0, 32.0, 30.0, 36.0, 16.0, 42.0, 42.0, 30.0, 30.0, 30.0, 26.0, 40.0, 60.0, 38.0, 50.0, 30.0, 16.0
   };
   private static final double[] START = new double[LENGTH.length + 1];
   public static final double LAP;
   public static final double APPROACH = 6.0;
   public static final double DEPART = 5.0;
   public static final double CAST_OFF = 3.0;
   public static final double HURRY = 4.0;
   public static final double BERTH_AT = 0.5;
   public static final double IGNITION = 0.41;
   public static final double LIFT = 1.6;
   private static final double[][] PASS;
   private static final boolean[] STATION;
   public static final double[] ORBIT_AU;
   public static final double[] ORBIT_SIZE;
   public static final double EARTH_YEAR = 6.0;
   public static final double DRIFT_SPEED = 5.2;
   public static final double TRAIL = 11.0;
   private static final double DRIFT_X;
   private static final double DRIFT_Y;
   public static final double GALAXY_RADIUS = 100.0;
   public static final double SUN_OUT = 52.0;
   public static final int ROCKS = 150;
   private double clock;
   private double elapsed;
   private double berth;
   private double castOff;
   private int laps;
   private SpaceTour.Mooring mooring = SpaceTour.Mooring.FREE;
   public static final double STATION_SIDE = 2.7;
   public static final double BERTH_GAP = 1.9;
   private final double[] a = new double[3];
   private final double[] b = new double[3];
   private final double[] c = new double[3];
   private final double[] eyeShip = new double[3];
   private final double[] eyeForward = new double[3];
   private final double[] eyeOut = new double[3];
   public static final double SWING_FROM = 0.4;
   public static final double SWING_OVER = 0.28;
   public static final double CUT = 0.4;
   public static final double STAGING = 0.52;

   private static void pass(SpaceTour.Stage s, double radius, double near, double far, double from, double sweep, double tilt) {
      double mid = Math.toRadians(from + sweep / 2.0 - 15.0);
      double[] sun = new double[]{Math.cos(mid), 0.32, Math.sin(mid)};
      double n = Math.sqrt(sun[0] * sun[0] + sun[1] * sun[1] + sun[2] * sun[2]);
      PASS[s.ordinal()] = new double[]{
         radius, near, far, Math.toRadians(from), Math.toRadians(sweep), Math.toRadians(tilt), sun[0] / n, sun[1] / n, sun[2] / n
      };
   }

   public void advance(double seconds, boolean plugged, int battery) {
      if (seconds > 0.0) {
         double left = Math.min(seconds, 3600.0);

         while (left > 1.0E-9) {
            double dt = Math.min(left, 0.03333333333333333);
            left -= dt;
            this.step(dt, plugged);
         }
      }
   }

   private void step(double dt, boolean plugged) {
      this.elapsed += dt;
      if (plugged) {
         if (this.mooring == SpaceTour.Mooring.FREE) {
            this.mooring = SpaceTour.Mooring.HEADING;
         } else if (this.mooring == SpaceTour.Mooring.LEAVING) {
            this.mooring = this.castOff > 0.0 ? SpaceTour.Mooring.DOCKED : SpaceTour.Mooring.HEADING;
         }
      } else if (this.mooring == SpaceTour.Mooring.HEADING) {
         this.mooring = SpaceTour.Mooring.FREE;
      } else if (this.mooring == SpaceTour.Mooring.DOCKED) {
         this.mooring = SpaceTour.Mooring.LEAVING;
         this.castOff = 3.0;
      }

      if (this.mooring == SpaceTour.Mooring.DOCKED) {
         this.berth = 1.0;
      } else {
         if (this.mooring == SpaceTour.Mooring.LEAVING) {
            if (this.castOff > 0.0) {
               this.castOff -= dt;
               this.berth = 1.0;
               return;
            }

            this.berth = Math.max(0.0, this.berth - dt / 5.0);
            if (this.berth == 0.0) {
               this.mooring = SpaceTour.Mooring.FREE;
            }
         }

         double rate = this.mooring == SpaceTour.Mooring.HEADING && this.stage().ordinal() >= SpaceTour.Stage.SYSTEM.ordinal() ? 4.0 : 1.0;
         if (this.mooring == SpaceTour.Mooring.HEADING) {
            double ahead = this.nextBerth() - this.clock;
            if (rate * dt >= ahead) {
               this.clock += ahead;
               this.berth = 1.0;
               this.mooring = SpaceTour.Mooring.DOCKED;
               return;
            }

            this.berth = Math.max(this.berth - dt / 5.0, Math.max(0.0, 1.0 - (ahead - rate * dt) / 6.0));
         } else if (this.mooring == SpaceTour.Mooring.FREE) {
            this.berth = Math.max(0.0, this.berth - dt / 5.0);
         }

         this.clock += rate * dt;
         if (this.clock >= LAP) {
            this.clock = this.clock - LAP;
            this.laps++;
            if (this.mooring == SpaceTour.Mooring.HEADING) {
               this.clock = Math.min(this.clock + START[SpaceTour.Stage.EARTH.ordinal()], nextBerthFrom(START[SpaceTour.Stage.EARTH.ordinal()]));
            }
         }
      }
   }

   private double nextBerth() {
      return nextBerthFrom(this.clock);
   }

   private static double nextBerthFrom(double from) {
      for (int i = 0; i < LENGTH.length; i++) {
         if (STATION[i]) {
            double at = START[i] + LENGTH[i] * 0.5;
            if (at >= from - 1.0E-9) {
               return at;
            }
         }
      }

      return LAP + START[SpaceTour.Stage.EARTH.ordinal()] + LENGTH[SpaceTour.Stage.EARTH.ordinal()] * 0.5;
   }

   public SpaceTour.Stage stage() {
      return stageAt(this.clock);
   }

   public static SpaceTour.Stage stageAt(double lapTime) {
      for (int i = LENGTH.length - 1; i > 0; i--) {
         if (lapTime >= START[i]) {
            return STAGES[i];
         }
      }

      return SpaceTour.Stage.PAD;
   }

   public double progress() {
      int i = this.stage().ordinal();
      return Math.min(1.0, Math.max(0.0, (this.clock - START[i]) / LENGTH[i]));
   }

   public double stageSeconds() {
      return this.clock - START[this.stage().ordinal()];
   }

   public static double start(SpaceTour.Stage s) {
      return START[s.ordinal()];
   }

   public static double length(SpaceTour.Stage s) {
      return LENGTH[s.ordinal()];
   }

   public static boolean hasStation(SpaceTour.Stage s) {
      return STATION[s.ordinal()];
   }

   public double clock() {
      return this.clock;
   }

   public double elapsed() {
      return this.elapsed;
   }

   public int laps() {
      return this.laps;
   }

   public SpaceTour.Mooring mooring() {
      return this.mooring;
   }

   public double berth() {
      return this.berth;
   }

   public double castingOff() {
      return this.mooring == SpaceTour.Mooring.LEAVING ? Math.max(0.0, this.castOff) : 0.0;
   }

   public void seek(double lapTime) {
      this.clock = (lapTime % LAP + LAP) % LAP;
      this.mooring = SpaceTour.Mooring.FREE;
      this.berth = 0.0;
      this.castOff = 0.0;
   }

   public static boolean isPass(SpaceTour.Stage s) {
      return PASS[s.ordinal()] != null;
   }

   public static double radius(SpaceTour.Stage s) {
      return PASS[s.ordinal()][0];
   }

   public static void sunDirection(SpaceTour.Stage s, double[] out) {
      double[] p = PASS[s.ordinal()];
      if (p == null) {
         out[0] = -0.45;
         out[1] = 0.5;
         out[2] = -0.74;
      } else {
         out[0] = p[6];
         out[1] = p[7];
         out[2] = p[8];
      }
   }

   public static void passPath(SpaceTour.Stage s, double progress, double[] out) {
      double[] p = PASS[s.ordinal()];
      double swing = Math.abs(2.0 * progress - 1.0);
      double r = p[1] + (p[2] - p[1]) * Math.pow(swing, 1.7);
      double angle = p[3] + p[4] * progress;
      double x = r * Math.cos(angle);
      double z = r * Math.sin(angle);
      out[0] = x;
      out[1] = z * Math.sin(p[5]);
      out[2] = z * Math.cos(p[5]);
   }

   public static void station(SpaceTour.Stage s, double[] out, double[] side) {
      double[] p = new double[3];
      double[] q = new double[3];
      passPath(s, 0.498, p);
      passPath(s, 0.502, q);
      double fx = q[0] - p[0];
      double fy = q[1] - p[1];
      double fz = q[2] - p[2];
      passPath(s, 0.5, out);
      double n = Math.sqrt(out[0] * out[0] + out[1] * out[1] + out[2] * out[2]);
      double ox = out[0] / n;
      double oy = out[1] / n;
      double oz = out[2] / n;
      unit(fy * oz - fz * oy, fz * ox - fx * oz, fx * oy - fy * ox, side);
      out[0] += side[0] * 2.7 - ox * 0.4;
      out[1] += side[1] * 2.7 - oy * 0.4;
      out[2] += side[2] * 2.7 - oz * 0.4;
   }

   public void craft(double[] position, double[] forward, double[] outward) {
      SpaceTour.Stage s = this.stage();
      double p = this.progress();
      if (!isPass(s)) {
         set(outward, 0.0, 1.0, 0.0);
         switch (s) {
            case PAD:
               set(position, 0.0, this.altitude(), 0.0);
               set(forward, 0.0, 1.0, 0.0);
               set(outward, 1.0, 0.0, 0.0);
               break;
            case ASCENT:
               set(position, 0.0, 0.0, 0.0);
               set(forward, 0.0, 1.0, 0.0);
               set(outward, 1.0, 0.0, 0.0);
               break;
            case BELT:
               set(position, Math.sin(p * 5.0) * 1.2, Math.sin(p * 3.1 + 1.0) * 0.8, -70.0 + 140.0 * p);
               unit(Math.cos(p * 5.0) * 6.0 / 140.0, Math.cos(p * 3.1 + 1.0) * 2.5 / 140.0, 1.0, forward);
               break;
            default:
               set(position, 0.0, 0.0, 0.0);
               set(forward, 0.0, 0.0, 1.0);
         }
      } else {
         passPath(s, p, position);
         passPath(s, Math.min(1.0, p + 0.002), this.a);
         passPath(s, Math.max(0.0, p - 0.002), this.b);
         unit(this.a[0] - this.b[0], this.a[1] - this.b[1], this.a[2] - this.b[2], forward);
         unit(position[0], position[1], position[2], outward);
         if (this.berth > 0.0 && STATION[s.ordinal()]) {
            station(s, this.c, this.a);
            double k = ease(this.berth);

            for (int i = 0; i < 3; i++) {
               position[i] += (this.c[i] - this.a[i] * 1.9 - position[i]) * k;
            }
         }
      }
   }

   public double altitude() {
      if (this.stage() != SpaceTour.Stage.PAD) {
         return this.stage() == SpaceTour.Stage.ASCENT ? padTop() : 0.0;
      } else {
         double t = Math.max(0.0, this.stageSeconds() - 0.41 * LENGTH[0]);
         return 0.8 * t * t;
      }
   }

   private static double padTop() {
      double t = 0.5900000000000001 * LENGTH[0];
      return 0.8 * t * t;
   }

   public double climbKm() {
      if (this.stage() == SpaceTour.Stage.PAD) {
         return this.altitude() / 1000.0;
      } else {
         return this.stage() != SpaceTour.Stage.ASCENT ? 400.0 : padTop() / 1000.0 * Math.pow(400.0 / (padTop() / 1000.0), Math.pow(this.progress(), 0.5));
      }
   }

   public double camera(double[] eye, double[] target) {
      SpaceTour.Stage s = this.stage();
      double p = this.progress();
      double sway = Math.sin(this.elapsed * 0.11);
      double nod = Math.sin(this.elapsed * 0.07 + 1.0);
      double[] at = this.a;
      double[] position = this.eyeShip;
      double[] forward = this.eyeForward;
      double[] outward = this.eyeOut;
      this.craft(position, forward, outward);
      if (!isPass(s) && s != SpaceTour.Stage.BELT) {
         switch (s) {
            case PAD:
               double h = this.altitude();
               double settle = ease(Math.min(1.0, p / 0.41));
               set(eye, 58.0 - settle * 14.0, 7.0 + h * 0.22, 70.0 - settle * 16.0);
               set(target, 0.0, 24.0 + h * 0.82, 0.0);
               return 46.0;
            case ASCENT:
               if (p < 0.4) {
                  double kx = p / 0.4;
                  set(eye, 34.0 - kx * 10.0, -30.0 - kx * 16.0, 44.0 - kx * 8.0);
                  set(target, 0.0, 22.0, 0.0);
               } else {
                  double kx = (p - 0.4) / 0.6;
                  set(eye, 32.0 - kx * 8.0, 27.0 + kx * 30.0, 44.0 + kx * 4.0);
                  set(target, 0.0, 9.0, 0.0);
               }

               return 48.0;
            case EARTH:
            case MOON:
            case MARS:
            case BELT:
            case JUPITER:
            case SATURN:
            case URANUS:
            case NEPTUNE:
            case VENUS:
            case MERCURY:
            case SUN:
            default:
               set(eye, 0.0, 0.0, 10.0);
               set(target, 0.0, 0.0, 0.0);
               return 50.0;
            case SYSTEM: {
               double k = ease(p);
               double turn = 0.6 + p * 1.1;
               double distance = 16.0 + k * 62.0;
               double lift = 5.0 + k * 58.0;
               set(eye, Math.cos(turn) * distance, lift, Math.sin(turn) * distance);
               set(target, 0.0, 0.0, 0.0);
               return 50.0;
            }
            case DRIFT: {
               double k = ease(Math.min(1.0, p * 2.2));
               double turn = 1.7000000000000002;
               this.sun(at);
               double fromX = Math.cos(turn) * 78.0;
               double fromY = 63.0;
               double fromZ = Math.sin(turn) * 78.0;
               double toX = -34.0 * DRIFT_X - 22.0 * DRIFT_Y;
               double toY = -34.0 * DRIFT_Y + 22.0 * DRIFT_X;
               double toZ = 96.0;
               set(eye, at[0] + fromX + (toX - fromX) * k, at[1] + fromY + (toY - fromY) * k, at[2] + fromZ + (toZ - fromZ) * k);
               set(target, at[0] - DRIFT_X * 14.0 * k, at[1] - DRIFT_Y * 14.0 * k, at[2]);
               return 50.0;
            }
            case GALAXY: {
               double k = Math.pow(p, 0.9);
               double distance = 70.0 * Math.pow(4.114285714285714, k);
               double turn = 2.4 - p * 0.5;
               set(eye, 52.0 * (1.0 - k * 0.75) + Math.cos(turn) * distance * 0.75, 0.6 + distance * 0.62, Math.sin(turn) * distance * 0.75);
               set(target, 52.0 * (1.0 - k), 0.0, 0.0);
               return 52.0;
            }
            case BEYOND: {
               double k = ease(p);
               double distance = 288.0 * Math.pow(3.9, k);
               double turn = 1.9 - p * 0.35;
               set(eye, 13.0 + Math.cos(turn) * distance * 0.75, 0.6 + distance * 0.62, Math.sin(turn) * distance * 0.75);
               set(target, k * 235.0, k * 30.0, -k * 175.0);
               return 52.0;
            }
            case RETURN: {
               double distance = 16.0 + 2400.0 * Math.pow(1.0 - p, 3.2);
               set(eye, distance * 0.5, distance * 0.28, distance * 0.82);
               set(target, 0.0, 0.0, 0.0);
               return 44.0;
            }
         }
      } else {
         double back = 7.4 + sway * 0.5;
         if (s != SpaceTour.Stage.BELT) {
            double swing = Math.PI * ease((p - 0.4) / 0.28);
            if (this.berth > 0.0) {
               swing += ((Math.PI / 2) + 0.42 * Math.sin(this.elapsed * 0.045) - swing) * ease(this.berth);
            }

            double ax = forward[1] * outward[2] - forward[2] * outward[1];
            double ay = forward[2] * outward[0] - forward[0] * outward[2];
            double az = forward[0] * outward[1] - forward[1] * outward[0];
            double c = Math.cos(swing);
            double w = Math.sin(swing);
            double lift = 3.6 + nod * 0.3;

            for (int i = 0; i < 3; i++) {
               double across = i == 0 ? ax : (i == 1 ? ay : az);
               double h = -forward[i] * c - across * w;
               eye[i] = position[i] + h * back * (1.0 + 0.22 * w) + outward[i] * lift;
               target[i] = position[i] - h * 2.0 - outward[i] * 3.4 + across * (hasStation(s) ? 1.5 * w * w : 0.0);
            }

            return 50.0;
         } else {
            for (int i = 0; i < 3; i++) {
               eye[i] = position[i] - forward[i] * back + outward[i] * 1.6;
               target[i] = position[i] + forward[i] * 4.5 - outward[i] * 1.1;
            }

            eye[1] += 1.7 + nod * 0.25;
            return 50.0;
         }
      }
   }

   public static double orbitRadius(int planet) {
      return 6.0 * Math.pow(ORBIT_AU[planet], 0.55);
   }

   public static double orbitPeriod(int planet) {
      return 6.0 * Math.pow(ORBIT_AU[planet], 1.5);
   }

   public void sun(double[] out) {
      sunAt(this.driftSeconds(), out);
   }

   private double driftSeconds() {
      SpaceTour.Stage s = this.stage();
      return s == SpaceTour.Stage.DRIFT ? this.stageSeconds() : 0.0;
   }

   public static void sunAt(double t, double[] out) {
      double gone = t <= 0.0 ? 0.0 : (t < 4.0 ? 5.2 * t * t / 8.0 : 5.2 * (t - 2.0));
      set(out, DRIFT_X * gone, DRIFT_Y * gone, 0.0);
   }

   public void planet(int planet, double ago, double[] out) {
      double when = this.elapsed - ago;
      double angle = (Math.PI * 2) * when / orbitPeriod(planet) + planet * 2.4;
      double r = orbitRadius(planet);
      sunAt(this.driftSeconds() - ago, out);
      out[0] += Math.cos(angle) * r;
      out[2] += Math.sin(angle) * r;
   }

   public static double rock(int n, double[] out) {
      double angle = JourneySimulation.noise(n * 31L + 7L) * Math.PI * 2.0;
      double off = 3.4 + Math.pow(JourneySimulation.noise(n * 17L + 3L), 1.6) * 30.0;
      double size = 0.25 + Math.pow(JourneySimulation.noise(n * 11L + 9L), 3.0) * 2.2;
      double x = Math.cos(angle) * off;
      double y = Math.sin(angle) * off * 0.6;
      double level = Math.min(4.3, Math.max(-0.9, y));
      double away = Math.hypot(x, y - level);
      double need = size + 2.3;
      if (away < need) {
         if (away < 1.0E-6) {
            x = need;
         } else {
            x *= need / away;
            y = level + (y - level) * need / away;
         }
      }

      set(out, x, y, -85.0 + 170.0 * JourneySimulation.noise(n * 13L + 5L));
      return size;
   }

   public String status() {
      SpaceTour.Stage s = this.stage();
      if (this.mooring == SpaceTour.Mooring.DOCKED) {
         return "Docked at the " + name(s) + " station";
      } else if (this.mooring == SpaceTour.Mooring.LEAVING) {
         return this.castOff > 0.0 ? "Unplugged · casting off" : "Leaving the " + name(s) + " station";
      } else {
         String where = switch (s) {
            case PAD -> this.progress() < 0.41 ? "On the pad · counting down" : "Lift-off";
            case ASCENT -> this.progress() < 0.52 ? "Climbing out of the atmosphere" : "Boosters away · into orbit";
            case EARTH -> "In Earth orbit";
            case MOON -> "Passing the Moon";
            default -> "Passing " + name(s);
            case BELT -> "Through the asteroid belt";
            case SUN -> "Passing the Sun";
            case SYSTEM -> "Above the solar system";
            case DRIFT -> "The Sun's own journey round the galaxy";
            case GALAXY -> "Leaving the Milky Way";
            case BEYOND -> "Among the neighbouring galaxies";
            case RETURN -> "Coming home";
         };
         return this.mooring == SpaceTour.Mooring.HEADING ? where + " · heading for a station" : where;
      }
   }

   private static String name(SpaceTour.Stage s) {
      String n = s.name();
      return n.charAt(0) + n.substring(1).toLowerCase(Locale.ROOT);
   }

   public String toJson() {
      return "{\"space\":1,\"clock\":"
         + this.clock
         + ",\"elapsed\":"
         + this.elapsed
         + ",\"laps\":"
         + this.laps
         + ",\"mooring\":"
         + this.mooring.ordinal()
         + ",\"berth\":"
         + this.berth
         + ",\"castOff\":"
         + this.castOff
         + "}";
   }

   public boolean restore(String json) {
      if (json != null && json.contains("\"space\":1")) {
         double savedClock = number(json, "clock");
         double savedElapsed = number(json, "elapsed");
         double savedBerth = number(json, "berth");
         double savedCast = number(json, "castOff");
         double savedLaps = number(json, "laps");
         double savedMooring = number(json, "mooring");
         if (savedClock >= 0.0
            && savedClock < LAP
            && savedElapsed >= 0.0
            && savedBerth >= 0.0
            && savedBerth <= 1.0
            && savedCast >= -1.0
            && savedCast <= 3.0
            && savedLaps >= 0.0
            && savedMooring >= 0.0
            && savedMooring < SpaceTour.Mooring.values().length) {
            SpaceTour.Mooring saved = SpaceTour.Mooring.values()[(int)savedMooring];
            if (saved == SpaceTour.Mooring.DOCKED && Math.abs(savedClock - nextBerthFrom(savedClock)) > 1.0E-6) {
               return false;
            } else {
               this.clock = savedClock;
               this.elapsed = savedElapsed;
               this.berth = savedBerth;
               this.castOff = savedCast;
               this.laps = (int)savedLaps;
               this.mooring = saved;
               return true;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static double number(String json, String key) {
      int at = json.indexOf("\"" + key + "\":");
      if (at < 0) {
         return Double.NaN;
      } else {
         int from = at + key.length() + 3;
         int to = from;

         while (to < json.length() && "+-.0123456789eE".indexOf(json.charAt(to)) >= 0) {
            to++;
         }

         try {
            return Double.parseDouble(json.substring(from, to));
         } catch (NumberFormatException var6) {
            return Double.NaN;
         }
      }
   }

   private static double ease(double t) {
      t = Math.min(1.0, Math.max(0.0, t));
      return t * t * (3.0 - 2.0 * t);
   }

   private static void set(double[] out, double x, double y, double z) {
      out[0] = x;
      out[1] = y;
      out[2] = z;
   }

   private static void unit(double x, double y, double z, double[] out) {
      double n = Math.sqrt(x * x + y * y + z * z);
      if (n < 1.0E-12) {
         set(out, 0.0, 0.0, 1.0);
      } else {
         set(out, x / n, y / n, z / n);
      }
   }

   static {
      for (int i = 0; i < LENGTH.length; i++) {
         START[i + 1] = START[i] + LENGTH[i];
      }

      LAP = START[LENGTH.length];
      PASS = new double[STAGES.length][];
      pass(SpaceTour.Stage.EARTH, 12.6, 18.5, 62.0, 205.0, 150.0, 12.0);
      pass(SpaceTour.Stage.MOON, 8.0, 12.0, 60.0, 20.0, 135.0, -9.0);
      pass(SpaceTour.Stage.MARS, 10.0, 15.0, 72.0, 150.0, 150.0, 8.0);
      pass(SpaceTour.Stage.JUPITER, 26.0, 40.0, 160.0, 300.0, 140.0, -6.0);
      pass(SpaceTour.Stage.SATURN, 22.0, 36.0, 170.0, 60.0, 140.0, -30.0);
      pass(SpaceTour.Stage.URANUS, 16.0, 24.0, 105.0, 190.0, 140.0, -12.0);
      pass(SpaceTour.Stage.NEPTUNE, 16.0, 24.0, 105.0, 330.0, 145.0, 9.0);
      pass(SpaceTour.Stage.VENUS, 12.0, 18.0, 72.0, 100.0, 150.0, -7.0);
      pass(SpaceTour.Stage.MERCURY, 8.0, 11.6, 60.0, 240.0, 140.0, 6.0);
      pass(SpaceTour.Stage.SUN, 60.0, 104.0, 340.0, 0.0, 120.0, 10.0);
      STATION = new boolean[STAGES.length];

      for (SpaceTour.Stage s : new SpaceTour.Stage[]{
         SpaceTour.Stage.EARTH, SpaceTour.Stage.MARS, SpaceTour.Stage.JUPITER, SpaceTour.Stage.SATURN, SpaceTour.Stage.NEPTUNE, SpaceTour.Stage.VENUS
      }) {
         STATION[s.ordinal()] = true;
      }

      ORBIT_AU = new double[]{0.387, 0.723, 1.0, 1.524, 5.203, 9.537, 19.19, 30.07};
      ORBIT_SIZE = new double[]{0.26, 0.42, 0.44, 0.32, 1.05, 0.9, 0.62, 0.6};
      DRIFT_X = Math.cos(Math.toRadians(60.0));
      DRIFT_Y = Math.sin(Math.toRadians(60.0));
   }

   public static enum Mooring {
      FREE,
      HEADING,
      DOCKED,
      LEAVING;
   }

   public static enum Stage {
      PAD,
      ASCENT,
      EARTH,
      MOON,
      MARS,
      BELT,
      JUPITER,
      SATURN,
      URANUS,
      NEPTUNE,
      VENUS,
      MERCURY,
      SUN,
      SYSTEM,
      DRIFT,
      GALAXY,
      BEYOND,
      RETURN;
   }
}
