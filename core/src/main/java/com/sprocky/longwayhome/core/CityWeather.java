package com.sprocky.longwayhome.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.LongSupplier;

/**
 * Pure-JDK weather policy resolver and hardened optional fetch cache.
 * Defaults commercial v1.0 builds to deterministic offline {@link Policy#SEASONAL} / {@link Policy#MANUAL}.
 */
public final class CityWeather {
   public enum Policy {
      SEASONAL,
      MANUAL,
      LIVE
   }

   @FunctionalInterface
   public interface Fetcher {
      String fetch(String url) throws Exception;
   }

   public static final int MAX_RESPONSE_BYTES = 16 * 1024;
   private static final long CACHE_TTL_MS = 60L * 60L * 1000L;
   private static final long[] BACKOFF_MS = {
      5L * 60_000L,
      15L * 60_000L,
      30L * 60_000L,
      60L * 60_000L
   };

   private static final ConcurrentHashMap<String, Entry> CACHE = new ConcurrentHashMap<>();
   private static final Executor DEFAULT_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "lwh-weather");
      t.setDaemon(true);
      return t;
   });

   private static volatile LongSupplier clock = System::currentTimeMillis;
   private static volatile Fetcher fetcher = CityWeather::fetchUrl;
   private static volatile Executor executor = DEFAULT_EXECUTOR;

   private CityWeather() {
   }

   public static void configureForTesting(LongSupplier customClock, Fetcher customFetcher, Executor customExecutor) {
      CACHE.clear();
      clock = customClock != null ? customClock : System::currentTimeMillis;
      fetcher = customFetcher != null ? customFetcher : CityWeather::fetchUrl;
      executor = customExecutor != null ? customExecutor : DEFAULT_EXECUTOR;
   }

   public static void resetDefaultsForTesting() {
      CACHE.clear();
      clock = System::currentTimeMillis;
      fetcher = CityWeather::fetchUrl;
      executor = DEFAULT_EXECUTOR;
   }

   public static int clampMode(int mode) {
      if (mode <= 0) {
         return 0;
      }
      return Math.min(2, mode);
   }

   /** Deterministic offline seasonal weather mode (0=clear, 1=overcast/Harmattan, 2=rain/snow). */
   public static int seasonalMode(String cityId, int month, int epochDay) {
      String key = cityId == null ? "" : cityId.trim().toLowerCase(Locale.ROOT);
      int cycle = Math.floorMod(epochDay * 7 + Math.abs(key.hashCode()), 12);
      int clampedMonth = Math.max(1, Math.min(12, month));
      if ("lagos".equals(key)) {
         if (clampedMonth == 12 || clampedMonth <= 2) {
            // Harmattan season: predominantly hazy/overcast, crisp clear spells ~1/3 of days
            return cycle < 4 ? 0 : 1;
         }
         if (clampedMonth >= 6 && clampedMonth <= 9) {
            // Rainy season: frequent showers, humid overcast, brief clear windows
            return cycle < 6 ? 2 : (cycle < 9 ? 1 : 0);
         }
         return cycle < 9 ? 0 : 1;
      }
      if ("nyc".equals(key)) {
         if (clampedMonth == 12 || clampedMonth <= 2) {
            // Winter mix: snow/rain, overcast, clear cold days
            return cycle < 4 ? 2 : (cycle < 8 ? 1 : 0);
         }
         if (clampedMonth >= 6 && clampedMonth <= 9) {
            return cycle < 9 ? 0 : (cycle == 9 ? 1 : 2);
         }
         return cycle < 7 ? 0 : (cycle < 10 ? 1 : 2);
      }
      return cycle < 8 ? 0 : 1;
   }

   public static int resolve(Policy policy, String cityId, int manualMode, int month, int epochDay, FlagSet flags) {
      Policy effectivePolicy = policy == null ? Policy.SEASONAL : policy;
      switch (effectivePolicy) {
         case MANUAL:
            return clampMode(manualMode);
         case LIVE:
            int seasonalFallback = seasonalMode(cityId, month, epochDay);
            if (flags != null && flags.isEnabled(FlagSet.WEATHER_LIVE)) {
               return cachedOrFetch(cityId, seasonalFallback);
            }
            return seasonalFallback;
         case SEASONAL:
         default:
            return seasonalMode(cityId, month, epochDay);
      }
   }

   public static int mapWmoCode(int wmoCode) {
      if (wmoCode < 0) {
         return 0;
      } else if (wmoCode <= 1) {
         return 0;
      } else if (wmoCode == 2 || wmoCode == 3 || wmoCode == 45 || wmoCode == 48) {
         return 1;
      } else {
         return wmoCode >= 51 ? 2 : 0;
      }
   }

   public static int parseWmoCode(String json) {
      if (json == null || json.isEmpty()) {
         return -1;
      }

      int objStart = findObjectValue(json, "current");
      if (objStart < 0) {
         return -1;
      }

      int i = objStart + 1;
      int depth = 1;
      boolean inString = false;
      while (i < json.length() && depth > 0) {
         char ch = json.charAt(i);
         if (ch == '\\' && inString) {
            i += 2;
            continue;
         }
         if (ch == '"') {
            if (!inString && depth == 1 && json.startsWith("\"weather_code\"", i)) {
               int p = i + "\"weather_code\"".length();
               while (p < json.length() && Character.isWhitespace(json.charAt(p))) {
                  p++;
               }
               if (p < json.length() && json.charAt(p) == ':') {
                  p++;
                  while (p < json.length() && Character.isWhitespace(json.charAt(p))) {
                     p++;
                  }
                  int start = p;
                  if (p < json.length() && json.charAt(p) == '-') {
                     p++;
                  }
                  while (p < json.length() && Character.isDigit(json.charAt(p))) {
                     p++;
                  }
                  if (p > start && !(p == start + 1 && json.charAt(start) == '-')) {
                     try {
                        return Integer.parseInt(json.substring(start, p));
                     } catch (NumberFormatException ignored) {
                        return -1;
                     }
                  }
                  return -1;
               }
            }
            inString = !inString;
         } else if (!inString) {
            if (ch == '{') {
               depth++;
            } else if (ch == '}') {
               depth--;
            }
         }
         i++;
      }

      return -1;
   }

   private static int findObjectValue(String json, String key) {
      String token = "\"" + key + "\"";
      int depth = 0;
      boolean inString = false;
      for (int i = 0; i < json.length(); i++) {
         char ch = json.charAt(i);
         if (ch == '\\' && inString) {
            i++;
            continue;
         }
         if (ch == '"') {
            if (!inString && depth == 1 && json.startsWith(token, i)) {
               int p = i + token.length();
               while (p < json.length() && Character.isWhitespace(json.charAt(p))) {
                  p++;
               }
               if (p < json.length() && json.charAt(p) == ':') {
                  p++;
                  while (p < json.length() && Character.isWhitespace(json.charAt(p))) {
                     p++;
                  }
                  if (p < json.length() && json.charAt(p) == '{') {
                     return p;
                  }
               }
            }
            inString = !inString;
         } else if (!inString) {
            if (ch == '{') {
               depth++;
            } else if (ch == '}') {
               depth--;
            }
         }
      }
      return -1;
   }

   public static int cachedOrFetch(String cityId, int fallbackMode) {
      final int clampedFallback = clampMode(fallbackMode);
      final String key = cityId == null ? "" : cityId.trim().toLowerCase(Locale.ROOT);
      final String endpoint = endpointFor(key);
      if (endpoint == null) {
         return clampedFallback;
      }

      final long now = clock.getAsLong();
      final Entry existing = CACHE.computeIfAbsent(key, k -> new Entry());
      int result = existing.hasValue ? existing.mode : clampedFallback;

      if (shouldAttempt(existing, now)) {
         synchronized (existing) {
            long currentNow = clock.getAsLong();
            if (shouldAttempt(existing, currentNow)) {
               existing.inFlight = true;
               try {
                  executor.execute(() -> runFetch(existing, endpoint));
               } catch (RuntimeException submitError) {
                  long finishedAt = clock.getAsLong();
                  recordFailure(existing, finishedAt);
                  existing.inFlight = false;
               }
            }
         }
      }

      return result;
   }

   private static boolean shouldAttempt(Entry existing, long now) {
      if (existing.inFlight) {
         return false;
      }
      if (now < existing.nextAttemptAtMs) {
         return false;
      }
      return !existing.hasValue || (now - existing.fetchedAtMs >= CACHE_TTL_MS);
   }

   private static void runFetch(Entry existing, String endpoint) {
      try {
         String response = fetcher.fetch(endpoint);
         int code = parseWmoCode(response);
         long finishedAt = clock.getAsLong();
         synchronized (existing) {
            if (code >= 0) {
               existing.mode = mapWmoCode(code);
               existing.hasValue = true;
               existing.fetchedAtMs = finishedAt;
               existing.consecutiveFailures = 0;
               existing.nextAttemptAtMs = finishedAt + CACHE_TTL_MS;
            } else {
               recordFailure(existing, finishedAt);
            }
         }
      } catch (Exception ignored) {
         long finishedAt = clock.getAsLong();
         synchronized (existing) {
            recordFailure(existing, finishedAt);
         }
      } finally {
         existing.inFlight = false;
      }
   }

   private static void recordFailure(Entry existing, long finishedAt) {
      existing.lastFailureAtMs = finishedAt;
      existing.consecutiveFailures++;
      int idx = Math.min(existing.consecutiveFailures - 1, BACKOFF_MS.length - 1);
      existing.nextAttemptAtMs = finishedAt + BACKOFF_MS[idx];
   }

   private static String endpointFor(String cityKey) {
      if ("lagos".equals(cityKey)) {
         return "https://api.open-meteo.com/v1/forecast?latitude=6.5244&longitude=3.3792&current=weather_code";
      }
      if ("nyc".equals(cityKey)) {
         return "https://api.open-meteo.com/v1/forecast?latitude=40.758&longitude=-73.9855&current=weather_code";
      }
      return null;
   }

   public static String readBoundedUtf8(InputStream in, int maxBytes) throws IOException {
      if (in == null) {
         return "";
      }
      try (InputStream stream = in) {
         ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(maxBytes, 4096));
         byte[] buf = new byte[2048];
         int total = 0;
         int read;
         while ((read = stream.read(buf)) >= 0) {
            if (total + read > maxBytes) {
               throw new IOException("Response exceeded " + maxBytes + " bytes");
            }
            out.write(buf, 0, read);
            total += read;
         }
         return out.toString(StandardCharsets.UTF_8);
      }
   }

   private static String fetchUrl(String spec) throws Exception {
      HttpURLConnection conn = (HttpURLConnection) new URL(spec).openConnection();
      conn.setConnectTimeout(4000);
      conn.setReadTimeout(4000);
      conn.setRequestMethod("GET");

      try {
         if (conn.getResponseCode() != 200) {
            return "";
         }
         return readBoundedUtf8(conn.getInputStream(), MAX_RESPONSE_BYTES);
      } finally {
         conn.disconnect();
      }
   }

   private static final class Entry {
      volatile boolean hasValue;
      volatile int mode;
      volatile long fetchedAtMs;
      volatile long nextAttemptAtMs;
      volatile long lastFailureAtMs;
      volatile int consecutiveFailures;
      volatile boolean inFlight;
   }
}
