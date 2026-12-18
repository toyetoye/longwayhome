package com.sprocky.longwayhome.desktop;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Application.ApplicationType;
import com.badlogic.gdx.Graphics.GraphicsType;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Files;
import com.badlogic.gdx.backends.lwjgl3.OffscreenGL20;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Cubemap;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureArray;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.sprocky.longwayhome.core.CityHost;
import com.sprocky.longwayhome.core.FlagSet;
import com.sprocky.longwayhome.core.JourneyApplication;
import com.sprocky.longwayhome.core.JourneyPlatform;
import com.sprocky.longwayhome.core.ShowroomApplication;
import com.sprocky.longwayhome.core.SpaceApplication;
import com.sprocky.longwayhome.core.SpaceTour;
import com.sprocky.longwayhome.core.TrafficSimulation;
import com.sprocky.longwayhome.core.WorldProfile;
import com.sprocky.longwayhome.core.JourneyPlatform.Snapshot;
import com.sprocky.longwayhome.core.ShowroomApplication.Selection;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.IntBuffer;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.lwjgl.PointerBuffer;
import org.lwjgl.egl.EGL;
import org.lwjgl.egl.EGL10;
import org.lwjgl.egl.EGL14;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.Configuration;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;

public final class OffscreenCapture {
   private static final int EGL_PLATFORM_SURFACELESS_MESA = 12765;
   private static long frame;
   private static int renderWidth;
   private static int renderHeight;
   private static final int[] date = parseDate(System.getProperty("journey.date", ""));

