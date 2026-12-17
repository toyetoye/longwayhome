package com.sprocky.longwayhome.desktop;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Files;
import com.badlogic.gdx.backends.lwjgl3.OffscreenGL20;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.sprocky.longwayhome.core.JourneyApplication;
import com.sprocky.longwayhome.core.JourneyPlatform;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.IntBuffer;
import org.lwjgl.PointerBuffer;
import org.lwjgl.egl.EGL;
import org.lwjgl.egl.EGL10;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.Configuration;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.JNI;
import static org.lwjgl.egl.EGL14.*;

/**
 * Runs the actual shared scene in a Mesa surfaceless EGL OpenGL pbuffer.
 * This is a deterministic art-review harness, not an Android lifecycle test.
 * The small Application/Graphics facades supply fixed time and viewport metadata;
 * all scene geometry, shaders, shadow maps and pixel rendering use real OpenGL.
 */
public final class OffscreenCapture {
    private static final int EGL_PLATFORM_SURFACELESS_MESA = 0x31DD;
    private static long frame;
    private static int renderWidth, renderHeight;

    public static void main(String[] args) {
        int width = Integer.getInteger("journey.width", 1280);
        int height = Integer.getInteger("journey.height", 720);
        renderWidth=width;renderHeight=height;
        int frames = Integer.getInteger("journey.frames", 6);
        boolean transitionRequested = Boolean.getBoolean("journey.rotate")
                || System.getProperty("journey.transitionWidth") != null
                || System.getProperty("journey.transitionHeight") != null;
        int transitionWidth = Integer.getInteger("journey.transitionWidth", height);
        int transitionHeight = Integer.getInteger("journey.transitionHeight", width);
        int transitionCycles = Integer.getInteger("journey.transitionCycles", transitionRequested ? 1 : 0);
        int contextLossCount = Integer.getInteger("journey.contextLossCount",
                Boolean.getBoolean("journey.contextLoss") ? 1 : 0);
        if (width <= 0 || height <= 0 || transitionWidth <= 0 || transitionHeight <= 0
                || transitionCycles < 0 || contextLossCount < 0 || frames < 1) {
            throw new IllegalArgumentException("Positive surface sizes/frame count and nonnegative recovery counts are required");
        }
        String output = System.getProperty("journey.capture", "offscreen-journey.png");
        String framePath = System.getProperty("journey.frameDir");
        FileHandle frameDirectory = framePath == null ? null : new FileHandle(framePath);
        if (frameDirectory != null) frameDirectory.mkdirs();
        long display = 0, surface = 0, context = 0;
        JourneyApplication journey = null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            // Client extensions precede display capabilities; resolve this extension
            // through EGL's documented entry-point loader before initializing a display.
            long platformDisplay = EGL10.eglGetProcAddress("eglGetPlatformDisplayEXT");
            require(platformDisplay != 0, "surfaceless display extension");
            display = JNI.callPPP(EGL_PLATFORM_SURFACELESS_MESA, 0L, 0L, platformDisplay);
            require(display != EGL_NO_DISPLAY, "surfaceless display");
            IntBuffer major = stack.mallocInt(1), minor = stack.mallocInt(1);
            require(eglInitialize(display, major, minor), "EGL initialization");
            EGL.createDisplayCapabilities(display, major.get(0), minor.get(0));
            PointerBuffer configs = stack.mallocPointer(1);
            IntBuffer count = stack.mallocInt(1);
            require(eglChooseConfig(display, stack.ints(
                    EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_BIT,
                    EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8,
                    EGL_DEPTH_SIZE, Integer.getInteger("journey.depth", 24), EGL_NONE), configs, count) && count.get(0) > 0,
                    "pbuffer configuration");
            require(eglBindAPI(EGL_OPENGL_API), "OpenGL API binding");
            surface = eglCreatePbufferSurface(display, configs.get(0),
                    stack.ints(EGL_WIDTH, width, EGL_HEIGHT, height, EGL_NONE));
            require(surface != EGL_NO_SURFACE, "pbuffer creation");
            context = eglCreateContext(display, configs.get(0), EGL_NO_CONTEXT, stack.ints(EGL_NONE));
            require(context != EGL_NO_CONTEXT, "OpenGL context creation");
            require(eglMakeCurrent(display, surface, surface, context), "current context");
            Configuration.OPENGL_EXPLICIT_INIT.set(true);
            GL.create(EGL10::eglGetProcAddress);
            GL.createCapabilities();
            GdxNativesLoader.load();
            Gdx.gl = Gdx.gl20 = new OffscreenGL20();
            Gdx.files = new Lwjgl3Files();
            Gdx.app = (Application)Proxy.newProxyInstance(Application.class.getClassLoader(),
                    new Class<?>[]{Application.class}, OffscreenCapture::applicationCall);
            GLVersion version = new GLVersion(Application.ApplicationType.Desktop,
                    Gdx.gl.glGetString(GL20.GL_VERSION), Gdx.gl.glGetString(GL20.GL_VENDOR),
                    Gdx.gl.glGetString(GL20.GL_RENDERER));
            Gdx.graphics = (Graphics)Proxy.newProxyInstance(Graphics.class.getClassLoader(),
                    new Class<?>[]{Graphics.class}, (proxy, method, values) ->
                            graphicsCall(proxy, method, values, width, height, version));
            System.out.println("EGL " + major.get(0) + "." + minor.get(0));
            System.out.println("GL " + version.getDebugVersionString());
            int baseline = com.badlogic.gdx.utils.BufferUtils.getAllocatedBytesUnsafe();
            ReviewPlatform platform = new ReviewPlatform();
            journey = new JourneyApplication(platform);
            journey.create();
            double advance = Double.parseDouble(System.getProperty("journey.advance", "0"));
            while (advance > 0) { double step=Math.min(advance,120); journey.getSimulation().advance(step, platform.charging, platform.battery); advance-=step; }
            journey.resize(width, height);
            for (frame = 0; frame < frames; frame++) {
                journey.render();
                if (frameDirectory != null) capture(frameDirectory.child(String.format("frame-%05d.png", frame)), width, height);
            }
            requireNoGlError("initial render");
            if(transitionCycles>0||contextLossCount>0) capture(new FileHandle(output.replace(".png","-before-recovery.png")),width,height);
            double sweep=Double.parseDouble(System.getProperty("journey.sweepSeconds","0"));
            while(sweep>0){
                double step=Math.min(sweep,2);journey.getSimulation().advance(step,platform.charging,platform.battery);sweep-=step;
                journey.render();frame++;requireNoGlError("streaming sweep");
            }
            for(int cycle=0;cycle<transitionCycles;cycle++){
                // Recreate only the pbuffer surface, retaining the context and
                // scene. The default remains one swapped-orientation round trip
                // for journey.rotate; explicit dimensions exercise a cover-like
                // to inner-like aspect change. This does not emulate Android
                // wallpaper engines, Samsung's host or its display callbacks.
                for(int pass=0;pass<2;pass++){
                    int rw=pass==0?transitionWidth:width,rh=pass==0?transitionHeight:height;
                    journey.pause();
                    long resized=eglCreatePbufferSurface(display,configs.get(0),stack.ints(EGL_WIDTH,rw,EGL_HEIGHT,rh,EGL_NONE));
                    require(resized!=EGL_NO_SURFACE,"resized surface");
                    require(eglMakeCurrent(display,resized,resized,context),"resized surface current");
                    require(eglDestroySurface(display,surface),"retire old surface");surface=resized;
                    renderWidth=rw;renderHeight=rh;journey.resize(rw,rh);
                    journey.resume();
                    for(int i=0;i<6;i++,frame++)journey.render();
                    requireNoGlError("surface transition cycle "+(cycle+1)+" pass "+pass);
                    if(pass==0&&cycle==0)capture(new FileHandle(output.replace(".png","-rotated.png")),rw,rh);
                    System.out.println("RESIZED "+rw+"x"+rh);
                    System.out.println("SURFACE_TRANSITION cycle="+(cycle+1)+" phase="+(pass==0?"alternate":"original")+" GL_NO_ERROR");
                }
            }
            for (int recreation = 1; recreation <= contextLossCount; recreation++) {
                journey.pause();
                require(eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT), "context detachment");
                require(eglDestroyContext(display, context), "context destruction");
                context = eglCreateContext(display, configs.get(0), EGL_NO_CONTEXT, stack.ints(EGL_NONE));
                require(context != EGL_NO_CONTEXT, "replacement context");
                require(eglMakeCurrent(display, surface, surface, context), "replacement current context");
                GL.setCapabilities(null);
                GL.createCapabilities();
                // Match AndroidGraphics.onSurfaceCreated's public resource recovery path.
                com.badlogic.gdx.graphics.Mesh.invalidateAllMeshes(Gdx.app);
                com.badlogic.gdx.graphics.Texture.invalidateAllTextures(Gdx.app);
                com.badlogic.gdx.graphics.Cubemap.invalidateAllCubemaps(Gdx.app);
                com.badlogic.gdx.graphics.TextureArray.invalidateAllTextureArrays(Gdx.app);
                com.badlogic.gdx.graphics.glutils.ShaderProgram.invalidateAllShaderPrograms(Gdx.app);
                com.badlogic.gdx.graphics.glutils.FrameBuffer.invalidateAllFrameBuffers(Gdx.app);
                journey.resume();
                for (int i = 0; i < frames; i++, frame++) journey.render();
                requireNoGlError("context recreation " + recreation);
                System.out.println("CONTEXT_RECREATED " + recreation);
            }
            Gdx.gl.glFinish();
            requireNoGlError("capture");
            System.out.println("FINAL_GL_NO_ERROR");
            capture(new FileHandle(output), width, height);
            int nativeBytes = com.badlogic.gdx.utils.BufferUtils.getAllocatedBytesUnsafe() - baseline;
            System.out.println("CAPTURE " + output);
            System.out.println("STATE " + journey.getSimulation().toJson());
            System.out.println("RENDER_DIAGNOSTICS " + journey.diagnostics());
            System.out.println("UNSAFE_MESH_BYTES " + nativeBytes);
        } finally {
            if (journey != null) journey.dispose();
            if (display != 0) {
                eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
                if (context != 0) eglDestroyContext(display, context);
                if (surface != 0) eglDestroySurface(display, surface);
                eglTerminate(display);
            }
        }
    }

    private static void require(boolean condition, String operation) {
        if (!condition) throw new IllegalStateException(operation + " failed: EGL 0x" + Integer.toHexString(eglGetError()));
    }

    private static void requireNoGlError(String operation) {
        int error = Gdx.gl.glGetError();
        if (error != GL20.GL_NO_ERROR) throw new IllegalStateException(operation + ": OpenGL error 0x" + Integer.toHexString(error));
    }

    private static void capture(FileHandle output, int width, int height) {
        output.parent().mkdirs();
        Pixmap pixels = Pixmap.createFromFrameBuffer(0, 0, width, height);
        PixmapIO.writePNG(output, pixels, 6, true);
        pixels.dispose();
    }

    private static Object applicationCall(Object proxy, Method method, Object[] values) {
        switch (method.getName()) {
            case "getType": return Application.ApplicationType.Desktop;
            case "getGraphics": return Gdx.graphics;
            case "getFiles": return Gdx.files;
            case "getLogLevel": return Application.LOG_INFO;
            case "postRunnable": ((Runnable)values[0]).run(); return null;
            case "log": case "debug": case "error":
                System.out.println(values[0] + ": " + values[1]); return null;
            default: return defaultCall(proxy, method, values);
        }
    }

    private static Object graphicsCall(Object proxy, Method method, Object[] values,
                                       int width, int height, GLVersion version) {
        switch (method.getName()) {
            case "getWidth": case "getBackBufferWidth": return renderWidth;
            case "getHeight": case "getBackBufferHeight": return renderHeight;
            case "getDeltaTime": case "getRawDeltaTime": return 1f/30f;
            case "getFramesPerSecond": return 30;
            case "getFrameId": return frame;
            case "getGL20": return Gdx.gl20;
            case "getGLVersion": return version;
            case "getType": return Graphics.GraphicsType.LWJGL3;
            case "getDensity": case "getBackBufferScale": return 1f;
            case "isContinuousRendering": return true;
            case "supportsExtension":
                String extensions = Gdx.gl.glGetString(GL20.GL_EXTENSIONS);
                return extensions != null && (" " + extensions + " ").contains(" " + values[0] + " ");
            default: return defaultCall(proxy, method, values);
        }
    }

    private static Object defaultCall(Object proxy, Method method, Object[] values) {
        if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
        if (method.getName().equals("equals")) return proxy == values[0];
        if (method.getName().equals("toString")) return "EGL review " + proxy.getClass().getInterfaces()[0].getSimpleName();
        Class<?> type = method.getReturnType();
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0f;
        if (type == double.class) return 0d;
        return null;
    }

    private static final class ReviewPlatform implements JourneyPlatform {
        final boolean charging = Boolean.getBoolean("journey.charging");
        final int battery = Integer.getInteger("journey.battery", 55);
        @Override public Snapshot snapshot() {
            return new Snapshot(charging, battery, Boolean.getBoolean("journey.media"),
                    Float.parseFloat(System.getProperty("journey.time", "15.5")),
                    Integer.getInteger("journey.weather", 0), Boolean.getBoolean("journey.paused"), true, true, Integer.getInteger("journey.car", 0));
        }
        @Override public String load() {
            String checkpoint = System.getProperty("journey.checkpoint");
            if (checkpoint == null || checkpoint.isBlank()) return "";
            FileHandle file = new FileHandle(checkpoint);
            if (!file.exists() || file.isDirectory()) {
                throw new IllegalArgumentException("Checkpoint file is missing or is a directory: " + checkpoint);
            }
            return file.readString("UTF-8");
        }
        @Override public void save(String state) { }
        @Override public void report(String message) { System.out.println(message); }
    }
}
