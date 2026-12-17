package com.sprocky.longwayhome.desktop;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics.DisplayMode;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Graphics;
import com.sprocky.longwayhome.core.CityHost;
import com.sprocky.longwayhome.core.CityWeather;
import com.sprocky.longwayhome.core.JourneyPlatform;
import com.sprocky.longwayhome.core.JourneyPlatform.Snapshot;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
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
      boolean windowed = false;

      for (String argument : args) {
         if ("--window".equals(argument)) {
            windowed = true;
         }
      }

      Path home = home();
      Files.createDirectories(home);
      String lockName = windowed ? "preview.lock" : "running.lock";
      FileChannel channel = FileChannel.open(home.resolve(lockName), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
      FileLock lock = channel.tryLock();
      if (lock == null) {
         System.out.println("Already running.");
         channel.close();
         if (!GraphicsEnvironment.isHeadless()) {
            JOptionPane.showMessageDialog(
               null,
               "The Long Way Home is already running.\n\nRight-click the yellow car icon in your Windows system tray (bottom-right, or click the ^ arrow) to switch cities or close the running wallpaper first.",
               "The Long Way Home",
               JOptionPane.INFORMATION_MESSAGE
            );
         }
      } else {
         final boolean behind = !windowed && WindowsDesktop.available();
         WallpaperLauncher.Settings settings = new WallpaperLauncher.Settings(home);
         final WallpaperLauncher.DesktopPlatform platform = new WallpaperLauncher.DesktopPlatform(
            settings, home, !behind && !WindowsDesktop.available() ? null : new WindowsDesktop()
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
         } else {
            configuration.setWindowedMode(Math.min(1280, screen.width * 3 / 4), Math.min(720, screen.height * 3 / 4));
         }

         configuration.useVsync(true);
         configuration.setForegroundFPS(30);
         configuration.setIdleFPS(30);
         configuration.disableAudio(true);
         configuration.setBackBufferConfig(8, 8, 8, 8, 24, 0, 0);
         final CityHost host = new CityHost(platform, "lagos");
         Tray tray = Tray.open(settings, () -> Gdx.app.postRunnable(() -> Gdx.app.exit()), platform::log);

         try {
            new Lwjgl3Application(
               new ApplicationListener() {
                  private long parent;
                  private long checked;
                  private int width;
                  private int height;

                  public void create() {
                     host.create();
                     if (behind) {
                        this.place();
                     }
                  }

                  private void place() {
                     StringBuilder log = new StringBuilder();

                     try {
                        long window = GLFWNativeWin32.glfwGetWin32Window(((Lwjgl3Graphics)Gdx.graphics).getWindow().getWindowHandle());
                        this.width = Gdx.graphics.getBackBufferWidth();
                        this.height = Gdx.graphics.getBackBufferHeight();
                        this.parent = platform.windows.embed(window, this.width, this.height, log);
                        log.append(this.parent != 0L ? "placed behind the icons " : "could not find the desktop ")
                           .append(this.width)
                           .append('x')
                           .append(this.height);
                        if (this.parent == 0L) {
                           GLFW.glfwShowWindow(((Lwjgl3Graphics)Gdx.graphics).getWindow().getWindowHandle());
                        }
                     } catch (Throwable var4) {
                        log.append("placing failed: ").append(var4);
                     }

                     platform.log(log.toString());
                  }

                  public void resize(int w, int h) {
                     host.resize(w, h);
                  }

                  public void render() {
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
                     host.pause();
                  }

                  public void resume() {
                     host.resume();
                  }

                  public void dispose() {
                     host.dispose();
                  }
               },
               configuration
            );
         } finally {
            if (tray != null) {
               tray.close();
            }

            lock.release();
            channel.close();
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
      private long sampled;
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
            int weather = this.settings.number("weather", 0);
            if (this.settings.flag("weather_live", false)) {
               weather = CityWeather.cachedOrFetch(this.city(), weather);
            }
            boolean media = this.settings.flag("media_active", false);
            this.current = new Snapshot(
                  charging,
                  percent,
                  media,
                  hours,
                  weather,
                  this.settings.flag("paused", false),
                  false,
                  this.settings.flag("cinematic", true),
                  this.settings.number("car_model", 0),
                  this.settings.number("car_color", -1),
                  this.settings.text("car_plate", "")
               )
               .dated((int)date.toEpochDay(), date.getMonthValue(), date.getDayOfMonth())
               .scenic(this.settings.flag("scenic", true))
               .fares(this.settings.flag("fares", true));
            this.sampled = now;
            return this.current;
         }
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
            Path file = this.slot(city);

            try {
               state = Files.isRegularFile(file) && Files.size(file) < 4000000L ? new String(Files.readAllBytes(file), StandardCharsets.UTF_8) : "";
            } catch (IOException var5) {
               state = "";
            }

            this.states.put(city, state);
         }

         return state;
      }

      public void save(String city, String serialized) {
         if (serialized != null && !serialized.isEmpty()) {
            this.states.put(city, serialized);

            try {
               Path file = this.slot(city);
               Path draft = file.resolveSibling(file.getFileName() + ".new");
               Files.write(draft, serialized.getBytes(StandardCharsets.UTF_8));
               Files.move(draft, file, StandardCopyOption.REPLACE_EXISTING);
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
            Path draft = this.file.resolveSibling("settings.properties.new");

            try (Writer writer = Files.newBufferedWriter(draft, StandardCharsets.UTF_8)) {
               this.values
                  .store(
                     writer,
                     "The Long Way Home 1.0.0. city: lagos, nyc, soccer, tennis or riverside. car_model: 0 tourer, 1 compact, 2 trail SUV. car_color: 0xRRGGBB or -1. weather: 0 clear, 1 overcast, 2 rain. weather_live: true/false. media_active: true/false. paused: true/false."
                  );
            }

            Files.move(draft, this.file, StandardCopyOption.REPLACE_EXISTING);
         } catch (IOException var9) {
         }
         for (Runnable listener : this.listeners) {
            listener.run();
         }
      }
   }
}
