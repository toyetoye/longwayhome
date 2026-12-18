package com.sprocky.longwayhome.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.glutils.ImmediateModeRenderer20;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import java.util.HashMap;

final class Overlays implements Disposable {
   private static final float[] WHITE = new float[]{2.0F, 2.0F, 12.0F, 12.0F};
   private static final float[] STAR = new float[]{32.0F, 0.0F, 16.0F, 16.0F};
   private static final float[] BIRD_UP = new float[]{64.0F, 0.0F, 32.0F, 16.0F};
   private static final float[] BIRD_DOWN = new float[]{96.0F, 0.0F, 32.0F, 16.0F};
   private static final float[] SUN = new float[]{0.0F, 32.0F, 128.0F, 128.0F};
   private static final float[] MOON = new float[]{128.0F, 32.0F, 96.0F, 96.0F};
   private static final float[] GLOW = new float[]{256.0F, 32.0F, 128.0F, 128.0F};
   private static final float[][] CLOUDS = new float[][]{
      {0.0F, 160.0F, 256.0F, 128.0F}, {256.0F, 160.0F, 256.0F, 128.0F}, {0.0F, 288.0F, 256.0F, 128.0F}, {256.0F, 288.0F, 256.0F, 128.0F}
   };
   private static final int MAX_SAID = 6;
   private final ImmediateModeRenderer20 quads = new ImmediateModeRenderer20(6000, false, true, 1);
   private final Texture sky;
   private Texture bubbles;
   private int columns = 1;
   private int rows = 1;
   private final HashMap<String, int[]> groups = new HashMap<>();
   private final Vector3 right = new Vector3();
   private final Vector3 up = new Vector3();
   private final Vector3 at = new Vector3();
   private final Vector3 toward = new Vector3();
   private final Color zenith = new Color();
   private final Color tint = new Color();
   private final float[] said = new float[36];
   private int saying;
   private static final int MAX_FOAM = 420;
   private final float[] foam = new float[3360];
   private int foaming;
   RoadBend bend;
   private final Vector3 placed = new Vector3();
   private static final int MAX_POOLS = 24;
   private final float[] pools = new float[192];
   private int pooling;
   static final int MAX_STEAM = NycMoments.MAX_STEAM_BILLBOARDS;
   private final float[] steamPuffs = new float[MAX_STEAM * 5];
   private int steaming;
   int sunFrames;
   int moonFrames;
   int skyFrames;

   void pool(float x, float y, float z, float size, float r, float g, float b, float strength) {
      if (this.pooling != 24 && !(strength <= 0.01F)) {
         if (this.bend != null) {
            this.bend.apply(this.placed.set(x, y, z));
            x = this.placed.x;
            z = this.placed.z;
         }

         int i = this.pooling++ * 8;
         this.pools[i] = x;
         this.pools[i + 1] = y;
         this.pools[i + 2] = z;
         this.pools[i + 3] = size;
         this.pools[i + 4] = r;
         this.pools[i + 5] = g;
         this.pools[i + 6] = b;
         this.pools[i + 7] = Math.min(1.0F, strength);
      }
   }

   void headlightBeam(float x, float y, float z, VehicleOptics.OpticsProfile optics, float strength) {
      VehicleOptics.OpticsProfile resolved = optics == null ? VehicleOptics.HALOGEN : optics;
      this.pool(x, y, z, resolved.beamSpreadM(), resolved.beamR(), resolved.beamG(), resolved.beamB(), strength);
   }

   void steam(float x, float y, float z, float size, float alpha) {
      if (this.steaming >= MAX_STEAM || alpha <= 0.01F || size <= 0.05F) {
         return;
      }
      if (this.bend != null) {
         this.bend.apply(this.placed.set(x, y, z));
         x = this.placed.x;
         z = this.placed.z;
      }
      int i = this.steaming++ * 5;
      this.steamPuffs[i] = x;
      this.steamPuffs[i + 1] = y;
      this.steamPuffs[i + 2] = z;
      this.steamPuffs[i + 3] = size;
      this.steamPuffs[i + 4] = Math.min(0.45F, alpha);
   }

   int steamCount() {
      return this.steaming;
   }

