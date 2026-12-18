package com.sprocky.longwayhome.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure-JDK immutable Schema v2 city chapter pack and strict validator.
 * Rejects legacy v1 packs, disconnected seams, invalid provenance/metrics,
 * and SHA-256 digest tampering explicitly via {@link PackResult.Rejected}.
 */
public final class CityPack {
    public static final int SCHEMA_VERSION = 2;
    public static final double MAX_SEAM_GAP_M = 0.5;
    public static final double MAX_CENTRELINE_ERROR_M = 0.25;

    private static final Set<String> ALLOWED_SPAN_KINDS = new HashSet<>(Arrays.asList(
            "road", "bridge", "viaduct", "tunnel", "overpass"
    ));
    private static final Set<String> ALLOWED_HEIGHT_SOURCES = new HashSet<>(Arrays.asList(
            "osm_height", "osm_levels", "type_default"
    ));

    public static final class Source {
        public final String provider;
        public final String extractSha256;
        public final String timestamp;
        public final String licence;

        public Source(String provider, String extractSha256, String timestamp, String licence) {
            this.provider = provider;
            this.extractSha256 = extractSha256;
            this.timestamp = timestamp;
            this.licence = licence;
        }
    }

    public static final class Origin {
        public final double lat;
        public final double lon;

        public Origin(double lat, double lon) {
            this.lat = lat;
            this.lon = lon;
        }
    }

    public static final class Sample {
        public final double s;
        public final double x;
        public final double y;
        public final double heading;
        public final double k;
        public final double z;

        public Sample(double s, double x, double y, double heading, double k, double z) {
            this.s = s;
            this.x = x;
            this.y = y;
            this.heading = heading;
            this.k = k;
            this.z = z;
        }
    }

    public static final class Span {
        public final double s0;
        public final double s1;
        public final String kind;
        public final double deckZ;

        public Span(double s0, double s1, String kind, double deckZ) {
            this.s0 = s0;
            this.s1 = s1;
            this.kind = kind;
            this.deckZ = deckZ;
        }

        public boolean isBridge() {
            return "bridge".equals(this.kind) || "viaduct".equals(this.kind) || "overpass".equals(this.kind);
        }

        public boolean isTunnel() {
            return "tunnel".equals(this.kind);
        }

        public boolean isRoad() {
            return "road".equals(this.kind);
        }

        public JourneySimulation.Terrain toTerrain(boolean urban) {
            if (isBridge()) {
                return JourneySimulation.Terrain.BRIDGE;
            }
            if (isTunnel()) {
                return JourneySimulation.Terrain.TUNNEL;
            }
            return urban ? JourneySimulation.Terrain.TOWN : JourneySimulation.Terrain.COUNTRY;
        }
    }

    public static final class Street {
        public final double s0;
        public final double s1;
        public final String name;

        public Street(double s0, double s1, String name) {
            this.s0 = s0;
            this.s1 = s1;
            this.name = name;
        }
    }

    public static final class LaneSegment {
        public final double s0;
        public final double s1;
        public final int forward;
        public final int backward;
        public final String source;

        public LaneSegment(double s0, double s1, int forward, int backward, String source) {
            this.s0 = s0;
            this.s1 = s1;
            this.forward = forward;
            this.backward = backward;
            this.source = source;
        }
    }

    public static final class Crossing {
        public final double s;
        public final String kind;
        public final boolean signalized;

        public Crossing(double s, String kind, boolean signalized) {
            this.s = s;
            this.kind = kind;
            this.signalized = signalized;
        }
    }

    public static final class Stop {
        public final double s;
        public final int side;
        public final String kind;
        public final String name;

        public Stop(double s, int side, String kind, String name) {
            this.s = s;
            this.side = side;
            this.kind = kind;
            this.name = name == null ? "" : name;
        }
    }

    public static final class Building {
        public final long id;
        private final double[] ringX;
        private final double[] ringY;
        public final double s;
        public final int side;
        public final double offset;
        public final double w;
        public final double d;
        public final double height;
        public final String heightSource;
        public final boolean shops;
        public final String name;

