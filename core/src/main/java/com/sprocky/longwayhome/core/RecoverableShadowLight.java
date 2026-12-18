package com.sprocky.longwayhome.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap.Format;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalShadowLight;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.GLFrameBuffer;
import com.badlogic.gdx.utils.Array;

final class RecoverableShadowLight extends DirectionalShadowLight {
   RecoverableShadowLight(int width, int height, float viewportWidth, float viewportHeight, float near, float far) {
      super(width, height, viewportWidth, viewportHeight, near, far);
      this.fbo.dispose();
      this.fbo = new RecoverableShadowLight.RecoverableFrameBuffer(width, height);
   }

   @SuppressWarnings("rawtypes")
   static void deduplicateTrailingEntry(Array<GLFrameBuffer> managed, GLFrameBuffer entry) {
      if (managed == null || entry == null) {
         return;
      }
      int first = managed.indexOf(entry, true);
      if (first < 0) {
         return;
      }
      for (int i = managed.size - 1; i > first; i--) {
         if (managed.get(i) == entry) {
            managed.removeIndex(i);
         }
      }
   }

   private static final class RecoverableFrameBuffer extends FrameBuffer {
      RecoverableFrameBuffer(int width, int height) {
         super(Format.RGBA8888, width, height, true);
      }

      @Override
      protected void build() {
         if (this.framebufferHandle != 0) {
            this.textureAttachments.clear();
            this.colorBufferHandles.clear();
         }

         super.build();
         if (Gdx.app != null) {
            deduplicateTrailingEntry(buffers.get(Gdx.app), this);
         }
      }
   }
}