   Overlays(String city) {
      this.sky = new Texture(Gdx.files.internal("sky/sky.png"));
      this.sky.setFilter(TextureFilter.Linear, TextureFilter.Linear);
      FileHandle sheet = Gdx.files.internal("sky/bubbles_" + city + ".png");
      FileHandle list = Gdx.files.internal("sky/bubbles_" + city + ".json");
      if (!sheet.exists() || !list.exists()) {
         sheet = Gdx.files.internal("sky/bubbles_nyc.png");
         list = Gdx.files.internal("sky/bubbles_nyc.json");
      }

      try {
         JsonValue data = new JsonReader().parse(list);
         this.columns = Math.max(1, data.getInt("columns", 4));
         this.rows = Math.max(1, data.getInt("rows", 1));

         for (JsonValue group = data.get("groups").child; group != null; group = group.next) {
            this.groups.put(group.name, group.asIntArray());
         }

         this.bubbles = new Texture(sheet);
         this.bubbles.setFilter(TextureFilter.Linear, TextureFilter.Linear);
      } catch (RuntimeException var6) {
         this.groups.clear();
         this.bubbles = null;
      }
   }

   boolean speaks(String kind) {
      return this.bubbles != null && this.groups.containsKey(kind);
   }

   private void corner(float[] region, float u, float v, float size, boolean flip) {
      this.quads.texCoord((region[0] + (flip ? 1.0F - u : u) * region[2]) / size, (region[1] + v * region[3]) / size);
   }

   private void sprite(float[] region, float size, float w, float h, float r, float g, float b, float a, boolean flip) {
      if (!(a <= 0.004F)) {
         if (this.quads.getNumVertices() + 6 <= this.quads.getMaxVertices()) {
            for (int k = 0; k < 6; k++) {
               int cornerIndex = k == 0 ? 0 : (k != 1 && k != 4 ? (k != 2 && k != 3 ? 2 : 3) : 1);
               float u = cornerIndex != 1 && cornerIndex != 2 ? 0.0F : 1.0F;
               float v = cornerIndex >= 2 ? 0.0F : 1.0F;
               this.quads.color(r, g, b, a);
               this.corner(region, u, v, size, flip);
               this.quads
                  .vertex(
                     this.at.x + this.right.x * (u - 0.5F) * w + this.up.x * (0.5F - v) * h,
                     this.at.y + this.right.y * (u - 0.5F) * w + this.up.y * (0.5F - v) * h,
                     this.at.z + this.right.z * (u - 0.5F) * w + this.up.z * (0.5F - v) * h
                  );
            }
         }
      }
   }

   private void aim(Camera camera, float azimuthDegrees, float elevationDegrees, float distance) {
      float e = elevationDegrees * (float) (Math.PI / 180.0);
      float a = azimuthDegrees * (float) (Math.PI / 180.0);
      this.toward.set(MathUtils.cos(e) * MathUtils.sin(a), MathUtils.sin(e), MathUtils.cos(e) * MathUtils.cos(a));
      this.at.set(camera.position).mulAdd(this.toward, distance);
   }

   private static float hash(int n) {
      return (float)JourneySimulation.noise(n * 7919L + 13L);
   }

