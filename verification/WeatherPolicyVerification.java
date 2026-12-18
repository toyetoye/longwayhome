package verification;

import com.sprocky.longwayhome.core.CityWeather;
import com.sprocky.longwayhome.core.FlagSet;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * G03 pure-JDK verification suite for {@link CityWeather} commercial policy,
 * offline retry-storm suppression, exponential backoff, 16 KiB response caps,
 * unknown-city isolation, and UI/doc hygiene.
 */
public final class WeatherPolicyVerification {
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

    public static void main(String[] args) throws IOException {
        try {
            AtomicLong fakeNow = new AtomicLong(1_000_000L);
            AtomicInteger fetchCalls = new AtomicInteger();
            AtomicInteger executorSubmissions = new AtomicInteger();
            final String[] nextResponse = { null };
            final boolean[] shouldThrow = { true };

            Executor syncExecutor = command -> {
                executorSubmissions.incrementAndGet();
                command.run();
            };

            CityWeather.configureForTesting(
                    fakeNow::get,
                    url -> {
                        fetchCalls.incrementAndGet();
                        if (shouldThrow[0]) {
                            throw new IOException("Simulated offline failure");
                        }
                        return nextResponse[0];
                    },
                    syncExecutor
            );

            // 1. Offline retry-storm negative control: 1,000 calls inside one backoff window -> 1 attempt
            for (int i = 0; i < 1000; i++) {
                int mode = CityWeather.cachedOrFetch("lagos", 0);
                require(mode == 0, "Expected fallback 0 during offline failure, got " + mode);
            }
            require(fetchCalls.get() == 1, "Retry storm detected! fetchCalls=" + fetchCalls.get());
            require(executorSubmissions.get() == 1, "Expected 1 executor submission, got " + executorSubmissions.get());

            // 2. Exponential backoff schedule: 5m -> 15m -> 30m -> 60m
            long t0 = 1_000_000L;
            fakeNow.set(t0 + 4L * 60_000L + 59_000L);
            CityWeather.cachedOrFetch("lagos", 0);
            require(fetchCalls.get() == 1, "Should still be in 5m backoff at +4m59s");

            fakeNow.set(t0 + 5L * 60_000L);
            CityWeather.cachedOrFetch("lagos", 0);
            require(fetchCalls.get() == 2, "Expected 2nd attempt at +5m00s, got " + fetchCalls.get());

            fakeNow.set(t0 + 19L * 60_000L + 59_000L);
            CityWeather.cachedOrFetch("lagos", 0);
            require(fetchCalls.get() == 2, "Should still be in 15m backoff at +19m59s");

            fakeNow.set(t0 + 20L * 60_000L);
            CityWeather.cachedOrFetch("lagos", 0);
            require(fetchCalls.get() == 3, "Expected 3rd attempt at +20m00s, got " + fetchCalls.get());

            fakeNow.set(t0 + 50L * 60_000L);
            CityWeather.cachedOrFetch("lagos", 0);
            require(fetchCalls.get() == 4, "Expected 4th attempt at +50m00s (30m backoff), got " + fetchCalls.get());

            fakeNow.set(t0 + 109L * 60_000L + 59_000L);
            CityWeather.cachedOrFetch("lagos", 0);
            require(fetchCalls.get() == 4, "Should still be in 60m backoff at +109m59s");

            fakeNow.set(t0 + 110L * 60_000L);
            CityWeather.cachedOrFetch("lagos", 0);
            require(fetchCalls.get() == 5, "Expected 5th attempt at +110m00s (60m backoff), got " + fetchCalls.get());

            // 3. Stale valid preservation across subsequent failure past TTL
            shouldThrow[0] = false;
            nextResponse[0] = "{\"current\":{\"weather_code\":63}}"; // rain -> mode 2
            long recoveryTime = t0 + 170L * 60_000L;
            fakeNow.set(recoveryTime);
            CityWeather.cachedOrFetch("lagos", 0);
            require(fetchCalls.get() == 6, "Expected recovery fetch attempt #6");
            require(CityWeather.cachedOrFetch("lagos", 0) == 2, "Expected cached rain mode 2");

            shouldThrow[0] = true;
            fakeNow.set(recoveryTime + 61L * 60_000L); // past 60m TTL
            int staleMode = CityWeather.cachedOrFetch("lagos", 0);
            require(fetchCalls.get() == 7, "Expected TTL refresh attempt #7");
            require(staleMode == 2, "Must preserve stale valid weather (2) on offline refresh failure");

            // 4. 16 KiB response cap
            byte[] exactLimit = new byte[CityWeather.MAX_RESPONSE_BYTES];
            for (int i = 0; i < exactLimit.length; i++) {
                exactLimit[i] = 'a';
            }
            String okBody = CityWeather.readBoundedUtf8(new ByteArrayInputStream(exactLimit), CityWeather.MAX_RESPONSE_BYTES);
            require(okBody.length() == CityWeather.MAX_RESPONSE_BYTES, "Exact 16 KiB read failed");

            byte[] tooBig = new byte[CityWeather.MAX_RESPONSE_BYTES + 1];
            boolean rejectedOversize = false;
            try {
                CityWeather.readBoundedUtf8(new ByteArrayInputStream(tooBig), CityWeather.MAX_RESPONSE_BYTES);
            } catch (IOException expected) {
                rejectedOversize = true;
            }
            require(rejectedOversize, "Response > 16 KiB must throw IOException");

            // 5. Unknown city isolation (no Reading UK fallback)
            int beforeUnknown = fetchCalls.get();
            require(CityWeather.cachedOrFetch("unknown_city", 1) == 1, "Unknown city must return fallback");
            require(CityWeather.cachedOrFetch(null, 1) == 1, "Null city must return fallback");
            require(fetchCalls.get() == beforeUnknown, "Unknown/null city must make zero fetch calls");

            // 6. Commercial policy resolution (FlagSet.defaults() suppresses LIVE)
            int beforeResolve = fetchCalls.get();
            int seasonalRes = CityWeather.resolve(CityWeather.Policy.LIVE, "nyc", 0, 1, 20000, FlagSet.defaults());
            require(fetchCalls.get() == beforeResolve, "Policy.LIVE with FlagSet.defaults() must not call network");
            require(seasonalRes == CityWeather.seasonalMode("nyc", 1, 20000), "Policy.LIVE fallback must match seasonalMode");
            require(CityWeather.resolve(CityWeather.Policy.MANUAL, "lagos", 2, 1, 20000, FlagSet.defaults()) == 2,
                    "Policy.MANUAL must return manual mode");
            require(CityWeather.resolve(CityWeather.Policy.SEASONAL, "lagos", 2, 1, 20000,
                    FlagSet.fromMap(Collections.singletonMap(FlagSet.WEATHER_LIVE, Boolean.TRUE)))
                    == CityWeather.seasonalMode("lagos", 1, 20000),
                    "Policy.SEASONAL remains offline even if WEATHER_LIVE flag is set");

            // 7. Commercial UI / README / Checklist hygiene
            String trayTxt = new String(Files.readAllBytes(resolveFile("desktop/src/main/java/com/sprocky/longwayhome/desktop/Tray.java")), StandardCharsets.UTF_8);
            String mainActTxt = new String(Files.readAllBytes(resolveFile("android/src/main/java/com/sprocky/longwayhome/MainActivity.java")), StandardCharsets.UTF_8);
            String desktopGradleTxt = new String(Files.readAllBytes(resolveFile("desktop/build.gradle")), StandardCharsets.UTF_8);
            require(!trayTxt.contains("Live hourly city weather"), "Tray.java must not offer Live hourly city weather");
            require(!mainActTxt.contains("Follow live city weather"), "MainActivity.java must not offer Follow live city weather");
            require(!desktopGradleTxt.contains("(live hourly or manual)"), "desktop/build.gradle README must not advertise live hourly weather");

            System.out.println("PASS WeatherPolicyVerification (G03): 1000-call storm=1 attempt, 5/15/30/60m backoff, stale preserve, 16 KiB cap, zero Reading UK fallback, offline defaults, and UI/doc hygiene verified.");
        } finally {
            CityWeather.resetDefaultsForTesting();
        }
    }
}