   public static void main(String[] args) {
      int width = Integer.getInteger("journey.width", 1280);
      int height = Integer.getInteger("journey.height", 720);
      renderWidth = width;
      renderHeight = height;
      int frames = Integer.getInteger("journey.frames", 6);
      boolean transitionRequested = Boolean.getBoolean("journey.rotate")
         || System.getProperty("journey.transitionWidth") != null
         || System.getProperty("journey.transitionHeight") != null;
      int transitionWidth = Integer.getInteger("journey.transitionWidth", height);
      int transitionHeight = Integer.getInteger("journey.transitionHeight", width);
      int transitionCycles = Integer.getInteger("journey.transitionCycles", transitionRequested ? 1 : 0);
      int contextLossCount = Integer.getInteger("journey.contextLossCount", Boolean.getBoolean("journey.contextLoss") ? 1 : 0);
      if (width > 0 && height > 0 && transitionWidth > 0 && transitionHeight > 0 && transitionCycles >= 0 && contextLossCount >= 0 && frames >= 1) {
         String output = System.getProperty("journey.capture", "offscreen-journey.png");
         String framePath = System.getProperty("journey.frameDir");
         FileHandle frameDirectory = framePath == null ? null : new FileHandle(framePath);
         if (frameDirectory != null) {
            frameDirectory.mkdirs();
         }

         long display = 0L;
         long surface = 0L;
         long context = 0L;
         JourneyApplication journey = null;

         try {
            MemoryStack stack = MemoryStack.stackPush();

            label843: {
               label844: {
                  label845: {
                     try {
                        long platformDisplay = EGL10.eglGetProcAddress("eglGetPlatformDisplayEXT");
                        require(platformDisplay != 0L, "surfaceless display extension");
                        display = JNI.callPPP(12765, 0L, 0L, platformDisplay);
                        require(display != 0L, "surfaceless display");
                        IntBuffer major = stack.mallocInt(1);
                        IntBuffer minor = stack.mallocInt(1);
                        require(EGL14.eglInitialize(display, major, minor), "EGL initialization");
                        EGL.createDisplayCapabilities(display, major.get(0), minor.get(0));
                        PointerBuffer configs = stack.mallocPointer(1);
                        IntBuffer count = stack.mallocInt(1);
                        require(
                           EGL14.eglChooseConfig(
                                 display,
                                 stack.ints(
                                    new int[]{
                                       12339, 1, 12352, 8, 12324, 8, 12323, 8, 12322, 8, 12321, 8, 12325, Integer.getInteger("journey.depth", 24), 12344
                                    }
                                 ),
                                 configs,
                                 count
                              )
                              && count.get(0) > 0,
                           "pbuffer configuration"
                        );
                        require(EGL14.eglBindAPI(12450), "OpenGL API binding");
                        surface = EGL14.eglCreatePbufferSurface(display, configs.get(0), stack.ints(new int[]{12375, width, 12374, height, 12344}));
                        require(surface != 0L, "pbuffer creation");
                        context = EGL14.eglCreateContext(display, configs.get(0), 0L, stack.ints(12344));
                        require(context != 0L, "OpenGL context creation");
                        require(EGL14.eglMakeCurrent(display, surface, surface, context), "current context");
                        Configuration.OPENGL_EXPLICIT_INIT.set(true);
                        GL.create(EGL10::eglGetProcAddress);
                        GL.createCapabilities();
                        GdxNativesLoader.load();
                        Gdx.gl = Gdx.gl20 = new OffscreenGL20();
                        Gdx.files = new Lwjgl3Files();
                        Gdx.app = (Application)Proxy.newProxyInstance(
                           Application.class.getClassLoader(), new Class[]{Application.class}, OffscreenCapture::applicationCall
                        );
                        GLVersion version = new GLVersion(ApplicationType.Desktop, Gdx.gl.glGetString(7938), Gdx.gl.glGetString(7936), Gdx.gl.glGetString(7937));
                        Gdx.graphics = (Graphics)Proxy.newProxyInstance(
                           Graphics.class.getClassLoader(),
                           new Class[]{Graphics.class},
                           (proxy, method, values) -> graphicsCall(proxy, method, values, width, height, version)
                        );
                        System.out.println("EGL " + major.get(0) + "." + minor.get(0));
                        System.out.println("GL " + version.getDebugVersionString());
                        int baseline = BufferUtils.getAllocatedBytesUnsafe();
                        final OffscreenCapture.ReviewPlatform platform = new OffscreenCapture.ReviewPlatform();
                        if (Boolean.getBoolean("journey.showroom")) {
                           float turn = Float.parseFloat(System.getProperty("journey.turn", "0"));
                           ShowroomApplication room = new ShowroomApplication(new Selection() {
                              public int model() {
                                 return Integer.getInteger("journey.car", 0);
                              }

                              public int color() {
                                 return OffscreenCapture.carColor();
                              }

                              public String plate() {
                                 return System.getProperty("journey.plate", "");
                              }
                           });
                           room.create();
                           room.resize(width, height);
                           room.turn(turn);

                           for (int i = 0; i < Math.max(3, frames); i++) {
                              room.render();
                           }

                           requireNoGlError("showroom render");
                           capture(new FileHandle(output), width, height);
                           boolean calibrated = room.usesCalibratedScenicShader();
                           room.dispose();
                           System.out.println("SHOWROOM_SHADER=" + (calibrated ? "ScenicShaderProvider(JOURNEY_RIGID)" : "default"));
                           System.out.println("SHOWROOM captured");
                           break label843;
                        }

                        if ("space".equals(System.getProperty("journey.city"))) {
                           SpaceApplication space = new SpaceApplication(platform);
                           space.create();
                           space.tour().seek(Double.parseDouble(System.getProperty("journey.lap", "0")));
                           double run = Double.parseDouble(System.getProperty("journey.advance", "0"));

                           while (run > 0.0) {
                              double step = Math.min(run, 30.0);
                              space.tour().advance(step, platform.charging, platform.battery);
                              run -= step;
                           }

                           space.resize(width, height);
                           if (Boolean.getBoolean("journey.sweep")) {
                              int drawn = 0;

                              for (double t = 0.0; t < SpaceTour.LAP; t += 0.5) {
                                 space.tour().seek(t);
                                 space.render();
                                 drawn++;
                              }

                              requireNoGlError("space sweep");

                              for (double from : new double[]{0.0, 470.0, 560.0}) {
                                 space.tour().seek(from);

                                 for (int i = 0; i < 400; i++) {
                                    space.tour().advance(0.5, true, 50);
                                    space.render();
                                    drawn++;
                                 }

                                 for (int i = 0; i < 60; i++) {
                                    space.tour().advance(0.5, false, 50);
                                    space.render();
                                    drawn++;
                                 }

                                 requireNoGlError("space plugged sweep from " + from);
                              }

                              System.out.println("SWEEP_OK " + drawn + " frames " + space.diagnostics());
                           }

                           for (int i = 0; i < Math.max(2, frames); i++) {
                              space.render();
                           }

                           requireNoGlError("space render");

                           for (int recreation = 1; recreation <= contextLossCount; recreation++) {
                              space.pause();
                              require(EGL14.eglMakeCurrent(display, 0L, 0L, 0L), "context detachment");
                              require(EGL14.eglDestroyContext(display, context), "context destruction");
                              context = EGL14.eglCreateContext(display, configs.get(0), 0L, stack.ints(12344));
                              require(context != 0L, "replacement context");
                              require(EGL14.eglMakeCurrent(display, surface, surface, context), "replacement current context");
                              GL.setCapabilities(null);
                              GL.createCapabilities();
                              Mesh.invalidateAllMeshes(Gdx.app);
                              Texture.invalidateAllTextures(Gdx.app);
                              ShaderProgram.invalidateAllShaderPrograms(Gdx.app);
                              space.resume();

                              for (int i = 0; i < Math.max(2, frames); i++) {
                                 space.render();
                              }

                              requireNoGlError("space context recreation " + recreation);
                              System.out.println("CONTEXT_RECREATED " + recreation);
                           }

                           Gdx.gl.glFinish();
                           capture(new FileHandle(output), width, height);
                           System.out.println("STATE " + space.tour().toJson() + " " + space.tour().status());
                           System.out.println("RENDER_DIAGNOSTICS " + space.diagnostics());
                           space.dispose();
                           break label844;
                        }

                        String tour = System.getProperty("journey.switch");
                        if (tour != null) {
                           String[] stops = tour.split(",");
                           final String[] chosen = new String[]{stops[0]};
                           final HashMap<String, String> saved = new HashMap<>();
                           JourneyPlatform shared = new JourneyPlatform() {
                              public Snapshot snapshot() {
                                 return platform.snapshot();
                              }

                              public String load() {
                                 return "";
                              }

                              public void save(String state) {
                              }

                              public void report(String message) {
                              }

                              public String city() {
                                 return chosen[0];
                              }

                              public String load(String city) {
                                 String s = saved.get(city);
                                 return s == null ? "" : s;
                              }

                              public void save(String city, String state) {
                                 saved.put(city, state);
                              }
                           };
                           CityHost host = new CityHost(shared, stops[0]);
                           host.create();
                           host.resize(width, height);
                           double[] first = new double[stops.length];

                           for (int stop = 0; stop < stops.length; stop++) {
                              chosen[0] = stops[stop];
                              long began = System.nanoTime();

                              for (int i = 0; i < 24; i++) {
                                 host.render();
                              }

                              if (!stops[stop].equals(host.city())) {
                                 throw new IllegalStateException("Host stayed in " + host.city() + " when asked for " + stops[stop]);
                              }

                              JourneyApplication now = (JourneyApplication)host.current();
                              first[stop] = now.getSimulation().position();

                              for (int i = 0; i < (40 + stop * 7) * 4; i++) {
                                 now.getSimulation().advance(0.25, false, platform.battery);
                                 if (i % 4 == 0) {
                                    host.render();
                                 }
                              }

                              for (int ix = 0; ix < 90; ix++) {
                                 host.render();
                              }

                              requireNoGlError("destination " + stops[stop]);
                              Gdx.gl.glFinish();
                              capture(new FileHandle(output.replace(".png", "-" + stop + "-" + stops[stop] + ".png")), width, height);
                              System.out
                                 .println(
                                    "SWITCHED "
                                       + stops[stop]
                                       + " in "
                                       + (System.nanoTime() - began) / 1000000L
                                       + " ms at "
                                       + Math.round(first[stop])
                                       + " m, left at "
                                       + Math.round(now.getSimulation().position())
                                       + " m"
                                 );
                           }

                           host.pause();
                           host.dispose();
                           System.out.println("SAVED " + saved.keySet());
                           break label845;
                        }

                        FlagSet captureFlags = captureFlags();
                        journey = new JourneyApplication(platform, WorldProfile.byId(System.getProperty("journey.city", "riverside")), captureFlags);
                        journey.create();
                        journey.getSimulation().setTrafficDemand(TrafficSimulation.demandAt(platform.snapshot().timeHours, date[0]));
                        double advance = Double.parseDouble(System.getProperty("journey.advance", "0"));

                        while (advance > 0.0) {
                           double step = Math.min(advance, 120.0);
                           journey.advance(step, platform.charging, platform.battery);
                           advance -= step;
                        }

                        double unplugged = Double.parseDouble(System.getProperty("journey.unplugged", "0"));
                        if (unplugged > 0.0) {
                           platform.charging = false;

                           while (unplugged > 0.0) {
                              double step = Math.min(unplugged, 0.016666666666666666);
                              journey.advance(step, false, platform.battery);
                              unplugged -= step;
                           }
                        }

                        journey.resize(width, height);

                        for (frame = 0L; frame < frames; frame++) {
                           journey.render();
                           if (frameDirectory != null) {
                              capture(frameDirectory.child(String.format("frame-%05d.png", frame)), width, height);
                           }
                        }

                        requireNoGlError("initial render");
                        if (transitionCycles > 0 || contextLossCount > 0) {
                           capture(new FileHandle(output.replace(".png", "-before-recovery.png")), width, height);
                        }

                        double sweep = Double.parseDouble(System.getProperty("journey.sweepSeconds", "0"));

                        while (sweep > 0.0) {
                           double step = Math.min(sweep, 2.0);
                           journey.advance(step, platform.charging, platform.battery);
                           sweep -= step;
                           journey.render();
                           frame++;
                           requireNoGlError("streaming sweep");
                        }

                        for (int cycle = 0; cycle < transitionCycles; cycle++) {
                           for (int pass = 0; pass < 2; pass++) {
                              int rw = pass == 0 ? transitionWidth : width;
                              int rh = pass == 0 ? transitionHeight : height;
                              journey.pause();
                              long resized = EGL14.eglCreatePbufferSurface(display, configs.get(0), stack.ints(new int[]{12375, rw, 12374, rh, 12344}));
                              require(resized != 0L, "resized surface");
                              require(EGL14.eglMakeCurrent(display, resized, resized, context), "resized surface current");
                              require(EGL14.eglDestroySurface(display, surface), "retire old surface");
                              surface = resized;
                              renderWidth = rw;
                              renderHeight = rh;
                              journey.resize(rw, rh);
                              journey.resume();

                              for (int ix = 0; ix < 6; frame++) {
                                 journey.render();
                                 ix++;
                              }

                              requireNoGlError("surface transition cycle " + (cycle + 1) + " pass " + pass);
                              if (pass == 0 && cycle == 0) {
                                 capture(new FileHandle(output.replace(".png", "-rotated.png")), rw, rh);
                              }

                              System.out.println("RESIZED " + rw + "x" + rh);
                              System.out
                                 .println("SURFACE_TRANSITION cycle=" + (cycle + 1) + " phase=" + (pass == 0 ? "alternate" : "original") + " GL_NO_ERROR");
                           }
                        }

                        for (int recreation = 1; recreation <= contextLossCount; recreation++) {
                           journey.pause();
                           require(EGL14.eglMakeCurrent(display, 0L, 0L, 0L), "context detachment");
                           require(EGL14.eglDestroyContext(display, context), "context destruction");
                           context = EGL14.eglCreateContext(display, configs.get(0), 0L, stack.ints(12344));
                           require(context != 0L, "replacement context");
                           require(EGL14.eglMakeCurrent(display, surface, surface, context), "replacement current context");
                           GL.setCapabilities(null);
                           GL.createCapabilities();
                           Mesh.invalidateAllMeshes(Gdx.app);
                           Texture.invalidateAllTextures(Gdx.app);
                           Cubemap.invalidateAllCubemaps(Gdx.app);
                           TextureArray.invalidateAllTextureArrays(Gdx.app);
                           ShaderProgram.invalidateAllShaderPrograms(Gdx.app);
                           FrameBuffer.invalidateAllFrameBuffers(Gdx.app);
                           journey.resume();

                           for (int ix = 0; ix < frames; frame++) {
                              journey.render();
                              ix++;
                           }

                           requireNoGlError("context recreation " + recreation);
                           System.out.println("CONTEXT_RECREATED " + recreation);
                        }

                        Gdx.gl.glFinish();
                        requireNoGlError("capture");
                        System.out.println("FINAL_GL_NO_ERROR");
                        capture(new FileHandle(output), width, height);
                        int nativeBytes = BufferUtils.getAllocatedBytesUnsafe() - baseline;
                        System.out.println("CAPTURE " + output);
                        System.out.println("STATE " + journey.getSimulation().toJson());
                        System.out.println("EVENT" + journey.eventReport());
                        System.out.println("RENDER_DIAGNOSTICS " + journey.diagnostics());
                        System.out.println("UNSAFE_MESH_BYTES " + nativeBytes);
                     } catch (Throwable var48) {
                        if (stack != null) {
                           try {
                              stack.close();
                           } catch (Throwable var47) {
                              var48.addSuppressed(var47);
                           }
                        }

                        throw var48;
                     }

                     if (stack != null) {
                        stack.close();
                     }

                     return;
                  }

                  if (stack != null) {
                     stack.close();
                  }

                  return;
               }

               if (stack != null) {
                  stack.close();
               }

               return;
            }

            if (stack != null) {
               stack.close();
            }
         } finally {
            if (journey != null) {
               journey.dispose();
            }

            if (display != 0L) {
               EGL14.eglMakeCurrent(display, 0L, 0L, 0L);
               if (context != 0L) {
                  EGL14.eglDestroyContext(display, context);
               }

               if (surface != 0L) {
                  EGL14.eglDestroySurface(display, surface);
               }

               EGL14.eglTerminate(display);
            }
         }
      } else {
         throw new IllegalArgumentException("Positive surface sizes/frame count and nonnegative recovery counts are required");
      }
   }

