package com.sprocky.longwayhome.core;

import com.badlogic.gdx.math.Vector3;
import java.util.List;

public final class RoadBend {
   public static final int KNOTS = 44;
   public static final float FIRST = -320.0F;
   public static final float SPACING = 20.0F;
   public static final float DECK = 12.2F;
   public final float[] knots = new float[176];
   public float carZ;
   public float first = -320.0F;
   public final float[] ramp = new float[]{0.0F, 1.0F, 0.0F, 0.0F};
   public boolean straight = true;
   float turned;
   private double lastPosition = Double.NaN;
   private List<JourneySimulation.Chunk> near;
   private JourneySimulation simulation;
   private int cursor;
   public static final String GLSL = "uniform vec4 u_journeyBend[KNOTS];\nuniform vec3 u_journeyBendFrame; // the car's z, the first knot's distance from it, knots per unit\nuniform vec4 u_journeyRamp;      // a ramp's stretch: where it begins, its length, the height\n// The centreline's place (x, y) and heading (z) a distance s on from a knot: an arc of\n// the knot's own curvature, exactly, with the change in curvature added to third order.\nvec3 journeyTrace(vec4 k, float kd, float s) {\n    float sn = sin(k.z), cs = cos(k.z), a = k.w * s;\n    float along = abs(a) < 0.02 ? s * (1.0 - a * a / 6.0) : sin(a) / k.w;\n    float across = abs(a) < 0.02 ? 0.5 * s * a : (1.0 - cos(a)) / k.w;\n    return vec3(k.xy + along * vec2(sn, cs) + (across + kd * s * s * s / 6.0) * vec2(cs, -sn), k.z + a + 0.5 * kd * s * s);\n}\nvec3 journeyBend(vec3 p, out vec2 turn) {\n    float d = p.z - u_journeyBendFrame.x;\n    float f = clamp(floor((d - u_journeyBendFrame.y) * u_journeyBendFrame.z), 0.0, LAST);\n    vec4 k = u_journeyBend[int(f)], q = u_journeyBend[int(f) + 1];\n    float kd = (q.w - k.w) * u_journeyBendFrame.z;\n    float s = d - u_journeyBendFrame.y - f / u_journeyBendFrame.z, t = clamp(s * u_journeyBendFrame.z, 0.0, 1.0);\n    // Traced on from the knot behind and back from the knot ahead, and the two blended,\n    // so that the tracing meets itself exactly at every knot.\n    vec3 c = mix(journeyTrace(k, kd, s), journeyTrace(q, kd, s - 1.0 / u_journeyBendFrame.z), t);\n    // Nothing is carried past the middle of a tight turn, where it would come out inside out.\n    float bendHere = mix(k.w, q.w, t), reach = 0.985 / max(abs(bendHere), 0.00001);\n    float x = bendHere > 0.0 ? min(p.x, reach) : max(p.x, -reach);\n    // A ramp lifts the road and what stands on it; what is rooted below ground is stretched.\n    float u = (p.z - u_journeyRamp.x) / u_journeyRamp.y;\n    float up = clamp((u - 0.08) / 0.34, 0.0, 1.0), down = clamp((0.92 - u) / 0.34, 0.0, 1.0);\n    float lift = u_journeyRamp.z * up * up * (3.0 - 2.0 * up) * down * down * (3.0 - 2.0 * down) * step(abs(p.x), DECK) * smoothstep(-6.0, -1.2, p.y);\n    turn = vec2(sin(c.z), cos(c.z));\n    return vec3(c.x + x * turn.y, p.y + lift, u_journeyBendFrame.x + c.y - x * turn.x);\n}\n"
      .replace("KNOTS", Integer.toString(44))
      .replace("LAST", "42.0")
      .replace("DECK", Float.toString(12.2F));
   private final float[] traced = new float[3];
   private final float[] other = new float[3];
   private float bendHere;

   private double curvature(double s) {
      if (!(s < 0.0) && this.near != null && !this.near.isEmpty()) {
         while (this.cursor > 0 && this.near.get(this.cursor).start > s) {
            this.cursor--;
         }

         while (this.cursor < this.near.size() - 1 && this.near.get(this.cursor).end() <= s) {
            this.cursor++;
         }

         JourneySimulation.Chunk c = this.near.get(this.cursor);
         return !(s < c.start) && !(s > c.end()) ? this.simulation.curvature(c, s) : 0.0;
      } else {
         return 0.0;
      }
   }

