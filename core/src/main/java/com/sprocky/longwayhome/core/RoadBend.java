package com.sprocky.longwayhome.core;

import com.badlogic.gdx.math.Vector3;
import java.util.List;
import java.util.Objects;

public final class RoadBend {
   public static final int KNOTS = 44;
   public static final float FIRST = -320.0F;
   public static final float SPACING = 20.0F;
   public static final float DECK = 12.2F;
   public final float[] knots = new float[176];
   public float carZ;
   public float first = -320.0F;
   public final float[] ramp = new float[]{0.0F, 1.0F, 0.0F, DECK};
   public boolean straight = true;
   public boolean horizontallyStraight = true;
   float turned;
   private double lastPosition = Double.NaN;
   private double worldPosition;
   private boolean packBacked;
   private boolean hasV2Elevation;
   private BendTable.ElevationProfile v2Profile;
   private final BendTable proceduralTable = new BendTable();
   private JourneySimulation cachedSimulation;
   private ChapterPlan cachedPlan;
   private String cachedProfileId;
   private int cachedFirstChunkId = Integer.MIN_VALUE;
   private long cachedFirstChunkSeed = Long.MIN_VALUE;
   private int tableBuildCount;
   private int proceduralCursor;
   private List<JourneySimulation.Chunk> proceduralWindow;
   private JourneySimulation simulation;
   public static final String GLSL = "uniform vec4 u_journeyBend[KNOTS];\nuniform vec3 u_journeyBendFrame; // the car's z, the first knot's distance from it, knots per unit\nuniform vec4 u_journeyRamp;      // a ramp's stretch: start z, length, height, legacy deck half-width\n// The centreline's place (x, y) and heading (z) a distance s on from a knot: an arc of\n// the knot's own curvature, exactly, with the change in curvature added to third order.\nvec3 journeyTrace(vec4 k, float kd, float s) {\n    float sn = sin(k.z), cs = cos(k.z), a = k.w * s;\n    float along = abs(a) < 0.02 ? s * (1.0 - a * a / 6.0) : sin(a) / k.w;\n    float across = abs(a) < 0.02 ? 0.5 * s * a : (1.0 - cos(a)) / k.w;\n    return vec3(k.xy + along * vec2(sn, cs) + (across + kd * s * s * s / 6.0) * vec2(cs, -sn), k.z + a + 0.5 * kd * s * s);\n}\nvec3 journeyBend(vec3 p, out vec2 turn) {\n    float d = p.z - u_journeyBendFrame.x;\n    float f = clamp(floor((d - u_journeyBendFrame.y) * u_journeyBendFrame.z), 0.0, LAST);\n    vec4 k = u_journeyBend[int(f)], q = u_journeyBend[int(f) + 1];\n    float kd = (q.w - k.w) * u_journeyBendFrame.z;\n    float s = d - u_journeyBendFrame.y - f / u_journeyBendFrame.z, t = clamp(s * u_journeyBendFrame.z, 0.0, 1.0);\n    // Traced on from the knot behind and back from the knot ahead, and the two blended,\n    // so that the tracing meets itself exactly at every knot.\n    vec3 c = mix(journeyTrace(k, kd, s), journeyTrace(q, kd, s - 1.0 / u_journeyBendFrame.z), t);\n    // Nothing is carried past the middle of a tight turn, where it would come out inside out.\n    float bendHere = mix(k.w, q.w, t), reach = 0.985 / max(abs(bendHere), 0.00001);\n    float x = bendHere > 0.0 ? min(p.x, reach) : max(p.x, -reach);\n    // A ramp lifts the road and what stands on it; what is rooted below ground is stretched.\n    float deck = u_journeyRamp.w > 0.0 ? u_journeyRamp.w : DECK;\n    float u = (p.z - u_journeyRamp.x) / u_journeyRamp.y;\n    float up = clamp((u - 0.08) / 0.34, 0.0, 1.0), down = clamp((0.92 - u) / 0.34, 0.0, 1.0);\n    float lift = u_journeyRamp.z * up * up * (3.0 - 2.0 * up) * down * down * (3.0 - 2.0 * down) * step(abs(p.x), deck) * smoothstep(-6.0, -1.2, p.y);\n    turn = vec2(sin(c.z), cos(c.z));\n    return vec3(c.x + x * turn.y, p.y + lift, u_journeyBendFrame.x + c.y - x * turn.x);\n}\n"
      .replace("KNOTS", Integer.toString(KNOTS))
      .replace("LAST", "42.0")
      .replace("DECK", Float.toString(DECK));
   private final float[] traced = new float[3];
   private final float[] other = new float[3];
   private final float[] coordScratch = new float[3];
   private float bendHere;