   private static void require(boolean condition, String operation) {
      if (!condition) {
         throw new IllegalStateException(operation + " failed: EGL 0x" + Integer.toHexString(EGL14.eglGetError()));
      }
   }

   private static void requireNoGlError(String operation) {
      int error = Gdx.gl.glGetError();
      if (error != 0) {
         throw new IllegalStateException(operation + ": OpenGL error 0x" + Integer.toHexString(error));
      }
   }

   private static void capture(FileHandle output, int width, int height) {
      output.parent().mkdirs();
      Pixmap pixels = Pixmap.createFromFrameBuffer(0, 0, width, height);
      PixmapIO.writePNG(output, pixels, 6, true);
      pixels.dispose();
   }

   private static Object applicationCall(Object proxy, Method method, Object[] values) {
      String var3 = method.getName();
      switch (var3) {
         case "getType":
            return ApplicationType.Desktop;
         case "getGraphics":
            return Gdx.graphics;
         case "getFiles":
            return Gdx.files;
         case "getLogLevel":
            return 2;
         case "postRunnable":
            ((Runnable)values[0]).run();
            return null;
         case "log":
         case "debug":
         case "error":
            System.out.println(values[0] + ": " + values[1]);
            return null;
         default:
            return defaultCall(proxy, method, values);
      }
   }

