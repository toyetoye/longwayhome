package com.sprocky.longwayhome.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.g3d.Attribute;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshBuilder;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import java.util.HashMap;

final class CityKit implements Disposable {
   enum SlotKind {
      BILLBOARD,
      POLE_BANNER,
      SHOP_FASCIA,
      HOME_WINDOW
   }
   static final int WINDOW_LIT = 0;
   static final int WINDOW_DARK = 1;
   static final int BALCONY = 2;
   static final int AIRCON = 3;
   static final int BLANK = 4;
   static final int GROUND_WALL = 5;
   static final int GROUND_DOOR = 6;
   static final int PARAPET = 7;
   static final int ZINC_RUST = 0;
   static final int ZINC_GREY = 1;
   static final int ROOF_CONCRETE = 2;
   static final int BLOCKWORK = 3;
   static final int FENCE = 4;
   static final int BOARD = 5;
   static final int LONGSPAN_RED = 6;
   static final int LONGSPAN_BLUE = 7;
   final String id;
   final Texture atlas;
   final Material material;
   final float bayWidth;
   final float floorHeight;
   final float groundHeight;
   final float parapetHeight;
   final int schemes;
   final int shops;
   final int shopRow;
   final int miscRow;
   private final float cell;
   private final float pad;
   private final float size;
   private final boolean mirrored;
   private final HashMap<String, Material> slotMaterials = new HashMap<>();
   private final HashMap<String, Texture> ownedSlotTextures = new HashMap<>();
   private StreetPhenology.FloraState activePhenology;

   CityKit(String id) {
      this(id, false);
   }

   CityKit(String id, boolean mirrored) {
      this.id = id;
      this.mirrored = mirrored;
      JsonValue kit = new JsonReader().parse(Gdx.files.internal("cities/" + id + "/kit.json"));
      this.size = kit.getFloat("size");
      this.cell = kit.getFloat("cell");
      this.pad = kit.getFloat("pad");
      this.bayWidth = kit.getFloat("bayWidth");
      this.floorHeight = kit.getFloat("floorHeight");
      this.groundHeight = kit.getFloat("groundHeight");
      this.parapetHeight = kit.getFloat("parapetHeight");
      this.schemes = kit.get("schemes").size;
      this.shops = kit.getInt("shops");
      this.shopRow = kit.getInt("shopRow");
      this.miscRow = kit.getInt("miscRow");
      if (kit.get("schemeColumns").size == 8 && kit.get("misc").size == 8) {
         this.atlas = new Texture(Gdx.files.internal("cities/" + id + "/" + kit.getString("atlas")), true);
         this.atlas.setFilter(TextureFilter.MipMapLinearLinear, TextureFilter.Linear);
         this.material = new Material(
            new Attribute[]{
               ColorAttribute.createDiffuse(1.0F, 1.0F, 1.0F, 1.0F),
               TextureAttribute.createDiffuse(this.atlas),
               ColorAttribute.createSpecular(0.09F, 0.1F, 0.1F, 1.0F),
               FloatAttribute.createShininess(28.0F),
               ColorAttribute.createEmissive(0.0F, 0.0F, 0.0F, 1.0F)
            }
         );
         this.material.id = "journey-window";
      } else {
         throw new IllegalStateException("City kit layout does not match CityKit columns: " + id);
      }
   }

   void cell(MeshBuilder builder, int column, int row) {
      float u = (column * this.cell + this.pad) / this.size;
      float v = (row * this.cell + this.pad) / this.size;
      float span = (this.cell - 2.0F * this.pad) / this.size;
      if (this.mirrored) {
         builder.setUVRange(u + span, v, u, v + span);
      } else {
         builder.setUVRange(u, v, u + span, v + span);
      }
   }

   float u(int column, float across) {
      if (this.mirrored) {
         across = 1.0F - across;
      }

      return (column * this.cell + this.pad + across * (this.cell - 2.0F * this.pad)) / this.size;
   }

   float v(int row, float down) {
      return (row * this.cell + this.pad + down * (this.cell - 2.0F * this.pad)) / this.size;
   }

   void fullCell(MeshBuilder builder) {
      if (this.mirrored) {
         builder.setUVRange(1.0F, 0.0F, 0.0F, 1.0F);
      } else {
         builder.setUVRange(0.0F, 0.0F, 1.0F, 1.0F);
      }
   }

   boolean isMirrored() {
      return this.mirrored;
   }

   void setSlotTexture(String slotKey, Texture texture, boolean owned) {
      this.clearSlot(slotKey);
      Material custom = new Material(
         new Attribute[]{
            ColorAttribute.createDiffuse(1.0F, 1.0F, 1.0F, 1.0F),
            TextureAttribute.createDiffuse(texture),
            ColorAttribute.createSpecular(0.09F, 0.1F, 0.1F, 1.0F),
            FloatAttribute.createShininess(28.0F),
            ColorAttribute.createEmissive(0.0F, 0.0F, 0.0F, 1.0F)
         }
      );
      custom.id = "journey-slot";
      this.slotMaterials.put(slotKey, custom);
      if (owned) {
         this.ownedSlotTextures.put(slotKey, texture);
      }
   }

   void clearSlot(String slotKey) {
      this.slotMaterials.remove(slotKey);
      Texture prev = this.ownedSlotTextures.remove(slotKey);
      if (prev != null) {
         prev.dispose();
      }
   }

   boolean bindManagedSlot(SlotRegistry registry, String slotId, String activePackDigest, TextureData textureData) {
      if (registry == null || textureData == null || !registry.canBindUserArt(slotId, activePackDigest)) {
         return false;
      }
      Texture texture = new Texture(textureData);
      texture.setFilter(TextureFilter.Linear, TextureFilter.Linear);
      this.setSlotTexture(slotId, texture, true);
      return true;
   }

   boolean bindCornerSign(SlotRegistry registry, String city, String activePackDigest, TextureData textureData) {
      if (registry == null) {
         return false;
      }
      String slotId = registry.userSlotForCity(city);
      if (slotId == null) {
         return false;
      }
      return this.bindManagedSlot(registry, slotId, activePackDigest, textureData);
   }

   boolean bindHomeWindow(SlotRegistry registry, String city, String activePackDigest, TextureData textureData) {
      if (registry == null) {
         return false;
      }
      String slotId = registry.homeWindowSlotForCity(city);
      if (slotId == null) {
         return false;
      }
      return this.bindManagedSlot(registry, slotId, activePackDigest, textureData);
   }

   boolean hasCustomMaterial(String slotKey) {
      return this.slotMaterials.containsKey(slotKey);
   }

   Material materialFor(SlotKind kind, String slotKey) {
      Material custom = this.slotMaterials.get(slotKey);
      return custom != null ? custom : this.material;
   }

   void setPhenology(StreetPhenology.FloraState flora) {
      this.activePhenology = flora;
   }

   StreetPhenology.FloraState activePhenology() {
      return this.activePhenology;
   }

   public void dispose() {
      this.atlas.dispose();

      for (Texture tex : this.ownedSlotTextures.values()) {
         tex.dispose();
      }

      this.ownedSlotTextures.clear();
      this.slotMaterials.clear();
   }
}
