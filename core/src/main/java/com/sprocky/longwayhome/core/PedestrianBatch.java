package com.sprocky.longwayhome.core;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.Mesh.VertexDataType;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.g3d.Attribute;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Renderable;
import com.badlogic.gdx.graphics.g3d.RenderableProvider;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshBuilder;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.Pool;
import java.util.HashMap;

final class PedestrianBatch implements RenderableProvider, Disposable {
   private static final int MAX_VERTS = 32000;
   private static final int MAX_INDICES = 65535;
   private static final int STRIDE = 7;
   private static final String[] SHAPES = new String[]{
      "limb", "shoe", "hips", "skirt", "torso", "torsoF", "head", "hair", "wrap", "sphere", "box", "cylinder", "cone"
   };
   private final HashMap<String, Template> templates = new HashMap<>();
   private final Array<Slab> slabs = new Array();
   private final Material material;
   private final Vector3 dir = new Vector3();
   private final Quaternion rot = new Quaternion();
   private final float[] rotMat = new float[16];
   private int activeSlabs;
   private int partCount;

   PedestrianBatch() {
      this.material = new Material(
         "pedestrians_batched",
         new Attribute[]{
            ColorAttribute.createDiffuse(Color.WHITE),
            ColorAttribute.createSpecular(0.09F, 0.1F, 0.1F, 1.0F),
            FloatAttribute.createShininess(28.0F)
         }
      );

      for (String shape : SHAPES) {
         this.templates.put(shape, buildTemplate(shape));
      }
   }

   private static Template buildTemplate(String shape) {
      MeshBuilder g = new MeshBuilder();
      g.begin(9L, 4);
      JourneyApplication.buildShape(g, shape);
      Mesh mesh = g.end();
      float[] verts = new float[mesh.getNumVertices() * 6];
      short[] inds = new short[mesh.getNumIndices()];
      mesh.getVertices(verts);
      mesh.getIndices(inds);
      mesh.dispose();
      return new Template(verts, inds);
   }

   void begin() {
      this.activeSlabs = 0;
      this.partCount = 0;
      if (this.slabs.size == 0) {
         this.slabs.add(new Slab());
      }

      ((Slab)this.slabs.get(0)).reset();
      this.activeSlabs = 1;
   }

   private Slab slabFor(Template tpl) {
      Slab current = (Slab)this.slabs.get(this.activeSlabs - 1);
      if (current.vertCount + tpl.vCount <= MAX_VERTS && current.idxCount + tpl.iCount <= MAX_INDICES) {
         return current;
      } else {
         Slab next;
         if (this.activeSlabs < this.slabs.size) {
            next = (Slab)this.slabs.get(this.activeSlabs);
            next.reset();
         } else {
            next = new Slab();
            this.slabs.add(next);
         }

         this.activeSlabs++;
         return next;
      }
   }

   void addPart(String shape, float packedColor, float tx, float ty, float tz, float yawDeg, float sx, float sy, float sz) {
      Template tpl = this.templates.get(shape);
      if (tpl != null) {
         Slab slab = this.slabFor(tpl);
         float cs = MathUtils.cosDeg(yawDeg);
         float sn = MathUtils.sinDeg(yawDeg);
         float isx = Math.abs(sx) > 1.0E-4F ? 1.0F / sx : 1.0F;
         float isy = Math.abs(sy) > 1.0E-4F ? 1.0F / sy : 1.0F;
         float isz = Math.abs(sz) > 1.0E-4F ? 1.0F / sz : 1.0F;
         int baseVert = slab.vertCount;
         int vo = baseVert * STRIDE;
         float[] src = tpl.posNorm;
         float[] dst = slab.vertices;

         for (int i = 0; i < src.length; i += 6) {
            float vx = src[i] * sx;
            float vy = src[i + 1] * sy;
            float vz = src[i + 2] * sz;
            dst[vo++] = tx + vx * cs + vz * sn;
            dst[vo++] = ty + vy;
            dst[vo++] = tz + vz * cs - vx * sn;
            float nx = src[i + 3] * isx;
            float ny = src[i + 4] * isy;
            float nz = src[i + 5] * isz;
            float len = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (len > 1.0E-5F) {
               float inv = 1.0F / len;
               nx *= inv;
               ny *= inv;
               nz *= inv;
            }

            dst[vo++] = nx * cs + nz * sn;
            dst[vo++] = ny;
            dst[vo++] = nz * cs - nx * sn;
            dst[vo++] = packedColor;
         }

         slab.vertCount += tpl.vCount;
         int io = slab.idxCount;
         short[] sIdx = tpl.indices;
         short[] dIdx = slab.indices;

         for (int i = 0; i < sIdx.length; i++) {
            dIdx[io++] = (short)(baseVert + sIdx[i]);
         }

         slab.idxCount = io;
         this.partCount++;
      }
   }