   private static Object graphicsCall(Object proxy, Method method, Object[] values, int width, int height, GLVersion version) {
      String var6 = method.getName();
      switch (var6) {
         case "getWidth":
         case "getBackBufferWidth":
            return renderWidth;
         case "getHeight":
         case "getBackBufferHeight":
            return renderHeight;
         case "getDeltaTime":
         case "getRawDeltaTime":
            return 0.033333335F;
         case "getFramesPerSecond":
            return 30;
         case "getFrameId":
            return frame;
         case "getGL20":
            return Gdx.gl20;
         case "getGLVersion":
            return version;
         case "getType":
            return GraphicsType.LWJGL3;
         case "getDensity":
         case "getBackBufferScale":
            return 1.0F;
         case "isContinuousRendering":
            return true;
         case "supportsExtension":
            String extensions = Gdx.gl.glGetString(7939);
            return extensions != null && (" " + extensions + " ").contains(" " + values[0] + " ");
         default:
            return defaultCall(proxy, method, values);
      }
   }

   private static Object defaultCall(Object proxy, Method method, Object[] values) {
      if (method.getName().equals("hashCode")) {
         return System.identityHashCode(proxy);
      } else if (method.getName().equals("equals")) {
         return proxy == values[0];
      } else if (method.getName().equals("toString")) {
         return "EGL review " + proxy.getClass().getInterfaces()[0].getSimpleName();
      } else {
         Class<?> type = method.getReturnType();
         if (type == boolean.class) {
            return false;
         } else if (type == int.class) {
            return 0;
         } else if (type == long.class) {
            return 0L;
         } else if (type == float.class) {
            return 0.0F;
         } else {
            return type == double.class ? 0.0 : null;
         }
      }
   }

