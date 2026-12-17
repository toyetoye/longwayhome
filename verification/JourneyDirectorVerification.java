package verification;

import com.sprocky.longwayhome.core.JourneyDirector;
import com.sprocky.longwayhome.core.JourneySimulation;
import com.sprocky.longwayhome.core.WorldProfile;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Route behavior and compatibility checks, including fixtures captured from 0.2.2. */
final class JourneyDirectorVerification {
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    private static String signature(JourneySimulation.Chunk c) {
        return c.id + ":" + c.start + ":" + c.length + ":" + c.terrain + ":" + c.seed + ":"
                + (c.station() == null ? -1.0 : c.station().position);
    }
    private static boolean connected(JourneyDirector.Region from, JourneyDirector.Region to) {
        if (from == to) return true;
        switch (from) {
            case TOWN: return to == JourneyDirector.Region.SUBURB;
            case SUBURB: return to == JourneyDirector.Region.TOWN || to == JourneyDirector.Region.COUNTRY;
            case COUNTRY: return to != JourneyDirector.Region.TOWN;
            case RIVERSIDE: return to == JourneyDirector.Region.COUNTRY || to == JourneyDirector.Region.WOODLAND;
            case HILLS: return to == JourneyDirector.Region.COUNTRY || to == JourneyDirector.Region.WOODLAND;
            default: return to == JourneyDirector.Region.COUNTRY || to == JourneyDirector.Region.RIVERSIDE || to == JourneyDirector.Region.HILLS;
        }
    }
    private static String trafficFields(String json) {
        int start = json.indexOf("\"trafficVersion\""), junctions = json.indexOf("\"trafficJunctions\"");
        return json.substring(start, json.indexOf(']', junctions) + 1);
    }

    static void logicalRoute() {
        JourneySimulation a = new JourneySimulation(), b = new JourneySimulation();
        String before = a.toJson();
        List<JourneySimulation.Chunk> road = a.chunksNear(0, 120000);
        require(road.size() > 500, "Long-route fixture is too short");
        require(before.equals(a.toJson()), "Route lookahead changed live state");
        require(a.activeChunkCount() < 30, "Distant lookahead retained its full route in the active cache");
        EnumSet<JourneyDirector.Region> seen = EnumSet.noneOf(JourneyDirector.Region.class);
        Set<Integer> runLengths = new HashSet<>();
        Set<String> triples = new HashSet<>();
        List<JourneyDirector.Region> regions = new ArrayList<>();
        int run = 0, bridges = 0, tunnels = 0;
        JourneyDirector.Region previousRegion = null;
        for (int i = 0; i < road.size(); i++) {
            JourneySimulation.Chunk c = road.get(i);
            require(c.id == i && c.length >= 146 && c.length <= 233, "Invalid directed chunk identity or length");
            seen.add(c.region);
            if (c.region != previousRegion) {
                if (run > 0) {
                    require(run >= 2 || regions.size() == 1, "A regular district ended after only one chunk");
                    runLengths.add(run);
                }
                regions.add(c.region); run = 0;
            }
            run++;
            if (i > 0) {
                JourneySimulation.Chunk prior = road.get(i - 1);
                require(prior.end() == c.start, "A route join has a gap or overlap");
                require(connected(prior.region, c.region), "Illogical region jump: " + prior.region + " to " + c.region);
            }
            if (c.terrain == JourneySimulation.Terrain.TOWN)
                require(c.region == JourneyDirector.Region.TOWN, "Town traffic lights escaped a settlement");
            if (c.terrain == JourneySimulation.Terrain.BRIDGE || c.terrain == JourneySimulation.Terrain.TUNNEL) {
                JourneyDirector.Region context = c.terrain == JourneySimulation.Terrain.BRIDGE
                        ? JourneyDirector.Region.RIVERSIDE : JourneyDirector.Region.HILLS;
                if (c.terrain == JourneySimulation.Terrain.BRIDGE) bridges++; else tunnels++;
                require(c.region == context && i > 0 && road.get(i - 1).region == context,
                        "Structure lacks its geographic approach");
                require(road.get(i - 1).terrain == JourneySimulation.Terrain.COUNTRY, "Structure has no land approach");
                if (i + 1 < road.size()) require(road.get(i + 1).region == context
                        && road.get(i + 1).terrain == JourneySimulation.Terrain.COUNTRY, "Structure has no matching land exit");
            }
            if (i % 17 == 0) {
                JourneySimulation.Chunk other = b.chunkAt(c.start + .01);
                require(signature(c).equals(signature(other)) && c.region == other.region, "Seeded history changed with lookahead order");
            }
            previousRegion = c.region;
        }
        for (int i = 2; i < regions.size(); i++) triples.add(regions.get(i - 2) + ":" + regions.get(i - 1) + ":" + regions.get(i));
        require(seen.size() == JourneyDirector.Region.values().length, "Long route omitted a region");
        require(bridges > 5 && tunnels > 5, "Long route did not exercise both geographic structures");
        require(runLengths.size() >= 4 && runLengths.stream().allMatch(length -> length <= 5), "Regional dwell is fixed or unbounded");
        require(triples.size() > 12, "Region choices reduce to a short repeating sequence");
        require(b.activeChunkCount() < 30, "Historical replay grew the active cache");
        WorldProfile base = WorldProfile.RIVERSIDE;
        JourneySimulation different = new JourneySimulation(new WorldProfile("alternate", "Alternate", base.seed + 193,
                base.grassColor, base.roadColor, base.roofColor, base.wallColor));
        List<JourneySimulation.Chunk> otherRoad = different.chunksNear(0, 12000);
        int changes = 0;
        for (int i = 1; i < Math.min(road.size(), otherRoad.size()); i++)
            if (road.get(i).region != otherRoad.get(i).region || road.get(i).length != otherRoad.get(i).length) changes++;
        require(changes > 20, "Changing the world seed did not change route planning");
    }

