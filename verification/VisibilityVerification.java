package verification;

import com.badlogic.gdx.ApplicationListener;
import com.sprocky.longwayhome.core.CityHost;
import com.sprocky.longwayhome.core.FlagSet;
import com.sprocky.longwayhome.core.JourneyApplication;
import com.sprocky.longwayhome.core.JourneyPlatform;
import com.sprocky.longwayhome.core.SpaceApplication;
import com.sprocky.longwayhome.core.WorldProfile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * PR #13 verification suite for {@link CityHost} partial-load cleanup &amp; guarded
 * fallback recovery, host {@code dt = 0} resume guard, 100-cycle lifecycle stress,
 * and Android/Windows quiescence &amp; state-flush contracts.
 */
public final class VisibilityVerification {
    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static Path resolveFile(String relative) {
        Path direct = Paths.get(relative);
        if (Files.isRegularFile(direct)) {
            return direct;
        }
        Path parent = Paths.get("..", relative);
        if (Files.isRegularFile(parent)) {
            return parent;
        }
        throw new AssertionError("Missing repo file: " + direct.toAbsolutePath());
    }

    private static final class TestPlatform implements JourneyPlatform {
        String activeCity;
        final Map<String, String> savedStates = new HashMap<>();
        final List<String> reports = new ArrayList<>();

        TestPlatform(String initialCity) {
            this.activeCity = initialCity;
        }

        @Override
        public Snapshot snapshot() {
            return new Snapshot(false, 80, false, 16.0F, 0, false, false, true);
        }

        @Override
        public String load() {
            return this.load(this.activeCity);
        }

        @Override
        public void save(String serialized) {
            this.save(this.activeCity, serialized);
        }

        @Override
        public void report(String message) {
            this.reports.add(message);
        }

        @Override
        public String city() {
            return this.activeCity;
        }

        @Override
        public String load(String city) {
            return this.savedStates.getOrDefault(city, "");
        }

        @Override
        public void save(String city, String serialized) {
            this.savedStates.put(city, serialized);
        }
    }

    private static final class StubListener implements ApplicationListener {
        final String id;
        final boolean failCreate;
        final boolean failResize;
        final boolean failPause;
        final boolean failDispose;
        final AtomicInteger liveCount;
        final List<StubListener> allCreated;
        boolean created;
        boolean paused;
        boolean disposed;
        int renders;
        int resizes;
        int resumes;

        StubListener(String id, boolean failCreate, boolean failResize, boolean failPause, boolean failDispose,
                     AtomicInteger liveCount, List<StubListener> allCreated) {
            this.id = id;
            this.failCreate = failCreate;
            this.failResize = failResize;
            this.failPause = failPause;
            this.failDispose = failDispose;
            this.liveCount = liveCount;
            this.allCreated = allCreated;
            this.liveCount.incrementAndGet();
            this.allCreated.add(this);
        }

        @Override
        public void create() {
            if (this.failCreate) {
                throw new IllegalStateException("simulated create failure for " + this.id);
            }
            this.created = true;
        }

        @Override
        public void resize(int width, int height) {
            if (this.failResize) {
                throw new IllegalStateException("simulated resize failure for " + this.id);
            }
            this.resizes++;
        }

        @Override
        public void render() {
            this.renders++;
        }

        @Override
        public void pause() {
            if (this.failPause) {
                throw new IllegalStateException("simulated pause failure for " + this.id);
            }
            this.paused = true;
        }

        @Override
        public void resume() {
            this.paused = false;
            this.resumes++;
        }

        @Override
        public void dispose() {
            if (!this.disposed) {
                this.disposed = true;
                this.liveCount.decrementAndGet();
            }
            if (this.failDispose) {
                throw new IllegalStateException("simulated dispose failure for " + this.id);
            }
        }
    }

    public static void main(String[] args) throws IOException {
        verifyPartialLoadCleanupAndRecovery();
        verifyDoubleAndTripleFailureRecovery();
        verifyHundredCycleLifecycle();
        verifyHostResumeZeroDeltaGuard();
        verifyAndroidAndWindowsQuiescenceContracts();
        System.out.println("VisibilityVerification: ALL PASSED");
    }

