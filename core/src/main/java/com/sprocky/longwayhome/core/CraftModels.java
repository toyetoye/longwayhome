package com.sprocky.longwayhome.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.Mesh.VertexDataType;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute;
import com.badlogic.gdx.graphics.g3d.model.Node;
import com.badlogic.gdx.graphics.g3d.model.NodePart;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.Array.ArrayIterator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map.Entry;

final class CraftModels implements Disposable {
   private final HashMap<String, CraftModels.Variant> variants = new HashMap<>();
   private final HashMap<Long, CraftModels.Craft> craft = new HashMap<>();
   private final Array<CraftModels.Craft> posed = new Array();

   private static Color color(JsonValue value) {
      float[] c = value.asFloatArray();
      return new Color(c[0], c[1], c[2], c.length > 3 ? c[3] : 1.0F);
   }

   void preload(String name) {
      this.variant(name);
   }

   float ride(String name) {
      return this.variant(name).ride;
   }

   private CraftModels.Variant variant(String name) {
      CraftModels.Variant found = this.variants.get(name);
      if (found == null) {
         found = this.load(name);
         this.variants.put(name, found);
      }

      return found;
   }

   private CraftModels.Variant load(String name) {
      JsonValue data = new JsonReader().parse(Gdx.files.internal("craft/" + name + ".json"));
      if (data.getInt("version", 0) != 1) {
         throw new IllegalArgumentException("Unsupported craft asset: " + name);
      } else {
         CraftModels.Variant result = new CraftModels.Variant();
         result.ride = data.getFloat("ride", 0.0F);
         HashMap<String, Material> materials = new HashMap<>();

         for (JsonValue item = data.get("materials").child; item != null; item = item.next) {
            Material material = new Material(item.getString("id"));
            material.set(ColorAttribute.createDiffuse(color(item.get("diffuse"))));
            material.set(ColorAttribute.createSpecular(color(item.get("specular"))));
            material.set(FloatAttribute.createShininess(item.getFloat("shininess", 24.0F)));
            material.set(ColorAttribute.createEmissive(item.has("emissive") ? color(item.get("emissive")) : new Color(0.0F, 0.0F, 0.0F, 1.0F)));
            materials.put(material.id, material);
         }

         ModelBuilder builder = new ModelBuilder();
         builder.begin();
         Array<Mesh> allocated = new Array();

         try {
            int n = 0;

            for (JsonValue part = data.get("parts").child; part != null; part = part.next) {
               float[] vertices = part.get("vertices").asFloatArray();
               int[] raw = part.get("indices").asIntArray();
               if (vertices.length % 6 != 0 || vertices.length / 6 > 65535) {
                  throw new IllegalArgumentException("Invalid craft vertex count: " + name);
               }

               short[] indices = new short[raw.length];

               for (int i = 0; i < raw.length; i++) {
                  if (raw[i] < 0 || raw[i] >= vertices.length / 6) {
                     throw new IllegalArgumentException("Invalid craft index: " + name);
                  }

                  indices[i] = (short)raw[i];
               }

               Mesh mesh = new Mesh(
                  VertexDataType.VertexBufferObjectSubData,
                  true,
                  vertices.length / 6,
                  indices.length,
                  new VertexAttribute[]{VertexAttribute.Position(), VertexAttribute.Normal()}
               );
               allocated.add(mesh);
               mesh.setVertices(vertices);
               mesh.setIndices(indices);
               Node node = builder.node();
               node.id = "part_" + n++;
               float[] pivot = part.get("pivot").asFloatArray();
               node.translation.set(pivot[0], pivot[1], pivot[2]);
               Material material = materials.get(part.getString("material"));
               if (material == null) {
                  throw new IllegalArgumentException("Unknown craft material: " + name);
               }

               builder.part(node.id, mesh, 4, material);
               String tag = part.getString("tag", null);
               if (tag != null) {
                  Array<String> nodes = result.tagged.get(tag);
                  if (nodes == null) {
                     nodes = new Array();
                     result.tagged.put(tag, nodes);
                  }

                  nodes.add(node.id);
                  String axis = part.getString("axis", null);
                  if (axis != null) {
                     result.axes.put(tag, "x".equals(axis) ? Vector3.X : ("y".equals(axis) ? Vector3.Y : Vector3.Z));
                  }
               }
            }

            result.model = builder.end();
            return result;
         } catch (Error | RuntimeException failure) {
            ArrayIterator part = allocated.iterator();

            while (part.hasNext()) {
               Mesh meshx = (Mesh)part.next();

               try {
                  meshx.dispose();
               } catch (Error | RuntimeException var19) {
                  if (var19 != failure) {
                     failure.addSuppressed(var19);
                  }
               }
            }

            throw failure;
         }
      }
   }

