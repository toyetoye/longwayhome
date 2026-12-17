package com.sprocky.longwayhome.core;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;

public final class CityWeather {
   private static final long CACHE_TTL_MS = 60L * 60L * 1000L;
   private static final ConcurrentHashMap<String, Entry> CACHE = new ConcurrentHashMap<>();

   private CityWeather() {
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
      final String key = cityId == null ? "default" : cityId.toLowerCase();
      long now = System.currentTimeMillis();
      final Entry existing = CACHE.computeIfAbsent(key, k -> new Entry());
      int result = existing.hasValue ? existing.mode : fallbackMode;
      boolean needFetch = !existing.hasValue || now - existing.fetchedAtMs >= CACHE_TTL_MS;
      if (needFetch && !existing.inFlight) {
         synchronized (existing) {
            if (!existing.inFlight && (!existing.hasValue || now - existing.fetchedAtMs >= CACHE_TTL_MS)) {
               existing.inFlight = true;
               Thread worker = new Thread(() -> {
                  try {
                     String response = fetchUrl(endpointFor(key));
                     int code = parseWmoCode(response);
                     if (code >= 0) {
                        existing.mode = mapWmoCode(code);
                        existing.hasValue = true;
                        existing.fetchedAtMs = System.currentTimeMillis();
                     }
                  } catch (Exception var8) {
                  } finally {
                     existing.inFlight = false;
                  }
               }, "lwh-weather-" + key);
               worker.setDaemon(true);
               worker.start();
            }
         }
      }

      return result;
   }

   private static String endpointFor(String cityKey) {
      double lat;
      double lon;
      if ("lagos".equals(cityKey)) {
         lat = 6.5244;
         lon = 3.3792;
      } else if ("nyc".equals(cityKey)) {
         lat = 40.758;
         lon = -73.9855;
      } else {
         lat = 51.45;
         lon = -0.97;
      }

      return "https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon + "&current=weather_code";
   }

   private static String fetchUrl(String spec) throws Exception {
      HttpURLConnection conn = (HttpURLConnection)new URL(spec).openConnection();
      conn.setConnectTimeout(4000);
      conn.setReadTimeout(4000);
      conn.setRequestMethod("GET");

      try {
         if (conn.getResponseCode() != 200) {
            return "";
         } else {
            StringBuilder out = new StringBuilder();
            BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));

            String line;
            while ((line = reader.readLine()) != null) {
               out.append(line);
            }

            reader.close();
            return out.toString();
         }
      } finally {
         conn.disconnect();
      }
   }

   private static final class Entry {
      volatile boolean hasValue;
      volatile int mode;
      volatile long fetchedAtMs;
      volatile boolean inFlight;
   }
}
