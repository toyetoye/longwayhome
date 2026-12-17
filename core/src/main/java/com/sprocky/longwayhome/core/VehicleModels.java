package com.sprocky.longwayhome.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.Mesh.VertexDataType;
import com.badlogic.gdx.graphics.Pixmap.Format;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.g3d.Attribute;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.model.Node;
import com.badlogic.gdx.graphics.g3d.model.NodePart;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.graphics.glutils.PixmapTextureData;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.FloatArray;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.ShortArray;
import com.badlogic.gdx.utils.Array.ArrayIterator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map.Entry;

final class VehicleModels implements Disposable {
   private static final String[] FILES = new String[]{"tourer", "compact", "trail", "danfo", "minibus", "citybus", "lorry", "keke", "okada", null, "boxtruck"};
   private final VehicleModels.Variant[] variants = new VehicleModels.Variant[FILES.length];
   private final HashMap<Long, VehicleModels.Car> cars = new HashMap<>();
   private final Quaternion spinRotation = new Quaternion();
   static final int FRONT_LEFT = 0;
   static final int FRONT_RIGHT = 1;
   static final int REAR_LEFT = 2;
   static final int REAR_RIGHT = 3;
   private static final String[] DOORS = new String[]{"front_left", "front_right", "rear_left", "rear_right"};
   private static final float SWING = 66.0F;
   private Model plateModel;
   private Texture plateTexture;
   private ModelInstance plateInstance;
   private String plateKey = "";

   VehicleModels() {
      this(false);
   }

   VehicleModels(boolean cityTraffic) {
      try {
         StringBuilder summary = new StringBuilder();

         for (int i = 0; i < (cityTraffic ? this.variants.length : 3); i++) {
            if (FILES[i] != null) {
               this.variants[i] = this.load(FILES[i]);
               if (summary.length() > 0) {
                  summary.append(", ");
               }

               summary.append(FILES[i]).append('=').append(this.activeDrawCalls(i));
            }
         }

         if (Gdx.app != null && summary.length() > 0) {
            Gdx.app.log("LongWayHome", "Vehicle batched draw calls (closed): " + summary);
         }
      } catch (RuntimeException var3) {
         this.dispose();
         throw var3;
      }
   }

   int activeDrawCalls(int style) {
      style = Math.max(0, Math.min(this.variants.length - 1, style));
      VehicleModels.Variant v = this.variants[style];
      if (v == null || v.model == null) {
         return 0;
      } else {
         int count = 0;

         for (Node node : v.model.nodes) {
            boolean isDoor = false;

            for (int d = 0; d < DOORS.length && !isDoor; d++) {
               if (v.leaves[d].contains(node.id, false) || v.gaps[d].contains(node.id, false)) {
                  isDoor = true;
               }
            }

            if (!isDoor) {
               count += node.parts.size;
            }
         }

         return count;
      }
   }

   private static boolean keepDynamicMaterial(String matName) {
      return "paint".equals(matName)
         || "headlight".equals(matName)
         || "brake".equals(matName)
         || "blinkL".equals(matName)
         || "blinkR".equals(matName);
   }

   private static final class ColorBucket {
      final FloatArray verts = new FloatArray();
      final ShortArray indices = new ShortArray();

      void append(float[] srcVerts, int[] srcIndices, float[] pivot, boolean bakePivot, float packedColor) {
         int baseVertex = this.verts.size / 7;

         for (int i = 0; i < srcVerts.length; i += 6) {
            this.verts.add(srcVerts[i] + (bakePivot ? pivot[0] : 0.0F));
            this.verts.add(srcVerts[i + 1] + (bakePivot ? pivot[1] : 0.0F));
            this.verts.add(srcVerts[i + 2] + (bakePivot ? pivot[2] : 0.0F));
            this.verts.add(srcVerts[i + 3]);
            this.verts.add(srcVerts[i + 4]);
            this.verts.add(srcVerts[i + 5]);
            this.verts.add(packedColor);
         }

         for (int idx : srcIndices) {
            this.indices.add((short)(baseVertex + idx));
         }
      }

      boolean isEmpty() {
         return this.verts.size == 0;
      }

      int vertexCount() {
         return this.verts.size / 7;
      }

