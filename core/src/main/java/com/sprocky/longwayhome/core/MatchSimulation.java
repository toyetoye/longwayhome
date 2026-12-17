package com.sprocky.longwayhome.core;

public final class MatchSimulation {
   public static final int SOCCER = 0;
   public static final int TENNIS = 1;
   public static final double STEP = 0.016666666666666666;
   public static final double GRAVITY = 9.8;
   public static final double BREAK = 22.0;
   public final int kind;
   private final long seed;
   private long draws;
   private double time;
   private double carry;
   private double energy = 1.0;
   private boolean wasCharging;
   private int fixture;
   public static final int NONE = 0;
   public static final int GOAL = 1;
   public static final int SAVE = 2;
   public static final int HALF_TIME = 3;
   public static final int FULL_TIME = 4;
   public static final int KICK_OFF = 5;
   public static final int OUT = 6;
   public static final int FAULT = 7;
   public static final int NETTED = 8;
   public static final int ACE = 9;
   public static final int GAME = 10;
   public static final int DEUCE = 11;
   public static final int ADVANTAGE = 12;
   public static final int SET = 13;
   public static final int MATCH = 14;
   public static final int REST = 15;
   public static final int WINNER = 16;
   private int event;
   private double eventTime = -100.0;
   private double eventX;
   private double eventZ;
   private long events;
   public final int[] counts = new int[17];
   public static final double W = 22.0;
   public static final double L = 34.0;
   public static final double POST = 2.45;
   public static final double BAR = 1.95;
   public static final double HALF_SECONDS = 300.0;
   public static final int KICKOFF = 0;
   public static final int PLAY = 1;
   public static final int DEAD = 2;
   public static final int SCORED = 3;
   public static final int INTERVAL = 4;
   public static final int FINISHED = 5;
   public static final int RESTING = 6;
   private static final double[][] FORM = new double[][]{
      {0.0, -0.94},
      {-0.62, -0.6},
      {-0.2, -0.66},
      {0.2, -0.66},
      {0.62, -0.6},
      {-0.66, -0.26},
      {-0.22, -0.3},
      {0.22, -0.3},
      {0.66, -0.26},
      {-0.26, 0.1},
      {0.26, 0.1}
   };
   public final MatchSimulation.Player[][] teams = new MatchSimulation.Player[2][11];
   public final MatchSimulation.Player referee = new MatchSimulation.Player();
   public double ballX;
   public double ballY;
   public double ballZ;
   private double ballVx;
   private double ballVy;
   private double ballVz;
   private MatchSimulation.Player owner;
   private MatchSimulation.Player receiver;
   private MatchSimulation.Player taker;
   private MatchSimulation.Player scorer;
   private int lastTeam;
   private int kicksOff;
   private int phase;
   private int half;
   private final int[] score = new int[2];
   private double clock;
   private double phaseSince;
   private double think;
   private boolean mustPass;
   private boolean shotLive;
   private long passId;
   private int shots;
   private int saves;
   public static final String[] SIDES = new String[]{"REDS", "BLUES", "GOLDS", "GREENS", "WHITES", "SKY"};
   private int lastScored;
   public static final double HW = 4.115;
   public static final double HL = 11.885;
   public static final double SERVICE = 6.4;
   public static final double NET = 0.95;
   public static final double NET_END = 6.4;
   public static final double UMPIRE_X = -7.4;
   public static final double CHAIR_X = -8.3;
   public static final double CHAIR_Z = 2.8;
   public static final double ROUND_X = -9.5;
   public static final int READY = 0;
   public static final int TOSS = 1;
   public static final int RALLY = 2;
   public static final int OVER = 3;
   public static final int CHANGE = 4;
   public static final int SITTING = 5;
   public static final int HANDSHAKE = 6;
   public static final String[] NAMES = new String[]{"ADEYORI", "VALTORRE", "HOLMQVIRE", "NAKAMIZU", "DUBRESSE", "OKONTE"};
   public final MatchSimulation.Player[] players = new MatchSimulation.Player[]{new MatchSimulation.Player(), new MatchSimulation.Player()};
   private final int[] end = new int[]{-1, 1};
   private final int[] points = new int[2];
   private final int[] games = new int[2];
   private final int[] sets = new int[2];
   private final int[][] played = new int[3][2];
   private int setsPlayed;
   private int server;
   private int serveNumber = 1;
   private int tPhase;
   private int hitter = -1;
   private int bounces;
   private int pointTo = -1;
   private int call;
   private int tieServer;
   private boolean tiebreak;
   private boolean liveBall;
   private boolean served;
   private boolean touched;
   private double tSince;
   private double aimX;
   private double aimZ;
   private double bounceAt;
   private double restUntil;
   private double reactAt;
   private int rallies;
   private int longest;
   private int strokes;
   private static final double REACH = 1.3;
   private int pointStart;

   public MatchSimulation(int kind, long seed) {
      this.kind = kind;
      this.seed = seed;
      if (kind == 0) {
         this.soccerStart();
      } else {
         this.tennisStart();
      }
   }

   private double random() {
      return JourneySimulation.noise(this.seed * 31L + ++this.draws * 977L);
   }

   private double random(double from, double to) {
      return from + (to - from) * this.random();
   }

   private static double clamp(double v, double lo, double hi) {
      return v < lo ? lo : (v > hi ? hi : v);
   }

   private void happen(int what, double x, double z) {
      this.event = what;
      this.eventTime = this.time;
      this.eventX = x;
      this.eventZ = z;
      this.events++;
      this.counts[what]++;
   }

   public double time() {
      return this.time;
   }

   public double energy() {
      return this.energy;
   }

   public int fixture() {
      return this.fixture;
   }

   public int event() {
      return this.event;
   }

   public double eventAge() {
      return this.time - this.eventTime;
   }

   public double eventX() {
      return this.eventX;
   }

   public double eventZ() {
      return this.eventZ;
   }

   public long events() {
      return this.events;
   }

   public void advance(double dt, boolean charging, int batteryPercent) {
      if (dt > 0.0) {
         this.energy = charging ? 1.0 : 0.62 + 0.38 * clamp(batteryPercent, 0.0, 100.0) / 100.0;
         boolean pluggedIn = charging && !this.wasCharging;
         this.wasCharging = charging;
         if (pluggedIn) {
            if (this.kind == 0) {
               this.soccerRest();
            } else {
               this.tennisRest();
            }
         }

         this.carry = this.carry + Math.min(dt, 3600.0);

         while (this.carry >= 0.016666666666666666) {
            this.carry -= 0.016666666666666666;
            this.time += 0.016666666666666666;
            if (this.kind == 0) {
               this.soccerStep(0.016666666666666666);
            } else {
               this.tennisStep(0.016666666666666666);
            }
         }
      }
   }