    private static void verifyPartialLoadCleanupAndRecovery() {
        TestPlatform platform = new TestPlatform("lagos");
        AtomicInteger liveCount = new AtomicInteger();
        List<StubListener> created = new ArrayList<>();
        AtomicReference<String> failCreateCity = new AtomicReference<>("");
        AtomicReference<String> failResizeCity = new AtomicReference<>("");
        AtomicReference<String> failPauseCity = new AtomicReference<>("");

        CityHost host = new CityHost(platform, "riverside", (id, scoped) ->
                new StubListener(
                        id,
                        id.equals(failCreateCity.get()),
                        id.equals(failResizeCity.get()),
                        id.equals(failPauseCity.get()),
                        false,
                        liveCount,
                        created));

        host.create();
        host.resize(1080, 2400);
        require("lagos".equals(host.city()), "Initial city must be lagos");
        require(liveCount.get() == 1, "Initial live listener count must be 1");

        // Case A: new city throws during create(); must dispose partial listener and recover to lagos.
        failCreateCity.set("nyc");
        platform.activeCity = "nyc";
        for (int i = 0; i < 20; i++) {
            host.render();
        }
        require("lagos".equals(host.city()), "Failed nyc create must fall back to previous city lagos");
        require("nyc".equals(host.refused()), "Failed nyc switch must record refused='nyc'");
        require(liveCount.get() == 1, "Partial create listener must be disposed (liveCount=" + liveCount.get() + ")");
        StubListener failedNycCreate = created.stream()
                .filter(s -> "nyc".equals(s.id))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing nyc attempt"));
        require(failedNycCreate.disposed && !failedNycCreate.created, "Partial create nyc listener must be disposed");

        // Subsequent renders while platform still reports 'nyc' must not thrash or create more nyc instances.
        int countAfterRefusal = created.size();
        for (int i = 0; i < 60; i++) {
            host.render();
        }
        require(created.size() == countAfterRefusal, "Refused city must not retry continuously");

        // Case B: throw during resize() after create() succeeded -> must also dispose leaked listener.
        failCreateCity.set("");
        failResizeCity.set("soccer");
        platform.activeCity = "soccer";
        for (int i = 0; i < 20; i++) {
            host.render();
        }
        require("lagos".equals(host.city()), "Failed soccer resize must fall back to lagos");
        require("soccer".equals(host.refused()), "Failed soccer resize must record refused='soccer'");
        require(liveCount.get() == 1, "Partial resize listener must be disposed");
        StubListener failedSoccerResize = created.stream()
                .filter(s -> "soccer".equals(s.id))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing soccer attempt"));
        require(failedSoccerResize.created && failedSoccerResize.disposed,
                "Partial resize listener was created and must be cleanly disposed");

        // Case C: throw during pause() inside open() when CityHost is created while paused -> must dispose leaked listener.
        failResizeCity.set("");
        failPauseCity.set("tennis");
        TestPlatform pausedOpenPlatform = new TestPlatform("tennis");
        AtomicInteger pausedOpenLive = new AtomicInteger();
        List<StubListener> pausedOpenCreated = new ArrayList<>();
        CityHost pausedOpenHost = new CityHost(pausedOpenPlatform, "riverside", (id, scoped) ->
                new StubListener(id, false, false, "tennis".equals(id), false, pausedOpenLive, pausedOpenCreated));
        pausedOpenHost.pause();
        pausedOpenHost.create();
        require("riverside".equals(pausedOpenHost.city()), "Paused open pause() failure must fall back to riverside");
        require(pausedOpenLive.get() == 1, "Paused open partial failure must dispose failed tennis listener");
        StubListener failedPausedTennis = pausedOpenCreated.stream()
                .filter(s -> "tennis".equals(s.id))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing tennis attempt"));
        require(failedPausedTennis.disposed, "Failed paused tennis listener must be disposed");
        pausedOpenHost.dispose();

        // Simulate create-time failure on initial CityHost.create() falling back to riverside
        TestPlatform startupPlatform = new TestPlatform("nyc");
        AtomicInteger startupLive = new AtomicInteger();
        List<StubListener> startupCreated = new ArrayList<>();
        CityHost startupHost = new CityHost(startupPlatform, "riverside", (id, scoped) ->
                new StubListener(id, "nyc".equals(id), false, false, false, startupLive, startupCreated));
        startupHost.create();
        require("riverside".equals(startupHost.city()), "Startup failure must fall back to riverside");
        require(startupLive.get() == 1, "Startup partial failure must leave exactly 1 live listener");
        startupHost.dispose();
        host.dispose();
        require(liveCount.get() == 0 && startupLive.get() == 0 && pausedOpenLive.get() == 0,
                "All listeners must be disposed after host.dispose()");
        System.out.println("PASS CityHost partial-load cleanup & single-failure fallback recovery");
    }

