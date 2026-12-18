package verification;

import com.sprocky.longwayhome.core.ChapterPlan;
import com.sprocky.longwayhome.core.CityPack;
import com.sprocky.longwayhome.core.FlagSet;
import com.sprocky.longwayhome.core.JourneySimulation;
import com.sprocky.longwayhome.core.PackChapterPlan;
import com.sprocky.longwayhome.core.PackResult;
import com.sprocky.longwayhome.core.WorldProfile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * PR #6 / G02 verification for shipped way-traced Lagos & NYC Schema v2 chapters,
 * zero procedural leakage into {@link JourneySimulation}, and explicit chapter cuts.
 */
public final class ChapterPlanVerification {
    private static final String[][] CHAPTERS = {
            {"lagos", "ikoyi_lekki_link", "routes/lagos/ikoyi_lekki_link.v2.json", "third_mainland", "true"},
            {"lagos", "third_mainland", "routes/lagos/third_mainland.v2.json", "ikoyi_lekki_link", "true"},
            {"nyc", "fifth_ave_midtown", "routes/nyc/fifth_ave_midtown.v2.json", "brooklyn_bridge_dumbo", "false"},
            {"nyc", "brooklyn_bridge_dumbo", "routes/nyc/brooklyn_bridge_dumbo.v2.json", "fifth_ave_midtown", "true"}
    };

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
        throw new AssertionError("Missing file: " + direct.toAbsolutePath());
    }

    private static String readUtf8(String relative) throws IOException {
        return new String(Files.readAllBytes(resolveFile(relative)), StandardCharsets.UTF_8);
    }

    public static void main(String[] args) throws IOException {
        // 1. Flag default & G00 isolation check
        require(!FlagSet.defaults().isEnabled(FlagSet.ROUTE_SCHEMA_V2),
                "route.schema_v2 must default false in FlagSet");
        JourneySimulation legacySim = new JourneySimulation(WorldProfile.LAGOS);
        require(!legacySim.isPackBacked(), "Default JourneySimulation must stay on LegacyChapterPlan");

        String manifestText = readUtf8("assets/routes/chapters.json");
        require(manifestText.contains("\"schema\": 2") && manifestText.contains("\"ODbL-1.0\""),
                "assets/routes/chapters.json missing schema=2 or ODbL-1.0");

        Map<String, CityPack> loadedPacks = new LinkedHashMap<>();
        for (String[] spec : CHAPTERS) {
            String city = spec[0];
            String chapter = spec[1];
            String assetRel = spec[2];
            String expectedNext = spec[3];
            boolean expectBridge = Boolean.parseBoolean(spec[4]);

            PackResult res = CityPack.load(readUtf8("assets/" + assetRel));
            require(res != null && res.isLoaded(),
                    "Shipped chapter " + assetRel + " rejected: " + (res == null ? "null" : res.reason()));
            CityPack pack = res.pack();
            require(city.equals(pack.city()), "City mismatch on " + assetRel);
            require(chapter.equals(pack.chapter()), "Chapter mismatch on " + assetRel);
            require("ODbL-1.0".equals(pack.source().licence), "ODbL-1.0 licence missing on " + assetRel);
            require(pack.metrics().maxSeamGapM <= 0.5, "Seam gap > 0.5m on " + assetRel);
            require(pack.metrics().maxCentrelineErrorM <= 0.25, "Centreline error > 0.25m on " + assetRel);
            require(!pack.streets().isEmpty(), "Missing streets on " + assetRel);
            require(pack.next() != null && expectedNext.equals(pack.next().chapter)
                    && "cut".equals(pack.next().transition), "Next chapter cut mismatch on " + assetRel);
            require(manifestText.contains("\"" + pack.digest() + "\"")
                    && manifestText.contains("\"" + assetRel + "\""),
                    "chapters.json out of sync with digest/path of " + assetRel);

            boolean hasBridge = false;
            for (CityPack.Span sp : pack.spans()) {
                if (sp.isBridge()) {
                    hasBridge = true;
                    break;
                }
            }
            require(!expectBridge || hasBridge, "Expected real bridge span in " + assetRel);
            loadedPacks.put(city + "/" + chapter, pack);
        }

        // 2. Drive each v2 chapter end-to-end inside JourneySimulation with zero procedural leakage
        for (String[] spec : CHAPTERS) {
            String key = spec[0] + "/" + spec[1];
            CityPack pack = loadedPacks.get(key);
            CityPack nextPack = loadedPacks.get(spec[0] + "/" + spec[3]);
            WorldProfile profile = WorldProfile.byId(spec[0]);

            JourneySimulation sim = new JourneySimulation(profile);
            PackChapterPlan plan = new PackChapterPlan(pack);
            sim.setChapterPlan(plan);
            require(sim.isPackBacked(), key + ": sim.isPackBacked() must be true");

            // Check every chunk exposed by PackChapterPlan for zero procedural leakage
            ChapterPlan.PlannedChunk pc = plan.firstChunk();
            JourneySimulation.Terrain prevT = null;
            int chunkCount = 0;
            while (pc != null) {
                chunkCount++;
                JourneySimulation.Chunk c = pc.chunk;
                require(Double.isNaN(sim.streetFrom(c)), key + ": procedural streetFrom leaked on chunk " + c.id);
                require(sim.venue(c) == 0, key + ": procedural venue leaked on chunk " + c.id);
                if (c.terrain == JourneySimulation.Terrain.BRIDGE || c.terrain == JourneySimulation.Terrain.TUNNEL) {
                    require(!sim.eventEligible(c), key + ": structure chunk marked road event-eligible: " + c.id);
                }
                double fs = sim.fareSpot(c);
                if (Double.isFinite(fs)) {
                    boolean foundStop = false;
                    for (CityPack.Stop st : pack.stops()) {
                        if (Math.abs(st.s - fs) < 1e-6) {
                            foundStop = true;
                            break;
                        }
                    }
                    require(foundStop, key + ": procedural fareSpot leaked at s=" + fs);
                }
                ChapterPlan.PlannedChunk nxt = plan.following(pc, prevT);
                prevT = pc.terrain();
                pc = nxt;
            }
            require(chunkCount >= 1, key + ": chapter has no chunks");

            // Drive simulation from start all the way to explicit chapter cut
            int steps = 0;
            while (!sim.isChapterComplete() && steps < 4000) {
                sim.advance(0.5, false, 60);
                String st = sim.status();
                require(st != null && !st.isEmpty(), key + ": empty status");
                steps++;
            }
            require(sim.isChapterComplete(),
                    key + ": failed to reach chapter end after " + steps + " steps (pos=" + sim.position() + "/" + pack.length() + ")");
            require(sim.nextChapter() != null && spec[3].equals(sim.nextChapter().chapter),
                    key + ": unexpected nextChapter");

            // Execute explicit chapter cut and drive 20 steps cleanly in next chapter
            sim.setChapterPlan(new PackChapterPlan(nextPack));
            require(sim.position() < 25.0, key + ": position did not reset cleanly on chapter cut");
            for (int k = 0; k < 20; k++) {
                sim.advance(0.5, false, 60);
            }
            require(sim.position() > 15.0, key + ": simulation stalled after cutting to " + nextPack.chapter());
            System.out.println("  [OK] " + key + " (" + String.format("%.1fm", pack.length())
                    + ", chunks=" + chunkCount + ", completed in " + (steps * 0.5) + "s -> cut to " + nextPack.chapter() + ")");
        }

        System.out.println("PASS ChapterPlanVerification (PR #6 / G02): 4 Lagos & NYC v2 chapters, zero procedural leakage, and chapter cuts verified.");
    }
}