   private void move(MatchSimulation.Player p, double tx, double tz, double top, double dt) {
      double dx = tx - p.x;
      double dz = tz - p.z;
      double d = Math.hypot(dx, dz);
      double want = d < 0.05 ? 0.0 : Math.min(top, d * 2.4);
      double ux = d < 0.05 ? 0.0 : dx / d * want;
      double uz = d < 0.05 ? 0.0 : dz / d * want;
      double ax = ux - p.vx;
      double az = uz - p.vz;
      double a = Math.hypot(ax, az);
      double most = 16.0 * dt;
      if (a > most) {
         ax *= most / a;
         az *= most / a;
      }

      p.vx += ax;
      p.vz += az;
      p.x = p.x + p.vx * dt;
      p.z = p.z + p.vz * dt;
   }

   private static void face(MatchSimulation.Player p, double tx, double tz, double dt) {
      double want = p.speed() > 0.7 ? Math.toDegrees(Math.atan2(p.vx, p.vz)) : Math.toDegrees(Math.atan2(tx - p.x, tz - p.z));
      double turn = ((want - p.heading) % 360.0 + 540.0) % 360.0 - 180.0;
      p.heading = p.heading + turn * Math.min(1.0, dt * 9.0);
   }

   public int phase() {
      return this.phase;
   }

   public int half() {
      return this.half;
   }

   public int score(int team) {
      return this.score[team];
   }

   public int minute() {
      return (int)Math.min(this.half == 0 ? 45.0 : 90.0, Math.floor(this.clock / 60.0));
   }

   public MatchSimulation.Player owner() {
      return this.owner;
   }

   public MatchSimulation.Player scorer() {
      return this.scorer;
   }

   public int shots() {
      return this.shots;
   }

   public int saves() {
      return this.saves;
   }

   public int side(int team) {
      int home = Math.floorMod(this.fixture, 6);
      return team == 0 ? home : (home + 1 + Math.floorMod(this.fixture / 6, 5)) % 6;
   }

   public int attacks(int team) {
      return (team == 0 ? 1 : -1) * (this.half == 0 ? 1 : -1);
   }

   private void soccerStart() {
      for (int t = 0; t < 2; t++) {
         int n = 0;

         while (n < 11) {
            MatchSimulation.Player p = this.teams[t][n] = new MatchSimulation.Player();
            p.team = t;
            p.n = n++;
         }
      }

      this.referee.team = -1;
      this.lineUp(true);
      this.kickOff(0);
   }

   private void lineUp(boolean place) {
      for (int t = 0; t < 2; t++) {
         for (int n = 0; n < 11; n++) {
            MatchSimulation.Player p = this.teams[t][n];
            int d = this.attacks(t);
            if (place) {
               p.x = FORM[n][0] * 22.0 * 0.85;
               p.z = d * (FORM[n][1] * 34.0 * 0.8 - 4.0);
               p.vx = p.vz = 0.0;
               p.heading = d > 0 ? 0.0 : 180.0;
            }
         }
      }

      if (place) {
         this.referee.x = -4.0;
         this.referee.z = -5.0;
      }
   }

   private void kickOff(int team) {
      this.phase = 0;
      this.phaseSince = this.time;
      this.kicksOff = team;
      this.owner = null;
      this.receiver = null;
      this.taker = null;
      this.shotLive = false;
      this.ballX = 0.0;
      this.ballZ = 0.0;
      this.ballY = 0.22;
      this.ballVx = this.ballVy = this.ballVz = 0.0;
      this.lastTeam = team;
   }

   private void soccerRest() {
      if (this.phase == 1 || this.phase == 2) {
         this.phase = 6;
         this.phaseSince = this.time;
         this.owner = null;
         this.receiver = null;
         this.shotLive = false;
         this.ballVx = this.ballVy = this.ballVz = 0.0;
         this.ballY = 0.22;
         this.ballX = clamp(this.ballX, -21.0, 21.0);
         this.ballZ = clamp(this.ballZ, -33.0, 33.0);
         this.happen(15, this.ballX, this.ballZ);
      }
   }

   private double homeX(MatchSimulation.Player p) {
      return clamp(FORM[p.n][0] * 22.0 * 0.88 + this.ballX * 0.22, -21.0, 21.0);
   }

   private double homeZ(MatchSimulation.Player p) {
      int d = this.attacks(p.team);
      double push = this.owner == null ? (this.lastTeam == p.team ? 3 : -1) : (this.owner.team == p.team ? 7.0 : -3.0);
      return clamp(d * (FORM[p.n][1] * 34.0 * 0.78 + push) + this.ballZ * 0.42, -32.5, 32.5);
   }

   private MatchSimulation.Player nearest(int team, double x, double z, MatchSimulation.Player except, boolean outfield) {
      MatchSimulation.Player best = null;
      double least = 1.0E9;

      for (MatchSimulation.Player p : this.teams[team]) {
         if (p != except && (!outfield || p.n != 0)) {
            double d = Math.hypot(p.x - x, p.z - z);
            if (d < least) {
               least = d;
               best = p;
            }
         }
      }

      return best;
   }

   private double openness(MatchSimulation.Player p) {
      double least = 1.0E9;

      for (MatchSimulation.Player o : this.teams[1 - p.team]) {
         least = Math.min(least, Math.hypot(o.x - p.x, o.z - p.z));
      }

      return least;
   }

   private void kick(MatchSimulation.Player from, double tx, double tz, double pace, double height) {
      double dx = tx - this.ballX;
      double dz = tz - this.ballZ;
      double d = Math.max(0.5, Math.hypot(dx, dz));
      double t = d / pace;
      this.ballVx = dx / t;
      this.ballVz = dz / t;
      this.ballVy = (height - this.ballY + 4.9 * t * t) / t;
      if (height <= 0.3 && d < 17.0 && this.ballY < 0.5) {
         this.ballVy = 0.0;
         this.ballVx *= 1.12;
         this.ballVz *= 1.12;
      }

      this.owner = null;
      this.lastTeam = from.team;
      from.struck = this.time;
      from.lockedUntil = this.time + 0.7;
      this.passId++;
   }

   private void decide(MatchSimulation.Player p) {
      int d = this.attacks(p.team);
      double toGoal = 34.0 - d * p.z;
      double pressure = this.openness(p);
      if (p.n != 0 && !this.mustPass) {
         if (toGoal < 22.0 && Math.abs(p.x) < 15.0 && this.random() < clamp(1.2 - toGoal / 20.0, 0.22, 0.95)) {
            double aim = (this.random() * 2.0 - 1.0) * 3.5500000000000003;
            double high = this.random(0.15, 2.55);
            double pace = this.random(21.0, 26.0);
            this.kick(p, aim, d * 34.6, pace, high);
            this.receiver = null;
            this.shotLive = true;
            this.shots++;
            this.scorer = p;
         } else {
            if (pressure < 3.6 ? this.random() < 0.8 : this.random() < 0.34) {
               MatchSimulation.Player to = this.choose(p, 0.0);
               if (to != null) {
                  double far = Math.hypot(to.x - p.x, to.z - p.z);
                  double lead = far / 15.0;
                  this.kick(p, to.x + to.vx * lead, to.z + to.vz * lead + d * 1.2, 15.5, 0.22);
                  this.receiver = to;
                  return;
               }
            }

            this.think = this.random(0.45, 1.2);
         }
      } else {
         MatchSimulation.Player to = this.choose(p, p.n == 0 ? 18.0 : 0.0);
         if (to == null) {
            to = this.nearest(p.team, p.x, p.z + d * 14, p, true);
         }

         double far = Math.hypot(to.x - p.x, to.z - p.z);
         this.kick(p, to.x + to.vx * 0.5, to.z + to.vz * 0.5 + d * 1.5, far > 17.0 ? 17.0 : 14.5, 0.22);
         this.receiver = to;
         this.mustPass = false;
      }
   }

