package verification;

import com.sprocky.longwayhome.core.ChapterPlan;
import com.sprocky.longwayhome.core.CityPack;
import com.sprocky.longwayhome.core.JourneySimulation;
import com.sprocky.longwayhome.core.LegacyChapterPlan;
import com.sprocky.longwayhome.core.MapCorridor;
import com.sprocky.longwayhome.core.PackChapterPlan;
import com.sprocky.longwayhome.core.PackResult;
import com.sprocky.longwayhome.core.WorldProfile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * G02 pure-JDK verification for {@link CityPack}, {@link PackResult}, {@link ChapterPlan},
 * {@link LegacyChapterPlan}, and {@link PackChapterPlan}.
 */
public final class CityPackVerification {
    private static final String GOLDEN_V2 =
            "verification/fixtures/corridors/connected_bake_fixture/expected_connected.v2.json";
    private static final String EXPECTED_GOLDEN_DIGEST =
            "96d948ca5a50db19e117e3be602a8339a4ecda3ec5cb17703f4d2475e567553c";

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void requireNear(double actual, double expected, double tol, String label) {
        double diff = Math.abs(actual - expected);
        if (!Double.isFinite(actual) || diff > tol) {
            throw new AssertionError(
                    label + ": expected " + expected + " +/- " + tol + ", got " + actual + " (diff=" + diff + ")"
            );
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
        throw new AssertionError("Missing test file: " + direct.toAbsolutePath());
    }

    private static String readUtf8(String relative) throws IOException {
        return new String(Files.readAllBytes(resolveFile(relative)), StandardCharsets.UTF_8);
    }

    private static void requireRejected(String label, String json, String expectedCode) {
        PackResult res = CityPack.load(json);
        require(res != null, label + ": CityPack.load returned null (must return PackResult)");
        require(res.isRejected(), label + ": expected Rejected(" + expectedCode + "), got Loaded");
        require(expectedCode.equals(res.code()), label + ": expected code " + expectedCode + ", got " + res.code() + " (" + res.reason() + ")");
        try {
            res.pack();
            throw new AssertionError(label + ": Rejected.pack() must throw IllegalStateException");
        } catch (IllegalStateException expected) {
            // Expected
        }
    }

    public static void main(String[] args) throws IOException {
        String goldenJson = readUtf8(GOLDEN_V2);

        // 1. Valid Schema v2 golden load & Java/Python canonical digest parity
        PackResult goldenRes = CityPack.load(goldenJson);
        require(goldenRes != null && goldenRes.isLoaded(), "Golden v2 pack must load cleanly: " + (goldenRes == null ? "null" : goldenRes.reason()));
        CityPack pack = goldenRes.pack();
        require("lagos".equals(pack.city()), "Expected city=lagos");
        require("fixture_connected".equals(pack.chapter()), "Expected chapter=fixture_connected");
        require(EXPECTED_GOLDEN_DIGEST.equals(pack.digest()), "Java/Python SHA-256 digest parity failed: " + pack.digest());
        requireNear(pack.length(), 223.822, 1e-3, "pack.length");
        require(!pack.closed(), "Golden fixture chapter should be open");
        require(pack.spans().size() == 3, "Expected 3 spans, got " + pack.spans().size());
        require(pack.streets().size() == 3, "Expected 3 streets, got " + pack.streets().size());
        require(pack.lanes().size() == 3, "Expected 3 lane segments, got " + pack.lanes().size());
        require(pack.crossings().size() == 1, "Expected 1 crossing, got " + pack.crossings().size());
        require(pack.stops().size() == 1, "Expected 1 stop, got " + pack.stops().size());
        require(pack.buildings().size() == 3, "Expected 3 buildings, got " + pack.buildings().size());
        require(pack.clamps().size() == 1, "Expected 1 clamp record, got " + pack.clamps().size());
        require("building:2003".equals(pack.clamps().get(0).feature), "Unexpected clamped feature");
        requireNear(pack.clamps().get(0).from, 250.0, 1e-3, "clamp from");
        requireNear(pack.clamps().get(0).to, 120.0, 1e-3, "clamp to");
        require(pack.metrics().clampCount == 1, "Expected metrics.clampCount=1");
        require(pack.metrics().maxCentrelineErrorM <= 0.25, "Centreline error exceeded");
        require(pack.metrics().maxSeamGapM <= 0.5, "Seam gap exceeded");
        require("Lekki Link Span".equals(pack.streetNameAt(130.0)), "Expected bridge street name at s=130");
        requireNear(pack.spanAt(130.0).deckZ, 6.5, 1e-3, "Bridge span.deckZ at s=130");
        requireNear(pack.elevationAt(164.15), 6.5, 1e-3, "Bridge crest elevation at s=164.15");
        require(pack.elevationAt(130.0) > 2.0 && pack.elevationAt(130.0) < 4.0, "Bridge ramp interpolation at s=130");
        require(pack.lanesAt(130.0).forward == 4 && pack.lanesAt(130.0).backward == 0, "Bridge oneway lane count mismatch");

        // MapCorridor projection bridge
        MapCorridor bridged = MapCorridor.fromCityPack(pack);
        requireNear(bridged.totalLength(), pack.length(), 1e-6, "MapCorridor bridge totalLength");
        require(bridged.sampleCount() == pack.centreline().size(), "MapCorridor bridge sampleCount");
        require(bridged.buildingCount() == pack.buildings().size(), "MapCorridor bridge buildingCount");
        require(!bridged.closed(), "MapCorridor bridge closed flag");
        require("Lekki Link Span".equals(bridged.streetNameAt(130.0)), "MapCorridor bridge streetNameAt");

        // 2. PackResult.Rejected loud negative controls (never null)
        requireRejected("null_json", null, "INVALID_JSON");
        requireRejected("empty_json", "   ", "INVALID_JSON");
        requireRejected("malformed_json", "{bad", "INVALID_JSON");
        requireRejected("truncated_exp", readUtf8("verification/fixtures/corridors/invalid_truncated_exp.json"), "INVALID_JSON");
        requireRejected("invalid_unicode", readUtf8("verification/fixtures/corridors/invalid_unicode.json"), "INVALID_JSON");
        requireRejected("legacy_lagos_v1", readUtf8("assets/routes/lagos_corridor.json"), "GEOGRAPHY_UNVERIFIABLE");
        requireRejected("legacy_nyc_v1", readUtf8("assets/routes/nyc_corridor.json"), "GEOGRAPHY_UNVERIFIABLE");
        requireRejected("disconnected_seam_v2", readUtf8("verification/fixtures/corridors/disconnected/disconnected_seam.v2.json"), "DISCONNECTED_SEAM");

        // Digest mutation & array reordering controls
        String mutatedHeight = goldenJson.replace("\"height\":18.5", "\"height\":19.5");
        require(!mutatedHeight.equals(goldenJson), "Mutation target missing in golden JSON");
        requireRejected("mutated_height_digest", mutatedHeight, "DIGEST_MISMATCH");

        int bStart = goldenJson.indexOf("\"buildings\":[{");
        int b1End = goldenJson.indexOf("},{", bStart);
        int b2End = goldenJson.indexOf("},{", b1End + 3);
        require(bStart > 0 && b1End > bStart && b2End > b1End, "Failed to slice first two buildings");
        String firstB = goldenJson.substring(bStart + "\"buildings\":[".length(), b1End + 1);
        String secondB = goldenJson.substring(b1End + 2, b2End + 1);
        String reordered = goldenJson.substring(0, bStart + "\"buildings\":[".length())
                + secondB + "," + firstB + goldenJson.substring(b2End + 1);
        requireRejected("reordered_buildings_digest", reordered, "DIGEST_MISMATCH");

        // Missing next on open chapter, bad licence, metric bound exceeded
        String noNext = goldenJson.replace(",\"next\":{\"chapter\":\"fixture_next\",\"transition\":\"cut\"}", "");
        require(!noNext.equals(goldenJson), "Missing next target");
        requireRejected("missing_next", noNext, "INVALID_NEXT");

        String badLicence = goldenJson.replace("\"ODbL-1.0\"", "\"MIT\"");
        requireRejected("bad_licence", badLicence, "INVALID_SOURCE");

        String badMetric = goldenJson.replace("\"maxCentrelineErrorM\":0.0", "\"maxCentrelineErrorM\":0.3");
        requireRejected("bad_metric_bound", badMetric, "METRIC_BOUND");

        // 3. PackChapterPlan contract & zero procedural leakage
        PackChapterPlan packPlan = new PackChapterPlan(pack);
        require(packPlan.isPackBacked(), "PackChapterPlan must report isPackBacked=true");
        List<ChapterPlan.PlannedChunk> walked = new ArrayList<>();
        ChapterPlan.PlannedChunk cur = packPlan.firstChunk();
        JourneySimulation.Terrain prevT = null;
        while (cur != null) {
            walked.add(cur);
            ChapterPlan.PlannedChunk nxt = packPlan.following(cur, prevT);
            prevT = cur.terrain();
            cur = nxt;
        }
        require(walked.size() == 3, "Expected 3 chunks across 3 spans, got " + walked.size());
        require(walked.get(0).terrain() == JourneySimulation.Terrain.TOWN, "Chunk 0 expected TOWN");
        require(walked.get(1).terrain() == JourneySimulation.Terrain.BRIDGE, "Chunk 1 expected BRIDGE");
        require(walked.get(2).terrain() == JourneySimulation.Terrain.TOWN, "Chunk 2 expected TOWN");
        require(!walked.get(0).chapterEnd && !walked.get(1).chapterEnd && walked.get(2).chapterEnd,
                "Only final chunk in open chapter may mark chapterEnd=true");

        for (ChapterPlan.PlannedChunk pc : walked) {
            require(Double.isNaN(packPlan.streetFrom(pc.chunk)), "Zero procedural leakage: streetFrom must be NaN");
            require(packPlan.venue(pc.chunk) == 0, "Zero procedural leakage: venue must be 0");
        }
        require(packPlan.eventEligible(walked.get(0).chunk), "Chunk 0 road >40m should be event-eligible");
        require(!packPlan.eventEligible(walked.get(1).chunk), "Bridge chunk must not be road event-eligible");
        require(packPlan.eventEligible(walked.get(2).chunk), "Chunk 2 road >40m should be event-eligible");
        requireNear(packPlan.fareSpot(walked.get(0).chunk), pack.stops().get(0).s, 1e-6, "fareSpot matches OSM stop");
        require(Double.isNaN(packPlan.fareSpot(walked.get(1).chunk)), "Bridge chunk has no stop -> fareSpot NaN");
        require(Double.isNaN(packPlan.fareSpot(walked.get(2).chunk)), "Chunk 2 has no stop -> fareSpot NaN");

        ChapterPlan.Lookahead la = packPlan.lookahead(150.0, 120.0);
        require(la.approachingChapterEnd, "Lookahead past pack length must signal approachingChapterEnd");
        require(la.nextChapter != null && "fixture_next".equals(la.nextChapter.chapter), "Lookahead must expose nextChapter");
        require(la.chunks.size() == 2, "Expected 2 chunks in [150, 270]");

        // 4. LegacyChapterPlan exact parity with JourneySimulation
        verifyLegacyParity(WorldProfile.LAGOS);
        verifyLegacyParity(WorldProfile.RIVERSIDE);

        System.out.println("PASS CityPackVerification (G02): Schema v2 load, Java/Python SHA-256 parity ("
                + EXPECTED_GOLDEN_DIGEST.substring(0, 12) + "), 13 negative controls, PackChapterPlan zero-leakage, "
                + "and LegacyChapterPlan parity verified.");
    }

    private static void verifyLegacyParity(WorldProfile profile) {
        JourneySimulation sim = new JourneySimulation(profile);
        LegacyChapterPlan plan = new LegacyChapterPlan(profile, null);
        require(!plan.isPackBacked(), "LegacyChapterPlan.isPackBacked must be false");

        ChapterPlan.PlannedChunk planned = plan.firstChunk();
        JourneySimulation.Terrain last2 = null;
        for (int i = 0; i < 25; i++) {
            JourneySimulation.Chunk simChunk = sim.chunkAt(planned.start() + 1.0);
            require(planned.id() == simChunk.id, profile.id + " id mismatch at " + i);
            requireNear(planned.start(), simChunk.start, 1e-9, profile.id + " start mismatch at " + i);
            requireNear(planned.length(), simChunk.length, 1e-9, profile.id + " length mismatch at " + i);
            require(planned.terrain() == simChunk.terrain, profile.id + " terrain mismatch at " + i);
            require(planned.seed() == simChunk.seed, profile.id + " seed mismatch at " + i);
            require(planned.region() == simChunk.region, profile.id + " region mismatch at " + i);
            require(plan.venue(planned.chunk) == sim.venue(simChunk), profile.id + " venue mismatch at " + i);

            double ps = plan.streetFrom(planned.chunk);
            double ss = sim.streetFrom(simChunk);
            require((Double.isNaN(ps) && Double.isNaN(ss)) || Math.abs(ps - ss) < 1e-9,
                    profile.id + " streetFrom mismatch at " + i);

            double pf = plan.fareSpot(planned.chunk);
            double sf = sim.fareSpot(simChunk);
            require((Double.isNaN(pf) && Double.isNaN(sf)) || Math.abs(pf - sf) < 1e-9,
                    profile.id + " fareSpot mismatch at " + i);

            ChapterPlan.PlannedChunk next = plan.following(planned, last2);
            last2 = planned.terrain();
            planned = next;
        }
    }
}
