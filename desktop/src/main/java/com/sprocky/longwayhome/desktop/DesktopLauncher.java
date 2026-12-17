package com.sprocky.longwayhome.desktop;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.sprocky.longwayhome.core.JourneyApplication;
import com.sprocky.longwayhome.core.JourneyPlatform;
import java.nio.file.Files;
import java.nio.file.Path;

/** Desktop renderer for art review and repeatable viewport captures. */
public final class DesktopLauncher {
    public static void main(String[] args) {
        Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
        configuration.setTitle("The Long Way Home — 3D study");
        configuration.setWindowedMode(Integer.getInteger("journey.width", 1280), Integer.getInteger("journey.height", 720));
        configuration.useVsync(false);
        configuration.setForegroundFPS(30);
        configuration.disableAudio(true);
        configuration.setBackBufferConfig(8, 8, 8, 8, 24, 0, 0);
        ReviewPlatform platform = new ReviewPlatform();
        JourneyApplication journey = new JourneyApplication(platform);
        new Lwjgl3Application(new ApplicationAdapter() {
            private long started;
            private boolean captured;
            @Override public void create() {
                journey.create();
                double skip = Double.parseDouble(System.getProperty("journey.advance", "0"));
                if (skip > 0) journey.getSimulation().advance(skip, platform.charging, platform.battery);
                started = System.nanoTime();
            }
            @Override public void resize(int width, int height) { journey.resize(width, height); }
            @Override public void render() {
                if (Gdx.input.isKeyJustPressed(Input.Keys.C)) platform.charging = !platform.charging;
                if (Gdx.input.isKeyJustPressed(Input.Keys.M)) platform.media = !platform.media;
                if (Gdx.input.isKeyJustPressed(Input.Keys.R)) platform.weather = (platform.weather + 1) % 3;
                if (Gdx.input.isKeyJustPressed(Input.Keys.N)) platform.hours = platform.hours < 18 ? 22 : 15;
                if (Gdx.input.isKeyJustPressed(Input.Keys.SPACE)) platform.paused = !platform.paused;
                journey.render();
                double elapsed = (System.nanoTime() - started) / 1_000_000_000.0;
                double captureAfter = Double.parseDouble(System.getProperty("journey.captureSeconds", "-1"));
                if (!captured && captureAfter >= 0 && elapsed >= captureAfter) {
                    captured = true;
                    String output = System.getProperty("journey.capture", "journey-preview.png");
                    Pixmap image = Pixmap.createFromFrameBuffer(0, 0,
                            Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
                    PixmapIO.writePNG(new FileHandle(output), image, 6, true);
                    image.dispose();
                    System.out.println("CAPTURE " + output);
                    System.out.println("STATE " + journey.getSimulation().toJson());
                    Gdx.app.exit();
                }
            }
            @Override public void pause() { journey.pause(); }
            @Override public void resume() { journey.resume(); }
            @Override public void dispose() { journey.dispose(); }
        }, configuration);
    }

    private static final class ReviewPlatform implements JourneyPlatform {
        boolean charging = Boolean.getBoolean("journey.charging");
        boolean media = Boolean.getBoolean("journey.media");
        boolean paused = Boolean.getBoolean("journey.paused");
        int battery = Integer.getInteger("journey.battery", 55);
        int weather = Integer.getInteger("journey.weather", 0);
        float hours = Float.parseFloat(System.getProperty("journey.time", "15.5"));
        String lastMessage = "";
        Path statePath = Path.of(System.getProperty("journey.state", "desktop-state.json"));
        boolean persist = Boolean.getBoolean("journey.persist");
        @Override public Snapshot snapshot() {
            return new Snapshot(charging, battery, media, hours, weather, paused, true, true, Integer.getInteger("journey.car", 0));
        }
        @Override public String load() {
            if (!persist || !Files.exists(statePath)) return "";
            try { return Files.readString(statePath); } catch (Exception error) { return ""; }
        }
        @Override public void save(String serialized) {
            if (!persist) return;
            try { Files.writeString(statePath, serialized); }
            catch (Exception error) { System.err.println("Could not save review state: " + error.getMessage()); }
        }
        @Override public void report(String message) {
            if (!message.equals(lastMessage)) { System.out.println(message); lastMessage = message; }
        }
    }
}