   void sky(Camera camera, Color horizon, Vector3 toSun, float night, float golden, float hour, int weather, double time) {
      float round = this.bend == null ? 0.0F : -this.bend.turned;
      float far = camera.far * 0.86F;
      float base = MathUtils.clamp(-MathUtils.atan2(camera.position.y, camera.far) * (180.0F / (float)Math.PI), -14.0F, 0.0F);
      float top = MathUtils.asin(MathUtils.clamp(camera.direction.y, -1.0F, 1.0F)) * (180.0F / (float)Math.PI)
         + (camera instanceof PerspectiveCamera ? ((PerspectiveCamera)camera).fieldOfView : 90.0F) * 0.5F
         + 4.0F;
      if (!(top < base)) {
         this.skyFrames++;
         this.right.set(camera.direction).crs(camera.up).nor();
         this.up.set(this.right).crs(camera.direction).nor();
         float veil = weather == 0 ? 0.0F : (weather == 1 ? 0.8F : 0.94F);
         this.zenith.set(0.3F, 0.52F, 0.86F, 1.0F).lerp(0.38F, 0.44F, 0.66F, 1.0F, golden * 0.6F).lerp(0.012F, 0.024F, 0.068F, 1.0F, night).lerp(horizon, veil);
         Gdx.gl.glDisable(2929);
         Gdx.gl.glDepthMask(false);
         Gdx.gl.glDisable(2884);
         Gdx.gl.glEnable(3042);
         Gdx.gl.glBlendFunc(770, 771);
         this.sky.bind();
         this.quads.begin(camera.combined, 4);
         float[] heights = new float[]{-45.0F, base + 1.0F, base + 11.0F, base + 36.0F, 89.5F};
         float[] depth = new float[]{0.0F, 0.0F, 0.38F, 0.82F, 1.0F};

         for (int seg = 0; seg < 12; seg++) {
            for (int band = 0; band < 4; band++) {
               for (int k = 0; k < 6; k++) {
                  int corner = k == 0 ? 0 : (k != 1 && k != 4 ? (k != 2 && k != 3 ? 2 : 3) : 1);
                  int s = seg + (corner != 1 && corner != 2 ? 0 : 1);
                  int b = band + (corner >= 2 ? 1 : 0);
                  this.tint.set(horizon).lerp(this.zenith, depth[b]);
                  this.quads.color(this.tint.r, this.tint.g, this.tint.b, 1.0F);
                  this.quads.texCoord((WHITE[0] + 6.0F) / 512.0F, (WHITE[1] + 6.0F) / 512.0F);
                  this.aim(camera, s * 30, heights[b], far);
                  this.quads.vertex(this.at.x, this.at.y, this.at.z);
               }
            }
         }

         float day = 1.0F - night;
         float clear = weather == 0 ? 1.0F : (weather == 1 ? 0.3F : 0.0F);
         float starlight = MathUtils.clamp((night - 0.3F) / 0.6F, 0.0F, 1.0F) * clear;
         if (starlight > 0.0F) {
            for (int n = 0; n < 130; n++) {
               this.aim(camera, hash(n) * 360.0F + round, base + 1.6F + hash(n + 500) * hash(n + 900) * 70.0F, far);
               if (!(this.toward.dot(camera.direction) < 0.25F)) {
                  float twinkle = 0.65F + 0.35F * MathUtils.sin((float)time * (1.3F + hash(n + 300) * 2.0F) + n);
                  float size = far * (0.005F + 0.007F * hash(n + 100));
                  this.sprite(STAR, 512.0F, size, size, 1.0F, 0.97F, 0.9F, starlight * twinkle, false);
               }
            }
         }

         float sunHeight = MathUtils.asin(MathUtils.clamp(toSun.y / Math.max(0.001F, toSun.len()), -1.0F, 1.0F)) * (180.0F / (float)Math.PI);
         float sunAzimuth = MathUtils.atan2(toSun.x, toSun.z) * (180.0F / (float)Math.PI);
         float sunShine = day * clear;
         if (sunShine > 0.0F) {
            this.aim(camera, sunAzimuth, base + 4.0F + sunHeight * 0.1F, far);
            if (camera.frustum.sphereInFrustum(this.at, far * 0.06F)) {
               this.sunFrames++;
            }

            if (this.toward.dot(camera.direction) > 0.0F) {
               this.sprite(GLOW, 512.0F, far * 0.95F, far * 0.95F, 1.0F, 0.86F - 0.2F * golden, 0.6F - 0.3F * golden, sunShine * (0.3F + 0.3F * golden), false);
               this.sprite(SUN, 512.0F, far * 0.13F, far * 0.13F, 1.0F, 0.97F - 0.16F * golden, 0.88F - 0.4F * golden, sunShine, false);
            }
         }

         if (golden * clear > 0.02F) {
            this.aim(camera, sunAzimuth + 180.0F, base + 3.5F, far);
            if (this.toward.dot(camera.direction) > -0.2F) {
               this.sprite(GLOW, 512.0F, far * 2.6F, far * 0.42F, 1.0F, 0.56F, 0.5F, golden * clear * 0.5F * (1.0F - night * 0.6F), false);
            }
         }

         float moonlight = Math.max(night, !(hour > 14.5F) && !(hour < 7.5F) ? 0.0F : 0.42F) * (weather == 2 ? 0.0F : (weather == 1 ? 0.5F : 1.0F));
         if (moonlight > 0.0F) {
            this.aim(camera, -sunAzimuth * 0.55F - 38.0F, base + 6.5F + 1.5F * MathUtils.sin(hour * 0.26F), far);
            if (camera.frustum.sphereInFrustum(this.at, far * 0.03F)) {
               this.moonFrames++;
            }

            if (this.toward.dot(camera.direction) > 0.0F) {
               this.sprite(GLOW, 512.0F, far * 0.3F, far * 0.3F, 0.6F, 0.72F, 1.0F, moonlight * night * 0.3F, false);
               this.sprite(MOON, 512.0F, far * 0.06F, far * 0.06F, 1.0F, 1.0F, 1.0F, moonlight, false);
            }
         }

         int count = weather == 0 ? 18 : (weather == 1 ? 26 : 30);
         this.tint.set(1.0F, 1.0F, 1.0F, 1.0F).lerp(1.0F, 0.82F, 0.66F, 1.0F, golden * 0.75F).lerp(0.2F, 0.24F, 0.34F, 1.0F, night);
         if (weather == 1) {
            this.tint.mul(0.8F, 0.82F, 0.85F, 1.0F);
         } else if (weather == 2) {
            this.tint.mul(0.52F, 0.55F, 0.6F, 1.0F);
         }

         for (int nx = 0; nx < count; nx++) {
            float height = base + (weather == 0 ? 2.4F : 1.6F) + hash(nx + 60) * hash(nx + 61) * (weather == 0 ? 11 : 13);
            float width = (weather == 0 ? 8 : 13) + (height - base) * 0.9F + hash(nx + 40) * 9.0F;
            this.aim(camera, nx * 360.0F / count + hash(nx) * 16.0F + round + (float)(time * (0.05 + 0.05 * hash(nx + 20))), height, far);
            if (!(this.toward.dot(camera.direction) < 0.1F)) {
               float w = far * 2.0F * (float)Math.tan(Math.toRadians(width / 2.0F));
               this.sprite(CLOUDS[nx % CLOUDS.length], 512.0F, w, w * 0.5F, this.tint.r, this.tint.g, this.tint.b, 0.94F, nx % 3 == 0);
            }
         }

         float pass = (float)(time % 47.0) / 16.0F;
         if (pass < 1.0F && day > 0.4F && weather < 2) {
            for (int nxx = 0; nxx < 7; nxx++) {
               int row = (nxx + 1) / 2;
               int wing = nxx % 2 == 0 ? 1 : -1;
               this.aim(
                  camera,
                  (float)Math.floor(time / 47.0) * 97.0F % 360.0F + round + pass * 70.0F - row * 0.9F,
                  base + 5.0F + pass * 2.0F + wing * row * 0.45F - row * 0.15F,
                  far
               );
               if (!(this.toward.dot(camera.direction) < 0.2F)) {
                  float size = far * 0.016F;
                  this.sprite(
                     ((float)time * 3.2F + nxx * 0.37F) % 1.0F < 0.5F ? BIRD_UP : BIRD_DOWN, 512.0F, size, size * 0.5F, 0.12F, 0.13F, 0.16F, day * 0.9F, false
                  );
               }
            }
         }

         this.quads.end();
         Gdx.gl.glDisable(3042);
         Gdx.gl.glDepthMask(true);
      }
   }