   private double sampleProceduralCurvature(double s) {
      if (s < 0.0 || this.proceduralWindow == null || this.proceduralWindow.isEmpty()) {
         return 0.0;
      }
      int size = this.proceduralWindow.size();
      while (this.proceduralCursor > 0 && this.proceduralWindow.get(this.proceduralCursor).start > s) {
         this.proceduralCursor--;
      }
      while (this.proceduralCursor < size - 1 && this.proceduralWindow.get(this.proceduralCursor).end() <= s) {
         this.proceduralCursor++;
      }
      JourneySimulation.Chunk c = this.proceduralWindow.get(this.proceduralCursor);
      return !(s < c.start) && !(s > c.end()) ? this.simulation.curvature(c, s) : 0.0;
   }

   public int tableBuildCount() {
      return this.tableBuildCount;
   }

   public void setLegacyRamp(float startZ, float length, float height, float deckHalfWidth) {
      this.ramp[0] = startZ;
      this.ramp[1] = Math.max(1.0E-3F, length);
      this.ramp[2] = height;
      this.ramp[3] = deckHalfWidth > 0.0F ? deckHalfWidth : DECK;
      this.straight = this.horizontallyStraight && this.ramp[2] == 0.0F && !this.hasV2Elevation;
   }

   public void set(JourneySimulation simulation, float carZ) {
      this.simulation = simulation;
      this.carZ = carZ;
      double position = simulation.position();
      this.worldPosition = position;

      // Always reset all four components of u_journeyRamp on every update, including .w (deck half-width).
      this.ramp[0] = 0.0F;
      this.ramp[1] = 1.0F;
      this.ramp[2] = 0.0F;
      this.ramp[3] = DECK;

      double base = Math.floor((position + FIRST) / SPACING) * SPACING;
      this.first = (float)(base - position);
      double minNeed = position + this.first;
      double maxNeed = minNeed + (KNOTS - 1) * SPACING;

      ChapterPlan plan = simulation.chapterPlan();
      this.packBacked = simulation.isPackBacked() && plan instanceof PackChapterPlan;

      final BendTable activeTable;
      if (this.packBacked) {
         PackChapterPlan packPlan = (PackChapterPlan)plan;
         activeTable = packPlan.bendTable();
         this.v2Profile = packPlan.elevationProfile();
         this.hasV2Elevation = this.v2Profile.hasNonZeroElevation(minNeed, maxNeed);
         // Multi-span Schema v2 elevations are baked into vertices and sampled via v2Profile; keep legacy ramp off.
      } else {
         this.v2Profile = null;
         this.hasV2Elevation = false;
         List<JourneySimulation.Chunk> near = simulation.chunksNear(380.0, 600.0);
         for (int i = 0; i < near.size(); i++) {
            JourneySimulation.Chunk c = near.get(i);
            if (simulation.interchange(c) == 1) {
               this.ramp[0] = (float)(c.start - position) + carZ;
               this.ramp[1] = (float)c.length;
               this.ramp[2] = 7.4F;
               this.ramp[3] = DECK;
            }
         }

         String profileId = simulation.profile() == null ? "" : simulation.profile().id;
         int firstChunkId = near.isEmpty() ? Integer.MIN_VALUE : near.get(0).id;
         long firstChunkSeed = near.isEmpty() ? Long.MIN_VALUE : near.get(0).seed;
         boolean contextChanged = simulation != this.cachedSimulation
            || plan != this.cachedPlan
            || !Objects.equals(profileId, this.cachedProfileId)
            || (this.cachedFirstChunkId == Integer.MIN_VALUE && firstChunkId != Integer.MIN_VALUE);

         if (contextChanged || !this.proceduralTable.covers(minNeed, maxNeed)) {
            double winStart = Math.max(0.0, Math.min(position - 420.0, minNeed - 40.0));
            double winEnd = Math.max(position + 1600.0, maxNeed + 40.0);
            this.proceduralWindow = simulation.chunksNear(
               Math.max(440.0, position - winStart + 40.0),
               Math.max(1640.0, winEnd - position + 40.0)
            );
            this.proceduralCursor = 0;
            this.proceduralTable.rebuild(winStart, winEnd, BendTable.DEFAULT_STEP_M, false, 0.0, winEnd, this::sampleProceduralCurvature);
            this.cachedSimulation = simulation;
            this.cachedPlan = plan;
            this.cachedProfileId = profileId;
            this.cachedFirstChunkId = firstChunkId;
            this.cachedFirstChunkSeed = firstChunkSeed;
            this.tableBuildCount++;
         }
         activeTable = this.proceduralTable;
      }

      if (Double.isFinite(this.lastPosition) && Math.abs(position - this.lastPosition) < 60.0) {
         this.turned += (float)Math.toDegrees(activeTable.headingAt(position) - activeTable.headingAt(this.lastPosition));
      }
      this.lastPosition = position;

      boolean curved = activeTable.fillKnots(position, this.first, SPACING, KNOTS, this.knots);
      this.horizontallyStraight = !curved;
      this.straight = this.horizontallyStraight && this.ramp[2] == 0.0F && !this.hasV2Elevation;

      if (!this.horizontallyStraight) {
         this.centre(0.0F);
         float x0 = this.traced[0];
         float z0 = this.traced[1];
         float h0 = this.traced[2];
         float sn = (float)Math.sin(h0);
         float cs = (float)Math.cos(h0);

         for (int i = 0; i < 176; i += 4) {
            float x = this.knots[i] - x0;
            float z = this.knots[i + 1] - z0;
            this.knots[i] = x * cs - z * sn;
            this.knots[i + 1] = x * sn + z * cs;
            this.knots[i + 2] = this.knots[i + 2] - h0;
         }
      }
   }

