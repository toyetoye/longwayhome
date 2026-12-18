package com.sprocky.longwayhome.core;

import java.util.Collections;
import java.util.List;

/**
 * Route/chapter abstraction decoupling simulation chunk generation and world
 * features from either legacy procedural synthesis ({@link LegacyChapterPlan})
 * or Schema v2 city packs ({@link PackChapterPlan}).
 */
public interface ChapterPlan {
    final class PlannedChunk {
        public final JourneySimulation.Chunk chunk;
        public final JourneyDirector.State directorState;
        public final boolean chapterEnd;

        public PlannedChunk(JourneySimulation.Chunk chunk, JourneyDirector.State directorState, boolean chapterEnd) {
            this.chunk = chunk;
            this.directorState = directorState;
            this.chapterEnd = chapterEnd;
        }

        public int id() {
            return this.chunk.id;
        }

        public double start() {
            return this.chunk.start;
        }

        public double length() {
            return this.chunk.length;
        }

        public double end() {
            return this.chunk.end();
        }

        public JourneySimulation.Terrain terrain() {
            return this.chunk.terrain;
        }

        public long seed() {
            return this.chunk.seed;
        }

        public JourneyDirector.Region region() {
            return this.chunk.region;
        }
    }

    final class Lookahead {
        public final List<PlannedChunk> chunks;
        public final List<CityPack.Span> spans;
        public final List<CityPack.Crossing> crossings;
        public final List<CityPack.Stop> stops;
        public final boolean approachingChapterEnd;
        public final CityPack.NextChapter nextChapter;

        public Lookahead(
                List<PlannedChunk> chunks,
                List<CityPack.Span> spans,
                List<CityPack.Crossing> crossings,
                List<CityPack.Stop> stops,
                boolean approachingChapterEnd,
                CityPack.NextChapter nextChapter
        ) {
            this.chunks = Collections.unmodifiableList(chunks);
            this.spans = Collections.unmodifiableList(spans);
            this.crossings = Collections.unmodifiableList(crossings);
            this.stops = Collections.unmodifiableList(stops);
            this.approachingChapterEnd = approachingChapterEnd;
            this.nextChapter = nextChapter;
        }
    }

    String cityId();

    String chapterId();

    boolean isPackBacked();

    PlannedChunk firstChunk();

    /**
     * Returns the next sequential chunk after {@code previous}, or {@code null} when
     * an open chapter reaches its end.
     */
    PlannedChunk following(PlannedChunk previous, JourneySimulation.Terrain last2);

    List<CityPack.Span> spansIn(double startS, double endS);

    CityPack.Span spanAt(double s);

    List<CityPack.Crossing> crossingsIn(double startS, double endS);

    List<CityPack.Stop> stopsIn(double startS, double endS);

    double streetFrom(JourneySimulation.Chunk chunk);

    int venue(JourneySimulation.Chunk chunk);

    double fareSpot(JourneySimulation.Chunk chunk);

    boolean eventEligible(JourneySimulation.Chunk chunk);

    double curvatureAt(JourneySimulation.Chunk chunk, double s);

    double elevationAt(JourneySimulation.Chunk chunk, double s);

    String streetNameAt(double s);

    Lookahead lookahead(double fromS, double distance);

    CityPack.NextChapter nextChapter();
}
