package com.sprocky.longwayhome.desktop;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.sprocky.longwayhome.core.FlagSet;
import com.sprocky.longwayhome.core.JourneyApplication;
import com.sprocky.longwayhome.core.JourneyPlatform;
import com.sprocky.longwayhome.core.JourneyPlatform.Snapshot;
import com.sprocky.longwayhome.core.JourneySimulation;
import com.sprocky.longwayhome.core.WorldProfile;
import java.nio.file.Files;
import java.nio.file.Path;

public final class DesktopLauncher {
   public static void main(String[] args) {
      Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
      WorldProfile profile = WorldProfile.byId(System.getProperty("journey.city", "riverside"));
      configuration.setTitle("The Long Way Home — " + profile.title);
      configuration.setWindowedMode(Integer.getInteger("journey.width", 1280), Integer.getInteger("journey.height", 720));
      configuration.useVsync(false);
      configuration.setForegroundFPS(30);
      configuration.disableAudio(true);
      configuration.setBackBufferConfig(8, 8, 8, 8, 24, 0, 0);
      final DesktopLauncher.ReviewPlatform platform = new DesktopLauncher.ReviewPlatform();
      final JourneyApplication journey = new JourneyApplication(platform, profile, FlagSet.releaseV1());
      new Lwjgl3Application(new ApplicationAdapter() {
         private long started;
         private boolean captured;

         public void create() {
            journey.create();
            double skip = Double.parseDouble(System.getProperty("journey.advance", "0"));
            if (skip > 0.0) {
               journey.getSimulation().advance(skip, platform.charging, platform.battery);
            }

            String seekLapProp = System.getProperty("journey.seekLap", "");
            String seekDistrictProp = System.getProperty("journey.seekDistrict", "");
            String seekTerrain = System.getProperty("journey.seekTerrain", "");
            if (!seekLapProp.isEmpty() || !seekDistrictProp.isEmpty() || !seekTerrain.isEmpty()) {
               Integer targetLap = seekLapProp.isEmpty() ? null : Integer.parseInt(seekLapProp);
               Integer targetDistrict = seekDistrictProp.isEmpty() ? null : Integer.parseInt(seekDistrictProp);
               JourneySimulation sim = journey.getSimulation();
               JourneySimulation.Chunk ahead = sim.chunkAt(sim.position() + 35.0);

               for (int step = 0; step < 4000; step++) {
                  int lap = Math.floorMod(ahead.id, JourneySimulation.EXPRESSWAY_LAP);
                  int district = lap < 6 ? 0 : (lap < 9 ? 1 : (lap < 12 ? 2 : (lap == 12 ? 3 : 4)));
                  boolean ok = (targetLap == null || lap == targetLap)
                     && (targetDistrict == null || district == targetDistrict)
                     && (seekTerrain.isEmpty() || ahead.terrain.name().equalsIgnoreCase(seekTerrain));
                  if (ok) {
                     break;
                  }

                  sim.advance(0.5, false, 80);
                  ahead = sim.chunkAt(sim.position() + 35.0);
               }

               int lap = Math.floorMod(ahead.id, JourneySimulation.EXPRESSWAY_LAP);
               String seekOffsetProp = System.getProperty("journey.seekOffset", "");
               if (!seekOffsetProp.isEmpty()) {
                  double targetPos = ahead.start + Double.parseDouble(seekOffsetProp);

                  for (int s = 0; s < 400 && sim.position() < targetPos; s++) {
                     sim.advance(0.25, false, 80);
                  }
               }

               System.out.println("SEEK pos=" + Math.round(sim.position()) + " chunk=" + ahead.id + " lap=" + lap + " terrain=" + ahead.terrain.name());
            }

            this.started = System.nanoTime();
         }

         public void resize(int width, int height) {
            journey.resize(width, height);
         }

         public void render() {
            if (Gdx.input.isKeyJustPressed(31)) {
               platform.charging = !platform.charging;
            }

            if (Gdx.input.isKeyJustPressed(41)) {
               platform.media = !platform.media;
            }

            if (Gdx.input.isKeyJustPressed(46)) {
               platform.weather = (platform.weather + 1) % 3;
            }

            if (Gdx.input.isKeyJustPressed(42)) {
               platform.hours = platform.hours < 18.0F ? 22.0F : 15.0F;
            }

            if (Gdx.input.isKeyJustPressed(62)) {
               platform.paused = !platform.paused;
            }

            journey.render();
            double elapsed = (System.nanoTime() - this.started) / 1.0E9;
            double captureAfter = Double.parseDouble(System.getProperty("journey.captureSeconds", "-1"));
            if (!this.captured && captureAfter >= 0.0 && elapsed >= captureAfter) {
               this.captured = true;
               String output = System.getProperty("journey.capture", "journey-preview.png");
               Pixmap image = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
               PixmapIO.writePNG(new FileHandle(output), image, 6, true);
               image.dispose();
               System.out.println("CAPTURE " + output);
               System.out.println("STATE " + journey.getSimulation().toJson());
               Gdx.app.exit();
            }
         }

         public void pause() {
            journey.pause();
         }

         public void resume() {
            journey.resume();
         }

         public void dispose() {
            journey.dispose();
         }
      }, configuration);
   }

   private static final class ReviewPlatform implements JourneyPlatform {
      boolean charging = Boolean.getBoolean("journey.charging");
      boolean media = Boolean.getBoolean("journey.media");
      boolean paused = Boolean.getBoolean("journey.paused");
      int battery = Integer.getInteger("journey.battery", 55);
      int weather = Integer.getInteger("journey.weather", 0);
      float hours = Float.parseFloat(System.getProperty("journey.time", "15.5"));
      int month = Integer.getInteger("journey.month", 0);
      String lastMessage = "";
      Path statePath = Path.of(System.getProperty("journey.state", "desktop-state.json"));
      boolean persist = Boolean.getBoolean("journey.persist");

      public Snapshot snapshot() {
         Snapshot base = new Snapshot(this.charging, this.battery, this.media, this.hours, this.weather, this.paused, true, true, Integer.getInteger("journey.car", 0));
         return this.month >= 1 && this.month <= 12 ? base.dated(1, this.month, 15) : base;
      }

      public String load() {
         if (this.persist && Files.exists(this.statePath)) {
            try {
               return Files.readString(this.statePath);
            } catch (Exception var2) {
               return "";
            }
         } else {
            return "";
         }
      }

      public void save(String serialized) {
         if (this.persist) {
            try {
               Files.writeString(this.statePath, serialized);
            } catch (Exception var3) {
               System.err.println("Could not save review state: " + var3.getMessage());
            }
         }
      }

      public void report(String message) {
         if (!message.equals(this.lastMessage)) {
            System.out.println(message);
            this.lastMessage = message;
         }
      }
   }
}
