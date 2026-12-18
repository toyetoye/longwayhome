package com.sprocky.longwayhome.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.Mesh.VertexDataType;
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
   static final int TIER_NEAR = 0;
   static final int TIER_MID = 1;
   static final int TIER_FAR = 2;
   static final float MID_TIER_DIST = 45.0F;
   static final float FAR_TIER_DIST = 75.0F;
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
   private final boolean rigidV2;
   private RoadBend rigidBend;
   private final Vector3 rigidPos = new Vector3();
   private int lastFrameDrawCalls;
   private int plateBuilds;

   VehicleModels() {
      this(false, false);
   }

   VehicleModels(boolean cityTraffic) {
      this(cityTraffic, false);
   }

   VehicleModels(boolean cityTraffic, boolean rigidV2) {
      this.rigidV2 = rigidV2;
      try {
         StringBuilder summary = new StringBuilder();

         for (int i = 0; i < (cityTraffic ? this.variants.length : 4); i++) {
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

   void setRigidBend(RoadBend bend) {
      this.rigidBend = bend;
   }

   boolean isRigidV2() {
      return this.rigidV2;
   }

   int lastFrameDrawCalls() {
      return this.lastFrameDrawCalls;
   }

   int plateBuildCount() {
      return this.plateBuilds;
   }

   int liveCarCount() {
      return this.cars.size();
   }

   long variantSignature(int style) {
      if (style < 0 || style >= this.variants.length || this.variants[style] == null || this.variants[style].model == null) {
         return 0L;
      }
      Model model = this.variants[style].model;
      long hash = 1469598103934665603L;
      for (int i = 0; i < model.materials.size; i++) {
         Material mat = model.materials.get(i);
         ColorAttribute diff = (ColorAttribute) mat.get(ColorAttribute.Diffuse);
         if (diff != null) {
            hash = (hash * 1099511628211L) ^ Float.floatToRawIntBits(diff.color.r) ^ Float.floatToRawIntBits(diff.color.g) ^ Float.floatToRawIntBits(diff.color.b);
         }
         ColorAttribute em = (ColorAttribute) mat.get(ColorAttribute.Emissive);
         if (em != null) {
            hash = (hash * 1099511628211L) ^ Float.floatToRawIntBits(em.color.r);
         }
      }
      for (int i = 0; i < model.nodes.size; i++) {
         Node n = model.nodes.get(i);
         hash = (hash * 1099511628211L) ^ Float.floatToRawIntBits(n.translation.y) ^ Float.floatToRawIntBits(n.rotation.y);
      }
      return hash;
   }

   long allVariantsSignature() {
      long hash = 17L;
      for (int i = 0; i < this.variants.length; i++) {
         hash = hash * 31L + variantSignature(i);
      }
      return hash;
   }

   private void applyRigidTag(Material material) {
      if (this.rigidV2 && material != null) {
         material.set(ScenicShaderProvider.RigidAttribute.INSTANCE);
      }
   }

   int activeDrawCalls(int style) {
      return this.activeDrawCalls(style, TIER_NEAR);
   }

   int activeDrawCalls(int style, int tier) {
      style = Math.max(0, Math.min(this.variants.length - 1, style));
      VehicleModels.Variant v = this.variants[style];
      if (v == null || v.model == null) {
         return 0;
      }
      int clampedTier = Math.max(TIER_NEAR, Math.min(TIER_FAR, tier));
      return countDrawCalls(v.model.nodes, v, clampedTier);
   }

   private static int countDrawCalls(Array<Node> nodes, VehicleModels.Variant v, int tier) {
      int count = 0;
      for (int i = 0; i < nodes.size; i++) {
         Node node = nodes.get(i);
         String id = node.id == null ? "" : node.id;
         boolean isDoor = false;
         for (int d = 0; d < DOORS.length && !isDoor; d++) {
            if (v.leaves[d].contains(id, false) || v.gaps[d].contains(id, false)) {
               isDoor = true;
            }
         }
         if (!isDoor) {
            boolean includeNode = true;
            if (id.startsWith("wheel_")) {
               includeNode = tier == TIER_NEAR;
            } else if ("wheels_static".equals(id)) {
               includeNode = tier != TIER_NEAR;
            } else if (isDynamicLampNodeId(id)) {
               includeNode = tier != TIER_FAR;
            } else if ("lamps_static".equals(id)) {
               includeNode = tier == TIER_FAR;
            }
            if (includeNode) {
               count += node.parts.size;
            }
            if (node.hasChildren()) {
               for (Node child : node.getChildren()) {
                  count += countSubtreeDrawCalls(child, v, tier);
               }
            }
         }
      }
      return count;
   }

   private static int countSubtreeDrawCalls(Node node, VehicleModels.Variant v, int tier) {
      String id = node.id == null ? "" : node.id;
      for (int d = 0; d < DOORS.length; d++) {
         if (v.leaves[d].contains(id, false) || v.gaps[d].contains(id, false)) {
            return 0;
         }
      }
      boolean includeNode = true;
      if (id.startsWith("wheel_")) {
         includeNode = tier == TIER_NEAR;
      } else if ("wheels_static".equals(id)) {
         includeNode = tier != TIER_NEAR;
      } else if (isDynamicLampNodeId(id)) {
         includeNode = tier != TIER_FAR;
      } else if ("lamps_static".equals(id)) {
         includeNode = tier == TIER_FAR;
      }
      int count = includeNode ? node.parts.size : 0;
      if (node.hasChildren()) {
         for (Node child : node.getChildren()) {
            count += countSubtreeDrawCalls(child, v, tier);
         }
      }
      return count;
   }

   private static boolean keepDynamicMaterial(String matName) {
      return "paint".equals(matName)
         || "headlight".equals(matName)
         || "brake".equals(matName)
         || "blinkL".equals(matName)
         || "blinkR".equals(matName);
   }

   private static boolean isDynamicLampMaterial(String matName) {
      return "headlight".equals(matName)
         || "brake".equals(matName)
         || "blinkL".equals(matName)
         || "blinkR".equals(matName);
   }

   private static boolean isDynamicLampNodeId(String nodeId) {
      return nodeId.startsWith("dyn_headlight")
         || nodeId.startsWith("dyn_brake")
         || nodeId.startsWith("dyn_blinkL")
         || nodeId.startsWith("dyn_blinkR");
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

   private static final class DynamicBucket {
      final String matName;
      final Material material;
      final FloatArray verts = new FloatArray();
      final ShortArray indices = new ShortArray();
      int batchIdx;

      DynamicBucket(String matName, Material material) {
         this.matName = matName;
         this.material = material;
      }

      void append(float[] srcVerts, int[] srcIndices, float[] pivot) {
         int baseVertex = this.verts.size / 6;
         for (int i = 0; i < srcVerts.length; i += 6) {
            this.verts.add(srcVerts[i] + pivot[0]);
            this.verts.add(srcVerts[i + 1] + pivot[1]);
            this.verts.add(srcVerts[i + 2] + pivot[2]);
            this.verts.add(srcVerts[i + 3]);
            this.verts.add(srcVerts[i + 4]);
            this.verts.add(srcVerts[i + 5]);
         }
         for (int idx : srcIndices) {
            this.indices.add((short)(baseVertex + idx));
         }
      }

      boolean isEmpty() {
         return this.verts.size == 0;
      }

      int vertexCount() {
         return this.verts.size / 6;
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

   private static Mesh flushDynamicBucket(ModelBuilder builder, Array<Mesh> allocatedMeshes, String nodeId, DynamicBucket bucket) {
      Mesh mesh = new Mesh(
         VertexDataType.VertexBufferObjectSubData,
         true,
         bucket.vertexCount(),
         bucket.indices.size,
         new VertexAttribute[]{VertexAttribute.Position(), VertexAttribute.Normal()}
      );
      allocatedMeshes.add(mesh);
      mesh.setVertices(bucket.verts.items, 0, bucket.verts.size);
      mesh.setIndices(bucket.indices.items, 0, bucket.indices.size);
      Node node = builder.node();
      node.id = nodeId;
      builder.part(nodeId, mesh, 4, bucket.material);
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
            this.applyRigidTag(material);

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
            ColorBucket staticWheelsBucket = new ColorBucket();
            ColorBucket staticLampsBucket = new ColorBucket();
            LinkedHashMap<String, DynamicBucket> dynamicBuckets = new LinkedHashMap<>();
            LinkedHashMap<String, WheelGroup> wheelGroups = new LinkedHashMap<>();
            Material detailMat = new Material(
               "body_detail",
               new Attribute[]{
                  ColorAttribute.createDiffuse(Color.WHITE),
                  ColorAttribute.createSpecular(0.14F, 0.14F, 0.14F, 1.0F),
                  FloatAttribute.createShininess(22.0F)
               }
            );
            this.applyRigidTag(detailMat);
            Material glossMat = new Material(
               "body_gloss",
               new Attribute[]{
                  ColorAttribute.createDiffuse(Color.WHITE),
                  ColorAttribute.createSpecular(0.8F, 0.8F, 0.8F, 1.0F),
                  FloatAttribute.createShininess(96.0F)
               }
            );
            this.applyRigidTag(glossMat);
            Material wheelMat = new Material(
               "wheel_batched",
               new Attribute[]{
                  ColorAttribute.createDiffuse(Color.WHITE),
                  ColorAttribute.createSpecular(0.28F, 0.28F, 0.28F, 1.0F),
                  FloatAttribute.createShininess(32.0F)
               }
            );
            this.applyRigidTag(wheelMat);
            Material lampsStaticMat = new Material(
               "lamps_static",
               new Attribute[]{
                  ColorAttribute.createDiffuse(Color.WHITE),
                  ColorAttribute.createSpecular(0.25F, 0.25F, 0.25F, 1.0F),
                  FloatAttribute.createShininess(48.0F)
               }
            );
            this.applyRigidTag(lampsStaticMat);
            int detailBatchIdx = 0;
            int glossBatchIdx = 0;
            int staticWheelBatchIdx = 0;
            int staticLampBatchIdx = 0;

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
               if (door != null) {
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
                  for (int d = 0; d < DOORS.length; d++) {
                     if (DOORS[d].equals(door)) {
                        ("gap".equals(part.getString("role", "leaf")) ? result.gaps[d] : result.leaves[d]).add(node.id);
                     }
                  }
               } else if (!isWheel && keepDynamicMaterial(matName)) {
                  DynamicBucket dyn = dynamicBuckets.get(matName);
                  if (dyn == null) {
                     dyn = new DynamicBucket(matName, material);
                     dynamicBuckets.put(matName, dyn);
                  }
                  if (!dyn.isEmpty() && dyn.vertexCount() + vertices.length / 6 > 65000) {
                     String suffix = dyn.batchIdx == 0 ? "" : "_" + dyn.batchIdx;
                     flushDynamicBucket(builder, allocatedMeshes, "dyn_" + matName + suffix, dyn);
                     dyn.batchIdx++;
                  }
                  dyn.append(vertices, rawIndices, pivot);

                  if (isDynamicLampMaterial(matName)) {
                     ColorAttribute diff = (ColorAttribute)material.get(ColorAttribute.Diffuse);
                     float packed = (diff != null ? diff.color : Color.WHITE).toFloatBits();
                     if (!staticLampsBucket.isEmpty() && staticLampsBucket.vertexCount() + vertices.length / 6 > 65000) {
                        String suffix = staticLampBatchIdx == 0 ? "" : "_" + staticLampBatchIdx;
                        flushBucket(builder, allocatedMeshes, "lamps_static" + suffix, staticLampsBucket, lampsStaticMat, null);
                        staticLampBatchIdx++;
                     }
                     staticLampsBucket.append(vertices, rawIndices, pivot, true, packed);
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

                     if (!staticWheelsBucket.isEmpty() && staticWheelsBucket.vertexCount() + vertices.length / 6 > 65000) {
                        String suffix = staticWheelBatchIdx == 0 ? "" : "_" + staticWheelBatchIdx;
                        flushBucket(builder, allocatedMeshes, "wheels_static" + suffix, staticWheelsBucket, wheelMat, null);
                        staticWheelBatchIdx++;
                     }
                     staticWheelsBucket.append(vertices, rawIndices, pivot, true, packed);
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

            for (DynamicBucket dyn : dynamicBuckets.values()) {
               if (!dyn.isEmpty()) {
                  String suffix = dyn.batchIdx == 0 ? "" : "_" + dyn.batchIdx;
                  flushDynamicBucket(builder, allocatedMeshes, "dyn_" + dyn.matName + suffix, dyn);
               }
            }

            if (!staticLampsBucket.isEmpty()) {
               String suffix = staticLampBatchIdx == 0 ? "" : "_" + staticLampBatchIdx;
               flushBucket(builder, allocatedMeshes, "lamps_static" + suffix, staticLampsBucket, lampsStaticMat, null);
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

            if (!staticWheelsBucket.isEmpty()) {
               String suffix = staticWheelBatchIdx == 0 ? "" : "_" + staticWheelBatchIdx;
               flushBucket(builder, allocatedMeshes, "wheels_static" + suffix, staticWheelsBucket, wheelMat, null);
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

            // Parent sprung body geometry under a dedicated sprung_body node while keeping
            // spinning/static wheel nodes anchored at root level on the road contact plane.
            Node sprungBody = new Node();
            sprungBody.id = "sprung_body";
            Array<Node> bodyNodes = new Array<>();
            Array<Node> wheelRootNodes = new Array<>();
            for (int i = 0; i < result.model.nodes.size; i++) {
               Node node = result.model.nodes.get(i);
               String id = node.id == null ? "" : node.id;
               if (id.startsWith("wheel_") || "wheels_static".equals(id)) {
                  wheelRootNodes.add(node);
               } else {
                  bodyNodes.add(node);
               }
            }
            result.model.nodes.clear();
            for (int i = 0; i < bodyNodes.size; i++) {
               sprungBody.addChild(bodyNodes.get(i));
            }
            result.model.nodes.add(sprungBody);
            for (int i = 0; i < wheelRootNodes.size; i++) {
               result.model.nodes.add(wheelRootNodes.get(i));
            }
            result.model.calculateTransforms();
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
      this.lastFrameDrawCalls = 0;
      for (VehicleModels.Car car : this.cars.values()) {
         car.used = false;
      }
   }

   ModelInstance pose(
      long id, int style, String paint, float x, float z, float yaw, double distance, float speed, float steering, boolean braking, float night, boolean hero
   ) {
      return this.pose(id, style, paint, x, z, yaw, distance, speed, steering, braking, night, hero, 0.0F, 0.0F, 0.0F, hero ? 0.0F : 25.0F);
   }

   ModelInstance pose(
      long id,
      int style,
      String paint,
      float x,
      float z,
      float yaw,
      double distance,
      float speed,
      float steering,
      boolean braking,
      float night,
      boolean hero,
      float pitchDeg,
      float rollDeg,
      float heaveM,
      float distanceToHero
   ) {
      style = Math.max(0, Math.min(this.variants.length - 1, style));
      int variantIdx = style == HeroFleet.NYC_CAB ? 0 : style;
      String effectivePaint = paint;
      if (style == HeroFleet.NYC_CAB && (effectivePaint == null || effectivePaint.isEmpty())) {
         effectivePaint = "f0b429";
      }
      if (this.variants[variantIdx] == null) {
         variantIdx %= 3;
      }

      VehicleModels.Car car = this.cars.get(id);
      if (car == null || car.style != style || (effectivePaint == null ? car.paint != null : !effectivePaint.equals(car.paint))) {
         car = new VehicleModels.Car(style, this.variants[variantIdx], effectivePaint);
         this.cars.put(id, car);
      }

      car.used = true;
      int tier = hero
         ? TIER_NEAR
         : (distanceToHero > FAR_TIER_DIST ? TIER_FAR : ((distanceToHero > MID_TIER_DIST || speed < 0.05F) ? TIER_MID : TIER_NEAR));
      car.applyTier(tier);
      this.lastFrameDrawCalls += car.tierDrawCalls;

      if (tier == TIER_NEAR) {
         float spin = (float)(distance / this.variants[variantIdx].radius * 180.0 / Math.PI % 360.0);
         this.spinRotation.set(Vector3.X, spin);

         for (int i = 0; i < car.wheels.length; i++) {
            car.wheels[i].rotation.set(Vector3.Y, car.front[i] ? steering : 0.0F).mul(this.spinRotation);
         }
      }

      if (car.sprungBody != null) {
         car.sprungBody.translation.set(0.0F, heaveM, 0.0F);
         car.sprungBody.rotation.setEulerAngles(0.0F, pitchDeg, rollDeg);
      }

      car.model.calculateTransforms();
      float y = 0.13F;
      if (this.rigidV2 && this.rigidBend != null) {
         float worldYaw = this.rigidBend.rigidPose(x, y, z, yaw, true, this.rigidPos);
         car.model.transform.setToTranslation(this.rigidPos).rotate(Vector3.Y, worldYaw);
      } else {
         car.model.transform.setToTranslation(x, y, z).rotate(Vector3.Y, yaw);
      }

      if (car.headlightEmissive != null) {
         car.headlightEmissive.color.set(0.16F + 0.58F * night, 0.14F + 0.49F * night, 0.1F + 0.31F * night, 1.0F);
      }

      if (car.brakeEmissive != null) {
         car.brakeEmissive.color.set(braking ? 0.75F : 0.14F, braking ? 0.055F : 0.012F, 0.009F, 1.0F);
      }

      blink(car, true, false);
      blink(car, false, false);
      if (car.doorsOpen) {
         for (int d = 0; d < DOORS.length; d++) {
            VehicleModels.Car.show(car.leaves[d], false);
            VehicleModels.Car.show(car.gaps[d], false);
         }

         car.doorsOpen = false;
      }

      return car.model;
   }

   private static void blink(VehicleModels.Car car, boolean left, boolean lit) {
      ColorAttribute emission = left ? car.blinkLEmissive : car.blinkREmissive;
      if (emission != null) {
         emission.color.set(lit ? 1.0F : 0.1F, lit ? 0.5F : 0.05F, lit ? 0.04F : 0.0F, 1.0F);
      }
   }

   void applyOpticsAndFinish(ModelInstance carInstance, String finishId, String opticsId, float night, FlagSet flags) {
      if (carInstance == null || flags == null || !flags.isEnabled(FlagSet.ATELIER_OPTICS)) {
         return;
      }
      VehicleOptics.FinishProfile finish = VehicleOptics.resolveFinish(finishId, flags);
      Material paintMat = carInstance.getMaterial("paint");
      if (paintMat != null) {
         Attribute spec = paintMat.get(ColorAttribute.Specular);
         if (spec instanceof ColorAttribute) {
            float s = Math.max(0.05F, Math.min(0.95F, 0.36F * finish.specularScale()));
            ((ColorAttribute)spec).color.set(s, s, s, 1.0F);
         }
         Attribute shine = paintMat.get(FloatAttribute.Shininess);
         if (shine instanceof FloatAttribute) {
            ((FloatAttribute)shine).value = finish.shininess();
         }
      }
      VehicleOptics.OpticsProfile optics = VehicleOptics.resolveOptics(opticsId, flags);
      ColorAttribute emissive = VehicleModels.Car.emissiveOf(carInstance.getMaterial("headlight"));
      if (emissive != null) {
         emissive.color.set(
            0.12F + optics.emissiveR() * night,
            0.10F + optics.emissiveG() * night,
            0.08F + optics.emissiveB() * night,
            1.0F
         );
      }
   }

   void signal(long id, boolean left, boolean right) {
      VehicleModels.Car car = this.cars.get(id);
      if (car != null) {
         blink(car, true, left);
         blink(car, false, right);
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
      return this.plate(car, style, text, Compat.PLATE_PLAIN, mirrored);
   }

   ModelInstance plate(ModelInstance car, int style, String text, String plateStyle, boolean mirrored) {
      int variantIdx = style == HeroFleet.NYC_CAB ? 0 : (style == HeroFleet.DANFO ? 3 : Math.max(0, Math.min(2, style)));
      if (this.variants[variantIdx] == null) {
         variantIdx %= 3;
      }
      String resolvedStyle = Compat.normalizePlateStyle(plateStyle);
      VehicleModels.Variant variant = this.variants[variantIdx];
      String plate = PlateArt.normalise(text);
      if (!plate.isEmpty() && variant != null && variant.plateRear != Float.MAX_VALUE) {
         String key = style + "|" + resolvedStyle + "|" + mirrored + "|" + plate;
         if (!key.equals(this.plateKey) || this.plateInstance == null) {
            this.disposePlate();
            this.plateTexture = new Texture(
               PersonalArt.managedRaster(
                  PlateArt.WIDTH,
                  PlateArt.HEIGHT,
                  () -> PlateArt.rasterStyledOpaque(plate, resolvedStyle, mirrored)
               )
            );
            this.plateTexture.setFilter(TextureFilter.Linear, TextureFilter.Linear);
            this.plateBuilds++;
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
            this.applyRigidTag(material);
            ModelBuilder builder = new ModelBuilder();
            builder.begin();
            builder.part("plate", mesh, 4, material);
            this.plateModel = builder.end();
            this.plateInstance = new ModelInstance(this.plateModel);
            this.plateKey = key;
         }

         this.plateInstance.transform.set(car.transform);
         Node sprung = car.getNode("sprung_body", false);
         if (sprung != null) {
            this.plateInstance.transform.mul(sprung.localTransform);
         }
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
      final Node sprungBody;
      final Node[] wheels;
      final boolean[] front;
      final Node[][] leaves = new Node[VehicleModels.DOORS.length][];
      final Node[][] gaps = new Node[VehicleModels.DOORS.length][];
      final ColorAttribute headlightEmissive;
      final ColorAttribute brakeEmissive;
      final ColorAttribute blinkLEmissive;
      final ColorAttribute blinkREmissive;
      final NodePart[] spinningWheelParts;
      final NodePart[] staticWheelParts;
      final NodePart[] dynamicLampParts;
      final NodePart[] staticLampParts;
      final int alwaysOnPartsCount;
      int currentTier = -1;
      int tierDrawCalls;
      boolean used;
      boolean doorsOpen;

      Car(int style, VehicleModels.Variant variant, String paint) {
         this.style = style;
         this.paint = paint;
         this.model = new ModelInstance(variant.model);
         this.sprungBody = this.model.getNode("sprung_body", false);
         Material body = paint == null ? null : this.model.getMaterial("paint");
         if (body != null) {
            ColorAttribute diffuse = (ColorAttribute)body.get(ColorAttribute.Diffuse);
            if (diffuse != null) {
               diffuse.color.set(Color.valueOf(paint));
            }
         }

         this.headlightEmissive = emissiveOf(this.model.getMaterial("headlight"));
         this.brakeEmissive = emissiveOf(this.model.getMaterial("brake"));
         this.blinkLEmissive = emissiveOf(this.model.getMaterial("blinkL"));
         this.blinkREmissive = emissiveOf(this.model.getMaterial("blinkR"));

         this.wheels = new Node[variant.wheels.size];
         this.front = new boolean[this.wheels.length];

         for (int i = 0; i < this.wheels.length; i++) {
            VehicleModels.Wheel wheel = (VehicleModels.Wheel)variant.wheels.get(i);
            this.wheels[i] = this.model.getNode(wheel.node, false);
            this.front[i] = wheel.front;
         }

         for (int d = 0; d < VehicleModels.DOORS.length; d++) {
            this.leaves[d] = this.nodes(variant.leaves[d]);
            this.gaps[d] = this.nodes(variant.gaps[d]);
            show(this.leaves[d], false);
            show(this.gaps[d], false);
         }

         Array<NodePart> spinParts = new Array<>();
         Array<NodePart> statWheelParts = new Array<>();
         Array<NodePart> dynLampParts = new Array<>();
         Array<NodePart> statLampParts = new Array<>();
         int[] alwaysOn = new int[1];
         collectSubtreeParts(this.model.nodes, variant, spinParts, statWheelParts, dynLampParts, statLampParts, alwaysOn);
         this.spinningWheelParts = spinParts.toArray(NodePart.class);
         this.staticWheelParts = statWheelParts.toArray(NodePart.class);
         this.dynamicLampParts = dynLampParts.toArray(NodePart.class);
         this.staticLampParts = statLampParts.toArray(NodePart.class);
         this.alwaysOnPartsCount = alwaysOn[0];
         this.applyTier(VehicleModels.TIER_NEAR);
      }

      private static ColorAttribute emissiveOf(Material mat) {
         return mat == null ? null : (ColorAttribute)mat.get(ColorAttribute.Emissive);
      }

      private static void collectSubtreeParts(
         Array<Node> nodes,
         VehicleModels.Variant v,
         Array<NodePart> spinWheels,
         Array<NodePart> statWheels,
         Array<NodePart> dynLamps,
         Array<NodePart> statLamps,
         int[] alwaysOn
      ) {
         for (int i = 0; i < nodes.size; i++) {
            collectNodeParts(nodes.get(i), v, spinWheels, statWheels, dynLamps, statLamps, alwaysOn);
         }
      }

      private static void collectNodeParts(
         Node node,
         VehicleModels.Variant v,
         Array<NodePart> spinWheels,
         Array<NodePart> statWheels,
         Array<NodePart> dynLamps,
         Array<NodePart> statLamps,
         int[] alwaysOn
      ) {
         String id = node.id == null ? "" : node.id;
         boolean isDoor = false;
         for (int d = 0; d < VehicleModels.DOORS.length && !isDoor; d++) {
            if (v.leaves[d].contains(id, false) || v.gaps[d].contains(id, false)) {
               isDoor = true;
            }
         }
         if (!isDoor) {
            for (int i = 0; i < node.parts.size; i++) {
               NodePart part = node.parts.get(i);
               if (id.startsWith("wheel_")) {
                  spinWheels.add(part);
               } else if (id.startsWith("wheels_static")) {
                  statWheels.add(part);
               } else if (VehicleModels.isDynamicLampNodeId(id)) {
                  dynLamps.add(part);
               } else if (id.startsWith("lamps_static")) {
                  statLamps.add(part);
               } else {
                  alwaysOn[0]++;
               }
            }
            if (node.hasChildren()) {
               for (Node child : node.getChildren()) {
                  collectNodeParts(child, v, spinWheels, statWheels, dynLamps, statLamps, alwaysOn);
               }
            }
         }
      }

      void applyTier(int tier) {
         if (this.currentTier == tier) {
            return;
         }
         this.currentTier = tier;
         boolean nearWheels = tier == VehicleModels.TIER_NEAR || this.staticWheelParts.length == 0;
         boolean farLamps = tier == VehicleModels.TIER_FAR && this.staticLampParts.length > 0;
         setPartsEnabled(this.spinningWheelParts, nearWheels);
         setPartsEnabled(this.staticWheelParts, !nearWheels);
         setPartsEnabled(this.dynamicLampParts, !farLamps);
         setPartsEnabled(this.staticLampParts, farLamps);
         this.tierDrawCalls = this.alwaysOnPartsCount
            + (nearWheels ? this.spinningWheelParts.length : this.staticWheelParts.length)
            + (farLamps ? this.staticLampParts.length : this.dynamicLampParts.length);
      }

      private static void setPartsEnabled(NodePart[] parts, boolean enabled) {
         for (int i = 0; i < parts.length; i++) {
            parts[i].enabled = enabled;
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