      void clear() {
         this.verts.clear();
         this.indices.clear();
      }
   }

   private static Mesh flushBucket(ModelBuilder builder, Array<Mesh> allocatedMeshes, String nodeId, ColorBucket bucket, Material material, float[] pivot) {
      Mesh mesh = new Mesh(
         VertexDataType.VertexBufferObjectSubData,
         true,
         bucket.vertexCount(),
         bucket.indices.size,
         new VertexAttribute[]{VertexAttribute.Position(), VertexAttribute.Normal(), VertexAttribute.ColorPacked()}
      );
      allocatedMeshes.add(mesh);
      mesh.setVertices(bucket.verts.items, 0, bucket.verts.size);
      mesh.setIndices(bucket.indices.items, 0, bucket.indices.size);
      Node node = builder.node();
      node.id = nodeId;
      if (pivot != null) {
         node.translation.set(pivot[0], pivot[1], pivot[2]);
      }

      builder.part(nodeId, mesh, 4, material);
      bucket.clear();
      return mesh;
   }

   private static final class WheelGroup {
      final float[] pivot;
      final boolean front;
      final ColorBucket bucket = new ColorBucket();

      WheelGroup(float[] pivot, boolean front) {
         this.pivot = pivot;
         this.front = front;
      }
   }

   private static Color color(JsonValue value, Color fallback) {
      if (value == null) {
         return new Color(fallback);
      } else {
         float[] c = value.asFloatArray();
         return new Color(c[0], c[1], c[2], c.length > 3 ? c[3] : 1.0F);
      }
   }