   private MatchSimulation.Player choose(MatchSimulation.Player p, double atLeast) {
      int d = this.attacks(p.team);
      MatchSimulation.Player best = null;
      double most = -1.0E9;

      for (MatchSimulation.Player t : this.teams[p.team]) {
         if (t != p && t.n != 0) {
            double far = Math.hypot(t.x - p.x, t.z - p.z);
            if (!(far < Math.max(5.0, atLeast)) && !(far > 34.0)) {
               double value = clamp(d * (t.z - p.z), -10.0, 16.0) * 1.1
                  + Math.min(8.0, this.openness(t)) * 1.3
                  - Math.abs(far - 14.0) * 0.35
                  + this.random() * 5.0;

               for (MatchSimulation.Player o : this.teams[1 - p.team]) {
                  double along = ((o.x - p.x) * (t.x - p.x) + (o.z - p.z) * (t.z - p.z)) / (far * far);
                  if (along > 0.1 && along < 0.95 && Math.hypot(p.x + (t.x - p.x) * along - o.x, p.z + (t.z - p.z) * along - o.z) < 1.4) {
                     value -= 9.0;
                  }
               }

               if (value > most) {
                  most = value;
                  best = t;
               }
            }
         }
      }

      return best;
   }

   private void soccerStep(double dt) {
      double pace = this.energy;
      boolean live = this.phase == 1 || this.phase == 2;
      if (live) {
         this.clock += dt * 2700.0 / 300.0;
      }

      if (this.phase == 1 && !this.shotLive && this.clock >= (this.half == 0 ? 2700 : 5400)) {
         this.clock = this.half == 0 ? 2700.0 : 5400.0;
         this.owner = null;
         this.receiver = null;
         this.ballVx = this.ballVy = this.ballVz = 0.0;
         this.ballY = 0.22;
         this.phase = this.half == 0 ? 4 : 5;
         this.phaseSince = this.time;
         this.happen(this.half == 0 ? 3 : 4, 0.0, 0.0);
      }

      double since = this.time - this.phaseSince;
      if (this.phase == 4 && since > 20.0) {
         this.half = 1;
         this.kickOff(1);
      }

      if (this.phase == 5 && since > 16.0) {
         this.fixture++;
         this.half = 0;
         this.clock = 0.0;
         this.score[0] = this.score[1] = 0;
         this.kickOff(0);
      }

      if (this.phase == 3 && since > 7.5) {
         this.kickOff(1 - this.lastScored);
      }

      if (this.phase == 6 && since > 22.0) {
         this.phase = 2;
         this.phaseSince = this.time;
         this.taker = this.nearest(this.lastTeam, this.ballX, this.ballZ, null, true);
      }

      MatchSimulation.Player presser = null;
      MatchSimulation.Player cover = null;
      MatchSimulation.Player loose0 = null;
      MatchSimulation.Player loose1 = null;
      if (this.phase == 1) {
         if (this.owner != null) {
            presser = this.nearest(1 - this.owner.team, this.owner.x, this.owner.z, null, true);
            cover = this.nearest(1 - this.owner.team, this.owner.x, this.owner.z, presser, true);
         } else {
            loose0 = this.receiver != null && this.receiver.team == 0
               ? this.receiver
               : this.nearest(0, this.ballX + this.ballVx * 0.4, this.ballZ + this.ballVz * 0.4, null, false);
            loose1 = this.receiver != null && this.receiver.team == 1
               ? this.receiver
               : this.nearest(1, this.ballX + this.ballVx * 0.4, this.ballZ + this.ballVz * 0.4, null, false);
         }
      }

      boolean ready = true;

      for (int t = 0; t < 2; t++) {
         for (MatchSimulation.Player p : this.teams[t]) {
            int d = this.attacks(t);
            double top = 5.6 * pace;
            double tx;
            double tz;
            if (this.phase == 0) {
               tx = FORM[p.n][0] * 22.0 * 0.85;
               tz = d * (FORM[p.n][1] * 34.0 * 0.8 - 4.0);
               top = 5.0 * pace;
               if (t == this.kicksOff && p.n == 9) {
                  tx = -0.5;
                  tz = -d * 0.7;
               } else if (t == this.kicksOff && p.n == 10) {
                  tx = 2.2;
                  tz = -d * 0.9;
               } else if (t != this.kicksOff && p.n >= 9) {
                  tz = d * -7.5;
               }

               if (Math.hypot(tx - p.x, tz - p.z) > 1.6) {
                  ready = false;
               }
            } else if (this.phase == 4 || this.phase == 6) {
               tx = -22.8 + p.n % 2 * 1.2;
               tz = (t == 0 ? -9 : 9) + (p.n - 5) * 0.95;
               top = 3.4;
            } else if (this.phase == 5) {
               tx = (p.n - 5) * 1.15;
               tz = t == 0 ? -1.3 : 1.3;
               top = 3.2;
            } else if (this.phase == 3) {
               int s = this.attacks(this.lastScored);
               MatchSimulation.Player hero = this.scorer != null && this.scorer.team == this.lastScored ? this.scorer : this.teams[this.lastScored][10];
               double cx = (hero.x >= 0.0 ? 1 : -1) * 19.5;
               double cz = s * 30.5;
               if (p == hero) {
                  tx = cx;
                  tz = cz;
                  top = 7.0 * pace;
               } else if (t == this.lastScored && p.n >= 5) {
                  tx = cx - Math.signum(cx) * (1.2 + (p.n - 5) * 0.9);
                  tz = cz - s * (1.0 + p.n % 3 * 1.1);
                  top = 6.6 * pace;
               } else {
                  tx = FORM[p.n][0] * 22.0 * 0.85;
                  tz = d * (FORM[p.n][1] * 34.0 * 0.8 - 4.0);
                  top = 2.6;
               }
            } else {
               tx = this.homeX(p);
               tz = this.homeZ(p);
               if (p.n == 0) {
                  double line = -d * 32.8;
                  tx = clamp(this.ballX * 0.2, -2.5, 2.5);
                  tz = line;
                  top = 5.0 * pace;
                  if (this.owner == null && this.ballVz * -d > 6.0 && Math.abs(this.ballZ - line) < 34.0) {
                     double t0 = (line - this.ballZ) / this.ballVz;
                     if (t0 > 0.0 && t0 < 2.5) {
                        tx = clamp(this.ballX + this.ballVx * t0, -2.85, 2.85);
                        top = 6.4 * pace;
                     }
                  } else if (this.owner == null && p == (t == 0 ? loose0 : loose1) && Math.hypot(this.ballX - p.x, this.ballZ - p.z) < 9.0) {
                     tx = this.ballX;
                     tz = this.ballZ;
                     top = 6.5 * pace;
                  }
               }

               if (this.phase == 2) {
                  if (p == this.taker) {
                     tx = this.ballX;
                     tz = this.ballZ;
                     top = 6.0 * pace;
                  } else if (Math.hypot(tx - this.ballX, tz - this.ballZ) < 5.0) {
                     double a = Math.atan2(tx - this.ballX, tz - this.ballZ);
                     tx = this.ballX + Math.sin(a) * 5.0;
                     tz = this.ballZ + Math.cos(a) * 5.0;
                  }
               } else if (p == this.owner) {
                  double toGoal = 34.0 - d * p.z;
                  tx = p.x + (toGoal < 26.0 ? -p.x * 0.35 : 0.0) + Math.sin(this.time * 1.3 + p.n) * 2.0;
                  tz = p.z + d * 9;
                  top = (p.n == 0 ? 0.0 : 5.0) * pace;
                  tx = clamp(tx, -20.5, 20.5);
                  tz = clamp(tz, -33.0, 33.0);
               } else if (p == presser) {
                  tx = this.owner.x;
                  tz = this.owner.z;
                  top = 6.2 * pace;
               } else if (p == cover) {
                  int od = this.attacks(p.team);
                  tx = this.owner.x * 0.7;
                  tz = this.owner.z - od * 6;
                  top = 6.0 * pace;
               } else if (this.owner == null && p == (t == 0 ? loose0 : loose1) && p.n != 0) {
                  if (p == this.receiver && Math.hypot(this.ballVx, this.ballVz) > 5.0) {
                     double v = Math.hypot(this.ballVx, this.ballVz);
                     double along = ((p.x - this.ballX) * this.ballVx + (p.z - this.ballZ) * this.ballVz) / v;
                     along = Math.max(along, 0.0);
                     tx = this.ballX + this.ballVx / v * along;
                     tz = this.ballZ + this.ballVz / v * along;
                  } else {
                     tx = this.ballX + this.ballVx * 0.35;
                     tz = this.ballZ + this.ballVz * 0.35;
                  }

                  top = 6.6 * pace;
               }
            }

            this.move(p, tx, tz, top, dt);
            p.x = clamp(p.x, -25.0, 25.0);
            p.z = clamp(p.z, -36.0, 36.0);
            face(p, this.ballX, this.ballZ, dt);
         }
      }

      for (int i = 0; i < 22; i++) {
         for (int j = i + 1; j < 22; j++) {
            MatchSimulation.Player a = this.teams[i / 11][i % 11];
            MatchSimulation.Player b = this.teams[j / 11][j % 11];
            double dx = b.x - a.x;
            double dz = b.z - a.z;
            double d = Math.hypot(dx, dz);
            if (d < 0.8 && d > 1.0E-6) {
               double push = (0.8 - d) * 0.5;
               a.x -= dx / d * push;
               a.z -= dz / d * push;
               b.x += dx / d * push;
               b.z += dz / d * push;
            }
         }
      }

      this.move(
         this.referee, clamp(this.ballX + (this.ballX > 0.0 ? -5 : 5), -20.0, 20.0), clamp(this.ballZ - 5.0, -31.0, 31.0), this.phase == 1 ? 5.2 : 3.0, dt
      );
      face(this.referee, this.ballX, this.ballZ, dt);
      if (this.phase == 0 && (ready && since > 2.5 || since > 20.0)) {
         this.phase = 1;
         this.owner = this.teams[this.kicksOff][9];
         this.mustPass = true;
         this.think = 0.7;
         this.lastTeam = this.kicksOff;
         this.happen(5, 0.0, 0.0);
      }

      if (this.phase == 2 && this.taker != null && Math.hypot(this.taker.x - this.ballX, this.taker.z - this.ballZ) < 0.9 && since > 1.4) {
         this.phase = 1;
         this.owner = this.taker;
         this.taker = null;
         this.mustPass = true;
         this.think = 0.5;
         this.lastTeam = this.owner.team;
      }

      if (this.phase == 1 || this.phase == 3) {
         if (this.owner != null) {
            double a = Math.toRadians(this.owner.heading);
            this.ballX = this.owner.x + Math.sin(a) * 0.55;
            this.ballZ = this.owner.z + Math.cos(a) * 0.55;
            this.ballY = this.owner.n == 0 ? 1.05 : 0.22;
            this.ballVx = this.owner.vx;
            this.ballVz = this.owner.vz;
            this.ballVy = 0.0;
            this.think -= dt;
            if (this.think <= 0.0) {
               this.decide(this.owner);
            }

            if (this.owner != null && this.owner.n != 0) {
               for (MatchSimulation.Player o : this.teams[1 - this.owner.team]) {
                  if (!(o.lockedUntil > this.time) && !(Math.hypot(o.x - this.owner.x, o.z - this.owner.z) > 1.15)) {
                     double chance = this.random();
                     if (chance < 1.5 * dt) {
                        this.owner.lockedUntil = this.time + 1.0;
                        this.owner = o;
                        this.lastTeam = o.team;
                        this.think = this.random(0.4, 0.9);
                        this.mustPass = false;
                        break;
                     }

                     if (chance < 2.1 * dt) {
                        this.owner.lockedUntil = this.time + 0.8;
                        this.lastTeam = o.team;
                        this.owner = null;
                        this.receiver = null;
                        this.ballVx = this.random(-6.0, 6.0);
                        this.ballVz = this.random(-6.0, 6.0);
                        break;
                     }
                  }
               }
            }
         } else {
            this.ballX = this.ballX + this.ballVx * dt;
            this.ballZ = this.ballZ + this.ballVz * dt;
            this.ballY = this.ballY + this.ballVy * dt;
            if (this.ballY > 0.22 || this.ballVy > 0.0) {
               this.ballVy -= 9.8 * dt;
            }

            if (this.ballY <= 0.22) {
               this.ballY = 0.22;
               if (this.ballVy < -1.5) {
                  this.ballVy = -this.ballVy * 0.5;
                  this.ballVx *= 0.8;
                  this.ballVz *= 0.8;
               } else {
                  this.ballVy = 0.0;
               }

               double slow = Math.max(0.0, 1.0 - 1.0 * dt);
               this.ballVx *= slow;
               this.ballVz *= slow;
            }

            if (this.phase == 3) {
               int s = this.ballZ > 0.0 ? 1 : -1;
               if (Math.abs(this.ballZ) > 35.3) {
                  this.ballZ = s * 35.3;
                  this.ballVz = 0.0;
                  this.ballVx *= 0.5;
               }

               this.ballX = clamp(this.ballX, -2.25, 2.25);
            } else if (Math.abs(this.ballZ) > 34.0) {
               int end = this.ballZ > 0.0 ? 1 : -1;
               int attacking = this.attacks(0) == end ? 0 : 1;
               if (Math.abs(this.ballX) < 2.45 && this.ballY < 1.95) {
                  this.score[attacking]++;
                  this.lastScored = attacking;
                  if (this.scorer == null || this.scorer.team != attacking) {
                     this.scorer = this.teams[attacking][10];
                  }

                  this.phase = 3;
                  this.phaseSince = this.time;
                  this.shotLive = false;
                  this.receiver = null;
                  this.happen(1, this.ballX, this.ballZ);
               } else {
                  this.shotLive = false;
                  this.receiver = null;
                  this.ballVx = this.ballVy = this.ballVz = 0.0;
                  this.ballY = 0.22;
                  this.ballX = this.ballX >= 0.0 ? 3.0 : -3.0;
                  this.ballZ = end * 28.5;
                  this.phase = 2;
                  this.phaseSince = this.time;
                  this.taker = this.teams[1 - attacking][0];
                  this.lastTeam = 1 - attacking;
               }
            } else if (Math.abs(this.ballX) > 22.0) {
               this.shotLive = false;
               this.receiver = null;
               this.ballVx = this.ballVy = this.ballVz = 0.0;
               this.ballY = 0.22;
               this.ballX = this.ballX > 0.0 ? 22.0 : -22.0;
               this.ballZ = clamp(this.ballZ, -33.0, 33.0);
               this.phase = 2;
               this.phaseSince = this.time;
               this.lastTeam = 1 - this.lastTeam;
               this.taker = this.nearest(this.lastTeam, this.ballX, this.ballZ, null, true);
            } else {
               double fast = Math.hypot(this.ballVx, this.ballVz);

               for (int t = 0; t < 2 && this.owner == null; t++) {
                  MatchSimulation.Player[] var43 = this.teams[t];
                  int var46 = var43.length;
                  int var48 = 0;

                  while (var48 < var46) {
                     MatchSimulation.Player p;
                     label581: {
                        p = var43[var48];
                        if (!(p.lockedUntil > this.time)) {
                           double d = Math.hypot(p.x - this.ballX, p.z - this.ballZ);
                           if (p.n == 0) {
                              if (!(d > 1.35) && !(this.ballY > 2.45)) {
                                 if (this.shotLive && this.attacks(t) * this.ballVz < 0.0) {
                                    if (p.tried != this.passId) {
                                       p.tried = this.passId;
                                       double far = Math.abs(this.ballZ - (this.scorer == null ? this.ballZ : this.scorer.z));
                                       if (!(this.random() > (far < 14.0 ? 0.5 : 0.72))) {
                                          this.saves++;
                                          this.shotLive = false;
                                          this.happen(2, this.ballX, this.ballZ);
                                          if (this.random() < 0.6) {
                                             this.owner = p;
                                             this.lastTeam = t;
                                             this.think = 1.3;
                                             this.receiver = null;
                                             break;
                                          }

                                          p.lockedUntil = this.time + 0.6;
                                          this.lastTeam = t;
                                          this.ballVz = -this.ballVz * 0.3;
                                          this.ballVx = this.random(-7.0, 7.0);
                                          this.ballVy = this.random(1.0, 4.0);
                                       }
                                    }
                                 } else if (!(fast > 15.0) || p.team == this.lastTeam) {
                                    this.owner = p;
                                    this.lastTeam = t;
                                    this.think = 1.2;
                                    this.receiver = null;
                                    this.shotLive = false;
                                    break;
                                 }
                              }
                           } else if (!(d > 0.95) && !(this.ballY > 1.7)) {
                              if (!(fast > 9.0) || p == this.receiver) {
                                 break label581;
                              }

                              if (p.team != this.lastTeam && p.tried != this.passId) {
                                 p.tried = this.passId;
                                 if (!(this.random() > (this.shotLive ? 0.12 : 0.3))) {
                                    break label581;
                                 }
                              }
                           }
                        }

                        var48++;
                        continue;
                     }

                     this.owner = p;
                     this.lastTeam = t;
                     this.receiver = null;
                     this.shotLive = false;
                     this.think = this.random(0.35, 0.85);
                     break;
                  }
               }
            }
         }
      }
   }

