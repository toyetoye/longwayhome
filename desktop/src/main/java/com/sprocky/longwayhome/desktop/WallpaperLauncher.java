package com.sprocky.longwayhome.desktop;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics.DisplayMode;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Graphics;
import com.sprocky.longwayhome.core.CityHost;
import com.sprocky.longwayhome.core.CityWeather;
import com.sprocky.longwayhome.core.FlagSet;
import com.sprocky.longwayhome.core.JourneyPlatform;
import com.sprocky.longwayhome.core.OwnerState;
import com.sprocky.longwayhome.core.PresentationEvents;
import com.sprocky.longwayhome.core.JourneyPlatform.Snapshot;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.swing.JOptionPane;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeWin32;

public final class WallpaperLauncher {
   public static void main(String[] args) throws Exception {
      DioramaMode.Mode launchMode = DioramaMode.fromArgs(args);
      boolean windowed = launchMode == DioramaMode.Mode.WINDOW;
      boolean diorama = launchMode == DioramaMode.Mode.DIORAMA;
      boolean handoff = false;

      for (String argument : args) {
         if ("--handoff".equals(argument)) {
            handoff = true;
         }
      }

      Path home = home();
      Files.createDirectories(home);
      AtomicCheckpoint.cleanupOrphanTemps(home);
      DesktopOwnership ownership = DesktopOwnership.tryAcquire(
         home,
         handoff,
         DesktopOwnership.DEFAULT_HANDOFF_TIMEOUT_MS,
         launchMode.label()
      );
      if (ownership == null) {
         System.out.println("Already running.");
         if (!GraphicsEnvironment.isHeadless()) {
            JOptionPane.showMessageDialog(
               null,
               "The Long Way Home is already running.\n\nRight-click the yellow car icon in your Windows system tray (bottom-right, or click the ^ arrow) to switch cities or close the running wallpaper first.",
               "The Long Way Home",
               JOptionPane.INFORMATION_MESSAGE
            );
         }
      } else {
         final boolean behind = launchMode == DioramaMode.Mode.WALLPAPER && WindowsDesktop.available();
         WallpaperLauncher.Settings settings = new WallpaperLauncher.Settings(home);
         final WallpaperLauncher.DesktopPlatform platform = new WallpaperLauncher.DesktopPlatform(
            settings, home, !behind && !diorama && !WindowsDesktop.available() ? null : new WindowsDesktop()
         );
         Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
         configuration.setTitle("The Long Way Home");
         DisplayMode screen = Lwjgl3ApplicationConfiguration.getDisplayMode();
         if (behind) {
            configuration.setDecorated(false);
            configuration.setResizable(false);
            configuration.setInitialVisible(false);
            configuration.setWindowedMode(screen.width, screen.height);
            configuration.setWindowPosition(0, 0);
         } else if (diorama) {
            configuration.setDecorated(false);
            configuration.setResizable(false);
            configuration.setWindowedMode(DioramaMode.DIORAMA_WIDTH, DioramaMode.DIORAMA_HEIGHT);
            configuration.setWindowPosition(
               Math.max(0, screen.width - DioramaMode.DIORAMA_WIDTH - 24),
               Math.max(0, screen.height - DioramaMode.DIORAMA_HEIGHT - 64)
            );
         } else {
            configuration.setWindowedMode(Math.min(1280, screen.width * 3 / 4), Math.min(720, screen.height * 3 / 4));
         }

         configuration.useVsync(true);
         configuration.setForegroundFPS(30);
         configuration.setIdleFPS(30);
         configuration.disableAudio(true);
         configuration.setBackBufferConfig(8, 8, 8, 8, 24, 0, 0);
         final CityHost host = new CityHost(platform, "lagos");
         final FlagSet flags = FlagSet.releaseV1();
         Runnable toggleDiorama = flags.isEnabled(FlagSet.WINDOWS_DIORAMA)
            ? () -> DioramaMode.launchHandoffRestart(
               home,
               DioramaMode.nextRestartTarget(launchMode),
               () -> Gdx.app.postRunnable(() -> Gdx.app.exit()),
               platform::log
            )
            : null;
         Tray tray = Tray.open(settings, () -> Gdx.app.postRunnable(() -> Gdx.app.exit()), toggleDiorama, diorama, platform::log);
         DesktopHotkeys hotkeys = flags.isEnabled(FlagSet.WINDOWS_HOTKEYS) && platform.windows != null
            ? DesktopHotkeys.start(
               platform.windows,
               () -> settings.set("presenter_freeze", String.valueOf(!settings.flag("presenter_freeze", false))),
               () -> {
                  String current = settings.text("city", "lagos");
                  String[] cities = CityHost.CITIES;
                  int nextIdx = 0;
                  for (int i = 0; i < cities.length; i++) {
                     if (cities[i].equals(current)) {
                        nextIdx = (i + 1) % cities.length;
                        break;
                     }
                  }
                  settings.set("city", cities[nextIdx]);
               },
               platform::log
            )
            : null;

         try {
            new Lwjgl3Application(
               new ApplicationListener() {
                  private long parent;
                  private long checked;
                  private int width;
                  private int height;
                  private volatile long glfwWindow;
                  private volatile long win32Hwnd;
                  private volatile boolean quiescent;
                  private volatile boolean presenterFrozen = settings.flag("presenter_freeze", false);
                  private volatile boolean watcherRunning;
                  private Thread quiescenceWatcher;
                  private volatile PresentationEvents.State presentationState = new PresentationEvents.State(
                     0.5F,
                     0.5F,
                     0.0F,
                     0.0F,
                     behind ? PresentationEvents.SurfaceMode.DESKTOP_WALLPAPER : PresentationEvents.SurfaceMode.DESKTOP_WINDOW,
                     true,
                     0,
                     0
                  );

                  public void create() {
                     host.create();
                     host.onPresentationEvent(this.presentationState);
                     this.glfwWindow = ((Lwjgl3Graphics)Gdx.graphics).getWindow().getWindowHandle();
                     if (platform.windows != null) {
                        this.win32Hwnd = GLFWNativeWin32.glfwGetWin32Window(this.glfwWindow);
                     }
                     if (behind) {
                        this.place();
                     } else if (diorama && platform.windows != null && this.win32Hwnd != 0L) {
                        platform.windows.setTopMost(this.win32Hwnd, true);
                     }
                     this.startQuiescenceWatcher();
                  }

                  private void startQuiescenceWatcher() {
                     this.watcherRunning = true;
                     this.quiescenceWatcher = new Thread(() -> {
                        while (this.watcherRunning) {
                           boolean frozen = settings.flag("presenter_freeze", false);
                           this.presenterFrozen = frozen;
                           boolean wantQuiesce = frozen;
                           if (!wantQuiesce && platform.windows != null) {
                              try {
                                 wantQuiesce = platform.windows.isQuiescent(this.win32Hwnd, behind);
                              } catch (Throwable ignored) {
                              }
                           }
                           boolean was = this.quiescent;
                           if (wantQuiesce != was) {
                              this.quiescent = wantQuiesce;
                              if (wantQuiesce) {
                                 if (Gdx.graphics != null) {
                                    Gdx.graphics.setContinuousRendering(false);
                                 }
                                 if (Gdx.app != null) {
                                    Gdx.app.postRunnable(() -> {
                                       if (this.quiescent) {
                                          this.presentationState = this.presentationState.withVisibility(false);
                                          host.onPresentationEvent(this.presentationState);
                                          if (!host.isPaused()) {
                                             host.pause();
                                          }
                                          if (Gdx.graphics != null) {
                                             Gdx.graphics.setContinuousRendering(false);
                                          }
                                       }
                                    });
                                 }
                              } else {
                                 if (Gdx.app != null) {
                                    Gdx.app.postRunnable(() -> {
                                       if (!this.quiescent) {
                                          this.presentationState = this.presentationState.withVisibility(true);
                                          host.onPresentationEvent(this.presentationState);
                                          if (host.isPaused()) {
                                             host.resume();
                                          }
                                          if (Gdx.graphics != null) {
                                             Gdx.graphics.setContinuousRendering(true);
                                             Gdx.graphics.requestRendering();
                                          }
                                       }
                                    });
                                 }
                              }
                           }
                           try {
                              Thread.sleep(this.quiescent ? WindowsDesktop.QUIESCENT_SLEEP_MS : WindowsDesktop.ACTIVE_POLL_MS);
                           } catch (InterruptedException ignored) {
                              if (!this.watcherRunning) {
                                 break;
                              }
                           }
                        }
                     }, "LongWayHome-Quiescence");
                     this.quiescenceWatcher.setDaemon(true);
                     this.quiescenceWatcher.start();
                  }

                  private void place() {
                     StringBuilder log = new StringBuilder();

                     try {
                        long window = this.win32Hwnd != 0L ? this.win32Hwnd : GLFWNativeWin32.glfwGetWin32Window(this.glfwWindow);
                        this.width = Gdx.graphics.getBackBufferWidth();
                        this.height = Gdx.graphics.getBackBufferHeight();
                        this.parent = platform.windows.embed(window, this.width, this.height, log);
                        log.append(this.parent != 0L ? "placed behind the icons " : "could not find the desktop ")
                           .append(this.width)
                           .append('x')
                           .append(this.height);
                        if (this.parent == 0L) {
                           GLFW.glfwShowWindow(this.glfwWindow);
                        }
                     } catch (Throwable var4) {
                        log.append("placing failed: ").append(var4);
                     }

                     platform.log(log.toString());
                  }

                  public void resize(int w, int h) {
                     this.presentationState = this.presentationState.withViewport(w, h);
                     host.onPresentationEvent(this.presentationState);
                     host.resize(w, h);
                  }

                  public void render() {
                     if (this.quiescent || this.presenterFrozen || settings.flag("presenter_freeze", false)) {
                        if (!host.isPaused()) {
                           host.pause();
                        }
                        Gdx.graphics.setContinuousRendering(false);
                        return;
                     }
                     host.render();
                     long now = System.nanoTime();
                     if (behind && this.parent != 0L && now - this.checked > 2000000000L) {
                        this.checked = now;
                        if (!platform.windows.alive(this.parent)) {
                           platform.log("the desktop restarted: closing");
                           Gdx.app.exit();
                        }
                     }
                  }

                  public void pause() {
                     if (!host.isPaused()) {
                        host.pause();
                     }
                  }

                  public void resume() {
                     if (!this.quiescent && host.isPaused()) {
                        host.resume();
                     }
                  }

                  public void dispose() {
                     this.watcherRunning = false;
                     if (this.quiescenceWatcher != null) {
                        this.quiescenceWatcher.interrupt();
                     }
                     host.dispose();
                  }
               },
               configuration
            );
         } finally {
            if (hotkeys != null) {
               hotkeys.close();
            }
            if (tray != null) {
               tray.close();
            }

            ownership.close();
         }

         System.exit(0);
      }
   }