   void beginFrame() {
      for (CraftModels.Craft each : this.craft.values()) {
         each.used = false;
      }

      this.posed.clear();
   }

   CraftModels.Craft pose(String name, long slot, float x, float y, float z, float heading, float pitch) {
      Long key = (long)name.hashCode() << 32 ^ slot;
      CraftModels.Craft found = this.craft.get(key);
      if (found == null) {
         found = new CraftModels.Craft(name, this.variant(name));
         this.craft.put(key, found);
      }

      found.used = true;
      found.model.transform.setToTranslation(x, y, z).rotate(Vector3.Y, heading + 90.0F).rotate(Vector3.X, -pitch);
      this.posed.add(found);
      return found;
   }

   Array<CraftModels.Craft> endFrame() {
      ArrayIterator iterator = this.posed.iterator();

      while (iterator.hasNext()) {
         CraftModels.Craft each = (CraftModels.Craft)iterator.next();
         if (each.turned) {
            each.model.calculateTransforms();
            each.turned = false;
         }
      }

      Iterator<Entry<Long, CraftModels.Craft>> iteratorx = this.craft.entrySet().iterator();

      while (iteratorx.hasNext()) {
         if (!iteratorx.next().getValue().used) {
            iteratorx.remove();
         }
      }

      return this.posed;
   }

   int loaded() {
      return this.variants.size();
   }

   public void dispose() {
      this.craft.clear();
      this.posed.clear();

      for (CraftModels.Variant variant : this.variants.values()) {
         if (variant.model != null) {
            variant.model.dispose();
         }
      }

      this.variants.clear();
   }

   static final class Craft {
      final String name;
      final ModelInstance model;
      final float ride;
      private final HashMap<String, Node[]> tagged = new HashMap<>();
      private final HashMap<String, Vector3> axes;
      private final HashMap<String, String> painted = new HashMap<>();
      private boolean used;
      private boolean turned;

      Craft(String name, CraftModels.Variant variant) {
         this.name = name;
         this.ride = variant.ride;
         this.axes = variant.axes;
         this.model = new ModelInstance(variant.model);

         for (Entry<String, Array<String>> entry : variant.tagged.entrySet()) {
            Node[] nodes = new Node[entry.getValue().size];

            for (int i = 0; i < nodes.length; i++) {
               nodes[i] = this.model.getNode((String)entry.getValue().get(i), true);
            }

            this.tagged.put(entry.getKey(), nodes);
         }
      }

      CraftModels.Craft paint(String material, String rrggbb) {
         if (rrggbb.equals(this.painted.get(material))) {
            return this;
         } else {
            Material target = this.model.getMaterial(material);
            if (target != null) {
               ((ColorAttribute)target.get(ColorAttribute.Diffuse)).color.set(Color.valueOf(rrggbb));
            }

            this.painted.put(material, rrggbb);
            return this;
         }
      }

      CraftModels.Craft glow(String material, float r, float g, float b) {
         Material target = this.model.getMaterial(material);
         if (target != null) {
            ColorAttribute emission = (ColorAttribute)target.get(ColorAttribute.Emissive);
            if (emission != null) {
               emission.color.set(r, g, b, 1.0F);
            }
         }

         return this;
      }

      CraftModels.Craft show(String tag, boolean on) {
         Node[] nodes = this.tagged.get(tag);
         if (nodes != null) {
            for (Node node : nodes) {
               ArrayIterator var8 = node.parts.iterator();

               while (var8.hasNext()) {
                  NodePart part = (NodePart)var8.next();
                  part.enabled = on;
               }
            }
         }

         return this;
      }

      CraftModels.Craft spin(String tag, float degrees) {
         Node[] nodes = this.tagged.get(tag);
         Vector3 axis = this.axes.get(tag);
         if (nodes != null && axis != null) {
            for (Node node : nodes) {
               node.rotation.set(axis, degrees);
            }

            this.turned = true;
            return this;
         } else {
            return this;
         }
      }

      boolean has(String tag) {
         return this.tagged.containsKey(tag);
      }
   }

   private static final class Variant {
      Model model;
      float ride;
      final HashMap<String, Array<String>> tagged = new HashMap<>();
      final HashMap<String, Vector3> axes = new HashMap<>();
   }
}
