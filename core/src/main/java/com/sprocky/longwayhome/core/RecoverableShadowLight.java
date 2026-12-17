package com.sprocky.longwayhome.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap.Format;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalShadowLight;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;

final class RecoverableShadowLight extends DirectionalShadowLight {
   RecoverableShadowLight(int width, int height, float viewportWidth, float viewportHeight, float near, float far) {
      super(width, height, viewportWidth, viewportHeight, near, far);
      this.fbo.dispose();
      this.fbo = new RecoverableShadowLight.RecoverableFrameBuffer(width, height);
   }

   private static final class RecoverableFrameBuffer extends FrameBuffer {
      RecoverableFrameBuffer(int width, int height) {
         super(Format.RGBA8888, width, height, true);
      }

      protected void build() {
         if (this.framebufferHandle != 0) {
            FrameBuffer.clearAllFrameBuffers(Gdx.app);
            this.textureAttachments.clear();
         }

         super.build();
      }
   }
}
