package com.sprocky.longwayhome.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-JDK OpenStreetMap corridor route and building layout loader.
 * Contains zero libGDX imports so core verification runs on plain JDK.
 */
public final class MapCorridor {
    public static final class Sample {
        public final double s;
        public final double k;
        public final boolean bridge;
        public final String street;

        public Sample(double s, double k, boolean bridge, String street) {
            this.s = s;
            this.k = k;
            this.bridge = bridge;
            this.street = street == null ? "" : street;
        }
    }

    public static final class Building {
        public final double s;
        public final int side;
        public final float offset;
        public final float w;
        public final float d;
        public final int floors;
        public final boolean shops;
        public final String name;

        public Building(double s, int side, float offset, float w, float d, int floors, boolean shops, String name) {
            this.s = s;
            this.side = side;
            this.offset = offset;
            this.w = w;
            this.d = d;
            this.floors = floors;
            this.shops = shops;
            this.name = name == null ? "" : name;
        }
    }

    private static final Pattern STRING_FIELD = Pattern.compile("\"([a-zA-Z0-9_]+)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern NUM_FIELD = Pattern.compile("\"([a-zA-Z0-9_]+)\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)");
    private static final Pattern BOOL_FIELD = Pattern.compile("\"([a-zA-Z0-9_]+)\"\\s*:\\s*(true|false)");

    private final String city;
    private final double totalLength;
    private final List<Sample> samples;
    private final List<Building> buildings;

    private MapCorridor(String city, double totalLength, List<Sample> samples, List<Building> buildings) {
        this.city = city;
        this.totalLength = totalLength;
        this.samples = Collections.unmodifiableList(samples);
        this.buildings = Collections.unmodifiableList(buildings);
    }