    static void continuousDensities() {
        JourneySimulation world = new JourneySimulation();
        int transitions = 0;
        for (JourneySimulation.Chunk c : world.chunksNear(0, 30000)) {
            if (c.id == 0) continue;
            double boundary = c.start;
            for (boolean settlement : new boolean[] {true, false}) {
                double left = settlement ? world.settlementAt(boundary - 36) : world.woodlandAt(boundary - 36);
                double right = settlement ? world.settlementAt(boundary + 36) : world.woodlandAt(boundary + 36);
                double middle = settlement ? world.settlementAt(boundary) : world.woodlandAt(boundary);
                double justBefore = settlement ? world.settlementAt(boundary - .001) : world.woodlandAt(boundary - .001);
                double justAfter = settlement ? world.settlementAt(boundary + .001) : world.woodlandAt(boundary + .001);
                require(Math.abs(middle - (left + right) * .5) < 1e-9, "Density did not blend across both sides of a boundary");
                require(Math.abs(justAfter - justBefore) < .0001, "Density jumps at a chunk join");
                require(left >= 0 && right >= 0 && left <= 1 && right <= 1, "Density escaped its normalized bounds");
                if (Math.abs(left - right) > .05) transitions++;
            }
        }
        require(transitions > 20, "Density test did not exercise enough regional changes");
    }

    static void migrateOldCheckpoint() {
        JourneySimulation migrated = new JourneySimulation();
        require(migrated.restore(LEGACY_V2), "0.2.2 checkpoint was rejected");
        require(migrated.position() == 621.7058034110138 && migrated.time() == 85.30000000001395, "Migration moved the existing journey");
        require(migrated.directorFrontier() >= migrated.position() + 2400, "Migration changes scenery inside existing lookahead");
        require(trafficFields(LEGACY_V2).equals(trafficFields(migrated.toJson())), "Migration replaced existing traffic identities or schedules");
        for (String expected : LEGACY_ROUTE.split("\n")) {
            String[] fields = expected.split(":");
            double start = Double.parseDouble(fields[1]);
            if (start >= migrated.directorFrontier()) break;
            require(expected.equals(signature(migrated.chunkAt(start + .01))), "Legacy route or station changed before the frontier: " + expected);
        }
        JourneySimulation.Chunk before = migrated.chunkAt(migrated.directorFrontier() - .01);
        JourneySimulation.Chunk after = migrated.chunkAt(migrated.directorFrontier() + .01);
        require(after.start == migrated.directorFrontier() && connected(before.region, after.region), "Migration boundary is disconnected");
        String saved = migrated.toJson();
        JourneySimulation restored = new JourneySimulation();
        require(restored.restore(saved) && saved.equals(restored.toJson()), "Migrated v3 checkpoint did not roundtrip");
        for (int i = 0; i < 1500 && migrated.position() <= migrated.directorFrontier() + 200; i++) {
            migrated.advance(.5, false, 50); restored.advance(.5, false, 50);
        }
        require(migrated.position() > migrated.directorFrontier() + 200, "Journey never crossed the migration frontier");
        require(migrated.toJson().equals(restored.toJson()), "Continuation diverged while entering the new director");
        JourneySimulation recreated = new JourneySimulation();
        require(recreated.restore(migrated.toJson()) && recreated.toJson().equals(migrated.toJson()), "Past-frontier checkpoint did not restore");
        require(recreated.directorFrontier() == restored.directorFrontier(), "Recreation moved the migration frontier");
        require(signature(recreated.chunkAt(605.01)).equals(LEGACY_ROUTE.split("\n")[3]), "Remembered legacy street changed after travelling onward");
        require(recreated.activeChunkCount() < 40, "Migration retained the whole route in memory");

        JourneySimulation parked = new JourneySimulation();
        require(parked.restore(LEGACY_PARKED_V2), "Parked 0.2.2 checkpoint was rejected");
        require(parked.service() == JourneySimulation.Service.REFUELLING && parked.position() == 113.9885708452534 && parked.station() == 114,
                "Migration abandoned the existing forecourt");
        require(trafficFields(LEGACY_PARKED_V2).equals(trafficFields(parked.toJson())), "Parked migration replaced traffic");
        require(parked.stationsNear(100, 100).stream().anyMatch(station -> station.position == 114), "Saved forecourt disappeared");
        parked.advance(1, true, 70);
        require(parked.position() == 113.9885708452534 && parked.service() == JourneySimulation.Service.REFUELLING, "Charging after migration moved the parked car");
    }