   static Path home() {
      String chosen = System.getProperty("journey.home");
      if (chosen != null && !chosen.isEmpty()) {
         return Paths.get(chosen);
      } else {
         String roaming = System.getenv("APPDATA");
         return roaming != null && !roaming.isEmpty() ? Paths.get(roaming, "LongWayHome") : Paths.get(System.getProperty("user.home", "."), ".longwayhome");
      }
   }

   static final class DesktopPlatform implements JourneyPlatform {
      final WindowsDesktop windows;
      private final WallpaperLauncher.Settings settings;
      private final Path home;
      private final ConcurrentHashMap<String, String> states = new ConcurrentHashMap<>();
      private volatile Snapshot current;
      private volatile long sampled;
      private String lastReport = "";

      DesktopPlatform(WallpaperLauncher.Settings settings, Path home, WindowsDesktop windows) {
         this.settings = settings;
         this.home = home;
         this.windows = windows;
         this.settings.onChange(() -> this.sampled = 0L);
      }

      public Snapshot snapshot() {
         long now = System.nanoTime();
         Snapshot result = this.current;
         if (result != null && now - this.sampled < 1000000000L) {
            return result;
         } else {
            boolean charging = false;
            int percent = 100;
            if (this.windows != null) {
               try {
                  int[] power = this.windows.power();
                  if (power[1] >= 0) {
                     percent = power[1];
                     charging = power[0] == 1;
                  }
               } catch (Throwable var9) {
               }
            }

            LocalTime clock = LocalTime.now();
            LocalDate date = LocalDate.now();
            float hours = this.settings.flag("follow_time", true) ? clock.getHour() + clock.getMinute() / 60.0F : this.settings.decimal("time_hours", 16.0F);
            int manualWeather = this.settings.number("weather", 0);
            CityWeather.Policy weatherPolicy = this.settings.flag("weather_seasonal", true)
               ? CityWeather.Policy.SEASONAL
               : CityWeather.Policy.MANUAL;
            int weather = CityWeather.resolve(
               weatherPolicy,
               this.city(),
               manualWeather,
               date.getMonthValue(),
               (int)date.toEpochDay(),
               FlagSet.defaults()
            );
            boolean media = this.settings.flag("media_active", false);
            OwnerState owner = this.ownerState();
            this.current = new Snapshot(
                  charging,
                  percent,
                  media,
                  hours,
                  weather,
                  this.settings.flag("paused", false),
                  false,
                  this.settings.flag("cinematic", true),
                  owner.carModel(),
                  owner.carColor(),
                  owner.carPlate()
               )
               .dated((int)date.toEpochDay(), date.getMonthValue(), date.getDayOfMonth())
               .scenic(this.settings.flag("scenic", true))
               .fares(this.settings.flag("fares", true))
               .withOwnerState(owner);
            this.sampled = now;
            return this.current;
         }
      }