        public Building(
                long id,
                double[] ringX,
                double[] ringY,
                double s,
                int side,
                double offset,
                double w,
                double d,
                double height,
                String heightSource,
                boolean shops,
                String name
        ) {
            this.id = id;
            this.ringX = ringX.clone();
            this.ringY = ringY.clone();
            this.s = s;
            this.side = side;
            this.offset = offset;
            this.w = w;
            this.d = d;
            this.height = height;
            this.heightSource = heightSource;
            this.shops = shops;
            this.name = name == null ? "" : name;
        }

        public int ringSize() {
            return this.ringX.length;
        }

        public double ringX(int index) {
            return this.ringX[index];
        }

        public double ringY(int index) {
            return this.ringY[index];
        }

        public int floors() {
            return Math.max(1, (int) Math.round(this.height / 3.4));
        }
    }

    public static final class ClampRecord {
        public final String feature;
        public final String field;
        public final double from;
        public final double to;

        public ClampRecord(String feature, String field, double from, double to) {
            this.feature = feature;
            this.field = field;
            this.from = from;
            this.to = to;
        }
    }

    public static final class Metrics {
        public final double maxSeamGapM;
        public final double maxCentrelineErrorM;
        public final int clampCount;
        public final int sampleCount;

        public Metrics(double maxSeamGapM, double maxCentrelineErrorM, int clampCount, int sampleCount) {
            this.maxSeamGapM = maxSeamGapM;
            this.maxCentrelineErrorM = maxCentrelineErrorM;
            this.clampCount = clampCount;
            this.sampleCount = sampleCount;
        }
    }

    public static final class NextChapter {
        public final String chapter;
        public final String transition;

        public NextChapter(String chapter, String transition) {
            this.chapter = chapter;
            this.transition = transition;
        }
    }

    private final String city;
    private final String chapter;
    private final Source source;
    private final Origin origin;
    private final double length;
    private final boolean closed;
    private final List<Sample> centreline;
    private final List<Span> spans;
    private final List<Street> streets;
    private final List<LaneSegment> lanes;
    private final List<Crossing> crossings;
    private final List<Stop> stops;
    private final List<Building> buildings;
    private final List<ClampRecord> clamps;
    private final Metrics metrics;
    private final NextChapter next;
    private final String digest;

    private CityPack(
            String city,
            String chapter,
            Source source,
            Origin origin,
            double length,
            boolean closed,
            List<Sample> centreline,
            List<Span> spans,
            List<Street> streets,
            List<LaneSegment> lanes,
            List<Crossing> crossings,
            List<Stop> stops,
            List<Building> buildings,
            List<ClampRecord> clamps,
            Metrics metrics,
            NextChapter next,
            String digest
    ) {
        this.city = city;
        this.chapter = chapter;
        this.source = source;
        this.origin = origin;
        this.length = length;
        this.closed = closed;
        this.centreline = Collections.unmodifiableList(centreline);
        this.spans = Collections.unmodifiableList(spans);
        this.streets = Collections.unmodifiableList(streets);
        this.lanes = Collections.unmodifiableList(lanes);
        this.crossings = Collections.unmodifiableList(crossings);
        this.stops = Collections.unmodifiableList(stops);
        this.buildings = Collections.unmodifiableList(buildings);
        this.clamps = Collections.unmodifiableList(clamps);
        this.metrics = metrics;
        this.next = next;
        this.digest = digest;
    }