   void say(Camera camera, String kind, int pick, float x, float y, float z, float age, float lasts) {
      int[] cells = this.bubbles == null ? null : this.groups.get(kind);
      if (cells != null && cells.length != 0 && !(age < 0.0F) && !(age > lasts)) {
         if (this.bend != null) {
            this.bend.apply(this.placed.set(x, y, z));
            x = this.placed.x;
            z = this.placed.z;
         }

         float grown = Math.min(1.0F, age / 0.16F) * Math.min(1.0F, (lasts - age) / 0.22F);
         float distance = camera.position.dst(x, y, z);
         int slot = this.saying;
         if (this.saying == 6) {
            slot = 0;

            for (int k = 1; k < 6; k++) {
               if (this.said[k * 6 + 5] > this.said[slot * 6 + 5]) {
                  slot = k;
               }
            }

            if (this.said[slot * 6 + 5] <= distance) {
               return;
            }
         } else {
            this.saying++;
         }

         int i = slot * 6;
         this.said[i] = x;
         this.said[i + 1] = y;
         this.said[i + 2] = z;
         this.said[i + 3] = cells[Math.floorMod(pick, cells.length)];
         this.said[i + 4] = grown;
         this.said[i + 5] = distance;
      }
   }

   void foam(float x, float y, float z, float alongX, float alongZ, float length, float width, float strength) {
      if (this.foaming != 420 && !(strength <= 0.01F)) {
         if (this.bend != null && !this.bend.straight) {
            float turn = this.bend.heading(z);
            float sn = (float)Math.sin(turn);
            float cs = (float)Math.cos(turn);
            float ax = alongX;
            alongX = alongX * cs + alongZ * sn;
            alongZ = alongZ * cs - ax * sn;
            this.bend.apply(this.placed.set(x, y, z));
            x = this.placed.x;
            z = this.placed.z;
         }

         int i = this.foaming++ * 8;
         this.foam[i] = x;
         this.foam[i + 1] = y;
         this.foam[i + 2] = z;
         this.foam[i + 3] = alongX;
         this.foam[i + 4] = alongZ;
         this.foam[i + 5] = length;
         this.foam[i + 6] = width;
         this.foam[i + 7] = Math.min(1.0F, strength);
      }
   }