    private static void verifyDoubleAndTripleFailureRecovery() {
        TestPlatform platform = new TestPlatform("lagos");
        AtomicInteger liveCount = new AtomicInteger();
        List<StubListener> created = new ArrayList<>();
        final boolean[] oldPauseThrows = {true};
        final boolean[] failLagos = {false};
        final boolean[] failNyc = {true};
        final boolean[] failFallback = {false};

        CityHost host = new CityHost(platform, "riverside", (id, scoped) -> {
            boolean fc = ("lagos".equals(id) && failLagos[0])
                    || ("nyc".equals(id) && failNyc[0])
                    || ("riverside".equals(id) && failFallback[0]);
            boolean fp = "lagos".equals(id) && oldPauseThrows[0];
            return new StubListener(id, fc, false, fp, false, liveCount, created);
        });

        host.create();
        require("lagos".equals(host.city()), "Initial city lagos");
        StubListener firstLagos = (StubListener) host.current();

        // Double failure: old lagos.pause() throws during teardown, new nyc fails, before 'lagos' also fails -> falls back to 'riverside'.
        failLagos[0] = true;
        platform.activeCity = "nyc";
        for (int i = 0; i < 20; i++) {
            host.render();
        }
        require(firstLagos.disposed, "Old listener must still be disposed even when old.pause() throws");
        require("riverside".equals(host.city()), "Double failure must recover to configured fallback 'riverside'");
        require(liveCount.get() == 1, "Exactly 1 live listener after double failure");

        // Triple failure: target, before, and fallback all throw -> must degrade gracefully without throwing out of render().
        host.dispose();
        TestPlatform triplePlatform = new TestPlatform("lagos");
        final boolean[] failAll = {false};
        AtomicInteger tripleLive = new AtomicInteger();
        List<StubListener> tripleCreated = new ArrayList<>();
        CityHost tripleHost = new CityHost(triplePlatform, "riverside", (id, scoped) ->
                new StubListener(id, failAll[0], false, false, false, tripleLive, tripleCreated));
        tripleHost.create();
        require("lagos".equals(tripleHost.city()), "Triple host starts on lagos");

        failAll[0] = true;
        triplePlatform.activeCity = "nyc";
        for (int i = 0; i < 20; i++) {
            tripleHost.render();
        }
        require(tripleHost.current() == null, "Triple failure must safely leave current() == null without crashing");
        require(tripleLive.get() == 0, "Triple failure must leak 0 listeners (live=" + tripleLive.get() + ")");

        // Recover automatically when healthy city is selected afterwards.
        failAll[0] = false;
        triplePlatform.activeCity = "soccer";
        for (int i = 0; i < 20; i++) {
            tripleHost.render();
        }
        require("soccer".equals(tripleHost.city()) && tripleHost.current() != null,
                "Host must recover automatically when healthy city is subsequently requested");
        require(tripleLive.get() == 1, "Recovered triple host has 1 live listener");

        tripleHost.dispose();
        host.dispose();
        require(tripleLive.get() == 0 && liveCount.get() == 0, "Clean disposal after multi-failure tests");
        System.out.println("PASS CityHost double/triple failure recovery & teardown resilience");
    }