   private VehicleModels.Variant load(String name) {
      JsonValue data = new JsonReader().parse(Gdx.files.internal("vehicles/" + name + ".json"));
      if (data.getInt("version", 0) != 1) {
         throw new IllegalArgumentException("Unsupported vehicle asset: " + name);
      } else {
         VehicleModels.Variant result = new VehicleModels.Variant();
         result.radius = data.getFloat("wheelRadius", 0.48F);
         HashMap<String, Material> materials = new HashMap<>();

         for (JsonValue item = data.get("materials").child; item != null; item = item.next) {
            Material material = new Material(item.getString("id"));
            material.set(ColorAttribute.createDiffuse(color(item.get("diffuse"), Color.WHITE)));
            material.set(ColorAttribute.createSpecular(color(item.get("specular"), Color.DARK_GRAY)));
            material.set(FloatAttribute.createShininess(item.getFloat("shininess", 24.0F)));
            if (item.has("emissive")) {
               material.set(ColorAttribute.createEmissive(color(item.get("emissive"), Color.BLACK)));
            }

            materials.put(material.id, material);
         }

         ModelBuilder builder = new ModelBuilder();
         builder.begin();
         Array<Mesh> allocatedMeshes = new Array();

         try {
            int n = 0;
            float tail = Float.MAX_VALUE;
            FloatArray plateSpots = new FloatArray();
            ColorBucket detailBucket = new ColorBucket();
            ColorBucket glossBucket = new ColorBucket();
            LinkedHashMap<String, WheelGroup> wheelGroups = new LinkedHashMap<>();
            Material detailMat = new Material(
               "body_detail",
               new Attribute[]{
                  ColorAttribute.createDiffuse(Color.WHITE),
                  ColorAttribute.createSpecular(0.14F, 0.14F, 0.14F, 1.0F),
                  FloatAttribute.createShininess(22.0F)
               }
            );
            Material glossMat = new Material(
               "body_gloss",
               new Attribute[]{
                  ColorAttribute.createDiffuse(Color.WHITE),
                  ColorAttribute.createSpecular(0.8F, 0.8F, 0.8F, 1.0F),
                  FloatAttribute.createShininess(96.0F)
               }
            );
            Material wheelMat = new Material(
               "wheel_batched",
               new Attribute[]{
                  ColorAttribute.createDiffuse(Color.WHITE),
                  ColorAttribute.createSpecular(0.28F, 0.28F, 0.28F, 1.0F),
                  FloatAttribute.createShininess(32.0F)
               }
            );
            int detailBatchIdx = 0;
            int glossBatchIdx = 0;

            for (JsonValue part = data.get("parts").child; part != null; part = part.next) {
               float[] vertices = part.get("vertices").asFloatArray();
               int[] rawIndices = part.get("indices").asIntArray();
               if (vertices.length % 6 != 0 || vertices.length / 6 > 65535) {
                  throw new IllegalArgumentException("Invalid vehicle vertex count");
               }

               for (int idx : rawIndices) {
                  if (idx < 0 || idx >= vertices.length / 6) {
                     throw new IllegalArgumentException("Invalid vehicle index");
                  }
               }

               float[] pivot = part.get("pivot").asFloatArray();
               String matName = part.getString("material");
               Material material = materials.get(matName);
               if (material == null) {
                  throw new IllegalArgumentException("Unknown vehicle material");
               }

               for (int v = 0; v < vertices.length; v += 6) {
                  tail = Math.min(tail, vertices[v + 2] + pivot[2]);
               }

               if ("paint".equals(matName)) {
                  for (int v = 0; v < vertices.length; v += 6) {
                     if (Math.abs(vertices[v] + pivot[0]) < 0.3F) {
                        result.roof = Math.max(result.roof, vertices[v + 1] + pivot[1]);
                     }
                  }
               }

               if ("chrome".equals(matName)) {
                  for (int vx = 0; vx < vertices.length; vx += 6) {
                     if (Math.abs(vertices[vx] + pivot[0]) < 0.25F) {
                        plateSpots.add(vertices[vx + 1] + pivot[1]);
                        plateSpots.add(vertices[vx + 2] + pivot[2]);
                     }
                  }
               }

               boolean isWheel = part.getBoolean("wheel", false);
               String door = part.getString("door", null);
               if (door != null || !isWheel && keepDynamicMaterial(matName)) {
                  short[] indices = new short[rawIndices.length];

                  for (int i = 0; i < rawIndices.length; i++) {
                     indices[i] = (short)rawIndices[i];
                  }

                  Mesh mesh = new Mesh(
                     VertexDataType.VertexBufferObjectSubData,
                     true,
                     vertices.length / 6,
                     indices.length,
                     new VertexAttribute[]{VertexAttribute.Position(), VertexAttribute.Normal()}
                  );
                  allocatedMeshes.add(mesh);
                  mesh.setVertices(vertices);
                  mesh.setIndices(indices);
                  Node node = builder.node();
                  node.id = "part_" + n++;
                  node.translation.set(pivot[0], pivot[1], pivot[2]);
                  builder.part(node.id, mesh, 4, material);
                  if (door != null) {
                     for (int d = 0; d < DOORS.length; d++) {
                        if (DOORS[d].equals(door)) {
                           ("gap".equals(part.getString("role", "leaf")) ? result.gaps[d] : result.leaves[d]).add(node.id);
                        }
                     }
                  }
               } else {
                  ColorAttribute diff = (ColorAttribute)material.get(ColorAttribute.Diffuse);
                  float packed = (diff != null ? diff.color : Color.WHITE).toFloatBits();
                  if (isWheel) {
                     boolean front = part.getBoolean("front", false);
                     String key = Math.round(pivot[0] * 1000.0F) + "," + Math.round(pivot[1] * 1000.0F) + "," + Math.round(pivot[2] * 1000.0F) + ":" + front;
                     WheelGroup wg = wheelGroups.get(key);
                     if (wg == null) {
                        wg = new WheelGroup(pivot, front);
                        wheelGroups.put(key, wg);
                     }

                     wg.bucket.append(vertices, rawIndices, pivot, false, packed);
                  } else if ("glass".equals(matName) || "chrome".equals(matName)) {
                     if (!glossBucket.isEmpty() && glossBucket.vertexCount() + vertices.length / 6 > 65000) {
                        flushBucket(builder, allocatedMeshes, "body_gloss_" + glossBatchIdx++, glossBucket, glossMat, null);
                     }

                     glossBucket.append(vertices, rawIndices, pivot, true, packed);
                  } else {
                     if (!detailBucket.isEmpty() && detailBucket.vertexCount() + vertices.length / 6 > 65000) {
                        flushBucket(builder, allocatedMeshes, "body_detail_" + detailBatchIdx++, detailBucket, detailMat, null);
                     }

                     detailBucket.append(vertices, rawIndices, pivot, true, packed);
                  }
               }
            }

            if (!detailBucket.isEmpty()) {
               flushBucket(builder, allocatedMeshes, "body_detail_" + detailBatchIdx, detailBucket, detailMat, null);
            }

            if (!glossBucket.isEmpty()) {
               flushBucket(builder, allocatedMeshes, "body_gloss_" + glossBatchIdx, glossBucket, glossMat, null);
            }

            int wheelIdx = 0;

            for (WheelGroup wg : wheelGroups.values()) {
               if (!wg.bucket.isEmpty()) {
                  String wNodeId = "wheel_" + wheelIdx++;
                  flushBucket(builder, allocatedMeshes, wNodeId, wg.bucket, wheelMat, wg.pivot);
                  result.wheels.add(new VehicleModels.Wheel(wNodeId, wg.front));
               }
            }

            float bottom = Float.MAX_VALUE;
            float top = -Float.MAX_VALUE;

            for (int i = 0; i < plateSpots.size; i += 2) {
               if (plateSpots.get(i + 1) < tail + 0.15F) {
                  bottom = Math.min(bottom, plateSpots.get(i));
                  top = Math.max(top, plateSpots.get(i));
                  result.plateRear = Math.min(result.plateRear, plateSpots.get(i + 1));
               }
            }

            result.plateBottom = bottom;
            result.plateTop = top;
            if (top - bottom < 0.08F || top - bottom > 0.4F) {
               result.plateRear = Float.MAX_VALUE;
            }

            result.model = builder.end();
            return result;
         } catch (Error | RuntimeException failure) {
            ArrayIterator tail = allocatedMeshes.iterator();

            while (tail.hasNext()) {
               Mesh mesh = (Mesh)tail.next();

               try {
                  mesh.dispose();
               } catch (Error | RuntimeException var20) {
                  if (var20 != failure) {
                     failure.addSuppressed(var20);
                  }
               }
            }

            throw failure;
         }
      }
   }