    public static PackResult load(String json) {
        final Map<String, Object> root;
        try {
            root = CorridorJson.parseObject(json);
        } catch (RuntimeException e) {
            return PackResult.rejected("INVALID_JSON", e.getMessage() == null ? "Malformed JSON" : e.getMessage());
        }

        try {
            if (!root.containsKey("schema")) {
                return PackResult.rejected(
                        "GEOGRAPHY_UNVERIFIABLE",
                        "Pack does not declare schema=2; world positions (x, y) and way topology cannot be verified"
                );
            }
            int schema = CorridorJson.requiredInt(root, "schema");
            if (schema != SCHEMA_VERSION) {
                return PackResult.rejected(
                        "GEOGRAPHY_UNVERIFIABLE",
                        "Pack uses schema=" + schema + " (expected schema=2)"
                );
            }

            final String city;
            final String chapter;
            try {
                city = CorridorJson.requiredNonEmptyString(root, "city");
                chapter = CorridorJson.requiredNonEmptyString(root, "chapter");
            } catch (CorridorJson.ParseException e) {
                return PackResult.rejected("MISSING_FIELD", e.getMessage());
            }

            final Source source;
            try {
                Map<String, Object> srcMap = CorridorJson.requiredObject(root, "source");
                String provider = CorridorJson.requiredString(srcMap, "provider");
                if (!"OpenStreetMap".equals(provider)) {
                    return PackResult.rejected("INVALID_SOURCE", "source.provider must be OpenStreetMap");
                }
                String licence = CorridorJson.requiredString(srcMap, "licence");
                if (!"ODbL-1.0".equals(licence)) {
                    return PackResult.rejected("INVALID_SOURCE", "source.licence must be ODbL-1.0");
                }
                String extractSha = CorridorJson.requiredString(srcMap, "extractSha256");
                if (!isHex64(extractSha)) {
                    return PackResult.rejected("INVALID_SOURCE", "source.extractSha256 must be 64-char lowercase hex");
                }
                String timestamp = CorridorJson.requiredNonEmptyString(srcMap, "timestamp");
                source = new Source(provider, extractSha, timestamp, licence);
            } catch (CorridorJson.ParseException e) {
                return PackResult.rejected("INVALID_SOURCE", e.getMessage());
            }

            final Origin origin;
            try {
                Map<String, Object> originMap = CorridorJson.requiredObject(root, "origin");
                double lat = CorridorJson.requiredDouble(originMap, "lat");
                double lon = CorridorJson.requiredDouble(originMap, "lon");
                if (lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) {
                    return PackResult.rejected("INVALID_ORIGIN", "origin lat/lon out of bounds");
                }
                origin = new Origin(lat, lon);
            } catch (CorridorJson.ParseException e) {
                return PackResult.rejected("INVALID_ORIGIN", e.getMessage());
            }

            final double length;
            try {
                length = CorridorJson.requiredDouble(root, "length");
                if (!(length > 0.0)) {
                    return PackResult.rejected("INVALID_LENGTH", "length must be positive");
                }
            } catch (CorridorJson.ParseException e) {
                return PackResult.rejected("INVALID_LENGTH", e.getMessage());
            }

            final boolean closed;
            try {
                closed = CorridorJson.requiredBoolean(root, "closed");
            } catch (CorridorJson.ParseException e) {
                return PackResult.rejected("INVALID_CLOSED", e.getMessage());
            }

            NextChapter nextChapter = null;
            if (!closed) {
                try {
                    Map<String, Object> nextMap = CorridorJson.requiredObject(root, "next");
                    String nextChap = CorridorJson.requiredNonEmptyString(nextMap, "chapter");
                    String transition = CorridorJson.requiredString(nextMap, "transition");
                    if (!"cut".equals(transition)) {
                        return PackResult.rejected("INVALID_NEXT", "next.transition must be 'cut'");
                    }
                    nextChapter = new NextChapter(nextChap, transition);
                } catch (CorridorJson.ParseException e) {
                    return PackResult.rejected("INVALID_NEXT", e.getMessage());
                }
            } else {
                Map<String, Object> optNext = CorridorJson.optionalObject(root, "next");
                if (optNext != null) {
                    String nextChap = CorridorJson.optionalString(optNext, "chapter", "");
                    String transition = CorridorJson.optionalString(optNext, "transition", "cut");
                    if (!nextChap.isEmpty()) {
                        nextChapter = new NextChapter(nextChap, transition);
                    }
                }
            }

            final List<Sample> samples;
            try {
                List<Object> rawCentreline = CorridorJson.requiredArray(root, "centreline");
                if (rawCentreline.size() < 2) {
                    return PackResult.rejected("INVALID_CENTRELINE", "centreline must have at least 2 samples");
                }
                samples = new ArrayList<>(rawCentreline.size());
                for (int i = 0; i < rawCentreline.size(); i++) {
                    double[] t = CorridorJson.requiredDoubleTuple(rawCentreline.get(i), 6, "centreline[" + i + "]");
                    samples.add(new Sample(t[0], t[1], t[2], t[3], t[4], t[5]));
                }
            } catch (CorridorJson.ParseException e) {
                return PackResult.rejected("INVALID_CENTRELINE", e.getMessage());
            }

            if (Math.abs(samples.get(0).s) > 1e-3) {
                return PackResult.rejected("INVALID_CENTRELINE", "centreline[0].s must start at 0");
            }
            double lastSampleS = samples.get(samples.size() - 1).s;
            if (Math.abs(lastSampleS - length) > 0.05) {
                return PackResult.rejected(
                        "INVALID_CENTRELINE",
                        "centreline[-1].s (" + lastSampleS + ") disagrees with length (" + length + ")"
                );
            }

            List<Double> headingDiffs = new ArrayList<>();
            for (int i = 1; i < samples.size(); i++) {
                Sample prev = samples.get(i - 1);
                Sample cur = samples.get(i);
                if (cur.s <= prev.s) {
                    return PackResult.rejected("NON_MONOTONIC_S", "s not strictly increasing at sample " + i);
                }
                double ds = cur.s - prev.s;
                double dx = cur.x - prev.x;
                double dy = cur.y - prev.y;
                double chord = Math.hypot(dx, dy);
                double seamDelta = Math.abs(chord - ds);
                if (seamDelta > MAX_SEAM_GAP_M) {
                    return PackResult.rejected(
                            "DISCONNECTED_SEAM",
                            "centreline[" + (i - 1) + "->" + i + "] seam gap " + seamDelta + "m exceeds " + MAX_SEAM_GAP_M + "m"
                    );
                }
                if (ds > 1.0 && chord > 1e-3) {
                    double segHdg = Math.atan2(dx, dy);
                    double midHdg = Math.atan2(
                            Math.sin(prev.heading) + Math.sin(cur.heading),
                            Math.cos(prev.heading) + Math.cos(cur.heading)
                    );
                    double diff = Math.abs(angleDiff(segHdg, midHdg));
                    headingDiffs.add(Double.valueOf(diff));
                    if (diff > 0.85) {
                        return PackResult.rejected(
                                "HEADING_MISMATCH",
                                "centreline[" + (i - 1) + "->" + i + "] heading mismatch " + diff + " rad"
                        );
                    }
                }
            }
            if (!headingDiffs.isEmpty()) {
                Collections.sort(headingDiffs);
                double median = headingDiffs.get(headingDiffs.size() / 2).doubleValue();
                if (median > 0.25) {
                    return PackResult.rejected("HEADING_MISMATCH", "median heading discrepancy " + median + " rad (> 0.25)");
                }
            }
            if (closed) {
                Sample first = samples.get(0);
                Sample last = samples.get(samples.size() - 1);
                double closeGap = Math.hypot(first.x - last.x, first.y - last.y);
                if (closeGap > MAX_SEAM_GAP_M) {
                    return PackResult.rejected("DISCONNECTED_SEAM", "closed wrap gap " + closeGap + "m exceeds " + MAX_SEAM_GAP_M + "m");
                }
            }

            final List<ClampRecord> clamps;
            try {
                List<Map<String, Object>> rawClamps = CorridorJson.requiredObjectArray(root, "clamps");
                clamps = new ArrayList<>(rawClamps.size());
                for (Map<String, Object> c : rawClamps) {
                    String feature = CorridorJson.requiredNonEmptyString(c, "feature");
                    String field = CorridorJson.requiredNonEmptyString(c, "field");
                    double from = CorridorJson.requiredDouble(c, "from");
                    double to = CorridorJson.requiredDouble(c, "to");
                    clamps.add(new ClampRecord(feature, field, from, to));
                }
            } catch (CorridorJson.ParseException e) {
                return PackResult.rejected("INVALID_CLAMPS", e.getMessage());
            }

            final Metrics metrics;
            try {
                Map<String, Object> m = CorridorJson.requiredObject(root, "metrics");
                double maxSeam = CorridorJson.requiredDouble(m, "maxSeamGapM");
                double maxErr = CorridorJson.requiredDouble(m, "maxCentrelineErrorM");
                int clampCount = CorridorJson.requiredInt(m, "clampCount");
                int sampleCount = CorridorJson.requiredInt(m, "sampleCount");
                if (maxSeam < 0.0 || maxSeam > MAX_SEAM_GAP_M) {
                    return PackResult.rejected("METRIC_BOUND", "metrics.maxSeamGapM=" + maxSeam + " exceeds " + MAX_SEAM_GAP_M);
                }
                if (maxErr < 0.0 || maxErr > MAX_CENTRELINE_ERROR_M) {
                    return PackResult.rejected("METRIC_BOUND", "metrics.maxCentrelineErrorM=" + maxErr + " exceeds " + MAX_CENTRELINE_ERROR_M);
                }
                if (clampCount != clamps.size()) {
                    return PackResult.rejected("METRIC_MISMATCH", "metrics.clampCount != clamps.size()");
                }
                if (sampleCount != samples.size()) {
                    return PackResult.rejected("METRIC_MISMATCH", "metrics.sampleCount != centreline.size()");
                }
                metrics = new Metrics(maxSeam, maxErr, clampCount, sampleCount);
            } catch (CorridorJson.ParseException e) {
                return PackResult.rejected("INVALID_METRICS", e.getMessage());
            }

            final List<Span> spans = parseSpans(root, length);
            final List<Street> streets = parseStreets(root, length);
            final List<LaneSegment> lanes = parseLanes(root, length);
            final List<Crossing> crossings = parseCrossings(root, length);
            final List<Stop> stops = parseStops(root, length);
            final List<Building> buildings = parseBuildings(root);

            final String declaredDigest;
            try {
                declaredDigest = CorridorJson.requiredString(root, "digest");
            } catch (CorridorJson.ParseException e) {
                return PackResult.rejected("DIGEST_MISMATCH", e.getMessage());
            }
            String expectedDigest = CorridorJson.canonicalSha256(root);
            if (!expectedDigest.equals(declaredDigest)) {
                return PackResult.rejected(
                        "DIGEST_MISMATCH",
                        "canonical digest mismatch (actual=" + declaredDigest + ", expected=" + expectedDigest + ")"
                );
            }

            return PackResult.loaded(new CityPack(
                    city, chapter, source, origin, length, closed,
                    samples, spans, streets, lanes, crossings, stops, buildings, clamps,
                    metrics, nextChapter, declaredDigest
            ));
        } catch (PackValidationException e) {
            return PackResult.rejected(e.code, e.getMessage());
        } catch (CorridorJson.ParseException e) {
            return PackResult.rejected("INVALID_FIELD", e.getMessage());
        }
    }