      @Override
      public OwnerState ownerState() {
         String raw = this.settings.text("owner_state_v1", "");
         if (!raw.isEmpty()) {
            return OwnerState.fromJson(raw);
         }
         return OwnerState.fromLegacy(
            this.settings.number("car_model", 0),
            this.settings.number("car_color", -1),
            this.settings.text("car_plate", "")
         );
      }

      public String city() {
         return this.settings.text("city", "lagos");
      }

      public String load() {
         return this.load(this.city());
      }

      public void save(String serialized) {
         this.save(this.city(), serialized);
      }

      private Path slot(String city) {
         StringBuilder safe = new StringBuilder();

         for (int i = 0; i < city.length() && i < 24; i++) {
            char c = city.charAt(i);
            if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') {
               safe.append(c);
            }
         }

         return this.home.resolve("journey_" + (safe.length() == 0 ? "x" : safe) + ".json");
      }

      public String load(String city) {
         String state = this.states.get(city);
         if (state == null) {
            state = AtomicCheckpoint.readUtf8(this.slot(city), 4000000L);
            this.states.put(city, state);
         }

         return state;
      }

      public void save(String city, String serialized) {
         if (serialized != null && !serialized.isEmpty()) {
            this.states.put(city, serialized);

            try {
               AtomicCheckpoint.writeUtf8(this.slot(city), serialized);
            } catch (IOException var5) {
            }
         }
      }