   public void set(JourneySimulation simulation, float carZ) {
      this.simulation = simulation;
      this.carZ = carZ;
      double position = simulation.position();
      this.near = simulation.chunksNear(380.0, 600.0);
      this.cursor = 0;
      this.straight = true;
      this.ramp[0] = 0.0F;
      this.ramp[1] = 1.0F;
      this.ramp[2] = 0.0F;

      for (JourneySimulation.Chunk c : this.near) {
         if (simulation.interchange(c) == 1) {
            this.ramp[0] = (float)(c.start - position) + carZ;
            this.ramp[1] = (float)c.length;
            this.ramp[2] = 7.4F;
            this.straight = false;
         }
      }

      if (Double.isFinite(this.lastPosition) && Math.abs(position - this.lastPosition) < 60.0) {
         this.turned = this.turned + (float)Math.toDegrees(this.curvature((position + this.lastPosition) * 0.5) * (position - this.lastPosition));
      }

      this.lastPosition = position;
      double base = Math.floor((position + -320.0) / 20.0) * 20.0;
      this.first = (float)(base - position);
      int home = (int)Math.floor(-this.first / 20.0F);

      for (int way = 1; way >= -1; way -= 2) {
         double x = 0.0;
         double z = 0.0;
         double heading = 0.0;
         double d = 0.0;

         for (int knot = way > 0 ? home + 1 : home; knot >= 0 && knot < 44; knot += way) {
            double to = this.first + knot * 20.0;
            int steps = Math.max(1, (int)Math.ceil(Math.abs(to - d) / 0.5));
            double step = (to - d) / steps;

            for (int n = 0; n < steps; n++) {
               double k = this.curvature(position + d + step * 0.5);
               double mid = heading + k * step * 0.5;
               if (k != 0.0) {
                  this.straight = false;
               }

               x += Math.sin(mid) * step;
               z += Math.cos(mid) * step;
               heading += k * step;
               d += step;
            }

            int i = knot * 4;
            this.knots[i] = (float)x;
            this.knots[i + 1] = (float)z;
            this.knots[i + 2] = (float)heading;
            this.knots[i + 3] = knot != 0 && knot != 43 ? (float)this.curvature(position + to) : 0.0F;
         }
      }

      if (!this.straight) {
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
      float f = Math.max(0.0F, Math.min(42.0F, (float)Math.floor((d - this.first) / 20.0F)));
      int i = (int)f * 4;
      float s = d - this.first - f * 20.0F;
      float kd = (this.knots[i + 7] - this.knots[i + 3]) / 20.0F;
      float t = Math.max(0.0F, Math.min(1.0F, s / 20.0F));
      this.trace(i, kd, s, this.traced);
      this.trace(i + 4, kd, s - 20.0F, this.other);

      for (int n = 0; n < 3; n++) {
         this.traced[n] = this.traced[n] + (this.other[n] - this.traced[n]) * t;
      }

      this.bendHere = this.knots[i + 3] + (this.knots[i + 7] - this.knots[i + 3]) * t;
   }

   public float lift(float x, float y, float z) {
      if (this.ramp[2] != 0.0F && !(Math.abs(x) > 12.2F)) {
         float u = (z - this.ramp[0]) / this.ramp[1];
         float up = Math.max(0.0F, Math.min(1.0F, (u - 0.08F) / 0.34F));
         float down = Math.max(0.0F, Math.min(1.0F, (0.92F - u) / 0.34F));
         float root = Math.max(0.0F, Math.min(1.0F, (y + 6.0F) / 4.8F));
         return this.ramp[2] * up * up * (3.0F - 2.0F * up) * down * down * (3.0F - 2.0F * down) * root * root * (3.0F - 2.0F * root);
      } else {
         return 0.0F;
      }
   }

   public Vector3 apply(Vector3 p) {
      if (this.straight) {
         return p;
      } else {
         this.centre(p.z - this.carZ);
         float reach = 0.985F / Math.max(Math.abs(this.bendHere), 1.0E-5F);
         float x = this.bendHere > 0.0F ? Math.min(p.x, reach) : Math.max(p.x, -reach);
         float sv = (float)Math.sin(this.traced[2]);
         float cv = (float)Math.cos(this.traced[2]);
         p.y = p.y + this.lift(p.x, p.y, p.z);
         p.x = this.traced[0] + x * cv;
         p.z = this.carZ + this.traced[1] - x * sv;
         return p;
      }
   }

   public float heading(float z) {
      if (this.straight) {
         return 0.0F;
      } else {
         this.centre(z - this.carZ);
         return this.traced[2];
      }
   }
}