    private static List<Span> parseSpans(Map<String, Object> root, double length) {
        List<Map<String, Object>> arr = CorridorJson.requiredObjectArray(root, "spans");
        if (arr.isEmpty()) {
            throw new PackValidationException("EMPTY_ARRAY", "spans must not be empty");
        }
        List<Span> out = new ArrayList<>(arr.size());
        double prevS0 = -1.0;
        for (int i = 0; i < arr.size(); i++) {
            Map<String, Object> obj = arr.get(i);
            double s0 = CorridorJson.requiredDouble(obj, "s0");
            double s1 = CorridorJson.requiredDouble(obj, "s1");
            validateRange("spans[" + i + "]", s0, s1, length, prevS0);
            prevS0 = s0;
            String kind = CorridorJson.requiredString(obj, "kind");
            if (!ALLOWED_SPAN_KINDS.contains(kind)) {
                throw new PackValidationException("INVALID_SPAN", "Invalid span kind: " + kind);
            }
            double deckZ = CorridorJson.optionalDouble(obj, "deckZ", 0.0);
            out.add(new Span(s0, s1, kind, deckZ));
        }
        return out;
    }

    private static List<Street> parseStreets(Map<String, Object> root, double length) {
        List<Map<String, Object>> arr = CorridorJson.requiredObjectArray(root, "streets");
        if (arr.isEmpty()) {
            throw new PackValidationException("EMPTY_ARRAY", "streets must not be empty");
        }
        List<Street> out = new ArrayList<>(arr.size());
        double prevS0 = -1.0;
        for (int i = 0; i < arr.size(); i++) {
            Map<String, Object> obj = arr.get(i);
            double s0 = CorridorJson.requiredDouble(obj, "s0");
            double s1 = CorridorJson.requiredDouble(obj, "s1");
            validateRange("streets[" + i + "]", s0, s1, length, prevS0);
            prevS0 = s0;
            String name = CorridorJson.requiredNonEmptyString(obj, "name");
            out.add(new Street(s0, s1, name));
        }
        return out;
    }