   public int tennisPhase() {
      return this.tPhase;
   }

   public int end(int player) {
      return this.end[player];
   }

   public int server() {
      return this.server;
   }

   public int points(int player) {
      return this.points[player];
   }

   public int games(int player) {
      return this.games[player];
   }

   public int sets(int player) {
      return this.sets[player];
   }

   public int setsPlayed() {
      return this.setsPlayed;
   }

   public int played(int set, int player) {
      return this.played[set][player];
   }

   public boolean tiebreak() {
      return this.tiebreak;
   }

   public int serveNumber() {
      return this.serveNumber;
   }

   public int name(int player) {
      return Math.floorMod(this.fixture * 2 + player, NAMES.length);
   }

   public int hitter() {
      return this.hitter;
   }

   public int strokes() {
      return this.strokes;
   }

   public int longestRally() {
      return this.longest;
   }

   public String pointText(int player) {
      if (this.tiebreak) {
         return Integer.toString(this.points[player]);
      } else {
         int mine = this.points[player];
         int theirs = this.points[1 - player];
         if (mine >= 3 && theirs >= 3) {
            return mine > theirs ? "AD" : "40";
         } else {
            return mine == 0 ? "0" : (mine == 1 ? "15" : (mine == 2 ? "30" : "40"));
         }
      }
   }