    static void restoreDirector() {
        JourneySimulation original = new JourneySimulation();
        for (int i = 0; i < 2000; i++) original.advance(.1, false, 50);
        String saved = original.toJson();
        JourneySimulation restored = new JourneySimulation();
        require(restored.restore(saved) && saved.equals(restored.toJson()), "New director checkpoint did not roundtrip");
        for (double at : new double[] {20, 100, 2400, 7777, 30000, 99999}) {
            JourneySimulation.Chunk a = original.chunkAt(at), b = restored.chunkAt(at);
            require(signature(a).equals(signature(b)) && a.region == b.region, "Restored director changed a remembered or future street");
        }
        require(saved.equals(original.toJson()), "Inspecting past/future roads consumed planning state");
        for (int i = 0; i < 100; i++) { original.advance(.1, false, 50); restored.advance(.1, false, 50); }
        require(original.toJson().equals(restored.toJson()), "Live world diverged after director recreation");
        String before = restored.toJson();
        require(!restored.restore(before.replace("\"directorVersion\":1", "\"directorVersion\":999")), "Unknown route generator version was silently reinterpreted");
        require(before.equals(restored.toJson()), "Rejected route version mutated the active journey");
    }

    // Captured using the unmodified 0.2.2 simulation, not synthesized by this generator.
    private static final String LEGACY_V2 = "{\"version\":2,\"seed\":927341,\"position\":621.7058034110138,\"speed\":8.0,\"time\":85.30000000001395,\"lateral\":2.6,\"station\":-1.0,\"startPosition\":0.0,\"startLateral\":2.6,\"zoom\":1.0000000000000089,\"service\":0,\"charging\":0,\"committed\":-1,\"legacyStation\":-1.0,\"trafficVersion\":1,\"trafficNextId\":19,\"trafficNextRoad\":96.3570255140137,\"trafficLastSync\":84.96666666668035,\"trafficVehicles\":[{\"vId\":6,\"vKind\":1,\"vChunk\":0,\"vModel\":0,\"vCruise\":6.5,\"vX\":-13.361239113523853,\"vZ\":59.4,\"vSpeed\":0.0,\"vDistance\":306.63876088647356,\"vCommitted\":-1},{"
            + "\"vId\":8,\"vKind\":2,\"vChunk\":0,\"vModel\":2,\"vCruise\":6.5,\"vX\":13.361239113523853,\"vZ\":64.6,\"vSpeed\":0.0,\"vDistance\":306.63876088647356,\"vCommitted\":-1},{"
            + "\"vId\":9,\"vKind\":1,\"vChunk\":3,\"vModel\":0,\"vCruise\":6.5,\"vX\":46.708333333353124,\"vZ\":664.4,\"vSpeed\":6.5,\"vDistance\":366.70833333335935,\"vCommitted\":3},{"
            + "\"vId\":10,\"vKind\":2,\"vChunk\":3,\"vModel\":1,\"vCruise\":6.5,\"vX\":-46.708333333353124,\"vZ\":669.6,\"vSpeed\":6.5,\"vDistance\":366.70833333335935,\"vCommitted\":3},{"
            + "\"vId\":11,\"vKind\":0,\"vChunk\":-1,\"vModel\":1,\"vCruise\":8.22865332891669,\"vX\":-2.6,\"vZ\":317.03735473195707,\"vSpeed\":8.22865332891669,\"vDistance\":407.06844867888645,\"vCommitted\":3},{"
            + "\"vId\":12,\"vKind\":0,\"vChunk\":-1,\"vModel\":2,\"vCruise\":8.900244959128104,\"vX\":-2.6,\"vZ\":663.7301739038987,\"vSpeed\":8.102500000000028,\"vDistance\":190.44229617372162,\"vCommitted\":-1},{"
            + "\"vId\":13,\"vKind\":1,\"vChunk\":3,\"vModel\":1,\"vCruise\":6.5,\"vX\":-104.57916666664268,\"vZ\":664.4,\"vSpeed\":6.5,\"vDistance\":215.42083333333818,\"vCommitted\":-1},{"
            + "\"vId\":14,\"vKind\":1,\"vChunk\":0,\"vModel\":2,\"vCruise\":6.5,\"vX\":-137.0249999999744,\"vZ\":59.4,\"vSpeed\":6.5,\"vDistance\":182.9750000000003,\"vCommitted\":-1},{"
            + "\"vId\":15,\"vKind\":2,\"vChunk\":3,\"vModel\":0,\"vCruise\":6.5,\"vX\":142.4958333333085,\"vZ\":669.6,\"vSpeed\":6.5,\"vDistance\":177.5041666666662,\"vCommitted\":-1},{"
            + "\"vId\":16,\"vKind\":2,\"vChunk\":0,\"vModel\":1,\"vCruise\":6.5,\"vX\":178.2458333333135,\"vZ\":64.6,\"vSpeed\":6.5,\"vDistance\":141.7541666666612,\"vCommitted\":-1},{"
            + "\"vId\":17,\"vKind\":0,\"vChunk\":-1,\"vModel\":1,\"vCruise\":8.159132893072652,\"vX\":-2.6,\"vZ\":822.4245332334752,\"vSpeed\":8.159132893072652,\"vDistance\":151.14793684417694,\"vCommitted\":-1},{"
            + "\"vId\":18,\"vKind\":0,\"vChunk\":-1,\"vModel\":2,\"vCruise\":8.383850169504836,\"vX\":-2.6,\"vZ\":1061.9714169589724,\"vSpeed\":8.383850169504836,\"vDistance\":30.601053118692615,\"vCommitted\":-1}],\"trafficJunctions\":[{\"jId\":0,\"jZ\":0.0,\"jEast\":93.20153393025187,\"jWest\":104.1717955839191},{"
            + "\"jId\":3,\"jZ\":605.0,\"jEast\":90.95119824008586,\"jWest\":97.5961521774991}]}";
    private static final String LEGACY_PARKED_V2 = "{\"version\":2,\"seed\":927341,\"position\":113.9885708452534,\"speed\":0.0,\"time\":49.999999999997804,\"lateral\":15.5,\"station\":114.0,\"startPosition\":72.03913674428476,\"startLateral\":2.6,\"zoom\":1.229999999999991,\"service\":3,\"charging\":1,\"committed\":-1,\"legacyStation\":-1.0,\"trafficVersion\":1,\"trafficNextId\":11,\"trafficNextRoad\":63.73783914979353,\"trafficLastSync\":49.73333333333115,\"trafficVehicles\":[{\"vId\":1,\"vKind\":0,\"vChunk\":-1,\"vModel\":0,\"vCruise\":8.215930047169314,\"vX\":-2.6,\"vZ\":-221.77229233277455,\"vSpeed\":8.215930047169314,\"vDistance\":364.7722923328144,\"vCommitted\":-1},{"
            + "\"vId\":2,\"vKind\":0,\"vChunk\":-1,\"vModel\":1,\"vCruise\":8.838341307235188,\"vX\":-2.6,\"vZ\":4.576948356210469,\"vSpeed\":8.838341307235188,\"vDistance\":323.4230516437906,\"vCommitted\":-1},{"
            + "\"vId\":3,\"vKind\":1,\"vChunk\":0,\"vModel\":0,\"vCruise\":6.5,\"vX\":279.9356112987672,\"vZ\":59.4,\"vSpeed\":6.5,\"vDistance\":324.9356112987732,\"vCommitted\":0},{"
            + "\"vId\":4,\"vKind\":2,\"vChunk\":0,\"vModel\":1,\"vCruise\":6.5,\"vX\":-93.57922803143641,\"vZ\":64.6,\"vSpeed\":6.5,\"vDistance\":171.57922803144086,\"vCommitted\":0},{"
            + "\"vId\":5,\"vKind\":0,\"vChunk\":-1,\"vModel\":1,\"vCruise\":9.42074243781019,\"vX\":-2.6,\"vZ\":152.88944816924857,\"vSpeed\":9.42074243781019,\"vDistance\":395.74968857502665,\"vCommitted\":-1},{"
            + "\"vId\":6,\"vKind\":1,\"vChunk\":0,\"vModel\":0,\"vCruise\":6.5,\"vX\":-131.770833333307,\"vZ\":59.4,\"vSpeed\":6.5,\"vDistance\":188.2291666666677,\"vCommitted\":-1},{"
            + "\"vId\":7,\"vKind\":0,\"vChunk\":-1,\"vModel\":0,\"vCruise\":8.422153881119945,\"vX\":-2.6,\"vZ\":351.8718434307359,\"vSpeed\":8.422153881119945,\"vDistance\":242.2772933135469,\"vCommitted\":-1},{"
            + "\"vId\":8,\"vKind\":2,\"vChunk\":0,\"vModel\":2,\"vCruise\":6.5,\"vX\":161.77916666664453,\"vZ\":64.6,\"vSpeed\":6.5,\"vDistance\":158.22083333333018,\"vCommitted\":-1},{"
            + "\"vId\":9,\"vKind\":0,\"vChunk\":-1,\"vModel\":2,\"vCruise\":8.723364502841132,\"vX\":-2.6,\"vZ\":488.29942730018,\"vSpeed\":8.723364502841132,\"vDistance\":125.68914354509945,\"vCommitted\":-1},{"
            + "\"vId\":10,\"vKind\":0,\"vChunk\":-1,\"vModel\":0,\"vCruise\":9.120632759046769,\"vX\":-2.6,\"vZ\":611.1763757445492,\"vSpeed\":9.120632759046769,\"vDistance\":2.812195100706087,\"vCommitted\":-1}],\"trafficJunctions\":[{\"jId\":0,\"jZ\":0.0,\"jEast\":57.15544207027865,\"jWest\":63.49381403810043}]}";
    private static final String LEGACY_ROUTE = "0:0.0:174.0:TOWN:927341:114.0\n"
            + "1:174.0:221.0:COUNTRY:927444:297.76\n"
            + "2:395.0:210.0:BRIDGE:927547:-1.0\n"
            + "3:605.0:182.0:TOWN:927650:719.0\n"
            + "4:787.0:165.0:COUNTRY:927753:879.4\n"
            + "5:952.0:212.0:TUNNEL:927856:-1.0\n"
            + "6:1164.0:152.0:TOWN:927959:1278.0\n"
            + "7:1316.0:211.0:BRIDGE:928062:-1.0\n"
            + "8:1527.0:211.0:COUNTRY:928165:1645.16\n"
            + "9:1738.0:190.0:TUNNEL:928268:-1.0\n"
            + "10:1928.0:140.0:TOWN:928371:2042.0\n"
            + "11:2068.0:172.0:COUNTRY:928474:2164.32\n"
            + "12:2240.0:151.0:BRIDGE:928577:-1.0\n"
            + "13:2391.0:192.0:TOWN:928680:2505.0\n"
            + "14:2583.0:183.0:TUNNEL:928783:-1.0\n"
            + "15:2766.0:181.0:COUNTRY:928886:2867.36\n"
            + "16:2947.0:163.0:TOWN:928989:3061.0\n"
            + "17:3110.0:171.0:BRIDGE:929092:-1.0\n"
            + "18:3281.0:200.0:COUNTRY:929195:3393.0\n"
            + "19:3481.0:185.0:TUNNEL:929298:-1.0\n"
            + "20:3666.0:172.0:TOWN:929401:3780.0\n"
            + "21:3838.0:169.0:COUNTRY:929504:3932.64\n"
            + "22:4007.0:189.0:BRIDGE:929607:-1.0\n"
            + "23:4196.0:174.0:TOWN:929710:4310.0\n"
            + "24:4370.0:166.0:TUNNEL:929813:-1.0\n"
            + "25:4536.0:204.0:COUNTRY:929916:4650.24\n"
            + "26:4740.0:150.0:TOWN:930019:4854.0\n"
            + "27:4890.0:175.0:TUNNEL:930122:-1.0\n"
            + "28:5065.0:211.0:COUNTRY:930225:5183.16\n"
            + "29:5276.0:168.0:BRIDGE:930328:-1.0\n"
            + "30:5444.0:156.0:TOWN:930431:5558.0\n"
            + "31:5600.0:207.0:COUNTRY:930534:5715.92\n"
            + "32:5807.0:151.0:BRIDGE:930637:-1.0\n"
            + "33:5958.0:207.0:TOWN:930740:6072.0";
}
