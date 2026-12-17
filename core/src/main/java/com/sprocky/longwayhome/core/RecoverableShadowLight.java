package com.sprocky.longwayhome.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalShadowLight;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;

/**
 * Context-restorable shadow map for the pinned libGDX 1.14.2 backend.
 *
 * Invariant: this scene owns exactly ONE framebuffer, the shadow map. Do not add
 * postprocessing or other FBOs without replacing this single-FBO recovery policy.
 *
 * In 1.14.2 GLFrameBuffer.invalidateAllFrameBuffers iterates a live registry while
 * build() adds the rebuilt framebuffer to that same registry. Detaching the old
 * registry before rebuilding prevents unbounded iteration. Clearing the obsolete
 * texture attachments ensures the shadow sampler uses the replacement context's
 * texture. The backend has already lost the old context, so old GL objects must
 * not be deleted by name in the replacement context.
 *
 * Regression: :desktop:captureOffscreen -Djourney.contextLossCount=3
 * -Djourney.capture=/absolute/path/context-restored.png. The test must render the
 * same scene after all three EGL recreations with GL_NO_ERROR and no unsafe mesh
 * allocations. This test is separate from Android service lifecycle testing.
 */
final class RecoverableShadowLight extends DirectionalShadowLight {
    RecoverableShadowLight(int width, int height, float viewportWidth, float viewportHeight,
                           float near, float far) {
        super(width, height, viewportWidth, viewportHeight, near, far);
        // The superclass creates its ordinary FBO. Replace it while this context
        // is current, so the temporary allocation is correctly disposed.
        fbo.dispose();
        fbo = new RecoverableFrameBuffer(width, height);
    }

    private static final class RecoverableFrameBuffer extends FrameBuffer {
        RecoverableFrameBuffer(int width, int height) {
            super(Pixmap.Format.RGBA8888, width, height, true);
        }

        @Override protected void build() {
            if (framebufferHandle != 0) {
                // Only this shadow FBO belongs to this app. The invalidation loop
                // retains its old one-entry array; super.build registers a fresh one.
                FrameBuffer.clearAllFrameBuffers(Gdx.app);
                textureAttachments.clear();
            }
            super.build();
        }
    }
}