   private void tennisStart() {
      for (int i = 0; i < 2; i++) {
         this.players[i].team = i;
         this.players[i].x = i == 0 ? 1.3 : -1.3;
         this.players[i].z = this.end[i] * 12.685;
         this.players[i].heading = this.end[i] < 0 ? 0.0 : 180.0;
      }

      this.ready(1);
   }

   private void tennisRest() {
      if (this.tPhase != 5 && this.tPhase != 6 && this.tPhase != 4) {
         this.tPhase = 5;
         this.tSince = this.time;
         this.restUntil = this.time + 22.0;
         this.liveBall = false;
         this.ballVx = this.ballVy = this.ballVz = 0.0;
         this.hitter = -1;
         this.happen(15, 0.0, 0.0);
      }
   }

   private int servingSide() {
      int total = this.points[0] + this.points[1];
      int right = this.end[this.server];
      return total % 2 == 0 ? right : -right;
   }

   private void ready(int number) {
      this.tPhase = 0;
      this.tSince = this.time;
      this.serveNumber = number;
      this.liveBall = false;
      this.bounces = 0;
      this.hitter = -1;
      this.pointTo = -1;
      this.served = false;
      this.touched = false;
      this.ballVx = this.ballVy = this.ballVz = 0.0;
      this.pointStart = this.strokes;
   }

   private double serverX() {
      return this.servingSide() * 1.25;
   }

