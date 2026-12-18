package com.sprocky.longwayhome.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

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

    private final String city;
    private final double totalLength;
    private final boolean closed;
    private final List<Sample> samples;
    private final List<Building> buildings;

    private MapCorridor(String city, double totalLength, boolean closed, List<Sample> samples, List<Building> buildings) {
        this.city = city;
        this.totalLength = totalLength;
        this.closed = closed;
        this.samples = Collections.unmodifiableList(samples);
        this.buildings = Collections.unmodifiableList(buildings);
    }

    public static MapCorridor parse(String json) {
        try {
            return parseStrict(json);
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static MapCorridor parseStrict(String json) {
        Map<String, Object> root = CorridorJson.parseObject(json);
        String city = CorridorJson.optionalString(root, "city", "");
        boolean closed = CorridorJson.optionalBoolean(root, "closed", true);
        Double declaredLength = CorridorJson.optionalFiniteDoubleObject(root, "totalLength");

        List<Map<String, Object>> rawSamples = CorridorJson.requiredObjectArray(root, "samples");
        List<Sample> parsedSamples = new ArrayList<>(rawSamples.size());
        double prevS = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < rawSamples.size(); i++) {
            Map<String, Object> obj = rawSamples.get(i);
            double s = CorridorJson.requiredDouble(obj, "s");
            if (s < prevS) {
                throw new CorridorJson.ParseException("Non-monotonic sample distance s=" + s, 0);
            }
            prevS = s;
            double k = CorridorJson.optionalDouble(obj, "k", 0.0);
            boolean bridge = CorridorJson.optionalBoolean(obj, "bridge", false);
            String street = CorridorJson.optionalString(obj, "street", "");
            parsedSamples.add(new Sample(s, clamp(k, -0.01, 0.01), bridge, street));
        }
        if (parsedSamples.size() < 2) {
            throw new CorridorJson.ParseException("Corridor requires at least 2 samples", 0);
        }

        double lastS = parsedSamples.get(parsedSamples.size() - 1).s;
        double resolvedLength;
        if (declaredLength == null) {
            resolvedLength = lastS + 20.0;
        } else {
            resolvedLength = declaredLength.doubleValue();
            if (!(resolvedLength > 0.0)) {
                throw new CorridorJson.ParseException("totalLength must be positive: " + resolvedLength, 0);
            }
            if (closed && resolvedLength <= lastS) {
                throw new CorridorJson.ParseException("Closed corridor totalLength must exceed last sample s", 0);
            }
            if (!closed && resolvedLength < lastS) {
                throw new CorridorJson.ParseException("Open corridor totalLength precedes last sample s", 0);
            }
        }

        List<Building> parsedBuildings = new ArrayList<>();
        List<Map<String, Object>> rawBuildings = CorridorJson.optionalObjectArray(root, "buildings");
        if (rawBuildings != null) {
            for (int i = 0; i < rawBuildings.size(); i++) {
                Map<String, Object> obj = rawBuildings.get(i);
                double s = CorridorJson.requiredDouble(obj, "s");
                double rawSide = CorridorJson.optionalDouble(obj, "side", 1.0);
                if (rawSide != -1.0 && rawSide != 1.0) {
                    throw new CorridorJson.ParseException("Building side must be -1 or 1: " + rawSide, 0);
                }
                int side = (int) rawSide;
                float offset = (float) CorridorJson.optionalDouble(obj, "offset", 18.0);
                float w = (float) CorridorJson.optionalDouble(obj, "w", 12.0);
                float d = (float) CorridorJson.optionalDouble(obj, "d", 10.0);
                int floors = (int) Math.round(CorridorJson.optionalDouble(obj, "floors", 2.0));
                boolean shops = CorridorJson.optionalBoolean(obj, "shops", false);
                String name = CorridorJson.optionalString(obj, "name", "");
                parsedBuildings.add(new Building(s, side, offset, w, d, Math.max(1, floors), shops, name));
            }
        }
        return new MapCorridor(city, resolvedLength, closed, parsedSamples, parsedBuildings);
    }

    public static MapCorridor fromCityPack(CityPack pack) {
        if (pack == null) {
            throw new IllegalArgumentException("CityPack required");
        }
        List<CityPack.Sample> rawSamples = pack.centreline();
        List<Sample> projectedSamples = new ArrayList<>(rawSamples.size());
        for (int i = 0; i < rawSamples.size(); i++) {
            CityPack.Sample cs = rawSamples.get(i);
            CityPack.Span sp = pack.spanAt(cs.s);
            String st = pack.streetNameAt(cs.s);
            projectedSamples.add(new Sample(cs.s, clamp(cs.k, -0.01, 0.01), sp.isBridge(), st));
        }

        List<CityPack.Building> rawBuildings = pack.buildings();
        List<Building> projectedBuildings = new ArrayList<>(rawBuildings.size());
        for (int i = 0; i < rawBuildings.size(); i++) {
            CityPack.Building cb = rawBuildings.get(i);
            projectedBuildings.add(new Building(
                    cb.s,
                    cb.side,
                    (float) cb.offset,
                    (float) cb.w,
                    (float) cb.d,
                    cb.floors(),
                    cb.shops,
                    cb.name
            ));
        }
        return new MapCorridor(pack.city(), pack.length(), pack.closed(), projectedSamples, projectedBuildings);
    }

    public String city() {
        return this.city;
    }

    public double totalLength() {
        return this.totalLength;
    }

    public boolean closed() {
        return this.closed;
    }

    public int sampleCount() {
        return this.samples.size();
    }

    public int buildingCount() {
        return this.buildings.size();
    }

    public List<Sample> samples() {
        return this.samples;
    }

    public List<Building> buildings() {
        return this.buildings;
    }

    public double wrap(double worldS) {
        if (!(this.totalLength > 0.0) || !Double.isFinite(worldS)) {
            return 0.0;
        }
        if (!this.closed) {
            return clamp(worldS, 0.0, this.totalLength);
        }
        double wrapped = worldS % this.totalLength;
        return wrapped < 0.0 ? wrapped + this.totalLength : wrapped;
    }

    public double curvatureAt(double worldS) {
        if (this.samples.size() < 2 || !(this.totalLength > 0.0)) {
            return 0.0;
        }
        if (!Double.isFinite(worldS)) {
            return 0.0;
        }
        Sample first = this.samples.get(0);
        Sample last = this.samples.get(this.samples.size() - 1);

        if (!this.closed) {
            if (worldS <= first.s) {
                return clamp(first.k, -0.01, 0.01);
            }
            if (worldS >= last.s) {
                return clamp(last.k, -0.01, 0.01);
            }
            return interpolateSegment(worldS);
        }

        double w = wrap(worldS);
        if (w >= last.s) {
            double span = Math.max(1e-6, this.totalLength + first.s - last.s);
            double t = clamp((w - last.s) / span, 0.0, 1.0);
            return clamp(last.k + (first.k - last.k) * t, -0.01, 0.01);
        }
        if (w < first.s) {
            double start = last.s - this.totalLength;
            double span = Math.max(1e-6, first.s - start);
            double t = clamp((w - start) / span, 0.0, 1.0);
            return clamp(last.k + (first.k - last.k) * t, -0.01, 0.01);
        }
        return interpolateSegment(w);
    }

    private double interpolateSegment(double s) {
        int lo = 0;
        int hi = this.samples.size() - 1;
        while (lo + 1 < hi) {
            int mid = (lo + hi) >>> 1;
            if (this.samples.get(mid).s <= s) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        Sample a = this.samples.get(lo);
        Sample b = this.samples.get(hi);
        double span = Math.max(1e-6, b.s - a.s);
        double t = clamp((s - a.s) / span, 0.0, 1.0);
        return clamp(a.k + (b.k - a.k) * t, -0.01, 0.01);
    }

    public String streetNameAt(double worldS) {
        if (this.samples.isEmpty() || !(this.totalLength > 0.0)) {
            return "";
        }
        if (!Double.isFinite(worldS)) {
            return this.samples.get(0).street;
        }
        double w = this.closed
                ? wrap(worldS)
                : clamp(worldS, this.samples.get(0).s, this.samples.get(this.samples.size() - 1).s);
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
        if (w >= this.samples.get(hi).s) {
            return this.samples.get(hi).street;
        }
        return this.samples.get(lo).street;
    }

    public List<Building> buildingsIn(double startS, double endS) {
        if (this.buildings.isEmpty() || !(this.totalLength > 0.0) || endS < startS) {
            return Collections.emptyList();
        }
        List<Building> result = new ArrayList<>();
        if (!this.closed) {
            for (int i = 0; i < this.buildings.size(); i++) {
                Building b = this.buildings.get(i);
                if (b.s >= startS && b.s <= endS) {
                    result.add(new Building(b.s, b.side, b.offset, b.w, b.d, b.floors, b.shops, b.name));
                }
            }
            return result;
        }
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
}