    public static MapCorridor parse(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            String city = readString(json, "city", "");
            double totalLength = readDouble(json, "totalLength", 0.0);
            String samplesArr = extractArray(json, "samples");
            if (samplesArr == null) {
                return null;
            }
            List<Sample> parsedSamples = new ArrayList<>();
            for (String obj : splitObjects(samplesArr)) {
                double s = readDouble(obj, "s", Double.NaN);
                double k = readDouble(obj, "k", 0.0);
                boolean bridge = readBoolean(obj, "bridge", false);
                String street = unescape(readString(obj, "street", ""));
                if (Double.isFinite(s)) {
                    parsedSamples.add(new Sample(s, clamp(k, -0.01, 0.01), bridge, street));
                }
            }
            if (parsedSamples.size() < 2) {
                return null;
            }
            if (!(totalLength > 0.0)) {
                totalLength = parsedSamples.get(parsedSamples.size() - 1).s + 20.0;
            }

            List<Building> parsedBuildings = new ArrayList<>();
            String buildingsArr = extractArray(json, "buildings");
            if (buildingsArr != null) {
                for (String obj : splitObjects(buildingsArr)) {
                    double s = readDouble(obj, "s", Double.NaN);
                    int side = (int) Math.round(readDouble(obj, "side", 1.0));
                    float offset = (float) readDouble(obj, "offset", 18.0);
                    float w = (float) readDouble(obj, "w", 12.0);
                    float d = (float) readDouble(obj, "d", 10.0);
                    int floors = (int) Math.round(readDouble(obj, "floors", 2.0));
                    boolean shops = readBoolean(obj, "shops", false);
                    String name = unescape(readString(obj, "name", ""));
                    if (Double.isFinite(s) && (side == -1 || side == 1)) {
                        parsedBuildings.add(new Building(s, side, offset, w, d, Math.max(1, floors), shops, name));
                    }
                }
            }
            return new MapCorridor(city, totalLength, parsedSamples, parsedBuildings);
        } catch (RuntimeException e) {
            return null;
        }
    }

    public String city() {
        return this.city;
    }

    public double totalLength() {
        return this.totalLength;
    }

    public int sampleCount() {
        return this.samples.size();
    }

    public int buildingCount() {
        return this.buildings.size();
    }

    public double wrap(double worldS) {
        if (!(this.totalLength > 0.0) || !Double.isFinite(worldS)) {
            return 0.0;
        }
        double wrapped = worldS % this.totalLength;
        return wrapped < 0.0 ? wrapped + this.totalLength : wrapped;
    }

    public double curvatureAt(double worldS) {
        if (this.samples.size() < 2 || !(this.totalLength > 0.0)) {
            return 0.0;
        }
        double w = wrap(worldS);
        int lo = 0;
        int hi = this.samples.size() - 1;
        while (lo + 1 < hi) {
            int mid = (lo + hi) >>> 1;
            if (this.samples.get(mid).s <= w) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        Sample a = this.samples.get(lo);
        Sample b = this.samples.get(hi);
        double span = Math.max(1e-6, b.s - a.s);
        double t = clamp((w - a.s) / span, 0.0, 1.0);
        double k = a.k + (b.k - a.k) * t;
        double edgeFade = 1.0;
        double seam = 40.0;
        if (w < seam) {
            edgeFade = 0.5 - 0.5 * Math.cos(Math.PI * (w / seam));
        } else if (w > this.totalLength - seam) {
            edgeFade = 0.5 - 0.5 * Math.cos(Math.PI * ((this.totalLength - w) / seam));
        }
        return clamp(k * edgeFade, -0.01, 0.01);
    }

    public String streetNameAt(double worldS) {
        if (this.samples.isEmpty() || !(this.totalLength > 0.0)) {
            return "";
        }
        double w = wrap(worldS);
        int lo = 0;
        int hi = this.samples.size() - 1;
        while (lo + 1 < hi) {
            int mid = (lo + hi) >>> 1;
            if (this.samples.get(mid).s <= w) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return this.samples.get(lo).street;
    }

    public List<Building> buildingsIn(double startS, double endS) {
        if (this.buildings.isEmpty() || !(this.totalLength > 0.0) || endS < startS) {
            return Collections.emptyList();
        }
        List<Building> result = new ArrayList<>();
        long lapStart = (long) Math.floor(startS / this.totalLength);
        long lapEnd = (long) Math.floor(endS / this.totalLength);
        for (long lap = lapStart; lap <= lapEnd; lap++) {
            double base = lap * this.totalLength;
            for (int i = 0; i < this.buildings.size(); i++) {
                Building b = this.buildings.get(i);
                double unwrappedS = base + b.s;
                if (unwrappedS >= startS && unwrappedS <= endS) {
                    result.add(new Building(unwrappedS, b.side, b.offset, b.w, b.d, b.floors, b.shops, b.name));
                }
            }
        }
        return result;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static String extractArray(String json, String key) {
        int keyIdx = json.indexOf("\"" + key + "\"");
        if (keyIdx < 0) {
            return null;
        }
        int bracket = json.indexOf('[', keyIdx);
        if (bracket < 0) {
            return null;
        }
        boolean inStr = false;
        boolean escape = false;
        int depth = 0;
        for (int i = bracket; i < json.length(); i++) {
            char c = json.charAt(i);
            if (escape) {
                escape = false;
                continue;
            }
            if (inStr) {
                if (c == '\\') {
                    escape = true;
                } else if (c == '"') {
                    inStr = false;
                }
                continue;
            }
            if (c == '"') {
                inStr = true;
            } else if (c == '[') {
                depth++;
            } else if (c == ']') {
                depth--;
                if (depth == 0) {
                    return json.substring(bracket + 1, i);
                }
            }
        }
        return null;
    }

    private static List<String> splitObjects(String arrayBody) {
        List<String> out = new ArrayList<>();
        boolean inStr = false;
        boolean escape = false;
        int depth = 0;
        int start = -1;
        for (int i = 0; i < arrayBody.length(); i++) {
            char c = arrayBody.charAt(i);
            if (escape) {
                escape = false;
                continue;
            }
            if (inStr) {
                if (c == '\\') {
                    escape = true;
                } else if (c == '"') {
                    inStr = false;
                }
                continue;
            }
            if (c == '"') {
                inStr = true;
            } else if (c == '{') {
                if (depth == 0) {
                    start = i;
                }
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0 && start >= 0) {
                    out.add(arrayBody.substring(start, i + 1));
                    start = -1;
                }
            }
        }
        return out;
    }

    private static String readString(String obj, String key, String fallback) {
        Matcher m = STRING_FIELD.matcher(obj);
        while (m.find()) {
            if (key.equals(m.group(1))) {
                return m.group(2);
            }
        }
        return fallback;
    }

    private static double readDouble(String obj, String key, double fallback) {
        Matcher m = NUM_FIELD.matcher(obj);
        while (m.find()) {
            if (key.equals(m.group(1))) {
                try {
                    return Double.parseDouble(m.group(2));
                } catch (NumberFormatException ignored) {
                    return fallback;
                }
            }
        }
        return fallback;
    }

    private static boolean readBoolean(String obj, String key, boolean fallback) {
        Matcher m = BOOL_FIELD.matcher(obj);
        while (m.find()) {
            if (key.equals(m.group(1))) {
                return "true".equals(m.group(2));
            }
        }
        return fallback;
    }

    private static String unescape(String s) {
        if (s.indexOf('\\') < 0) {
            return s;
        }
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char next = s.charAt(++i);
                sb.append(next);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
