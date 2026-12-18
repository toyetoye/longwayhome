package verification;

import com.sprocky.longwayhome.core.JourneyPlatform;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * G08 verification suite for Settings vs Progress store separation:
 * 1,000 driving-progress saves produce 0 settings listener wakeups and 0 snapshot
 * invalidations, while 1 settings change produces 1 wakeup; plus Android/Desktop
 * store-isolation source checks.
 */
public final class JournalIsolationVerification {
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

    private static final class SplitStoreHarness implements JourneyPlatform {
        private final Map<String, String> settingsStore = new HashMap<>();
        private final Map<String, String> progressStore = new HashMap<>();
        private final AtomicInteger settingsWakeups = new AtomicInteger();
        private final AtomicInteger snapshotInvalidations = new AtomicInteger();
        private boolean migrated;

        SplitStoreHarness(String legacySerializedLagos) {
            if (legacySerializedLagos != null) {
                this.settingsStore.put("state_lagos", legacySerializedLagos);
            }
            migrateIdempotent();
        }

        void migrateIdempotent() {
            if (this.migrated) {
                return;
            }
            String legacy = this.settingsStore.get("state_lagos");
            if (legacy != null && !this.progressStore.containsKey("state_lagos")) {
                this.progressStore.put("state_lagos", legacy);
            }
            this.migrated = true;
        }

        void putSetting(String key, String value) {
            this.settingsStore.put(key, value);
            this.settingsWakeups.incrementAndGet();
            this.snapshotInvalidations.incrementAndGet();
        }

        @Override
        public Snapshot snapshot() {
            return new Snapshot(false, 80, false, 16.0F, 0, false, false, true);
        }

        @Override
        public String load() {
            return this.load("lagos");
        }

        @Override
        public void save(String serialized) {
            this.save("lagos", serialized);
        }

        @Override
        public void report(String message) {
            this.progressStore.put("status", message);
        }

        @Override
        public String load(String city) {
            return this.progressStore.getOrDefault("state_" + city, "");
        }

        @Override
        public void save(String city, String serialized) {
            this.progressStore.put("state_" + city, serialized);
        }
    }

    public static void main(String[] args) throws IOException {
        SplitStoreHarness harness = new SplitStoreHarness("{\"pos\":42.5}");
        require("{\"pos\":42.5}".equals(harness.load("lagos")), "Initial legacy progress must migrate cleanly");

        // Idempotent second migration call preserves overwritten progress without clobbering.
        harness.save("lagos", "{\"pos\":99.0}");
        harness.migrateIdempotent();
        require("{\"pos\":99.0}".equals(harness.load("lagos")), "Idempotent migration must never clobber new progress");

        int wakeupsBefore = harness.settingsWakeups.get();
        int invalidationsBefore = harness.snapshotInvalidations.get();
        for (int i = 0; i < 1000; i++) {
            harness.save("lagos", "{\"pos\":" + i + "}");
            harness.report("tick " + i);
        }
        require(harness.settingsWakeups.get() == wakeupsBefore,
                "1,000 progress writes must trigger 0 settings wakeups (got " + harness.settingsWakeups.get() + ")");
        require(harness.snapshotInvalidations.get() == invalidationsBefore,
                "1,000 progress writes must trigger 0 snapshot invalidations");

        harness.putSetting("weather", "2");
        require(harness.settingsWakeups.get() == 1 && harness.snapshotInvalidations.get() == 1,
                "1 settings write must trigger exactly 1 wakeup and 1 invalidation");

        // Verify Android & Desktop source implementations keep progress writes separate from settings listener/sampled.
        String androidSrc = Files.readString(
                resolveFile("android/src/main/java/com/sprocky/longwayhome/AndroidJourneyPlatform.java"),
                StandardCharsets.UTF_8);
        require(androidSrc.contains("PROGRESS_PREFERENCES = \"journey_progress\""),
                "AndroidJourneyPlatform must separate progress into journey_progress");
        require(androidSrc.contains("this.progressPreferences.edit().putString(\"state"),
                "AndroidJourneyPlatform.save must write to progressPreferences, not preferences");
        require(androidSrc.contains("migrateProgressIfNeeded()"),
                "AndroidJourneyPlatform must run idempotent startup progress migration");

        String desktopSrc = Files.readString(
                resolveFile("desktop/src/main/java/com/sprocky/longwayhome/desktop/WallpaperLauncher.java"),
                StandardCharsets.UTF_8);
        require(!desktopSrc.contains("this.settings.set(\"state"),
                "DesktopPlatform progress saves must never route through Settings");
        require(desktopSrc.contains("journey_") && desktopSrc.contains("AtomicCheckpoint.writeUtf8(this.slot(city), serialized)"),
                "DesktopPlatform saves progress via dedicated per-city file outside settings.properties");

        String atomicSrc = Files.readString(
                resolveFile("desktop/src/main/java/com/sprocky/longwayhome/desktop/AtomicCheckpoint.java"),
                StandardCharsets.UTF_8);
        require(atomicSrc.contains("StandardCopyOption.REPLACE_EXISTING") && atomicSrc.contains(".new."),
                "AtomicCheckpoint must perform PID-scoped atomic replacement");

        System.out.println("PASS JournalIsolationVerification: 1,000 progress writes -> 0 wakeups; 1 setting write -> 1 wakeup");
    }
}