   void addSegment(String shape, float packedColor, float ax, float ay, float az, float bx, float by, float bz, float width) {
      Template tpl = this.templates.get(shape);
      if (tpl != null) {
         float dx = bx - ax;
         float dy = by - ay;
         float dz = bz - az;
         float length = (float)Math.sqrt(dx * dx + dy * dy + dz * dz);
         if (!(length < 1.0E-4F)) {
            this.dir.set(dx, dy, dz).scl(1.0F / length);
            this.rot.setFromCross(Vector3.Y, this.dir);
            this.rot.toMatrix(this.rotMat);
            float m00 = this.rotMat[0];
            float m01 = this.rotMat[4];
            float m02 = this.rotMat[8];
            float m10 = this.rotMat[1];
            float m11 = this.rotMat[5];
            float m12 = this.rotMat[9];
            float m20 = this.rotMat[2];
            float m21 = this.rotMat[6];
            float m22 = this.rotMat[10];
            float mx = (ax + bx) * 0.5F;
            float my = (ay + by) * 0.5F;
            float mz = (az + bz) * 0.5F;
            float iw = Math.abs(width) > 1.0E-4F ? 1.0F / width : 1.0F;
            float il = 1.0F / length;
            Slab slab = this.slabFor(tpl);
            int baseVert = slab.vertCount;
            int vo = baseVert * STRIDE;
            float[] src = tpl.posNorm;
            float[] dst = slab.vertices;

            for (int i = 0; i < src.length; i += 6) {
               float vx = src[i] * width;
               float vy = src[i + 1] * length;
               float vz = src[i + 2] * width;
               dst[vo++] = mx + m00 * vx + m01 * vy + m02 * vz;
               dst[vo++] = my + m10 * vx + m11 * vy + m12 * vz;
               dst[vo++] = mz + m20 * vx + m21 * vy + m22 * vz;
               float nx = src[i + 3] * iw;
               float ny = src[i + 4] * il;
               float nz = src[i + 5] * iw;
               float len = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
               if (len > 1.0E-5F) {
                  float inv = 1.0F / len;
                  nx *= inv;
                  ny *= inv;
                  nz *= inv;
               }

               dst[vo++] = m00 * nx + m01 * ny + m02 * nz;
               dst[vo++] = m10 * nx + m11 * ny + m12 * nz;
               dst[vo++] = m20 * nx + m21 * ny + m22 * nz;
               dst[vo++] = packedColor;
            }

            slab.vertCount += tpl.vCount;
            int io = slab.idxCount;
            short[] sIdx = tpl.indices;
            short[] dIdx = slab.indices;

            for (int i = 0; i < sIdx.length; i++) {
               dIdx[io++] = (short)(baseVert + sIdx[i]);
            }

            slab.idxCount = io;
            this.partCount++;
         }
      }
   }

   void end() {
      for (int i = 0; i < this.activeSlabs; i++) {
         Slab slab = (Slab)this.slabs.get(i);
         if (slab.idxCount > 0) {
            slab.mesh.setVertices(slab.vertices, 0, slab.vertCount * STRIDE);
            slab.mesh.setIndices(slab.indices, 0, slab.idxCount);
         }
      }
   }

   int partCount() {
      return this.partCount;
   }

   int slabCount() {
      int nonEmpty = 0;

      for (int i = 0; i < this.activeSlabs; i++) {
         if (((Slab)this.slabs.get(i)).idxCount > 0) {
            nonEmpty++;
         }
      }

      return nonEmpty;
   }

   public void getRenderables(Array<Renderable> out, Pool<Renderable> pool) {
      for (int i = 0; i < this.activeSlabs; i++) {
         Slab slab = (Slab)this.slabs.get(i);
         if (slab.idxCount > 0) {
            Renderable r = (Renderable)pool.obtain();
            r.worldTransform.idt();
            r.meshPart.id = "pedestrians_" + i;
            r.meshPart.mesh = slab.mesh;
            r.meshPart.offset = 0;
            r.meshPart.size = slab.idxCount;
            r.meshPart.primitiveType = GL20.GL_TRIANGLES;
            r.material = this.material;
            r.environment = null;
            r.shader = null;
            out.add(r);
         }
      }
   }

   public void dispose() {
      for (Slab slab : this.slabs) {
         slab.mesh.dispose();
      }

      this.slabs.clear();
   }

   private static final class Template {
      final float[] posNorm;
      final short[] indices;
      final int vCount;
      final int iCount;

      Template(float[] posNorm, short[] indices) {
         this.posNorm = posNorm;
         this.indices = indices;
         this.vCount = posNorm.length / 6;
         this.iCount = indices.length;
      }
   }

   private static final class Slab {
      final Mesh mesh = new Mesh(
         VertexDataType.VertexBufferObjectSubData,
         false,
         MAX_VERTS,
         MAX_INDICES,
         new VertexAttribute[]{VertexAttribute.Position(), VertexAttribute.Normal(), VertexAttribute.ColorPacked()}
      );
      final float[] vertices = new float[MAX_VERTS * STRIDE];
      final short[] indices = new short[MAX_INDICES];
      int vertCount;
      int idxCount;

      void reset() {
         this.vertCount = 0;
         this.idxCount = 0;
      }
   }
}