   private void water(Camera camera, float r, float g, float b) {
      if (this.foaming != 0 || this.pooling != 0 || this.steaming != 0) {
         this.sky.bind();
         this.quads.begin(camera.combined, 4);

         for (int k = 0; k < this.pooling; k++) {
            int i = k * 8;
            float half = this.pools[i + 3] * 0.5F;

            for (int n = 0; n < 6; n++) {
               int corner = n == 0 ? 0 : (n != 1 && n != 4 ? (n != 2 && n != 3 ? 2 : 3) : 1);
               float u = corner != 1 && corner != 2 ? 0.0F : 1.0F;
               float v = corner >= 2 ? 0.0F : 1.0F;
               this.quads.color(this.pools[i + 4], this.pools[i + 5], this.pools[i + 6], this.pools[i + 7]);
               this.corner(GLOW, u, v, 512.0F, false);
               this.quads.vertex(this.pools[i] + half * (u * 2.0F - 1.0F), this.pools[i + 1], this.pools[i + 2] + half * (v * 2.0F - 1.0F));
            }
         }

         this.pooling = 0;

         for (int k = 0; k < this.steaming; k++) {
            int i = k * 5;
            if (this.quads.getNumVertices() + 6 > this.quads.getMaxVertices()) {
               this.quads.end();
               this.quads.begin(camera.combined, 4);
            }
            float half = this.steamPuffs[i + 3] * 0.5F;
            float alpha = this.steamPuffs[i + 4];
            for (int n = 0; n < 6; n++) {
               int corner = n == 0 ? 0 : (n != 1 && n != 4 ? (n != 2 && n != 3 ? 2 : 3) : 1);
               float u = corner != 1 && corner != 2 ? 0.0F : 1.0F;
               float v = corner >= 2 ? 0.0F : 1.0F;
               this.quads.color(0.92F, 0.94F, 0.97F, alpha);
               this.corner(GLOW, u, v, 512.0F, false);
               this.quads.vertex(
                  this.steamPuffs[i] + this.right.x * (u - 0.5F) * half * 2.0F + this.up.x * (0.5F - v) * half * 2.0F,
                  this.steamPuffs[i + 1] + this.right.y * (u - 0.5F) * half * 2.0F + this.up.y * (0.5F - v) * half * 2.0F,
                  this.steamPuffs[i + 2] + this.right.z * (u - 0.5F) * half * 2.0F + this.up.z * (0.5F - v) * half * 2.0F
               );
            }
         }
         this.steaming = 0;

         for (int k = 0; k < this.foaming; k++) {
            int i = k * 8;
            if (this.quads.getNumVertices() + 6 > this.quads.getMaxVertices()) {
               this.quads.end();
               this.quads.begin(camera.combined, 4);
            }

            float ax = this.foam[i + 3] * this.foam[i + 5] * 0.5F;
            float az = this.foam[i + 4] * this.foam[i + 5] * 0.5F;
            float bx = -this.foam[i + 4] * this.foam[i + 6] * 0.5F;
            float bz = this.foam[i + 3] * this.foam[i + 6] * 0.5F;
            float haze = MathUtils.clamp(1.25F - camera.position.dst(this.foam[i], this.foam[i + 1], this.foam[i + 2]) / (camera.far * 0.8F), 0.0F, 1.0F);

            for (int n = 0; n < 6; n++) {
               int corner = n == 0 ? 0 : (n != 1 && n != 4 ? (n != 2 && n != 3 ? 2 : 3) : 1);
               float u = corner != 1 && corner != 2 ? 0.0F : 1.0F;
               float v = corner >= 2 ? 0.0F : 1.0F;
               this.quads.color(r, g, b, this.foam[i + 7] * haze);
               this.corner(GLOW, u, v, 512.0F, false);
               this.quads
                  .vertex(
                     this.foam[i] + ax * (u * 2.0F - 1.0F) + bx * (v * 2.0F - 1.0F),
                     this.foam[i + 1],
                     this.foam[i + 2] + az * (u * 2.0F - 1.0F) + bz * (v * 2.0F - 1.0F)
                  );
            }
         }

         this.quads.end();
         this.foaming = 0;
      }
   }

