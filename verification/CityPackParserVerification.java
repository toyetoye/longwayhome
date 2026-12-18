package verification;

import com.sprocky.longwayhome.core.MapCorridor;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * G01 verification suite for {@link MapCorridor} / {@code CorridorJson}.
 * Also supports {@code --dump <path>} for cross-checking against the independent Python oracle.
 */
public final class CityPackParserVerification {
    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void requireNear(double actual, double expected, double tol, String label) {
        double diff = Math.abs(actual - expected);
        if (!Double.isFinite(actual) || diff > tol) {
            throw new AssertionError(label + ": expected " + expected + " +/- " + tol + ", got " + actual + " (diff=" + diff + ")");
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

    private static String escapeDumpField(String s) {
        return s.replace("\\", "\\\\")
                .replace("|", "\\p")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }

    private static void dumpFile(Path file) throws IOException {
        String json = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        MapCorridor c = MapCorridor.parseStrict(json);
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        out.println("HEADER|" + escapeDumpField(c.city()) + "|" + c.totalLength() + "|" + c.closed()
                + "|" + c.sampleCount() + "|" + c.buildingCount());
        for (MapCorridor.Sample s : c.samples()) {
            out.println("S|" + s.s + "|" + s.k + "|" + s.bridge + "|" + escapeDumpField(s.street));
        }
        for (MapCorridor.Building b : c.buildings()) {
            out.println("B|" + b.s + "|" + b.side + "|" + b.offset + "|" + b.w + "|" + b.d
                    + "|" + b.floors + "|" + b.shops + "|" + escapeDumpField(b.name));
        }
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 2 && "--dump".equals(args[0])) {
            dumpFile(Paths.get(args[1]));
            return;
        }

        // 1. Valid exponent, Unicode, nested-key isolation, and closing interpolation tests
        MapCorridor testMap = MapCorridor.parseStrict(readUtf8("verification/fixtures/corridors/valid_exponents_unicode.json"));
        require("lagos_test".equals(testMap.city()), "Nested city key hijacked top-level city: " + testMap.city());
        requireNear(testMap.totalLength(), 100.0, 1e-12, "Nested totalLength isolation");
        require(testMap.closed(), "Default closed flag should be true");
        require(testMap.sampleCount() == 4, "Expected 4 samples");
        require(testMap.buildingCount() == 1, "Expected 1 building");

        requireNear(testMap.samples().get(0).k, -6.6e-05, 1e-12, "Negative exponent sample[0].k");
        requireNear(testMap.samples().get(1).k, 1e-05, 1e-12, "Positive/small exponent sample[1].k");
        requireNear(testMap.samples().get(2).s, 32.0, 1e-12, "Upper-case exponent E+01 sample[2].s");

        String expectedStreet0 = "\u1ECCb\u00E1f\u1EB9\u0301mi \"Test\" Way";
        require(expectedStreet0.equals(testMap.samples().get(0).street),
                "Unicode/quote unescape mismatch: got '" + testMap.samples().get(0).street + "'");
        String expectedBldName = "\u1ECC\u1E63un \"Plaza\"";
        require(expectedBldName.equals(testMap.buildings().get(0).name),
                "Building Unicode/quote unescape mismatch: got '" + testMap.buildings().get(0).name + "'");

        // Exact curvatureAt exponent & zero-seam-fade verification
        requireNear(testMap.curvatureAt(20.0), 0.00001, 1e-12, "curvatureAt(20.0) without seam fade");
        // Closing segment [80..100] interpolates halfway between k=0.0002 and k=-6.6e-05
        double expectedMidClosing = (0.0002 + (-6.6e-05)) * 0.5;
        requireNear(testMap.curvatureAt(90.0), expectedMidClosing, 1e-12, "Closing-segment curvatureAt(90.0)");
        require("Closing Approach".equals(testMap.streetNameAt(90.0)), "streetNameAt(90.0) should return Closing Approach");
        require("Closing Approach".equals(testMap.streetNameAt(80.0)), "streetNameAt(80.0) should return Closing Approach");

        // 2. Open chapter endpoint behavior (no wrap-around)
        MapCorridor openMap = MapCorridor.parseStrict(readUtf8("verification/fixtures/corridors/open_chapter.json"));
        require(!openMap.closed(), "open_chapter must have closed() == false");
        requireNear(openMap.curvatureAt(-10.0), 0.001, 1e-12, "Open chapter start clamp");
        requireNear(openMap.curvatureAt(150.0), 0.004, 1e-12, "Open chapter end clamp");
        require("Start Ave".equals(openMap.streetNameAt(-5.0)), "Open chapter start street");
        require("End Ave".equals(openMap.streetNameAt(140.0)), "Open chapter end street");

        // 3. Invalid fixture negative controls (must throw in parseStrict and return null in parse)
        String[] invalidFixtures = {
            "verification/fixtures/corridors/invalid_truncated_exp.json",
            "verification/fixtures/corridors/invalid_suffix_num.json",
            "verification/fixtures/corridors/invalid_missing_s.json",
            "verification/fixtures/corridors/invalid_unicode.json"
        };
        for (String rel : invalidFixtures) {
            String bad = readUtf8(rel);
            require(MapCorridor.parse(bad) == null, "parse() should return null on " + rel);
            boolean threw = false;
            try {
                MapCorridor.parseStrict(bad);
            } catch (IllegalArgumentException expected) {
                threw = true;
            }
            require(threw, "parseStrict() should reject " + rel);
        }
        require(MapCorridor.parse(null) == null && MapCorridor.parse("") == null && MapCorridor.parse("{bad") == null,
                "Null/empty/malformed inputs must safely return null in parse()");

        // 4. Shipped city routes (prove Fifth Ave exponent bug is eliminated)
        MapCorridor lagos = MapCorridor.parseStrict(readUtf8("assets/routes/lagos_corridor.json"));
        MapCorridor nyc = MapCorridor.parseStrict(readUtf8("assets/routes/nyc_corridor.json"));
        require("lagos".equals(lagos.city()) && lagos.sampleCount() == 523, "Lagos route check");
        require("nyc".equals(nyc.city()) && nyc.sampleCount() == 332, "NYC route check");
        requireNear(nyc.curvatureAt(20.0), 1e-05, 1e-12, "NYC s=20.0 exponent curvature");
        require(Math.abs(nyc.curvatureAt(20.0)) < 1e-3, "NYC s=20.0 must not clamp to 0.01");

        System.out.println("PASS CityPackParserVerification (G01): exponents, Unicode \\u, nested-key isolation, closing interp, open endpoints, 4 invalid fixtures, and Lagos/NYC routes verified.");
    }
}