    private static List<LaneSegment> parseLanes(Map<String, Object> root, double length) {
        List<Map<String, Object>> arr = CorridorJson.requiredObjectArray(root, "lanes");
        if (arr.isEmpty()) {
            throw new PackValidationException("EMPTY_ARRAY", "lanes must not be empty");
        }
        List<LaneSegment> out = new ArrayList<>(arr.size());
        double prevS0 = -1.0;
        for (int i = 0; i < arr.size(); i++) {
            Map<String, Object> obj = arr.get(i);
            double s0 = CorridorJson.requiredDouble(obj, "s0");
            double s1 = CorridorJson.requiredDouble(obj, "s1");
            validateRange("lanes[" + i + "]", s0, s1, length, prevS0);
            prevS0 = s0;
            int fwd = CorridorJson.requiredInt(obj, "forward");
            int bwd = CorridorJson.requiredInt(obj, "backward");
            if (fwd < 1 || bwd < 0) {
                throw new PackValidationException("INVALID_LANES", "Invalid forward/backward lane count at lanes[" + i + "]");
            }
            String src = CorridorJson.requiredNonEmptyString(obj, "source");
            out.add(new LaneSegment(s0, s1, fwd, bwd, src));
        }
        return out;
    }

    private static List<Crossing> parseCrossings(Map<String, Object> root, double length) {
        List<Map<String, Object>> arr = CorridorJson.requiredObjectArray(root, "crossings");
        List<Crossing> out = new ArrayList<>(arr.size());
        for (int i = 0; i < arr.size(); i++) {
            Map<String, Object> obj = arr.get(i);
            double s = CorridorJson.requiredDouble(obj, "s");
            if (s < -1e-3 || s > length + 0.05) {
                throw new PackValidationException("INVALID_RANGE", "crossings[" + i + "].s out of range");
            }
            String kind = CorridorJson.optionalString(obj, "kind", "marked");
            boolean signalized = CorridorJson.optionalBoolean(obj, "signalized", false);
            out.add(new Crossing(s, kind, signalized));
        }
        return out;
    }

