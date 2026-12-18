package verification;

import com.sprocky.longwayhome.core.BendTable;
import com.sprocky.longwayhome.core.CityPack;
import com.sprocky.longwayhome.core.JourneySimulation;
import com.sprocky.longwayhome.core.PackChapterPlan;
import com.sprocky.longwayhome.core.PackResult;
import com.sprocky.longwayhome.core.RoadBend;
import com.sprocky.longwayhome.core.WorldProfile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * G05 verification for pre-integrated {@link BendTable}, {@link RoadBend}
 * legacy {@code u_journeyRamp.w} reset, and Schema v2 multi-span elevation profiles.
 */
public final class RoadBendVerification {
    private static final double REF_STEP_M = 0.02;
    private static final double MAX_POS_ERR_M = 0.001; // 1 mm
    private static final double MAX_HDG_ERR_DEG = 0.05;

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void requireNear(double actual, double expected, double tol, String label) {
        double diff = Math.abs(actual - expected);
        if (!Double.isFinite(actual) || diff > tol) {
            throw new AssertionError(
                    String.format(Locale.US, "%s: expected %.6f +/- %.6f, got %.6f (diff=%.6f)",
                            label, expected, tol, actual, diff)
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

    private static CityPack loadPackAsset(String relative) throws IOException {
        PackResult res = CityPack.load(readUtf8(relative));
        require(res != null && res.isLoaded(), "Failed to load pack " + relative + ": "
                + (res == null ? "null" : res.code() + " " + res.reason()));
        return res.pack();
    }

    private static void advanceTo(JourneySimulation sim, double targetPos) {
        sim.setFares(false);
        int guard = 0;
        while (sim.position() < targetPos && guard++ < 15000) {
            sim.advance(0.1, false, 80);
        }
        require(sim.position() >= targetPos,
                String.format(Locale.US, "Simulation failed to reach %.1fm (stopped at %.1fm)", targetPos, sim.position()));
    }

    /**
     * Synthesizes a valid Schema v2 CityPack from clean parameters by discovering
     * the exact canonical SHA-256 computed inside CityPack.load().
     */
    private static CityPack buildSyntheticPack(
            String chapter,
            double length,
            boolean closed,
            double[][] centrelineRows,
            String spansJson,
            String lanesJson,
            String nextJson
    ) {
        StringBuilder cl = new StringBuilder("[");
        for (int i = 0; i < centrelineRows.length; i++) {
            if (i > 0) {
                cl.append(',');
            }
            double[] r = centrelineRows[i];
            cl.append(String.format(Locale.US, "[%.6f,%.6f,%.6f,%.6f,%.6f,%.6f]",
                    r[0], r[1], r[2], r[3], r[4], r[5]));
        }
        cl.append(']');
        String shaZero = "0000000000000000000000000000000000000000000000000000000000000000";
        String nextPart = nextJson == null ? "" : (",\"next\":" + nextJson);
        String template = String.format(Locale.US,
                "{\"schema\":2,\"city\":\"lagos\",\"chapter\":\"%s\","
                        + "\"source\":{\"provider\":\"OpenStreetMap\",\"extractSha256\":\"%s\",\"timestamp\":\"2026-12-18T12:00:00Z\",\"licence\":\"ODbL-1.0\"},"
                        + "\"origin\":{\"lat\":6.45,\"lon\":3.44},\"length\":%.3f,\"closed\":%s,"
                        + "\"centreline\":%s,\"spans\":%s,"
                        + "\"streets\":[{\"s0\":0.0,\"s1\":%.3f,\"name\":\"Synthetic Road\"}],"
                        + "\"lanes\":%s,\"crossings\":[],\"stops\":[],\"buildings\":[],\"clamps\":[],"
                        + "\"metrics\":{\"maxSeamGapM\":0.0,\"maxCentrelineErrorM\":0.0,\"clampCount\":0,\"sampleCount\":%d}%s,"
                        + "\"digest\":\"%s\"}",
                chapter, shaZero, length, closed ? "true" : "false", cl, spansJson,
                length, lanesJson, centrelineRows.length, nextPart, shaZero
        );
        PackResult probe = CityPack.load(template);
        require(probe.isRejected() && "DIGEST_MISMATCH".equals(probe.code()),
                "Unexpected probe result for synthetic pack: " + probe.code() + " " + probe.reason());
        String marker = "expected=";
        int idx = probe.reason().indexOf(marker);
        require(idx >= 0 && probe.reason().length() >= idx + marker.length() + 64,
                "Could not extract expected canonical digest: " + probe.reason());
        String digest = probe.reason().substring(idx + marker.length(), idx + marker.length() + 64);
        String validJson = template.replace("\"digest\":\"" + shaZero + "\"", "\"digest\":\"" + digest + "\"");
        PackResult loaded = CityPack.load(validJson);
        require(loaded.isLoaded(), "Synthetic pack rejected after digest stamp: " + loaded.code() + " " + loaded.reason());
        return loaded.pack();
    }

    private static final class RefTrajectory {
        final double stepM;
        final int count;
        final double[] xs;
        final double[] zs;
        final double[] hs;

        RefTrajectory(double maxS, double stepM, BendTable.CurvatureSource source) {
            this.stepM = stepM;
            this.count = (int) Math.ceil(maxS / stepM) + 1;
            this.xs = new double[this.count];
            this.zs = new double[this.count];
            this.hs = new double[this.count];

            double x = 0.0;
            double z = 0.0;
            double h = 0.0;
            double k0 = source.curvatureAt(0.0);
            for (int i = 0; i < this.count - 1; i++) {
                double s0 = i * stepM;
                double sm = s0 + 0.5 * stepM;
                double s1 = s0 + stepM;
                double km = source.curvatureAt(sm);
                double k1 = source.curvatureAt(s1);

                double dx1 = Math.sin(h);
                double dz1 = Math.cos(h);
                double h2 = h + 0.5 * stepM * k0;
                double dx2 = Math.sin(h2);
                double dz2 = Math.cos(h2);
                double h3 = h + 0.5 * stepM * km;
                double dx3 = Math.sin(h3);
                double dz3 = Math.cos(h3);
                double h4 = h + stepM * km;
                double dx4 = Math.sin(h4);
                double dz4 = Math.cos(h4);

                x += (stepM / 6.0) * (dx1 + 2.0 * dx2 + 2.0 * dx3 + dx4);
                z += (stepM / 6.0) * (dz1 + 2.0 * dz2 + 2.0 * dz3 + dz4);
                h += (stepM / 6.0) * (k0 + 4.0 * km + k1);
                k0 = k1;

                this.xs[i + 1] = x;
                this.zs[i + 1] = z;
                this.hs[i + 1] = h;
            }
        }

        void sample(double s, double[] out3) {
            double clamped = Math.max(0.0, Math.min((this.count - 1) * this.stepM, s));
            double rel = clamped / this.stepM;
            int idx = Math.min(this.count - 2, Math.max(0, (int) Math.floor(rel)));
            double frac = rel - idx;
            out3[0] = this.xs[idx] + (this.xs[idx + 1] - this.xs[idx]) * frac;
            out3[1] = this.zs[idx] + (this.zs[idx + 1] - this.zs[idx]) * frac;
            out3[2] = this.hs[idx] + (this.hs[idx + 1] - this.hs[idx]) * frac;
        }
    }

    private static double check10kDifferential(
            String label,
            double maxS,
            int sampleCount,
            BendTable.CurvatureSource refSource,
            BendTable table
    ) {
        RefTrajectory ref = new RefTrajectory(maxS, REF_STEP_M, refSource);
        double[] got = new double[4];
        double[] exp = new double[3];
        double maxPosErr = 0.0;
        double maxHdgErrDeg = 0.0;

        for (int i = 0; i < sampleCount; i++) {
            double s = (sampleCount <= 1) ? 0.0 : (maxS * i) / (sampleCount - 1);
            table.sampleAt(s, got);
            ref.sample(s, exp);
            double errPos = Math.hypot(got[0] - exp[0], got[1] - exp[1]);
            double errDeg = Math.abs(Math.toDegrees(got[2] - exp[2]));
            if (errPos > maxPosErr) {
                maxPosErr = errPos;
            }
            if (errDeg > maxHdgErrDeg) {
                maxHdgErrDeg = errDeg;
            }
        }
        require(maxPosErr <= MAX_POS_ERR_M,
                String.format(Locale.US, "%s position error %.6fm > %.6fm", label, maxPosErr, MAX_POS_ERR_M));
        require(maxHdgErrDeg <= MAX_HDG_ERR_DEG,
                String.format(Locale.US, "%s heading error %.6fdeg > %.6fdeg", label, maxHdgErrDeg, MAX_HDG_ERR_DEG));
        return maxPosErr;
    }

    private static void verify10kDifferentialAndKnots() throws IOException {
        CityPack ikoyi = loadPackAsset("assets/routes/lagos/ikoyi_lekki_link.v2.json");
        PackChapterPlan ikoyiPlan = new PackChapterPlan(ikoyi);
        BendTable ikoyiTable = ikoyiPlan.bendTable();

        CityPack brooklyn = loadPackAsset("assets/routes/nyc/brooklyn_bridge_dumbo.v2.json");
        PackChapterPlan brooklynPlan = new PackChapterPlan(brooklyn);
        BendTable brooklynTable = brooklynPlan.bendTable();

        JourneySimulation lagosProc = new JourneySimulation(WorldProfile.LAGOS);
        List<JourneySimulation.Chunk> procChunks = new ArrayList<>();
        procChunks.addAll(lagosProc.chunksNear(0.0, 2200.0));
        advanceTo(lagosProc, 1200.0);
        for (JourneySimulation.Chunk c : lagosProc.chunksNear(1200.0, 2200.0)) {
            if (procChunks.isEmpty() || c.id > procChunks.get(procChunks.size() - 1).id) {
                procChunks.add(c);
            }
        }
        BendTable procTable = new BendTable();
        BendTable.CurvatureSource procSource = s -> {
            if (s < 0.0) {
                return 0.0;
            }
            for (int i = 0; i < procChunks.size(); i++) {
                JourneySimulation.Chunk c = procChunks.get(i);
                if (s >= c.start && s <= c.end()) {
                    return lagosProc.curvature(c, s);
                }
            }
            return lagosProc.curvature(s);
        };
        procTable.rebuild(0.0, 3200.0, BendTable.DEFAULT_STEP_M, false, 0.0, 3200.0, procSource);

        // 4,000 + 3,000 + 3,000 = 10,000 points across all 3 trajectories
        double errIkoyi = check10kDifferential("ikoyi_lekki_link", ikoyi.length(), 4000,
                s -> ikoyiPlan.curvatureAt(null, s), ikoyiTable);
        double errBrooklyn = check10kDifferential("brooklyn_bridge", brooklyn.length(), 3000,
                s -> brooklynPlan.curvatureAt(null, s), brooklynTable);
        double errProc = check10kDifferential("lagos_procedural", 3000.0, 3000, procSource, procTable);

        // Verify RoadBend knots filled via BendTable match reference SE(2) local transform on procedural expressway curves
        RoadBend bend = new RoadBend();
        bend.set(lagosProc, 0.0F);
        RefTrajectory ref = new RefTrajectory(2200.0, REF_STEP_M, procSource);
        double[] heroRef = new double[3];
        double[] knotRef = new double[3];
        ref.sample(lagosProc.position(), heroRef);
        double sn0 = Math.sin(heroRef[2]);
        double cs0 = Math.cos(heroRef[2]);
        for (int k = 0; k < RoadBend.KNOTS; k++) {
            double ws = lagosProc.position() + bend.first + k * RoadBend.SPACING;
            if (ws < 0.0 || ws > 2100.0) {
                continue;
            }
            ref.sample(ws, knotRef);
            double dx = knotRef[0] - heroRef[0];
            double dz = knotRef[1] - heroRef[1];
            double expLocalX = dx * cs0 - dz * sn0;
            double expLocalZ = dx * sn0 + dz * cs0;
            double expLocalH = knotRef[2] - heroRef[2];
            int idx = k * 4;
            double posDiff = Math.hypot(bend.knots[idx] - expLocalX, bend.knots[idx + 1] - expLocalZ);
            double hdgDiffDeg = Math.abs(Math.toDegrees(bend.knots[idx + 2] - expLocalH));
            require(posDiff <= 0.0025, "RoadBend knot " + k + " local pos diff too large: " + posDiff);
            require(hdgDiffDeg <= MAX_HDG_ERR_DEG, "RoadBend knot " + k + " hdg diff too large: " + hdgDiffDeg);
        }

        // Verify RoadBend.applyCoords matches hero origin
        float[] v = new float[]{0.0F, 0.0F, 0.0F};
        bend.applyCoords(v);
        require(Math.hypot(v[0], v[2]) < 1e-4F,
                "Hero local origin must map to (0, 0), got (" + v[0] + ", " + v[2] + ")");

        System.out.printf(Locale.US,
                "[PASS] Check 1: 10k differential RK4 parity (ikoyi=%.4fmm, brooklyn=%.4fmm, procedural=%.4fmm <= 1.0mm / 0.05deg)%n",
                errIkoyi * 1000.0, errBrooklyn * 1000.0, errProc * 1000.0);
    }

    private static void verifyOpenChapterBoundaries() throws IOException {
        CityPack ikoyi = loadPackAsset("assets/routes/lagos/ikoyi_lekki_link.v2.json");
        PackChapterPlan plan = new PackChapterPlan(ikoyi);

        // Synthetic open chapter with non-zero curvature right up to an elevated final span
        CityPack syn = buildSyntheticPack(
                "open_end_test",
                200.0,
                false,
                new double[][]{
                        {0.0, 0.0, 0.0, 0.0, 0.0, 0.0},
                        {100.0, 0.0, 100.0, 0.0, 0.0, 0.0},
                        {200.0, 5.0, 199.5, 0.1, 0.02, 5.0}
                },
                "[{\"s0\":0.0,\"s1\":100.0,\"kind\":\"road\",\"deckZ\":0.0},"
                        + "{\"s0\":100.0,\"s1\":200.0,\"kind\":\"bridge\",\"deckZ\":5.0}]",
                "[{\"s0\":0.0,\"s1\":200.0,\"forward\":2,\"backward\":2,\"source\":\"osm_tag\"}]",
                "{\"chapter\":\"next_open\",\"transition\":\"cut\"}"
        );
        PackChapterPlan synPlan = new PackChapterPlan(syn);
        PackChapterPlan.BoundarySample pre = synPlan.sample(-10.0);
        PackChapterPlan.BoundarySample mid = synPlan.sample(150.0);
        PackChapterPlan.BoundarySample post = synPlan.sample(240.0);

        require(!pre.inBounds && pre.curvature == 0.0 && pre.slope == 0.0, "Pre-start open bound must be out-of-bounds straight");
        requireNear(pre.elevation, 0.0, 1e-6, "Pre-start elevation clamps to start span deckZ");
        require(mid.inBounds && mid.curvature > 0.0, "Mid-chapter must report inBounds curvature");
        requireNear(mid.elevation, 5.0, 1e-6, "Mid bridge elevation crest");
        require(!post.inBounds && post.curvature == 0.0 && post.slope == 0.0, "Post-end open bound must not wrap or clamp onto nonzero curvature");
        requireNear(post.elevation, 5.0, 1e-6, "Post-end open chapter keeps terminal span elevation (no cliff drop/wrap)");

        // RoadBend past open chapter end extends straight along terminal tangent rather than wrapping
        JourneySimulation sim = new JourneySimulation(WorldProfile.LAGOS);
        sim.setChapterPlan(synPlan);
        advanceTo(sim, 180.0);
        RoadBend bend = new RoadBend();
        bend.set(sim, 0.0F);
        int lastKnotIdx = (RoadBend.KNOTS - 1) * 4;
        int prevKnotIdx = (RoadBend.KNOTS - 2) * 4;
        requireNear(bend.knots[lastKnotIdx + 3], 0.0, 1e-6, "Terminal knot curvature zero");
        requireNear(bend.knots[lastKnotIdx + 2], bend.knots[prevKnotIdx + 2], 1e-5,
                "Post-end knots hold constant tangent heading without wrapping");
        requireNear(plan.sample(ikoyi.length() + 50.0).curvature, 0.0, 1e-6, "Ikoyi post-end curvature zero");
        System.out.println("[PASS] Check 2: Open chapter boundary tangent extension & elevation hold (no clamp/wrap)");
    }

    private static void verifyRampWResetAndWideDeck() {
        RoadBend bend = new RoadBend();
        JourneySimulation sim = new JourneySimulation(WorldProfile.LAGOS);
        advanceTo(sim, 200.0);

        // Dirty all 4 components of ramp[] including .w (index 3)
        bend.ramp[0] = 11.0F;
        bend.ramp[1] = 22.0F;
        bend.ramp[2] = 33.0F;
        bend.ramp[3] = 99.0F;

        bend.set(sim, 0.0F);
        requireNear(bend.ramp[3], RoadBend.DECK, 1e-6, "ramp[3] (u_journeyRamp.w) must reset to DECK on set()");
        require(RoadBend.GLSL.contains("u_journeyRamp.w"), "RoadBend.GLSL must read u_journeyRamp.w");

        // Wide-deck legacy ramp fixture
        bend.setLegacyRamp(100.0F, 200.0F, 7.4F, 18.5F);
        requireNear(bend.ramp[3], 18.5F, 1e-6, "Wide deck stored in ramp[3]");
        requireNear(bend.lift(15.0F, 0.0F, 200.0F), 7.4F, 1e-4, "Wide deck lift active at |x|=15m > 12.2m");
        requireNear(bend.shaderLift(15.0F, 0.0F, 200.0F), 7.4F, 1e-4, "Wide deck shaderLift matches lift()");
        requireNear(bend.lift(19.0F, 0.0F, 200.0F), 0.0F, 1e-6, "Zero lift outside wide deck |x|=19m > 18.5m");

        // Next set() resets ramp[3] back to default DECK even over legacy ramp chunks
        advanceTo(sim, 880.0);
        bend.set(sim, (float) sim.position());
        requireNear(bend.ramp[3], RoadBend.DECK, 1e-6, "Subsequent set() resets ramp[3] back to DECK");
        System.out.println("[PASS] Check 3: u_journeyRamp.w reset per set() & wide-deck legacy fixture");
    }

    private static void verifyTwoVisibleSpansMultiElevation() {
        // Two separate elevated spans inside the 860m RoadBend view window around pos=250m.
        // Build continuous arc-length centreline rows (0.0m seam gap).
        double[] segLens = {100.0, 160.0, 120.0, 160.0, 160.0};
        double[] segHdgs = {0.0, 0.25, 0.30, 0.15, 0.05};
        double[] segKs = {0.002, 0.002, -0.001, -0.001, 0.0};
        double[] rowZs = {0.0, 0.0, 6.5, 0.0, 9.0, 0.0};
        double[][] rows = new double[6][6];
        double sx = 0.0;
        double sy = 0.0;
        double ss = 0.0;
        rows[0] = new double[]{0.0, 0.0, 0.0, 0.0, 0.0, 0.0};
        for (int i = 0; i < segLens.length; i++) {
            double hdg = segHdgs[i];
            sx += segLens[i] * Math.sin(hdg);
            sy += segLens[i] * Math.cos(hdg);
            ss += segLens[i];
            rows[i + 1] = new double[]{ss, sx, sy, hdg, segKs[i], rowZs[i + 1]};
        }
        CityPack twoSpans = buildSyntheticPack(
                "two_visible_spans",
                700.0,
                false,
                rows,
                "[{\"s0\":0.0,\"s1\":100.0,\"kind\":\"road\",\"deckZ\":0.0},"
                        + "{\"s0\":100.0,\"s1\":260.0,\"kind\":\"bridge\",\"deckZ\":6.5},"
                        + "{\"s0\":260.0,\"s1\":380.0,\"kind\":\"road\",\"deckZ\":0.0},"
                        + "{\"s0\":380.0,\"s1\":540.0,\"kind\":\"viaduct\",\"deckZ\":9.0},"
                        + "{\"s0\":540.0,\"s1\":700.0,\"kind\":\"road\",\"deckZ\":0.0}]",
                "[{\"s0\":0.0,\"s1\":700.0,\"forward\":4,\"backward\":4,\"source\":\"osm_tag\"}]",
                "{\"chapter\":\"after_two\",\"transition\":\"cut\"}"
        );
        PackChapterPlan plan = new PackChapterPlan(twoSpans);
        JourneySimulation sim = new JourneySimulation(WorldProfile.LAGOS);
        sim.setChapterPlan(plan);
        advanceTo(sim, 250.0);
        double pos = sim.position();

        RoadBend bend = new RoadBend();
        bend.set(sim, 0.0F);
        requireNear(bend.ramp[2], 0.0F, 1e-6, "Legacy u_journeyRamp.z must stay 0 on Schema v2 pack");

        // Deck half-width derived from 8 total lanes = 8 * 1.85 + 2.5 = 17.3m > 12.2m
        requireNear(plan.deckHalfWidthAt(180.0), 17.3, 1e-4, "Wide 8-lane deckHalfWidth");

        // Check both span crests, road trough, and C1 smoothstep transitions
        requireNear(plan.elevationAt(40.0), 0.0, 1e-5, "Road 1 elevation");
        requireNear(plan.elevationAt(180.0), 6.5, 1e-5, "Bridge span 1 crest elevation");
        requireNear(plan.elevationAt(320.0), 0.0, 1e-5, "Road 2 middle trough elevation");
        requireNear(plan.elevationAt(460.0), 9.0, 1e-5, "Viaduct span 2 crest elevation");
        requireNear(plan.elevationAt(620.0), 0.0, 1e-5, "Road 3 elevation");

        // Continuity check along every 0.5m across both spans (bounded C1 slope, no cliff jumps)
        double maxStepJump = 0.0;
        double prevE = plan.elevationAt(0.0);
        for (double s = 0.5; s <= 700.0; s += 0.5) {
            double e = plan.elevationAt(s);
            double jump = Math.abs(e - prevE);
            if (jump > maxStepJump) {
                maxStepJump = jump;
            }
            prevE = e;
        }
        require(maxStepJump <= 0.25, "Multi-span step jump exceeds smooth slope bound: " + maxStepJump);

        // Baked vertex path vs CPU rigid-frame path at wide lateral x=15.0 across BOTH spans (ZERO double lift!)
        double[] sampleDistances = {40.0, 100.0, 180.0, 260.0, 320.0, 380.0, 460.0, 540.0, 620.0};
        for (double s : sampleDistances) {
            float localZ = (float) (s - pos);
            float expectedY = (float) plan.elevationAt(s);

            float[] baked = new float[]{15.0F, plan.bakeVertexY(s, 0.0F), localZ};
            bend.applyBakedCoords(baked);

            float[] rigidCpu = new float[]{15.0F, 0.0F, localZ};
            bend.applyCoords(rigidCpu);

            requireNear(bend.elevationAt(localZ), expectedY, 1e-4, "RoadBend.elevationAt at s=" + s);
            requireNear(baked[1], expectedY, 1e-4, "Baked shader path Y (no double-lift) at s=" + s);
            requireNear(rigidCpu[1], expectedY, 1e-4, "CPU rigid-frame Y at wide x=15m s=" + s);
            requireNear(baked[0], rigidCpu[0], 1e-4, "X parity at s=" + s);
            requireNear(baked[2], rigidCpu[2], 1e-4, "Z parity at s=" + s);
        }
        System.out.println("[PASS] Check 4: Two visible elevated spans + wide 8-lane deck + zero double-lift parity");
    }

    private static void verifyStraightButElevated() throws IOException {
        CityPack thirdMainland = loadPackAsset("assets/routes/lagos/third_mainland.v2.json");
        PackChapterPlan tmPlan = new PackChapterPlan(thirdMainland);
        requireNear(tmPlan.elevationAt(1000.0), 4.5, 1e-5, "Third Mainland constant 4.5m bridge elevation");

        CityPack straightElevated = buildSyntheticPack(
                "straight_elevated",
                400.0,
                false,
                new double[][]{
                        {0.0, 0.0, 0.0, 0.0, 0.0, 0.0},
                        {100.0, 0.0, 100.0, 0.0, 0.0, 0.0},
                        {300.0, 0.0, 300.0, 0.0, 0.0, 6.5},
                        {400.0, 0.0, 400.0, 0.0, 0.0, 0.0}
                },
                "[{\"s0\":0.0,\"s1\":100.0,\"kind\":\"road\",\"deckZ\":0.0},"
                        + "{\"s0\":100.0,\"s1\":300.0,\"kind\":\"bridge\",\"deckZ\":6.5},"
                        + "{\"s0\":300.0,\"s1\":400.0,\"kind\":\"road\",\"deckZ\":0.0}]",
                "[{\"s0\":0.0,\"s1\":400.0,\"forward\":2,\"backward\":2,\"source\":\"osm_tag\"}]",
                "{\"chapter\":\"after_straight\",\"transition\":\"cut\"}"
        );
        PackChapterPlan plan = new PackChapterPlan(straightElevated);
        JourneySimulation sim = new JourneySimulation(WorldProfile.LAGOS);
        sim.setChapterPlan(plan);
        advanceTo(sim, 200.0);
        double pos = sim.position();

        RoadBend bend = new RoadBend();
        bend.set(sim, 0.0F);
        require(bend.horizontallyStraight, "Straight elevated corridor must set horizontallyStraight=true");
        require(!bend.straight, "Straight elevated corridor must NOT set straight=true (vertical lift is active)");
        requireNear(bend.heading(0.0F), 0.0F, 1e-6, "Straight elevated corridor heading must stay 0");

        float[] cpuRigid = new float[]{3.5F, 0.0F, 0.0F};
        bend.applyCoords(cpuRigid);
        float[] baked = new float[]{3.5F, plan.bakeVertexY(pos, 0.0F), 0.0F};
        bend.applyBakedCoords(baked);

        requireNear(cpuRigid[0], 3.5F, 1e-6, "Zero X shear on straight elevated span");
        requireNear(cpuRigid[2], 0.0F, 1e-6, "Zero Z shear on straight elevated span");
        requireNear(cpuRigid[1], 6.5F, 1e-5, "CPU lift reaches 6.5m");
        requireNear(baked[1], 6.5F, 1e-5, "Baked vertex matches 6.5m with zero double-lift");
        System.out.println("[PASS] Check 5: Straight-but-elevated fixture (no shear, matching height, zero double-lift)");
    }

    private static void verifyTableCachingZeroFrameRebuilds() {
        JourneySimulation sim = new JourneySimulation(WorldProfile.LAGOS);
        advanceTo(sim, 200.0);
        RoadBend bend = new RoadBend();
        bend.set(sim, (float) sim.position());
        double startPos = sim.position();
        for (int frame = 0; frame < 200; frame++) {
            sim.advance(0.15, false, 80);
            bend.set(sim, (float) sim.position());
        }
        require(sim.position() - startPos > 100.0, "Simulation must advance smoothly across cached window");
        require(bend.tableBuildCount() == 1,
                "Expected 1 BendTable build across steady-state drive, got " + bend.tableBuildCount());
        System.out.println("[PASS] Check 6: Steady-state BendTable caching (200 frames -> 1 table build)");
    }

    private static void verifyShippedIkoyiMultiSpanElevation() throws IOException {
        CityPack ikoyi = loadPackAsset("assets/routes/lagos/ikoyi_lekki_link.v2.json");
        PackChapterPlan plan = new PackChapterPlan(ikoyi);
        JourneySimulation sim = new JourneySimulation(WorldProfile.LAGOS);
        sim.setChapterPlan(plan);
        advanceTo(sim, 2500.0);

        RoadBend bend = new RoadBend();
        bend.set(sim, 0.0F);
        requireNear(bend.ramp[2], 0.0F, 1e-6, "Shipped v2 Ikoyi bridge must keep legacy ramp[2]=0");
        requireNear(plan.elevationAt(1800.0), 0.0, 1e-5, "Alexander Ave road level 0.0m");
        requireNear(plan.elevationAt(1969.788), 2.25, 1e-3, "Bridge approach ramp midpoint at s=1969.788");
        requireNear(plan.elevationAt(2600.0), 4.5, 1e-5, "Lekki-Ikoyi bridge crest 4.5m");
        requireNear(plan.elevationAt(3333.749), 2.25, 1e-3, "Bridge exit ramp midpoint at s=3333.749");
        requireNear(plan.elevationAt(3500.0), 0.0, 1e-5, "Admiralty Way road level 0.0m");
        System.out.println("[PASS] Check 7: Shipped ikoyi_lekki_link.v2.json C1 bridge approach/exit elevation ramps");
    }

    private static void verifyRigidPoseDifferential() {
        // (a) Curved procedural expressway: rigidPose must match applyCoords position & yaw + deg(heading)
        JourneySimulation procSim = new JourneySimulation(WorldProfile.LAGOS);
        advanceTo(procSim, 1200.0);
        RoadBend procBend = new RoadBend();
        procBend.set(procSim, 0.0F);
        float[] rigidOut = new float[4];
        float[] applyOut = new float[3];
        for (float z = -80.0F; z <= 120.0F; z += 15.0F) {
            procBend.rigidPoseCoords(5.95F, 0.13F, z, 12.5F, rigidOut);
            applyOut[0] = 5.95F;
            applyOut[1] = 0.13F;
            applyOut[2] = z;
            procBend.applyCoords(applyOut);
            requireNear(rigidOut[0], applyOut[0], 1e-5, "Curved rigidPose X at z=" + z);
            requireNear(rigidOut[1], applyOut[1], 1e-5, "Curved rigidPose Y at z=" + z);
            requireNear(rigidOut[2], applyOut[2], 1e-5, "Curved rigidPose Z at z=" + z);
            double expYaw = 12.5 + (procBend.horizontallyStraight ? 0.0 : Math.toDegrees(procBend.heading(z)));
            requireNear(rigidOut[3], expYaw, 1e-4, "Curved rigidPose yaw at z=" + z);
        }

        // (b) Two visible elevated Schema v2 spans with wide 8-lane deck: zero double-lift vs applyBakedCoords
        double[] segLens = {100.0, 160.0, 120.0, 160.0, 160.0};
        double[] segHdgs = {0.0, 0.25, 0.30, 0.15, 0.05};
        double[] segKs = {0.002, 0.002, -0.001, -0.001, 0.0};
        double[] rowZs = {0.0, 0.0, 6.5, 0.0, 9.0, 0.0};
        double[][] rows = new double[6][6];
        double sx = 0.0;
        double sy = 0.0;
        double ss = 0.0;
        rows[0] = new double[]{0.0, 0.0, 0.0, 0.0, 0.0, 0.0};
        for (int i = 0; i < segLens.length; i++) {
            double hdg = segHdgs[i];
            sx += segLens[i] * Math.sin(hdg);
            sy += segLens[i] * Math.cos(hdg);
            ss += segLens[i];
            rows[i + 1] = new double[]{ss, sx, sy, hdg, segKs[i], rowZs[i + 1]};
        }
        CityPack twoSpans = buildSyntheticPack(
                "rigid_two_spans",
                700.0,
                false,
                rows,
                "[{\"s0\":0.0,\"s1\":100.0,\"kind\":\"road\",\"deckZ\":0.0},"
                        + "{\"s0\":100.0,\"s1\":260.0,\"kind\":\"bridge\",\"deckZ\":6.5},"
                        + "{\"s0\":260.0,\"s1\":380.0,\"kind\":\"road\",\"deckZ\":0.0},"
                        + "{\"s0\":380.0,\"s1\":540.0,\"kind\":\"viaduct\",\"deckZ\":9.0},"
                        + "{\"s0\":540.0,\"s1\":700.0,\"kind\":\"road\",\"deckZ\":0.0}]",
                "[{\"s0\":0.0,\"s1\":700.0,\"forward\":4,\"backward\":4,\"source\":\"osm_tag\"}]",
                "{\"chapter\":\"after_two\",\"transition\":\"cut\"}"
        );
        PackChapterPlan v2Plan = new PackChapterPlan(twoSpans);
        JourneySimulation v2Sim = new JourneySimulation(WorldProfile.LAGOS);
        v2Sim.setChapterPlan(v2Plan);
        advanceTo(v2Sim, 250.0);
        double pos = v2Sim.position();
        RoadBend v2Bend = new RoadBend();
        v2Bend.set(v2Sim, 0.0F);
        for (double s : new double[]{40.0, 180.0, 320.0, 460.0, 620.0}) {
            float lz = (float) (s - pos);
            v2Bend.rigidPoseCoords(15.0F, 0.13F, lz, -15.0F, rigidOut);
            float[] baked = new float[]{15.0F, v2Plan.bakeVertexY(s, 0.13F), lz};
            v2Bend.applyBakedCoords(baked);
            requireNear(rigidOut[0], baked[0], 1e-4, "v2 rigidPose vs baked X at s=" + s);
            requireNear(rigidOut[1], baked[1], 1e-4, "v2 rigidPose vs baked Y (no double-lift) at s=" + s);
            requireNear(rigidOut[2], baked[2], 1e-4, "v2 rigidPose vs baked Z at s=" + s);
            requireNear(rigidOut[3], -15.0 + Math.toDegrees(v2Bend.heading(lz)), 1e-4, "v2 rigidPose yaw at s=" + s);

            com.badlogic.gdx.math.Vector3 unbakedDeckPos = new com.badlogic.gdx.math.Vector3();
            float unbakedYaw = v2Bend.rigidPose(15.0F, 0.13F, lz, -15.0F, true, unbakedDeckPos);
            requireNear(unbakedDeckPos.x, baked[0], 1e-4, "v2 bakedElevation rigidPose X at s=" + s);
            requireNear(unbakedDeckPos.y, 0.13, 1e-5, "v2 bakedElevation keeps flat deck y=0.13 without +elevation float");
            requireNear(unbakedDeckPos.z, baked[2], 1e-4, "v2 bakedElevation rigidPose Z at s=" + s);
            requireNear(unbakedYaw, -15.0 + Math.toDegrees(v2Bend.heading(lz)), 1e-4, "v2 bakedElevation yaw at s=" + s);
        }

        // (c) Straight-but-elevated corridor: zero yaw shift, zero shear, exact 6.5m elevation
        CityPack straightElevated = buildSyntheticPack(
                "rigid_straight_elevated",
                400.0,
                false,
                new double[][]{
                        {0.0, 0.0, 0.0, 0.0, 0.0, 0.0},
                        {100.0, 0.0, 100.0, 0.0, 0.0, 0.0},
                        {300.0, 0.0, 300.0, 0.0, 0.0, 6.5},
                        {400.0, 0.0, 400.0, 0.0, 0.0, 0.0}
                },
                "[{\"s0\":0.0,\"s1\":100.0,\"kind\":\"road\",\"deckZ\":0.0},"
                        + "{\"s0\":100.0,\"s1\":300.0,\"kind\":\"bridge\",\"deckZ\":6.5},"
                        + "{\"s0\":300.0,\"s1\":400.0,\"kind\":\"road\",\"deckZ\":0.0}]",
                "[{\"s0\":0.0,\"s1\":400.0,\"forward\":2,\"backward\":2,\"source\":\"osm_tag\"}]",
                "{\"chapter\":\"after_straight\",\"transition\":\"cut\"}"
        );
        PackChapterPlan straightPlan = new PackChapterPlan(straightElevated);
        JourneySimulation straightSim = new JourneySimulation(WorldProfile.LAGOS);
        straightSim.setChapterPlan(straightPlan);
        advanceTo(straightSim, 200.0);
        RoadBend straightBend = new RoadBend();
        straightBend.set(straightSim, 0.0F);
        straightBend.rigidPoseCoords(3.5F, 0.13F, 0.0F, 90.0F, rigidOut);
        requireNear(rigidOut[0], 3.5F, 1e-6, "Straight-elevated rigidPose X");
        requireNear(rigidOut[1], 6.63F, 1e-5, "Straight-elevated rigidPose Y = 0.13 + 6.5");
        requireNear(rigidOut[2], 0.0F, 1e-6, "Straight-elevated rigidPose Z");
        requireNear(rigidOut[3], 90.0F, 1e-6, "Straight-elevated rigidPose preserves yaw");
        System.out.println("[PASS] Check 8: RoadBend.rigidPose differential parity across curved, v2 multi-span & straight-elevated");
    }

    private static void verifyShaderPathsAndLightingSpaceSplit() throws IOException {
        String shaderSrc = readUtf8("core/src/main/java/com/sprocky/longwayhome/core/ScenicShaderProvider.java");
        require(shaderSrc.contains("public static final class RigidAttribute extends Attribute"),
                "ScenicShaderProvider missing RigidAttribute");
        require(shaderSrc.contains("#define JOURNEY_RIGID"),
                "ScenicShaderProvider prefix must define JOURNEY_RIGID for rigid renderables");

        // All 3 vertex shader paths (LIT_VERTEX, legacyConfiguration, depthProvider) must honor JOURNEY_RIGID
        require(shaderSrc.contains("#ifdef JOURNEY_RIGID"),
                "LIT_VERTEX must gate bending with #ifdef JOURNEY_RIGID");
        int ifndefCount = shaderSrc.split("#ifndef JOURNEY_RIGID", -1).length - 1;
        require(ifndefCount >= 2,
                "Expected >= 2 #ifndef JOURNEY_RIGID blocks (legacyConfiguration + depthProvider), found " + ifndefCount);

        // Both ScenicShader and JourneyDepthShader must check rigid parity in canRender
        int canRenderCount = shaderSrc.split("isRigid\\(instance\\)", -1).length - 1;
        require(canRenderCount >= 2,
                "Both ScenicShader and JourneyDepthShader must override canRender checking isRigid(instance)");

        // Lighting space split: v_surfacePos unbent (before journeyBend) for surface grain; v_worldPos bent (after journeyBend) for lighting
        int surfPosAssign = shaderSrc.indexOf("v_surfacePos = pos.xyz;");
        int bendCall = shaderSrc.indexOf("pos.xyz = journeyBend(pos.xyz, journeyTurn);");
        int worldPosAssign = shaderSrc.indexOf("v_worldPos = pos.xyz;", bendCall);
        require(surfPosAssign > 0 && bendCall > surfPosAssign && worldPosAssign > bendCall,
                "LIT_VERTEX must assign v_surfacePos before journeyBend and v_worldPos after journeyBend");
        require(shaderSrc.contains("vec3 p = v_surfacePos;") && !shaderSrc.contains("vec3 p = v_worldPos;"),
                "SURFACE_FUNCTIONS and legacy fragment must sample procedural grain from unbent v_surfacePos");

        // u_journeyRamp.w must forward bend.ramp[3] rather than hardcoded 0.0F
        require(shaderSrc.contains("shader.set(inputID, bend.ramp[0], bend.ramp[1], bend.ramp[2], bend.ramp[3]);"),
                "registerBend must pass bend.ramp[3] into u_journeyRamp.w");

        // JourneyApplication & VehicleModels flag gating and bent light coordinates
        String appSrc = readUtf8("core/src/main/java/com/sprocky/longwayhome/core/JourneyApplication.java");
        require(appSrc.contains("FlagSet.RENDER_RIGID_V2"),
                "JourneyApplication must gate rigid vehicles behind FlagSet.RENDER_RIGID_V2");
        require(appSrc.contains("this.roadBend.apply(this.headlight.position);"),
                "JourneyApplication.lighting must transform headlight.position into bent world space");
        require(appSrc.contains("this.roadBend.apply(this.shadowCenter);"),
                "JourneyApplication.render must transform shadowCenter into bent world space");

        String vehSrc = readUtf8("core/src/main/java/com/sprocky/longwayhome/core/VehicleModels.java");
        require(vehSrc.contains("ScenicShaderProvider.RigidAttribute.INSTANCE") && vehSrc.contains("this.rigidBend.rigidPose("),
                "VehicleModels must tag rigid materials with RigidAttribute.INSTANCE and pose via rigidBend.rigidPose()");
        System.out.println("[PASS] Check 9: 3-path #ifdef JOURNEY_RIGID, v_worldPos/v_surfacePos split, u_journeyRamp.w & RENDER_RIGID_V2 gating");
    }

    private static void verifyRecoverableShadowLightSingleFboCleanup() throws IOException {
        String shadowSrc = readUtf8("core/src/main/java/com/sprocky/longwayhome/core/RecoverableShadowLight.java");
        require(!shadowSrc.contains("clearAllFrameBuffers"),
                "RecoverableShadowLight must NOT wipe sibling FBOs via clearAllFrameBuffers()");
        require(shadowSrc.contains("this.colorBufferHandles.clear();")
                && shadowSrc.contains("this.textureAttachments.clear();"),
                "RecoverableFrameBuffer.build() must clear only its own attachment/handle lists before rebuild");
        require(shadowSrc.contains("deduplicateTrailingEntry("),
                "RecoverableFrameBuffer.build() must deduplicate only its own entry in GLFrameBuffer.buffers");
        System.out.println("[PASS] Check 10: RecoverableShadowLight single-FBO recovery preserves sibling managed FBOs");
    }

    public static void main(String[] args) throws IOException {
        verify10kDifferentialAndKnots();
        verifyOpenChapterBoundaries();
        verifyRampWResetAndWideDeck();
        verifyTwoVisibleSpansMultiElevation();
        verifyStraightButElevated();
        verifyTableCachingZeroFrameRebuilds();
        verifyShippedIkoyiMultiSpanElevation();
        verifyRigidPoseDifferential();
        verifyShaderPathsAndLightingSpaceSplit();
        verifyRecoverableShadowLightSingleFboCleanup();
        System.out.println("G05 RoadBendVerification PASSED all 10 checks.");
    }
}