   private void trace(int i, float kd, float s, float[] out) {
      float heading = this.knots[i + 2];
      float k = this.knots[i + 3];
      float sn = (float)Math.sin(heading);
      float cs = (float)Math.cos(heading);
      float a = k * s;
      float along = Math.abs(a) < 0.02F ? s * (1.0F - a * a / 6.0F) : (float)Math.sin(a) / k;
      float across = (Math.abs(a) < 0.02F ? 0.5F * s * a : (1.0F - (float)Math.cos(a)) / k) + kd * s * s * s / 6.0F;
      out[0] = this.knots[i] + along * sn + across * cs;
      out[1] = this.knots[i + 1] + along * cs - across * sn;
      out[2] = heading + a + 0.5F * kd * s * s;
   }

   private void centre(float d) {
      float f = Math.max(0.0F, Math.min(42.0F, (float)Math.floor((d - this.first) / SPACING)));
      int i = (int)f * 4;
      float s = d - this.first - f * SPACING;
      float kd = (this.knots[i + 7] - this.knots[i + 3]) / SPACING;
      float t = Math.max(0.0F, Math.min(1.0F, s / SPACING));
      this.trace(i, kd, s, this.traced);
      this.trace(i + 4, kd, s - SPACING, this.other);

      for (int n = 0; n < 3; n++) {
         this.traced[n] = this.traced[n] + (this.other[n] - this.traced[n]) * t;
      }

      this.bendHere = this.knots[i + 3] + (this.knots[i + 7] - this.knots[i + 3]) * t;
   }

   public float shaderLift(float x, float y, float z) {
      float deck = this.ramp[3] > 0.0F ? this.ramp[3] : DECK;
      if (this.ramp[2] != 0.0F && !(Math.abs(x) > deck)) {
         float u = (z - this.ramp[0]) / this.ramp[1];
         float up = Math.max(0.0F, Math.min(1.0F, (u - 0.08F) / 0.34F));
         float down = Math.max(0.0F, Math.min(1.0F, (0.92F - u) / 0.34F));
         float root = Math.max(0.0F, Math.min(1.0F, (y + 6.0F) / 4.8F));
         return this.ramp[2] * up * up * (3.0F - 2.0F * up) * down * down * (3.0F - 2.0F * down) * root * root * (3.0F - 2.0F * root);
      } else {
         return 0.0F;
      }
   }