   float roof(int style) {
      style = Math.max(0, Math.min(this.variants.length - 1, style));
      if (this.variants[style] == null) {
         style %= 3;
      }

      return this.variants[style].roof;
   }

   void beginFrame() {
      for (VehicleModels.Car car : this.cars.values()) {
         car.used = false;
      }
   }

   ModelInstance pose(
      long id, int style, String paint, float x, float z, float yaw, double distance, float speed, float steering, boolean braking, float night, boolean hero
   ) {
      style = Math.max(0, Math.min(this.variants.length - 1, style));
      if (this.variants[style] == null) {
         style %= 3;
      }

      VehicleModels.Car car = this.cars.get(id);
      if (car == null || car.style != style || (paint == null ? car.paint != null : !paint.equals(car.paint))) {
         car = new VehicleModels.Car(style, this.variants[style], paint);
         this.cars.put(id, car);
      }

      car.used = true;
      float spin = (float)(distance / this.variants[style].radius * 180.0 / Math.PI % 360.0);
      this.spinRotation.set(Vector3.X, spin);

      for (int i = 0; i < car.wheels.length; i++) {
         car.wheels[i].rotation.set(Vector3.Y, car.front[i] ? steering : 0.0F).mul(this.spinRotation);
      }

      car.model.calculateTransforms();
      float bob = (float)Math.sin(distance * 2.7) * 0.012F * Math.min(speed / 8.0F, 1.0F);
      car.model.transform.setToTranslation(x, 0.13F + bob, z).rotate(Vector3.Y, yaw);
      Material lamp = car.model.getMaterial("headlight");
      if (lamp != null) {
         ColorAttribute emission = (ColorAttribute)lamp.get(ColorAttribute.Emissive);
         if (emission != null) {
            emission.color.set(0.16F + 0.58F * night, 0.14F + 0.49F * night, 0.1F + 0.31F * night, 1.0F);
         }
      }

      Material brake = car.model.getMaterial("brake");
      if (brake != null) {
         ColorAttribute emission = (ColorAttribute)brake.get(ColorAttribute.Emissive);
         if (emission != null) {
            emission.color.set(braking ? 0.75F : 0.14F, braking ? 0.055F : 0.012F, 0.009F, 1.0F);
         }
      }

      blink(car, "blinkL", false);
      blink(car, "blinkR", false);
      if (car.doorsOpen) {
         for (int d = 0; d < DOORS.length; d++) {
            VehicleModels.Car.show(car.leaves[d], false);
            VehicleModels.Car.show(car.gaps[d], false);
         }

         car.doorsOpen = false;
      }

      return car.model;
   }