    private static List<Stop> parseStops(Map<String, Object> root, double length) {
        List<Map<String, Object>> arr = CorridorJson.requiredObjectArray(root, "stops");
        List<Stop> out = new ArrayList<>(arr.size());
        for (int i = 0; i < arr.size(); i++) {
            Map<String, Object> obj = arr.get(i);
            double s = CorridorJson.requiredDouble(obj, "s");
            if (s < -1e-3 || s > length + 0.05) {
                throw new PackValidationException("INVALID_RANGE", "stops[" + i + "].s out of range");
            }
            int side = CorridorJson.requiredInt(obj, "side");
            if (side != -1 && side != 1) {
                throw new PackValidationException("INVALID_STOP", "stops[" + i + "].side must be -1 or 1");
            }
            String kind = CorridorJson.optionalString(obj, "kind", "bus_stop");
            String name = CorridorJson.optionalString(obj, "name", "");
            out.add(new Stop(s, side, kind, name));
        }
        return out;
    }

    private static List<Building> parseBuildings(Map<String, Object> root) {
        List<Map<String, Object>> arr = CorridorJson.requiredObjectArray(root, "buildings");
        List<Building> out = new ArrayList<>(arr.size());
        for (int i = 0; i < arr.size(); i++) {
            Map<String, Object> obj = arr.get(i);
            long id = CorridorJson.requiredLong(obj, "id");
            List<Object> rawRing = CorridorJson.requiredArray(obj, "ring");
            if (rawRing.size() < 3) {
                throw new PackValidationException("INVALID_BUILDING", "buildings[" + i + "].ring needs >= 3 vertices");
            }
            double[] rx = new double[rawRing.size()];
            double[] ry = new double[rawRing.size()];
            for (int r = 0; r < rawRing.size(); r++) {
                double[] pt = CorridorJson.requiredDoubleTuple(rawRing.get(r), 2, "buildings[" + i + "].ring[" + r + "]");
                rx[r] = pt[0];
                ry[r] = pt[1];
            }
            double s = CorridorJson.requiredDouble(obj, "s");
            int side = CorridorJson.requiredInt(obj, "side");
            if (side != -1 && side != 1) {
                throw new PackValidationException("INVALID_BUILDING", "buildings[" + i + "].side must be -1 or 1");
            }
            double offset = CorridorJson.requiredDouble(obj, "offset");
            double w = CorridorJson.requiredDouble(obj, "w");
            double d = CorridorJson.requiredDouble(obj, "d");
            double height = CorridorJson.requiredDouble(obj, "height");
            if (!(height > 0.0)) {
                throw new PackValidationException("INVALID_BUILDING", "buildings[" + i + "].height must be positive");
            }
            String heightSource = CorridorJson.requiredString(obj, "heightSource");
            if (!ALLOWED_HEIGHT_SOURCES.contains(heightSource)) {
                throw new PackValidationException("INVALID_BUILDING", "Invalid heightSource: " + heightSource);
            }
            boolean shops = CorridorJson.optionalBoolean(obj, "shops", false);
            String name = CorridorJson.optionalString(obj, "name", "");
            out.add(new Building(id, rx, ry, s, side, offset, w, d, height, heightSource, shops, name));
        }
        return out;
    }