   private static int[] parseDate(String value) {
      if (value.isEmpty()) {
         return new int[]{-1, 1, 1};
      } else {
         LocalDate day = LocalDate.parse(value);
         return new int[]{(int)day.toEpochDay(), day.getMonthValue(), day.getDayOfMonth()};
      }
   }

   private static FlagSet captureFlags() {
      Map<String, Boolean> map = new HashMap<>();
      if (Boolean.getBoolean("journey.rigidV2")) {
         map.put(FlagSet.RENDER_RIGID_V2, Boolean.TRUE);
      }
      if (Boolean.getBoolean("journey.routeV2")) {
         map.put(FlagSet.ROUTE_SCHEMA_V2, Boolean.TRUE);
      }
      if (Boolean.getBoolean("journey.motionV2")) {
         map.put(FlagSet.MOTION_METRIC_V2, Boolean.TRUE);
      }
      return FlagSet.fromMap(map);
   }

   private static int carColor() {
      String value = System.getProperty("journey.carColor", "");
      return value.isEmpty() ? -1 : Integer.parseInt(value, 16);
   }

   private static final class ReviewPlatform implements JourneyPlatform {
      boolean charging = Boolean.getBoolean("journey.charging");
      final int battery = Integer.getInteger("journey.battery", 55);

      public Snapshot snapshot() {
         return new Snapshot(
               this.charging,
               this.battery,
               Boolean.getBoolean("journey.media"),
               Float.parseFloat(System.getProperty("journey.time", "15.5")),
               Integer.getInteger("journey.weather", 0),
               Boolean.getBoolean("journey.paused"),
               true,
               true,
               Integer.getInteger("journey.car", 0),
               OffscreenCapture.carColor(),
               System.getProperty("journey.plate", "")
            )
            .dated(OffscreenCapture.date[0], OffscreenCapture.date[1], OffscreenCapture.date[2])
            .scenic(!"false".equals(System.getProperty("journey.scenic")))
            .fares(!"false".equals(System.getProperty("journey.fares")));
      }

      public String load() {
         String checkpoint = System.getProperty("journey.checkpoint");
         if (checkpoint != null && !checkpoint.isBlank()) {
            FileHandle file = new FileHandle(checkpoint);
            if (file.exists() && !file.isDirectory()) {
               return file.readString("UTF-8");
            } else {
               throw new IllegalArgumentException("Checkpoint file is missing or is a directory: " + checkpoint);
            }
         } else {
            return "";
         }
      }

      public void save(String state) {
      }

      public void report(String message) {
         System.out.println(message);
      }
   }
}
