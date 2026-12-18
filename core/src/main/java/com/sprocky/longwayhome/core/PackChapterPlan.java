package com.sprocky.longwayhome.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Pure-JDK Schema v2 {@link ChapterPlan} backed exclusively by a verified {@link CityPack}.
 * Enforces zero leakage from legacy procedural {@code EXPRESSWAY_ROUTE}, {@code streetFrom},
 * {@code venue}, {@code EVENT_HOSTS}, or synthetic {@code fareSpot}.
 */
public final class PackChapterPlan implements ChapterPlan {
    private static final double MAX_CHUNK_LENGTH_M = 220.0;
    private static final double TARGET_SUBCHUNK_LENGTH_M = 180.0;

    public static final class BoundarySample {
        public final double s;
        public final double curvature;
        public final double elevation;
        public final double slope;
        public final double deckHalfWidth;
        public final boolean inBounds;

        public BoundarySample(
                double s,
                double curvature,
                double elevation,
                double slope,
                double deckHalfWidth,
                boolean inBounds
        ) {
            this.s = s;
            this.curvature = curvature;
            this.elevation = elevation;
            this.slope = slope;
            this.deckHalfWidth = deckHalfWidth;
            this.inBounds = inBounds;
        }
    }

    private final CityPack pack;
    private final List<PlannedChunk> baseChunks;
    private final List<CityPack.Span> chunkSpans;
    private final BendTable.ElevationProfile elevationProfile;
    private BendTable bendTable;

    public PackChapterPlan(CityPack pack) {
        this.pack = Objects.requireNonNull(pack, "CityPack required");
        this.elevationProfile = BendTable.ElevationProfile.fromPack(pack);
        List<PlannedChunk> builtChunks = new ArrayList<>();
        List<CityPack.Span> builtSpans = new ArrayList<>();
        long baseSeed = stableSeed(pack.city(), pack.chapter());

        List<CityPack.Span> spans = pack.spans();
        int nextId = 0;
        for (int i = 0; i < spans.size(); i++) {
            CityPack.Span sp = spans.get(i);
            double spanLen = sp.s1 - sp.s0;
            int parts = spanLen > MAX_CHUNK_LENGTH_M ? Math.max(2, (int) Math.ceil(spanLen / TARGET_SUBCHUNK_LENGTH_M)) : 1;
            for (int p = 0; p < parts; p++) {
                double cStart = sp.s0 + (spanLen * p) / parts;
                double cEnd = (p == parts - 1) ? sp.s1 : sp.s0 + (spanLen * (p + 1)) / parts;
                double cLen = Math.max(1e-3, cEnd - cStart);

                boolean urban = sp.isRoad()
                        && (!pack.crossingsIn(cStart, cEnd).isEmpty() || !pack.buildingsIn(cStart, cEnd).isEmpty());
                JourneySimulation.Terrain terrain = sp.toTerrain(urban);
                JourneyDirector.Region region = terrain == JourneySimulation.Terrain.BRIDGE
                        ? JourneyDirector.Region.RIVERSIDE
                        : (terrain == JourneySimulation.Terrain.TUNNEL
                        ? JourneyDirector.Region.HILLS
                        : (urban ? JourneyDirector.Region.TOWN : JourneyDirector.Region.COUNTRY));
                long chunkSeed = baseSeed + (nextId * 103L);
                JourneySimulation.Chunk chunk = new JourneySimulation.Chunk(
                        nextId, cStart, cLen, terrain, chunkSeed, region, null
                );
                boolean isLastInChapter = (i == spans.size() - 1) && (p == parts - 1) && !pack.closed();
                builtChunks.add(new PlannedChunk(chunk, null, isLastInChapter));
                builtSpans.add(sp);
                nextId++;
            }
        }
        this.baseChunks = Collections.unmodifiableList(builtChunks);
        this.chunkSpans = Collections.unmodifiableList(builtSpans);
    }

    public CityPack pack() {
        return this.pack;
    }

    @Override
    public String cityId() {
        return this.pack.city();
    }

    @Override
    public String chapterId() {
        return this.pack.chapter();
    }

    @Override
    public boolean isPackBacked() {
        return true;
    }

    @Override
    public PlannedChunk firstChunk() {
        return this.baseChunks.get(0);
    }

    @Override
    public PlannedChunk following(PlannedChunk previous, JourneySimulation.Terrain last2) {
        if (previous == null) {
            return firstChunk();
        }
        int nextId = previous.id() + 1;
        int n = this.baseChunks.size();
        if (!this.pack.closed()) {
            if (nextId >= n) {
                return null;
            }
            return this.baseChunks.get(nextId);
        }
        int lap = Math.floorDiv(nextId, n);
        int idx = Math.floorMod(nextId, n);
        PlannedChunk template = this.baseChunks.get(idx);
        double offsetStart = template.start() + lap * this.pack.length();
        JourneySimulation.Chunk wrapped = new JourneySimulation.Chunk(
                nextId,
                offsetStart,
                template.length(),
                template.terrain(),
                template.seed() + (lap * 997L),
                template.region(),
                null
        );
        return new PlannedChunk(wrapped, null, false);
    }