    private static void validateRange(String label, double s0, double s1, double length, double prevS0) {
        if (s0 < -1e-3 || s1 <= s0 || s1 > length + 0.05) {
            throw new PackValidationException("INVALID_RANGE", label + " range [" + s0 + "," + s1 + "] outside [0," + length + "]");
        }
        if (s0 < prevS0 - 1e-6) {
            throw new PackValidationException("UNSORTED_ARRAY", label + " is not sorted by s0");
        }
    }

    private static boolean isHex64(String s) {
        if (s.length() != 64) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) {
                return false;
            }
        }
        return true;
    }

    private static double angleDiff(double a, double b) {
        return Math.atan2(Math.sin(a - b), Math.cos(a - b));
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static final class PackValidationException extends RuntimeException {
        final String code;

        PackValidationException(String code, String message) {
            super(message);
            this.code = code;
        }
    }

    public String city() {
        return this.city;
    }

    public String chapter() {
        return this.chapter;
    }

    public Source source() {
        return this.source;
    }

    public Origin origin() {
        return this.origin;
    }

    public double length() {
        return this.length;
    }

    public boolean closed() {
        return this.closed;
    }

    public List<Sample> centreline() {
        return this.centreline;
    }

    public List<Span> spans() {
        return this.spans;
    }

    public List<Street> streets() {
        return this.streets;
    }

    public List<LaneSegment> lanes() {
        return this.lanes;
    }

    public List<Crossing> crossings() {
        return this.crossings;
    }

    public List<Stop> stops() {
        return this.stops;
    }

    public List<Building> buildings() {
        return this.buildings;
    }

    public List<ClampRecord> clamps() {
        return this.clamps;
    }

    public Metrics metrics() {
        return this.metrics;
    }

    public NextChapter next() {
        return this.next;
    }

    public String digest() {
        return this.digest;
    }

    public double wrap(double worldS) {
        if (!Double.isFinite(worldS) || !(this.length > 0.0)) {
            return 0.0;
        }
        if (!this.closed) {
            return clamp(worldS, 0.0, this.length);
        }
        double wrapped = worldS % this.length;
        return wrapped < 0.0 ? wrapped + this.length : wrapped;
    }

    public Sample sampleAt(double worldS) {
        double w = wrap(worldS);
        int lo = 0;
        int hi = this.centreline.size() - 1;
        while (lo + 1 < hi) {
            int mid = (lo + hi) >>> 1;
            if (this.centreline.get(mid).s <= w) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        Sample a = this.centreline.get(lo);
        Sample b = this.centreline.get(hi);
        double span = Math.max(1e-6, b.s - a.s);
        double t = clamp((w - a.s) / span, 0.0, 1.0);
        double dHdg = angleDiff(b.heading, a.heading);
        return new Sample(
                w,
                a.x + (b.x - a.x) * t,
                a.y + (b.y - a.y) * t,
                a.heading + dHdg * t,
                a.k + (b.k - a.k) * t,
                a.z + (b.z - a.z) * t
        );
    }

    public double curvatureAt(double worldS) {
        return sampleAt(worldS).k;
    }

    public double headingAt(double worldS) {
        return sampleAt(worldS).heading;
    }

    public double elevationAt(double worldS) {
        return sampleAt(worldS).z;
    }

    public Span spanAt(double worldS) {
        double w = wrap(worldS);
        for (int i = 0; i < this.spans.size(); i++) {
            Span sp = this.spans.get(i);
            if (w >= sp.s0 && (w < sp.s1 || i == this.spans.size() - 1)) {
                return sp;
            }
        }
        return this.spans.get(this.spans.size() - 1);
    }

    public String streetNameAt(double worldS) {
        double w = wrap(worldS);
        for (int i = 0; i < this.streets.size(); i++) {
            Street st = this.streets.get(i);
            if (w >= st.s0 && (w < st.s1 || i == this.streets.size() - 1)) {
                return st.name;
            }
        }
        return this.streets.get(this.streets.size() - 1).name;
    }

    public LaneSegment lanesAt(double worldS) {
        double w = wrap(worldS);
        for (int i = 0; i < this.lanes.size(); i++) {
            LaneSegment ln = this.lanes.get(i);
            if (w >= ln.s0 && (w < ln.s1 || i == this.lanes.size() - 1)) {
                return ln;
            }
        }
        return this.lanes.get(this.lanes.size() - 1);
    }

    public List<Span> spansIn(double startS, double endS) {
        if (endS < startS) {
            return Collections.emptyList();
        }
        List<Span> result = new ArrayList<>();
        for (int i = 0; i < this.spans.size(); i++) {
            Span sp = this.spans.get(i);
            if (sp.s1 >= startS && sp.s0 <= endS) {
                result.add(sp);
            }
        }
        return Collections.unmodifiableList(result);
    }

    public List<Crossing> crossingsIn(double startS, double endS) {
        if (endS < startS) {
            return Collections.emptyList();
        }
        List<Crossing> result = new ArrayList<>();
        for (int i = 0; i < this.crossings.size(); i++) {
            Crossing cr = this.crossings.get(i);
            if (cr.s >= startS && cr.s <= endS) {
                result.add(cr);
            }
        }
        return Collections.unmodifiableList(result);
    }

    public List<Stop> stopsIn(double startS, double endS) {
        if (endS < startS) {
            return Collections.emptyList();
        }
        List<Stop> result = new ArrayList<>();
        for (int i = 0; i < this.stops.size(); i++) {
            Stop st = this.stops.get(i);
            if (st.s >= startS && st.s <= endS) {
                result.add(st);
            }
        }
        return Collections.unmodifiableList(result);
    }

    public List<Building> buildingsIn(double startS, double endS) {
        if (this.buildings.isEmpty() || endS < startS) {
            return Collections.emptyList();
        }
        List<Building> result = new ArrayList<>();
        for (int i = 0; i < this.buildings.size(); i++) {
            Building b = this.buildings.get(i);
            if (b.s >= startS && b.s <= endS) {
                result.add(b);
            }
        }
        return Collections.unmodifiableList(result);
    }
}