   void speech(Camera camera, boolean mirrored, float night) {
      if (this.saying != 0 || this.foaming != 0 || this.pooling != 0 || this.steaming != 0) {
         this.right.set(camera.direction).crs(camera.up).nor();
         this.up.set(this.right).crs(camera.direction).nor();
         Gdx.gl.glEnable(2929);
         Gdx.gl.glDepthFunc(515);
         Gdx.gl.glDepthMask(false);
         Gdx.gl.glDisable(2884);
         Gdx.gl.glEnable(3042);
         Gdx.gl.glBlendFunc(770, 771);
         this.water(camera, 1.0F - 0.72F * night, 1.0F - 0.66F * night, 1.0F - 0.52F * night);
         if (this.saying != 0 && this.bubbles != null) {
            this.bubbles.bind();
            this.quads.begin(camera.combined, 4);
            float cellW = 1.0F / this.columns;
            float cellH = 1.0F / this.rows;
            float lean = mirrored ? -1.0F : 1.0F;

            for (int k = 0; k < this.saying; k++) {
               int i = k * 6;
               int cell = (int)this.said[i + 3];
               float near = 0.82F;
               float grown = this.said[i + 4];
               float w = MathUtils.clamp(this.said[i + 5] * 0.085F, 2.6F, 7.4F) * (0.6F + 0.4F * grown) * near;
               float h = w * 96.0F / 256.0F;
               this.at
                  .set(this.said[i], this.said[i + 1], this.said[i + 2])
                  .sub(camera.position)
                  .scl(near)
                  .add(camera.position)
                  .mulAdd(this.up, h * 0.5F + 0.1F)
                  .mulAdd(this.right, lean * w * 0.34F);
               float u0 = cell % this.columns * cellW;
               float v0 = cell / this.columns * cellH;

               for (int n = 0; n < 6; n++) {
                  int corner = n == 0 ? 0 : (n != 1 && n != 4 ? (n != 2 && n != 3 ? 2 : 3) : 1);
                  float u = corner != 1 && corner != 2 ? 0.0F : 1.0F;
                  float v = corner >= 2 ? 0.0F : 1.0F;
                  this.quads.color(1.0F, 1.0F, 1.0F, grown);
                  this.quads.texCoord(u0 + (mirrored ? 1.0F - u : u) * cellW, v0 + v * cellH);
                  this.quads
                     .vertex(
                        this.at.x + this.right.x * (u - 0.5F) * w + this.up.x * (0.5F - v) * h,
                        this.at.y + this.right.y * (u - 0.5F) * w + this.up.y * (0.5F - v) * h,
                        this.at.z + this.right.z * (u - 0.5F) * w + this.up.z * (0.5F - v) * h
                     );
               }
            }

            this.quads.end();
            Gdx.gl.glDisable(3042);
            Gdx.gl.glDepthMask(true);
            this.saying = 0;
         } else {
            Gdx.gl.glDisable(3042);
            Gdx.gl.glDepthMask(true);
            this.saying = 0;
         }
      }
   }

   int spoken() {
      return this.saying;
   }

   public void dispose() {
      this.quads.dispose();
      this.sky.dispose();
      if (this.bubbles != null) {
         this.bubbles.dispose();
      }
   }
}