   private void strike(int by, double tx, double tz, double pace, boolean intoNet) {
      double dx = tx - this.ballX;
      double dz = tz - this.ballZ;
      double d = Math.max(1.0, Math.hypot(dx, dz));
      double t = d / pace;

      for (int tries = 0; tries < 40; tries++) {
         double vy = (0.0 - this.ballY + 4.9 * t * t) / t;
         double vz = dz / t;
         double tn = Math.abs(vz) < 1.0E-6 ? 0.0 : -this.ballZ / vz;
         double atNet = this.ballY + vy * tn - 4.9 * tn * tn;
         if (tn <= 0.0 || tn >= t || atNet > 1.23) {
            break;
         }

         t *= 1.05;
      }

      this.ballVx = dx / t;
      this.ballVz = dz / t;
      this.ballVy = (0.0 - this.ballY + 4.9 * t * t) / t;
      if (intoNet) {
         double tn = Math.max(0.05, -this.ballZ / this.ballVz);
         this.ballVy = (0.475 - this.ballY + 4.9 * tn * tn) / tn;
      }

      this.hitter = by;
      this.bounces = 0;
      this.liveBall = true;
      this.players[by].struck = this.time;
      this.strokes++;
      this.reactAt = this.time + (this.served && !this.touched ? 0.38 : 0.3);
      double x = this.ballX;
      double y = this.ballY;
      double z = this.ballZ;
      double vx = this.ballVx;
      double vy = this.ballVy;
      double vz = this.ballVz;
      double after = -1.0;

      for (int n = 0; n < 600; n++) {
         x += vx * 0.016666666666666666;
         y += vy * 0.016666666666666666;
         z += vz * 0.016666666666666666;
         vy -= 0.16333333333333333;
         if (y <= 0.035 && vy < 0.0) {
            if (after >= 0.0) {
               break;
            }

            y = 0.035;
            vy = -vy * 0.72;
            vx *= 0.68;
            vz *= 0.68;
            after = 0.0;
         }

         if (after >= 0.0 && (after += 0.016666666666666666) >= 0.4) {
            break;
         }
      }

      this.aimX = x;
      this.aimZ = z;
   }

   private void pointOver(int winner, int what, double x, double z) {
      if (this.tPhase == 2) {
         this.liveBall = false;
         this.pointTo = winner;
         this.tPhase = 3;
         this.tSince = this.time;
         this.call = what;
         if (what != 0) {
            this.happen(what, x, z);
         }
      }
   }

   private void award(int w) {
      this.rallies++;
      this.points[w]++;
      boolean game;
      if (this.tiebreak) {
         game = this.points[w] >= 7 && this.points[w] - this.points[1 - w] >= 2;
         if (!game && (this.points[0] + this.points[1]) % 2 == 1) {
            this.server = 1 - this.server;
         }
      } else {
         game = this.points[w] >= 4 && this.points[w] - this.points[1 - w] >= 2;
      }

      if (!game) {
         if (!this.tiebreak && this.points[0] >= 3 && this.points[0] == this.points[1]) {
            this.happen(11, -7.4, 0.0);
         } else if (!this.tiebreak && this.points[0] >= 3 && this.points[1] >= 3) {
            this.happen(12, -7.4, 0.0);
         }

         this.ready(1);
      } else {
         this.games[w]++;
         this.points[0] = this.points[1] = 0;
         if (this.tiebreak) {
            this.server = 1 - this.tieServer;
         } else {
            this.server = 1 - this.server;
         }

         boolean set = this.tiebreak || this.games[w] >= 6 && this.games[w] - this.games[1 - w] >= 2;
         this.tiebreak = false;
         int total = this.games[0] + this.games[1];
         if (set) {
            this.played[this.setsPlayed][0] = this.games[0];
            this.played[this.setsPlayed][1] = this.games[1];
            this.setsPlayed++;
            this.sets[w]++;
            this.games[0] = this.games[1] = 0;
            if (this.sets[w] == 2) {
               this.tPhase = 6;
               this.tSince = this.time;
               this.happen(14, 0.0, 0.0);
               return;
            }

            this.happen(13, -7.4, 0.0);
         } else {
            this.happen(10, -7.4, 0.0);
            if (this.games[0] == 6 && this.games[1] == 6) {
               this.tiebreak = true;
               this.tieServer = this.server;
            }
         }

         if (total % 2 == 1) {
            this.tPhase = 4;
            this.tSince = this.time;
         } else {
            this.ready(1);
         }
      }
   }

   private void go(MatchSimulation.Player p, double tx, double tz, double top, double dt) {
      if (p.z * tz < 0.0 && Math.abs(p.z) > 0.05) {
         if (p.x > -9.1) {
            tx = -9.5;
            tz = Math.signum(p.z) * 1.0;
         } else {
            tx = -9.5;
            tz = Math.signum(tz) * 1.0;
         }
      }

      this.move(p, tx, tz, top, dt);
   }