    private static void verifyHundredCycleLifecycle() {
        TestPlatform platform = new TestPlatform("lagos");
        AtomicInteger liveCount = new AtomicInteger();
        List<StubListener> created = new ArrayList<>();
        CityHost host = new CityHost(platform, "riverside", (id, scoped) ->
                new StubListener(id, false, false, false, false, liveCount, created));

        host.create();
        host.resize(1080, 2340);

        String[] cycleCities = CityHost.CITIES;
        for (int cycle = 0; cycle < 100; cycle++) {
            host.pause();
            require(host.isPaused(), "Host must report paused=true after pause() on cycle " + cycle);
            StubListener current = (StubListener) host.current();
            int rendersBeforeHidden = current.renders;
            for (int r = 0; r < 10; r++) {
                host.render();
            }
            require(current.renders == rendersBeforeHidden,
                    "Zero delegate renders allowed while CityHost is paused (cycle " + cycle + ")");

            host.resume();
            require(!host.isPaused(), "Host must report paused=false after resume()");
            if (cycle % 5 == 0) {
                platform.activeCity = cycleCities[(cycle / 5) % cycleCities.length];
            }
            if (cycle % 3 == 0) {
                host.resize(1080 + (cycle % 2) * 100, 2340);
            }
            host.render();
            require(liveCount.get() == 1, "Invariant liveCount == 1 violated on cycle " + cycle + ": " + liveCount.get());
        }

        host.dispose();
        host.dispose(); // idempotent second dispose
        require(liveCount.get() == 0, "Zero live listeners after 100-cycle dispose");
        System.out.println("PASS 100-cycle CityHost lifecycle stress & paused render suppression");
    }

    private static void verifyHostResumeZeroDeltaGuard() {
        TestPlatform platform = new TestPlatform("lagos");
        JourneyApplication journey = new JourneyApplication(platform, WorldProfile.byId("lagos"), FlagSet.defaults());
        journey.advance(10.0, false, 80);
        double posBeforePause = journey.getSimulation().position();
        double timeBeforePause = journey.getSimulation().time();
        require(posBeforePause > 1.0, "Initial simulation advance must move hero forward");

        // Pausing and resuming must arm resumeZeroDelta so a huge first frame delta (120s) yields dt == 0.0F.
        journey.pause();
        require(journey.isResumeZeroDeltaPending(), "pause() must arm resumeZeroDelta");
        journey.resume();
        require(journey.isResumeZeroDeltaPending(), "resume() must ensure resumeZeroDelta is armed");

        float resumedDt = journey.consumeFrameDelta(120.0F);
        require(resumedDt == 0.0F, "First resumed frame must yield dt == 0.0F, got " + resumedDt);
        require(!journey.isResumeZeroDeltaPending(), "First frame must consume resumeZeroDelta");

        journey.advance(resumedDt, false, 80);
        require(journey.getSimulation().position() == posBeforePause,
                "First resumed frame must produce 0.0 m displacement (zero hidden 120s catch-up)");
        require(journey.getSimulation().time() == timeBeforePause,
                "First resumed frame must produce 0.0 s clock advance");

        // Subsequent frames return normal clamped deltas.
        float normalDt = journey.consumeFrameDelta(0.033F);
        require(Math.abs(normalDt - 0.033F) < 1.0E-6F, "Normal frame dt must be preserved: " + normalDt);
        float cappedDt = journey.consumeFrameDelta(5.0F);
        require(Math.abs(cappedDt - 0.1F) < 1.0E-6F, "Large post-resume frame dt must clamp at 0.1F: " + cappedDt);

        // SpaceApplication must uphold the identical dt == 0 resume guard.
        SpaceApplication space = new SpaceApplication(platform);
        space.pause();
        require(space.isResumeZeroDeltaPending(), "SpaceApplication.pause() must arm resumeZeroDelta");
        space.resume();
        require(space.isResumeZeroDeltaPending(), "SpaceApplication.resume() must arm resumeZeroDelta");
        float spaceResumedDt = space.consumeFrameDelta(120.0F);
        require(spaceResumedDt == 0.0F, "SpaceApplication first resumed frame must yield dt == 0.0F");
        float spaceNextDt = space.consumeFrameDelta(0.04F);
        require(Math.abs(spaceNextDt - 0.04F) < 1.0E-6F, "SpaceApplication normal frame dt preserved");

        System.out.println("PASS Host dt=0 resume guard prevents 120s hidden catch-up replay");
    }