   public float elevationAt(float z) {
      if (this.packBacked && this.v2Profile != null) {
         return (float)this.v2Profile.elevationAt(this.worldPosition + (z - this.carZ));
      }
      return this.shaderLift(0.0F, 0.0F, z);
   }

   public float lift(float x, float y, float z) {
      if (this.packBacked && this.v2Profile != null) {
         double worldS = this.worldPosition + (z - this.carZ);
         double deck = this.v2Profile.deckHalfWidthAt(worldS);
         if (Math.abs(x) > deck) {
            return 0.0F;
         }
         float root = Math.max(0.0F, Math.min(1.0F, (y + 6.0F) / 4.8F));
         float rootMask = root * root * (3.0F - 2.0F * root);
         return (float)this.v2Profile.elevationAt(worldS) * rootMask;
      }
      return this.shaderLift(x, y, z);
   }

   private void applyInternal(float px, float py, float pz, boolean baked, float[] outXyz) {
      float liftY = baked ? this.shaderLift(px, py, pz) : this.lift(px, py, pz);
      if (this.straight || this.horizontallyStraight) {
         outXyz[0] = px;
         outXyz[1] = py + (this.straight ? 0.0F : liftY);
         outXyz[2] = pz;
         return;
      }
      this.centre(pz - this.carZ);
      float reach = 0.985F / Math.max(Math.abs(this.bendHere), 1.0E-5F);
      float x = this.bendHere > 0.0F ? Math.min(px, reach) : Math.max(px, -reach);
      float sv = (float)Math.sin(this.traced[2]);
      float cv = (float)Math.cos(this.traced[2]);
      outXyz[0] = this.traced[0] + x * cv;
      outXyz[1] = py + liftY;
      outXyz[2] = this.carZ + this.traced[1] - x * sv;
   }

   public void applyCoords(float[] xyz) {
      this.applyInternal(xyz[0], xyz[1], xyz[2], false, xyz);
   }

   public void applyBakedCoords(float[] xyz) {
      this.applyInternal(xyz[0], xyz[1], xyz[2], true, xyz);
   }

   public Vector3 apply(Vector3 p) {
      if (this.straight) {
         return p;
      }
      this.applyInternal(p.x, p.y, p.z, false, this.coordScratch);
      p.set(this.coordScratch[0], this.coordScratch[1], this.coordScratch[2]);
      return p;
   }

   public Vector3 applyBaked(Vector3 p) {
      if (this.straight) {
         return p;
      }
      this.applyInternal(p.x, p.y, p.z, true, this.coordScratch);
      p.set(this.coordScratch[0], this.coordScratch[1], this.coordScratch[2]);
      return p;
   }

   public void rigidPoseCoords(float x, float y, float z, float yawDeg, float[] out4) {
      this.applyInternal(x, y, z, false, this.coordScratch);
      float bendHeadingDeg = this.horizontallyStraight ? 0.0F : (float)Math.toDegrees(this.heading(z));
      out4[0] = this.coordScratch[0];
      out4[1] = this.coordScratch[1];
      out4[2] = this.coordScratch[2];
      out4[3] = yawDeg + bendHeadingDeg;
   }

   public float rigidPose(float x, float y, float z, float yawDeg, Vector3 outPos) {
      return this.rigidPose(x, y, z, yawDeg, false, outPos);
   }

   public float rigidPose(float x, float y, float z, float yawDeg, boolean bakedElevation, Vector3 outPos) {
      this.applyInternal(x, y, z, bakedElevation, this.coordScratch);
      outPos.set(this.coordScratch[0], this.coordScratch[1], this.coordScratch[2]);
      float bendHeadingDeg = this.horizontallyStraight ? 0.0F : (float)Math.toDegrees(this.heading(z));
      return yawDeg + bendHeadingDeg;
   }

   public float heading(float z) {
      if (this.horizontallyStraight) {
         return 0.0F;
      }
      this.centre(z - this.carZ);
      return this.traced[2];
   }
}