    @Override
    public List<CityPack.Span> spansIn(double startS, double endS) {
        return this.pack.spansIn(startS, endS);
    }

    @Override
    public CityPack.Span spanAt(double s) {
        return this.pack.spanAt(s);
    }

    @Override
    public List<CityPack.Crossing> crossingsIn(double startS, double endS) {
        return this.pack.crossingsIn(startS, endS);
    }

    @Override
    public List<CityPack.Stop> stopsIn(double startS, double endS) {
        return this.pack.stopsIn(startS, endS);
    }

    @Override
    public double streetFrom(JourneySimulation.Chunk chunk) {
        return Double.NaN;
    }

    @Override
    public int venue(JourneySimulation.Chunk chunk) {
        return 0;
    }

    @Override
    public double fareSpot(JourneySimulation.Chunk chunk) {
        if (chunk == null) {
            return Double.NaN;
        }
        List<CityPack.Stop> stops = this.pack.stopsIn(chunk.start, chunk.end());
        return stops.isEmpty() ? Double.NaN : stops.get(0).s;
    }

    @Override
    public boolean eventEligible(JourneySimulation.Chunk chunk) {
        if (chunk == null || chunk.length < 40.0) {
            return false;
        }
        CityPack.Span sp = spanForChunk(chunk);
        return sp.isRoad();
    }

    public BendTable.ElevationProfile elevationProfile() {
        return this.elevationProfile;
    }

    public BendTable bendTable() {
        if (this.bendTable == null) {
            this.bendTable = BendTable.forPack(this.pack);
        }
        return this.bendTable;
    }

    @Override
    public double curvatureAt(JourneySimulation.Chunk chunk, double s) {
        if (!this.pack.closed() && (s < 0.0 || s > this.pack.length())) {
            return 0.0;
        }
        return this.pack.curvatureAt(s);
    }

    @Override
    public double elevationAt(JourneySimulation.Chunk chunk, double s) {
        return this.elevationProfile.elevationAt(s);
    }

    public double elevationAt(double s) {
        return this.elevationProfile.elevationAt(s);
    }

    public double slopeAt(double s) {
        return this.elevationProfile.slopeAt(s);
    }

    public double deckHalfWidthAt(double s) {
        return this.elevationProfile.deckHalfWidthAt(s);
    }

    public float bakeVertexY(double worldS, float localY) {
        return this.elevationProfile.bakeVertexY(worldS, localY);
    }

    public void bakeVertexElevations(double[] worldS, float[] yInOut) {
        this.elevationProfile.bakeVertexElevations(worldS, yInOut);
    }

    public BoundarySample sample(double s) {
        boolean inBounds = this.pack.closed() || (s >= 0.0 && s <= this.pack.length());
        double k = inBounds ? this.pack.curvatureAt(s) : 0.0;
        double elev = this.elevationProfile.elevationAt(s);
        double slope = inBounds ? this.elevationProfile.slopeAt(s) : 0.0;
        double deck = this.elevationProfile.deckHalfWidthAt(s);
        return new BoundarySample(s, k, elev, slope, deck, inBounds);
    }

    @Override
    public String streetNameAt(double s) {
        return this.pack.streetNameAt(s);
    }

    @Override
    public Lookahead lookahead(double fromS, double distance) {
        double start = Math.max(0.0, fromS);
        double end = Math.max(start, fromS + Math.max(0.0, distance));
        double clampedEnd = this.pack.closed() ? end : Math.min(this.pack.length(), end);

        List<PlannedChunk> matching = new ArrayList<>();
        PlannedChunk cur = firstChunk();
        while (cur != null && cur.start() <= end) {
            if (cur.end() >= start) {
                matching.add(cur);
            }
            cur = following(cur, cur.terrain());
        }

        boolean approachingEnd = !this.pack.closed() && end >= this.pack.length();
        return new Lookahead(
                matching,
                this.pack.spansIn(start, clampedEnd),
                this.pack.crossingsIn(start, clampedEnd),
                this.pack.stopsIn(start, clampedEnd),
                approachingEnd,
                this.pack.next()
        );
    }

    @Override
    public CityPack.NextChapter nextChapter() {
        return this.pack.next();
    }

    private CityPack.Span spanForChunk(JourneySimulation.Chunk chunk) {
        int idx = Math.floorMod(chunk.id, this.chunkSpans.size());
        return this.chunkSpans.get(idx);
    }

    private static long stableSeed(String city, String chapter) {
        long h = 1125899906842597L;
        for (int i = 0; i < city.length(); i++) {
            h = 31L * h + city.charAt(i);
        }
        h = 31L * h + '/';
        for (int i = 0; i < chapter.length(); i++) {
            h = 31L * h + chapter.charAt(i);
        }
        return h == 0L ? 1L : Math.abs(h);
    }
}