   private static void blink(VehicleModels.Car car, String side, boolean lit) {
      Material lens = car.model.getMaterial(side);
      if (lens != null) {
         ColorAttribute emission = (ColorAttribute)lens.get(ColorAttribute.Emissive);
         if (emission != null) {
            emission.color.set(lit ? 1.0F : 0.1F, lit ? 0.5F : 0.05F, lit ? 0.04F : 0.0F, 1.0F);
         }
      }
   }

   void signal(long id, boolean left, boolean right) {
      VehicleModels.Car car = this.cars.get(id);
      if (car != null) {
         blink(car, "blinkL", left);
         blink(car, "blinkR", right);
      }
   }

   void doors(long id, float[] open) {
      VehicleModels.Car car = this.cars.get(id);
      if (car != null) {
         boolean any = false;

         for (int d = 0; d < DOORS.length; d++) {
            boolean shown = open[d] > 0.01F && car.leaves[d].length > 0;
            VehicleModels.Car.show(car.leaves[d], shown);
            VehicleModels.Car.show(car.gaps[d], shown);
            if (shown) {
               for (Node node : car.leaves[d]) {
                  node.rotation.set(Vector3.Y, (d % 2 == 0 ? -66.0F : 66.0F) * Math.min(1.0F, open[d]));
               }
            }

            any |= shown;
         }

         if (any) {
            car.doorsOpen = true;
            car.model.calculateTransforms();
         }
      }
   }

   ModelInstance plate(ModelInstance car, int style, String text, boolean mirrored) {
      style = Math.max(0, Math.min(2, style));
      VehicleModels.Variant variant = this.variants[style];
      String plate = PlateArt.normalise(text);
      if (!plate.isEmpty() && variant != null && variant.plateRear != Float.MAX_VALUE) {
         String key = style + "|" + mirrored + "|" + plate;
         if (!key.equals(this.plateKey) || this.plateInstance == null) {
            this.disposePlate();
            Pixmap pixmap = new Pixmap(256, 64, Format.RGBA8888);
            int[] pixels = PlateArt.raster(plate, mirrored);

            for (int y = 0; y < 64; y++) {
               for (int x = 0; x < 256; x++) {
                  pixmap.drawPixel(x, y, pixels[y * 256 + x]);
               }
            }

            this.plateTexture = new Texture(new PixmapTextureData(pixmap, null, false, false, true));
            this.plateTexture.setFilter(TextureFilter.Linear, TextureFilter.Linear);
            float w = 0.27F;
            float y0 = variant.plateBottom - 0.012F;
            float y1 = variant.plateTop + 0.012F;
            float rear = variant.plateRear - 0.008F;
            float[] vertices = new float[]{
               w,
               y0,
               rear,
               0.0F,
               0.0F,
               -1.0F,
               0.0F,
               1.0F,
               -w,
               y0,
               rear,
               0.0F,
               0.0F,
               -1.0F,
               1.0F,
               1.0F,
               -w,
               y1,
               rear,
               0.0F,
               0.0F,
               -1.0F,
               1.0F,
               0.0F,
               w,
               y1,
               rear,
               0.0F,
               0.0F,
               -1.0F,
               0.0F,
               0.0F
            };
            Mesh mesh = new Mesh(
               VertexDataType.VertexBufferObjectSubData,
               true,
               4,
               6,
               new VertexAttribute[]{VertexAttribute.Position(), VertexAttribute.Normal(), VertexAttribute.TexCoords(0)}
            );
            mesh.setVertices(vertices);
            mesh.setIndices(new short[]{0, 1, 2, 0, 2, 3});
            Material material = new Material(
               "plate",
               new Attribute[]{
                  TextureAttribute.createDiffuse(this.plateTexture),
                  ColorAttribute.createDiffuse(Color.WHITE),
                  ColorAttribute.createSpecular(0.12F, 0.12F, 0.12F, 1.0F),
                  FloatAttribute.createShininess(16.0F)
               }
            );
            ModelBuilder builder = new ModelBuilder();
            builder.begin();
            builder.part("plate", mesh, 4, material);
            this.plateModel = builder.end();
            this.plateInstance = new ModelInstance(this.plateModel);
            this.plateKey = key;
         }

         this.plateInstance.transform.set(car.transform);
         return this.plateInstance;
      } else {
         return null;
      }
   }