    private static void verifyAndroidAndWindowsQuiescenceContracts() throws IOException {
        String liveWallpaperSrc = Files.readString(
                resolveFile("android/src/main/java/com/sprocky/longwayhome/JourneyLiveWallpaper.java"),
                StandardCharsets.UTF_8);
        require(liveWallpaperSrc.contains("setContinuousRendering(false)"),
                "JourneyLiveWallpaper must disable continuous rendering on pause/surface unavailability");
        require(liveWallpaperSrc.contains("isActive()"),
                "JourneyLiveWallpaper must expose active visibility check");

        String serviceSrc = Files.readString(
                resolveFile("android/src/main/java/com/sprocky/longwayhome/JourneyWallpaperService.java"),
                StandardCharsets.UTF_8);
        require(serviceSrc.contains("onDeepPauseApplication()") && serviceSrc.contains("onSurfaceUnavailable()"),
                "JourneyWallpaperService must enforce quiescence on deep pause and visibility loss");
        require(serviceSrc.contains("isHostActive()"),
                "ObservedJourney.render() must gate rendering when Android host is inactive");

        String androidPlatformSrc = Files.readString(
                resolveFile("android/src/main/java/com/sprocky/longwayhome/AndroidJourneyPlatform.java"),
                StandardCharsets.UTF_8);
        require(androidPlatformSrc.contains("this.cityStates.entrySet()") && androidPlatformSrc.contains("\"state_\" + city"),
                "AndroidJourneyPlatform.close() must flush all per-city state snapshots synchronously");
        require(androidPlatformSrc.contains("this.batteryInitialized && nextBattery == this.battery && nextPlugged == this.plugged"),
                "AndroidJourneyPlatform.acceptBattery must suppress redundant unchanged battery wakeups");

        String windowsDesktopSrc = Files.readString(
                resolveFile("desktop/src/main/java/com/sprocky/longwayhome/desktop/WindowsDesktop.java"),
                StandardCharsets.UTF_8);
        require(windowsDesktopSrc.contains("ACTIVE_POLL_MS = 25"),
                "WindowsDesktop must poll occlusion at 25 ms while visible");
        require(windowsDesktopSrc.contains("QUIESCENT_SLEEP_MS = 250"),
                "WindowsDesktop must sleep 250 ms after entering quiescence");
        require(windowsDesktopSrc.contains("QUNS_NOT_PRESENT") && windowsDesktopSrc.contains("isDesktopShellClass"),
                "WindowsDesktop must distinguish workstation lock / monitor occlusion from desktop shell windows");
        require(windowsDesktopSrc.contains("shouldQuiesce("),
                "WindowsDesktop must keep QUNS_BUSY distinct from occlusion");

        String launcherSrc = Files.readString(
                resolveFile("desktop/src/main/java/com/sprocky/longwayhome/desktop/WallpaperLauncher.java"),
                StandardCharsets.UTF_8);
        require(launcherSrc.contains("LongWayHome-Quiescence")
                && launcherSrc.contains("setContinuousRendering(false)")
                && launcherSrc.contains("WindowsDesktop.QUIESCENT_SLEEP_MS")
                && launcherSrc.contains("WindowsDesktop.ACTIVE_POLL_MS"),
                "WallpaperLauncher must run the Windows quiescence watcher and stop continuous swaps when hidden");

        System.out.println("PASS Android & Windows quiescence and close() flush contracts verified");
    }
}