   private void tennisStep(double dt) {
      double since = this.time - this.tSince;
      double run = 5.6 * this.energy;
      MatchSimulation.Player s = this.players[this.server];
      MatchSimulation.Player r = this.players[1 - this.server];
      if (this.tPhase == 0) {
         double sx = this.serverX();
         double sz = this.end[this.server] * 12.435;
         double rx = -sx * 2.6;
         double rz = this.end[1 - this.server] * 12.885;
         this.go(s, sx, sz, 3.6, dt);
         this.go(r, rx, rz, 3.6, dt);
         face(s, 0.0, 0.0, dt);
         face(r, 0.0, 0.0, dt);
         boolean there = Math.hypot(s.x - sx, s.z - sz) < 0.5 && Math.hypot(r.x - rx, r.z - rz) < 0.8;
         this.ballX = s.x + this.end[this.server] * 0.35;
         this.ballZ = s.z - this.end[this.server] * 0.45;
         this.ballY = 0.12 + Math.abs(Math.sin(since * 5.2)) * 0.85;
         if (there && since > (this.serveNumber == 1 ? 3.0 : 1.8) || since > 16.0) {
            if (!there) {
               s.x = sx;
               s.z = sz;
               r.x = rx;
               r.z = rz;
               s.vx = s.vz = r.vx = r.vz = 0.0;
            }

            this.tPhase = 1;
            this.tSince = this.time;
         }
      } else if (this.tPhase == 1) {
         this.ballX = s.x + this.end[this.server] * 0.2;
         this.ballZ = s.z - this.end[this.server] * 0.45;
         this.ballY = 1.3 + 5.2 * since - 4.1 * since * since;
         face(s, 0.0, 0.0, dt);
         face(r, s.x, s.z, dt);
         if (since >= 0.85) {
            int box = -this.servingSide();
            boolean fault = this.random() < (this.serveNumber == 1 ? 0.27 : 0.06) + (1.0 - this.energy) * 0.1;
            boolean intoNet = fault && this.random() < 0.5;
            boolean line = this.random() < 0.4;
            double tx = box * (line ? (this.random() < 0.5 ? this.random(0.15, 0.6) : this.random(3.3150000000000004, 3.865)) : this.random(0.6, 3.615));
            double tz = -this.end[this.server] * this.random(3.4, 5.95);
            if (fault && !intoNet) {
               tz = -this.end[this.server] * (6.4 + this.random(0.25, 1.3));
            }

            this.tPhase = 2;
            this.tSince = this.time;
            this.served = true;
            this.touched = false;
            s.side = 1;
            this.strike(this.server, tx, tz, this.serveNumber == 1 ? this.random(24.0, 27.5) : this.random(19.0, 21.5), intoNet);
            if (line && this.serveNumber == 1) {
               this.reactAt += 0.24;
            }
         }
      } else if (this.tPhase == 4) {
         for (int i = 0; i < 2; i++) {
            this.go(this.players[i], -8.3, this.end[i] * 2.8, 3.2, dt);
            face(this.players[i], 0.0, this.end[i] * 2.8, dt);
         }

         this.ballY = 0.035;
         this.ballVx = this.ballVy = this.ballVz = 0.0;
         if (since > 11.0) {
            this.end[0] = -this.end[0];
            this.end[1] = -this.end[1];
            this.ready(1);
         }
      } else if (this.tPhase == 5) {
         for (int i = 0; i < 2; i++) {
            this.go(this.players[i], -8.3, this.end[i] * 2.8, 3.2, dt);
            face(this.players[i], 0.0, this.end[i] * 2.8, dt);
         }

         this.ballY = Math.max(0.035, this.ballY - dt);
         if (this.time >= this.restUntil) {
            this.ready(1);
         }
      } else if (this.tPhase == 6) {
         for (int i = 0; i < 2; i++) {
            this.go(this.players[i], 0.0, this.end[i] * 0.75, 3.2, dt);
            face(this.players[i], 0.0, 0.0, dt);
         }

         this.ballY = 0.035;
         if (since > 13.0) {
            this.fixture++;
            this.sets[0] = this.sets[1] = this.games[0] = this.games[1] = this.points[0] = this.points[1] = 0;
            this.setsPlayed = 0;
            this.tiebreak = false;

            for (int[] each : this.played) {
               each[0] = each[1] = 0;
            }

            this.server = this.fixture % 2;
            this.ready(1);
         }
      } else {
         double before = this.ballZ;
         this.ballX = this.ballX + this.ballVx * dt;
         this.ballY = this.ballY + this.ballVy * dt;
         this.ballZ = this.ballZ + this.ballVz * dt;
         this.ballVy -= 9.8 * dt;
         if (before * this.ballZ < 0.0 && Math.abs(this.ballX) < 6.4 && this.ballY < 0.95) {
            this.ballZ = before;
            this.ballVz = -this.ballVz * 0.1;
            this.ballVx *= 0.3;
            this.ballVy = Math.min(this.ballVy, 0.0);
            if (this.liveBall) {
               boolean serve = this.served && !this.touched;
               this.pointOver(serve ? -2 : 1 - this.hitter, serve ? 7 : 8, this.ballX, 0.0);
            }
         }

         if (this.ballY <= 0.035 && this.ballVy < 0.0) {
            this.ballY = 0.035;
            this.bounces++;
            if (Math.abs(this.ballVy) < 1.2) {
               this.ballVy = 0.0;
               double slow = Math.max(0.0, 1.0 - 2.2 * dt);
               this.ballVx *= slow;
               this.ballVz *= slow;
            } else {
               this.ballVy = -this.ballVy * 0.72;
               this.ballVx *= 0.68;
               this.ballVz *= 0.68;
            }

            if (this.liveBall && this.bounces == 1) {
               this.bounceAt = this.time;
               boolean serve = this.served && !this.touched;
               boolean far = this.ballZ * this.end[this.hitter] < 0.0;
               boolean in = far && Math.abs(this.ballX) <= 4.155 && Math.abs(this.ballZ) <= (serve ? 6.4 : 11.885) + 0.04;
               if (serve && in) {
                  in = this.ballX * -this.servingSide() >= -0.04;
               }

               if (!in) {
                  this.pointOver(serve ? -2 : 1 - this.hitter, serve ? 7 : 6, this.ballX, this.ballZ);
               }
            } else if (this.liveBall && this.bounces == 2) {
               this.pointOver(this.hitter, this.served && !this.touched ? 9 : 16, this.ballX, this.ballZ);
            }
         }

         this.ballX = clamp(this.ballX, -17.0, 17.0);
         this.ballZ = clamp(this.ballZ, -20.0, 20.0);
         if (Math.abs(this.ballX) >= 17.0 || Math.abs(this.ballZ) >= 20.0) {
            this.ballVx = 0.0;
            this.ballVz = 0.0;
         }

         for (int i = 0; i < 2; i++) {
            MatchSimulation.Player p = this.players[i];
            if (this.tPhase == 2 && this.liveBall && i != this.hitter) {
               if (this.time >= this.reactAt) {
                  this.go(
                     p,
                     this.aimX,
                     clamp(
                        this.aimZ + this.end[i] * 0.35,
                        Math.min(this.end[i] * 0.8, (double)(this.end[i] * 19)),
                        Math.max(this.end[i] * 0.8, (double)(this.end[i] * 19))
                     ),
                     run,
                     dt
                  );
               } else {
                  this.go(p, p.x, p.z, 1.0, dt);
               }

               double d = Math.hypot(p.x - this.ballX, p.z - this.ballZ);
               if (this.bounces == 1 && this.time - this.bounceAt >= 0.3 && d < 1.3 && this.ballY < 2.3 && this.ballZ * this.end[i] > 0.0) {
                  MatchSimulation.Player other = this.players[1 - i];
                  double stretch = clamp(d / 1.3, 0.0, 1.0);
                  double miss = 0.04 + 0.17 * stretch * stretch + (1.0 - this.energy) * 0.12;
                  boolean error = this.random() < miss;
                  boolean intoNetx = error && this.random() < 0.5;
                  double txx = (this.random() < 0.68 ? -Math.signum(other.x == 0.0 ? this.random() - 0.5 : other.x) : Math.signum(this.random() - 0.5))
                     * this.random(1.7, 3.8150000000000004);
                  double tzx = -this.end[i] * this.random(7.2, 11.084999999999999);
                  if (error && !intoNetx) {
                     if (this.random() < 0.5) {
                        tzx = -this.end[i] * (11.885 + this.random(0.25, 1.6));
                     } else {
                        txx = Math.signum(txx) * (4.115 + this.random(0.2, 1.2));
                     }
                  }

                  p.side = this.ballX - p.x >= 0.0 == this.end[i] > 0 ? 1 : -1;
                  this.ballY = Math.max(this.ballY, 0.45);
                  this.touched = true;
                  this.strike(i, txx, tzx, this.random(19.0, 23.5) * (0.86 + 0.14 * this.energy), intoNetx);
               }
            } else if (this.tPhase == 2) {
               this.go(p, clamp(p.x * 0.35, -1.5, 1.5), this.end[i] * 12.584999999999999, run * 0.6, dt);
            } else {
               this.go(p, p.x, p.z, 1.0, dt);
            }

            p.x = clamp(p.x, -10.0, 9.0);
            if (this.end[i] < 0) {
               p.z = Math.min(p.z, -0.6);
            } else {
               p.z = Math.max(p.z, 0.6);
            }

            face(p, this.ballX, this.ballZ, dt);
         }

         if (this.tPhase == 2 && this.liveBall) {
            this.longest = Math.max(this.longest, this.strokesThisPoint());
         }

         if (this.tPhase == 3 && since > 1.9) {
            if (this.pointTo == -2) {
               if (this.serveNumber == 1) {
                  this.ready(2);
               } else {
                  this.award(1 - this.server);
               }
            } else {
               this.award(this.pointTo);
            }
         }
      }
   }