   private void disposePlate() {
      if (this.plateModel != null) {
         this.plateModel.dispose();
      }

      if (this.plateTexture != null) {
         this.plateTexture.dispose();
      }

      this.plateModel = null;
      this.plateTexture = null;
      this.plateInstance = null;
      this.plateKey = "";
   }

   void endFrame() {
      Iterator<Entry<Long, VehicleModels.Car>> iterator = this.cars.entrySet().iterator();

      while (iterator.hasNext()) {
         if (!iterator.next().getValue().used) {
            iterator.remove();
         }
      }
   }

   public void dispose() {
      this.cars.clear();
      this.disposePlate();

      for (VehicleModels.Variant variant : this.variants) {
         if (variant != null && variant.model != null) {
            variant.model.dispose();
         }
      }
   }

   private static final class Car {
      final int style;
      final String paint;
      final ModelInstance model;
      final Node[] wheels;
      final boolean[] front;
      final Node[][] leaves = new Node[VehicleModels.DOORS.length][];
      final Node[][] gaps = new Node[VehicleModels.DOORS.length][];
      boolean used;
      boolean doorsOpen;

      Car(int style, VehicleModels.Variant variant, String paint) {
         this.style = style;
         this.paint = paint;
         this.model = new ModelInstance(variant.model);
         Material body = paint == null ? null : this.model.getMaterial("paint");
         if (body != null) {
            ColorAttribute diffuse = (ColorAttribute)body.get(ColorAttribute.Diffuse);
            if (diffuse != null) {
               diffuse.color.set(Color.valueOf(paint));
            }
         }

         this.wheels = new Node[variant.wheels.size];
         this.front = new boolean[this.wheels.length];

         for (int i = 0; i < this.wheels.length; i++) {
            VehicleModels.Wheel wheel = (VehicleModels.Wheel)variant.wheels.get(i);
            this.wheels[i] = this.model.getNode(wheel.node, true);
            this.front[i] = wheel.front;
         }

         for (int d = 0; d < VehicleModels.DOORS.length; d++) {
            this.leaves[d] = this.nodes(variant.leaves[d]);
            this.gaps[d] = this.nodes(variant.gaps[d]);
            show(this.leaves[d], false);
            show(this.gaps[d], false);
         }
      }

      private Node[] nodes(Array<String> ids) {
         Node[] result = new Node[ids.size];

         for (int i = 0; i < result.length; i++) {
            result[i] = this.model.getNode((String)ids.get(i), true);
         }

         return result;
      }

      static void show(Node[] nodes, boolean on) {
         for (Node node : nodes) {
            ArrayIterator var6 = node.parts.iterator();

            while (var6.hasNext()) {
               NodePart part = (NodePart)var6.next();
               part.enabled = on;
            }
         }
      }
   }

   private static final class Variant {
      Model model;
      float radius;
      float roof;
      float plateRear = Float.MAX_VALUE;
      float plateBottom;
      float plateTop;
      final Array<VehicleModels.Wheel> wheels = new Array();
      final Array<String>[] leaves = new Array[VehicleModels.DOORS.length];
      final Array<String>[] gaps = new Array[VehicleModels.DOORS.length];

      private Variant() {
         for (int i = 0; i < VehicleModels.DOORS.length; i++) {
            this.leaves[i] = new Array();
            this.gaps[i] = new Array();
         }
      }
   }

   private static final class Wheel {
      final String node;
      final boolean front;

      Wheel(String node, boolean front) {
         this.node = node;
         this.front = front;
      }
   }
}