      public synchronized void report(String message) {
         if (message != null && !message.equals(this.lastReport)) {
            this.lastReport = message;
         }
      }

      synchronized void log(String message) {
         System.out.println(message);

         try {
            Path file = this.home.resolve("wallpaper.log");
            if (Files.isRegularFile(file) && Files.size(file) > 200000L) {
               Files.delete(file);
            }

            Files.write(file, (Instant.now() + " " + message + "\n").getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
         } catch (IOException var3) {
         }
      }
   }

   static final class Settings {
      private final Path file;
      private final Properties values = new Properties();
      private final CopyOnWriteArrayList<Runnable> listeners = new CopyOnWriteArrayList<>();

      void onChange(Runnable listener) {
         if (listener != null) {
            this.listeners.add(listener);
         }
      }

      Settings(Path home) {
         this.file = home.resolve("settings.properties");
         if (Files.isRegularFile(this.file)) {
            try (Reader reader = Files.newBufferedReader(this.file, StandardCharsets.UTF_8)) {
               this.values.load(reader);
            } catch (IllegalArgumentException | IOException var7) {
               this.values.clear();
            }
         }
      }

      synchronized String text(String key, String fallback) {
         return this.values.getProperty(key, fallback);
      }

      synchronized boolean flag(String key, boolean fallback) {
         return Boolean.parseBoolean(this.values.getProperty(key, String.valueOf(fallback)));
      }

      synchronized int number(String key, int fallback) {
         try {
            return Integer.decode(this.values.getProperty(key, String.valueOf(fallback)).trim());
         } catch (NumberFormatException var4) {
            return fallback;
         }
      }

      synchronized float decimal(String key, float fallback) {
         try {
            return Float.parseFloat(this.values.getProperty(key, String.valueOf(fallback)).trim());
         } catch (NumberFormatException var4) {
            return fallback;
         }
      }

      synchronized void set(String key, String value) {
         this.values.setProperty(key, value);

         try {
            StringWriter writer = new StringWriter();
            this.values
               .store(
                  writer,
                  "The Long Way Home 1.0.0. city: lagos, nyc, soccer, tennis or riverside. car_model: 0 tourer, 1 compact, 2 trail SUV. car_color: 0xRRGGBB or -1. weather: 0 clear, 1 overcast, 2 rain. weather_seasonal: true/false. media_active: true/false. paused: true/false."
               );
            AtomicCheckpoint.writeUtf8(this.file, writer.toString());
         } catch (IOException var9) {
         }
         for (Runnable listener : this.listeners) {
            listener.run();
         }
      }
   }
}