   private int strokesThisPoint() {
      return this.strokes - this.pointStart;
   }

   public String status() {
      if (this.kind == 0) {
         return SIDES[this.side(0)]
            + " "
            + this.score[0]
            + " : "
            + this.score[1]
            + " "
            + SIDES[this.side(1)]
            + " · "
            + (this.phase == 4 ? "half time" : (this.phase == 5 ? "full time" : this.minute() + "'"));
      } else {
         StringBuilder b = new StringBuilder();

         for (int i = 0; i < 2; i++) {
            if (i > 0) {
               b.append(" · ");
            }

            b.append(NAMES[this.name(i)]);

            for (int k = 0; k < this.setsPlayed; k++) {
               b.append(' ').append(this.played[k][i]);
            }

            b.append(' ').append(this.games[i]).append(" (").append(this.pointText(i)).append(')');
         }

         return b.toString();
      }
   }

   public String toJson() {
      StringBuilder b = new StringBuilder("{\"mKind\":")
         .append(this.kind)
         .append(",\"mTime\":")
         .append(this.time)
         .append(",\"mFixture\":")
         .append(this.fixture)
         .append(",\"mDraws\":")
         .append(this.draws);
      if (this.kind == 0) {
         b.append(",\"mA\":")
            .append(this.score[0])
            .append(",\"mB\":")
            .append(this.score[1])
            .append(",\"mClock\":")
            .append(this.clock)
            .append(",\"mHalf\":")
            .append(this.half);
      } else {
         b.append(",\"mServer\":")
            .append(this.server)
            .append(",\"mEnd\":")
            .append(this.end[0])
            .append(",\"mTie\":")
            .append(this.tiebreak ? 1 : 0)
            .append(",\"mTieServer\":")
            .append(this.tieServer)
            .append(",\"mSetsPlayed\":")
            .append(this.setsPlayed);

         for (int i = 0; i < 2; i++) {
            b.append(",\"mPoints")
               .append(i)
               .append("\":")
               .append(this.points[i])
               .append(",\"mGames")
               .append(i)
               .append("\":")
               .append(this.games[i])
               .append(",\"mSets")
               .append(i)
               .append("\":")
               .append(this.sets[i]);

            for (int k = 0; k < 3; k++) {
               b.append(",\"mPlayed").append(k).append(i).append("\":").append(this.played[k][i]);
            }
         }
      }

      return b.append('}').toString();
   }

   public boolean restore(String json) {
      if (json != null && (int)JourneySimulation.number(json, "mKind", -1.0) == this.kind) {
         double t = JourneySimulation.number(json, "mTime", -1.0);
         double f = JourneySimulation.number(json, "mFixture", -1.0);
         if (!(t >= 0.0) || !(f >= 0.0) || f > 1.0E9) {
            return false;
         } else if (this.kind == 0) {
            int a = (int)JourneySimulation.number(json, "mA", -1.0);
            int b = (int)JourneySimulation.number(json, "mB", -1.0);
            int h = (int)JourneySimulation.number(json, "mHalf", -1.0);
            double c = JourneySimulation.number(json, "mClock", -1.0);
            if (a >= 0 && b >= 0 && a <= 99 && b <= 99 && h >= 0 && h <= 1 && c >= 0.0 && !(c > 5400.0)) {
               this.time = t;
               this.fixture = (int)f;
               this.draws = (long)Math.max(0.0, JourneySimulation.number(json, "mDraws", 0.0));
               this.score[0] = a;
               this.score[1] = b;
               this.half = h;
               this.clock = clamp(c, h == 0 ? 0.0 : 2700.0, h == 0 ? 2700.0 : 5400.0);
               this.lineUp(true);
               this.kickOff(h);
               return true;
            } else {
               return false;
            }
         } else {
            int sv = (int)JourneySimulation.number(json, "mServer", -1.0);
            int e = (int)JourneySimulation.number(json, "mEnd", 0.0);
            int sp = (int)JourneySimulation.number(json, "mSetsPlayed", -1.0);
            if (sv >= 0 && sv <= 1 && (e == 1 || e == -1) && sp >= 0 && sp <= 2) {
               int[] p = new int[2];
               int[] g = new int[2];
               int[] s = new int[2];
               int[][] was = new int[3][2];

               for (int i = 0; i < 2; i++) {
                  p[i] = (int)JourneySimulation.number(json, "mPoints" + i, -1.0);
                  g[i] = (int)JourneySimulation.number(json, "mGames" + i, -1.0);
                  s[i] = (int)JourneySimulation.number(json, "mSets" + i, -1.0);
                  if (p[i] < 0 || p[i] > 200 || g[i] < 0 || g[i] > 7 || s[i] < 0 || s[i] > 1) {
                     return false;
                  }

                  for (int k = 0; k < 3; k++) {
                     was[k][i] = (int)JourneySimulation.number(json, "mPlayed" + k + i, 0.0);
                     if (was[k][i] < 0 || was[k][i] > 7) {
                        return false;
                     }
                  }
               }

               if (s[0] + s[1] != sp) {
                  return false;
               } else {
                  this.time = t;
                  this.fixture = (int)f;
                  this.draws = (long)Math.max(0.0, JourneySimulation.number(json, "mDraws", 0.0));
                  this.server = sv;
                  this.end[0] = e;
                  this.end[1] = -e;
                  this.setsPlayed = sp;
                  this.tiebreak = JourneySimulation.number(json, "mTie", 0.0) == 1.0;
                  this.tieServer = (int)clamp(JourneySimulation.number(json, "mTieServer", 0.0), 0.0, 1.0);

                  for (int i = 0; i < 2; i++) {
                     this.points[i] = p[i];
                     this.games[i] = g[i];
                     this.sets[i] = s[i];

                     for (int kx = 0; kx < 3; kx++) {
                        this.played[kx][i] = was[kx][i];
                     }
                  }

                  for (int i = 0; i < 2; i++) {
                     this.players[i].x = i == 0 ? 1.3 : -1.3;
                     this.players[i].z = this.end[i] * 12.685;
                     this.players[i].vx = this.players[i].vz = 0.0;
                  }

                  this.ready(1);
                  return true;
               }
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   public static final class Player {
      public double x;
      public double z;
      public double vx;
      public double vz;
      public double heading;
      public int team;
      public int n;
      public double struck = -100.0;
      public int side = 1;
      double lockedUntil;
      long tried;

      public double speed() {
         return Math.hypot(this.vx, this.vz);
      }
   }
}
