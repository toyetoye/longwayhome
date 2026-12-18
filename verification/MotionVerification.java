package verification;

import com.sprocky.longwayhome.core.BodyResponse;
import com.sprocky.longwayhome.core.CityPack;
import com.sprocky.longwayhome.core.JourneySimulation;
import com.sprocky.longwayhome.core.PackChapterPlan;
import com.sprocky.longwayhome.core.PackResult;
import com.sprocky.longwayhome.core.RouteMotion;
import com.sprocky.longwayhome.core.StopKind;
import com.sprocky.longwayhome.core.StreetLifeSimulation;
import com.sprocky.longwayhome.core.TrafficSimulation;
import com.sprocky.longwayhome.core.WorldProfile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * G04 characterization suite for metric route-space lateral coordinates ({@link RouteMotion}),
 * knot continuity across {@code |x| = 2.6} / {@code |x| = 6.0}, anti-double-warp safety,
 * and live simulation accessor parity across expressway and rural profiles.
 */
public final class MotionVerification {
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

    private static double legacyExpresswayX(double x) {
        double a = Math.abs(x);
        double r = a <= 2.6
                ? a * 2.2884615384615383
                : (a <= 6.0 ? 5.95 + (a - 2.6) * 1.5735294117647058 : a + 5.3);
        return x < 0.0 ? -r : r;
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

    public static void main(String[] args) throws IOException {
        // 1. Locked metric lane centers, midpoint, kerb bay & forecourt landmarks
        requireNear(RouteMotion.laneCenterMetric(0, true), 2.38, 1e-12, "inner lane metric");
        requireNear(RouteMotion.laneCenterMetric(1, true), 5.95, 1e-12, "middle lane metric");
        requireNear(RouteMotion.laneCenterMetric(2, true), 9.5219118, 1e-7, "outer lane metric");
        double mid = 0.5 * (RouteMotion.laneCenterMetric(0, true) + RouteMotion.laneCenterMetric(1, true));
        requireNear(mid, 4.165, 1e-12, "lane midpoint metric");
        requireNear(RouteMotion.toLogicalX(4.165, true), 1.82, 1e-12, "midpoint logical inverse");
        requireNear(RouteMotion.toMetricX(1.82, true), 4.165, 1e-12, "midpoint round-trip");

        requireNear(RouteMotion.toMetricX(6.0, true), 11.3, 1e-12, "road edge");
        requireNear(RouteMotion.toMetricX(7.6, true), 12.9, 1e-12, "kerb bay");
        requireNear(RouteMotion.toMetricX(15.5, true), 20.8, 1e-12, "forecourt");
        requireNear(RouteMotion.laneCenterMetric(0, false), 2.6, 1e-12, "non-expressway lane");

        // 2. Full-range bijection, monotonicity, odd symmetry & no double-warp across |x|=2.6 and |x|=6.0
        double prevMetric = Double.NEGATIVE_INFINITY;
        for (int i = 0; i <= 10000; i++) {
            double x = -25.0 + (50.0 * i) / 10000.0;
            double m = RouteMotion.toMetricX(x, true);
            require(m > prevMetric, "toMetricX must be strictly monotonic at x=" + x);
            prevMetric = m;

            require(Double.doubleToLongBits(m) == Double.doubleToLongBits(legacyExpresswayX(x)),
                    "IEEE-754 parity with legacy formula at x=" + x);
            require(Double.doubleToLongBits(m) == Double.doubleToLongBits(TrafficSimulation.expresswayX(x)),
                    "TrafficSimulation.expresswayX delegation parity at x=" + x);
            requireNear(RouteMotion.toMetricX(-x, true), -m, 1e-12, "odd symmetry at x=" + x);

            double inv = RouteMotion.toLogicalX(m, true);
            requireNear(inv, x, 1e-11, "round-trip bijection at x=" + x);

            // Finite-difference slope check away from piecewise knots +/-2.6 and +/-6.0
            double ax = Math.abs(x);
            if (Math.abs(ax - 2.6) > 1e-3 && Math.abs(ax - 6.0) > 1e-3) {
                double eps = 1e-5;
                double numSlope = (RouteMotion.toMetricX(x + eps, true) - RouteMotion.toMetricX(x - eps, true)) / (2.0 * eps);
                double symSlope = RouteMotion.metricSlope(x, true);
                requireNear(symSlope, numSlope, 1e-9, "analytic vs numeric slope at x=" + x);
                require(Double.doubleToLongBits(symSlope) == Double.doubleToLongBits(TrafficSimulation.expresswaySlope(x)),
                        "TrafficSimulation.expresswaySlope parity");
                require(Double.doubleToLongBits(symSlope) == Double.doubleToLongBits(StreetLifeSimulation.warp(x)),
                        "StreetLifeSimulation.warp parity");
            }

            // Anti-double-warp contract via MetricX
            RouteMotion.MetricX mx = RouteMotion.MetricX.fromLogical(x, true);
            requireNear(mx.meters(), m, 1e-12, "MetricX meters parity");
            requireNear(mx.toLogical(true), x, 1e-11, "MetricX inverse parity");

            // Non-expressway identity contract
            requireNear(RouteMotion.toMetricX(x, false), x, 1e-12, "non-expressway identity");
            requireNear(RouteMotion.toLogicalX(x, false), x, 1e-12, "non-expressway inverse identity");
        }

        // Continuity explicitly across |x| = 2.6 and |x| = 6.0 boundaries
        for (double knot : new double[]{-6.0, -2.6, 2.6, 6.0}) {
            double left = RouteMotion.toMetricX(knot - 1e-9, true);
            double exact = RouteMotion.toMetricX(knot, true);
            double right = RouteMotion.toMetricX(knot + 1e-9, true);
            requireNear(left, exact, 1e-7, "left continuity at knot " + knot);
            requireNear(right, exact, 1e-7, "right continuity at knot " + knot);
        }

        // Clearance helper sanity
        requireNear(RouteMotion.metricClearance(2.38, 0.95, 5.95, 0.95), 1.67, 1e-9, "lane clear gap");
        require(!RouteMotion.metricIntervalsOverlap(2.38, 0.95, 5.95, 0.95, 0.5), "separate lanes do not overlap");
        require(RouteMotion.metricIntervalsOverlap(2.38, 1.25, 4.165, 1.25, 0.5), "bus overlapping midpoint");

        // 3. Live simulation metric accessors & characterization across profiles
        verifySimulationProfile(WorldProfile.LAGOS, true);
        verifySimulationProfile(WorldProfile.NYC, true);
        verifySimulationProfile(WorldProfile.RIVERSIDE, false);

        // 4. Metric C2 quintic blend, boundary derivative zeros, and trajectory yaw
        verifyQuinticAndYaw();

        // 5. Swept metric occupancy & zero ghost-car/bus overlaps in traffic
        verifySweptOccupancy();

        // 6. Corner speed braking in RouteMotion & live JourneySimulation
        verifyCornerBraking();

        // 7. Identical canonical 120 Hz fixed-tick traces across 20 Hz, 30 Hz & 120 Hz
        verifyTickDeterminism();

        // 8. StopKind arbiter & non-EV PLUGGED_KERB isolation
        verifyStopKindArbiter();

        // 9. PR #12 BodyResponse braking pitch, acceleration squat, corner roll & bounds
        verifyBodyResponsePhysics();

        // 10. PR #12 Live TrafficSimulation body response on Ikoyi & procedural Lagos + tick determinism
        verifyLiveTrafficBodyResponse();

        // 11. PR #12 VehicleModels dynamic-material consolidation, wheel isolation & distance tiers
        verifyVehicleModelsConsolidationAndTiers();

        System.out.println("PASS MotionVerification (G04): lane centers (2.38/5.95/9.5219118m), midpoint 4.165m, "
                + "quintic blends, swept bus occupancy, corner braking, 20/30/120 Hz determinism, "
                + "StopKind arbiter, BodyResponse pitch/roll, and VehicleModels consolidation verified.");
    }

    private static void verifyQuinticAndYaw() {
        double[] out = new double[3];
        RouteMotion.evalQuintic(2.38, 5.95, 2.5, 0.0, out);
        requireNear(out[0], 2.38, 1e-12, "quintic t=0 pos");
        requireNear(out[1], 0.0, 1e-12, "quintic t=0 vel zero");
        requireNear(out[2], 0.0, 1e-12, "quintic t=0 acc zero");

        RouteMotion.evalQuintic(2.38, 5.95, 2.5, 1.25, out);
        requireNear(out[0], 4.165, 1e-12, "quintic t=mid pos");
        require(out[1] > 0.0, "quintic t=mid positive vel");
        requireNear(out[2], 0.0, 1e-12, "quintic t=mid inflection acc zero");

        RouteMotion.evalQuintic(2.38, 5.95, 2.5, 2.5, out);
        requireNear(out[0], 5.95, 1e-12, "quintic t=1 pos");
        requireNear(out[1], 0.0, 1e-12, "quintic t=1 vel zero");
        requireNear(out[2], 0.0, 1e-12, "quintic t=1 acc zero");

        double yaw = RouteMotion.trajectoryYawDeg(2.6775, 8.0, 18.0);
        require(yaw > 10.0 && yaw <= 18.0, "trajectory yaw out of range: " + yaw);
        requireNear(RouteMotion.trajectoryYawDeg(2.0, 0.05, 18.0), 0.0, 1e-12, "stationary zero yaw");
    }

    private static void verifySweptOccupancy() {
        // Explicit bus-at-midpoint check: bus halfWidth=1.25m at 4.165m overlaps both lane 0 (2.38m) and lane 1 (5.95m)
        double busMin = RouteMotion.METRIC_LANE_MIDPOINT - 1.25;
        double busMax = RouteMotion.METRIC_LANE_MIDPOINT + 1.25;
        require(RouteMotion.sweptIntervalsOverlap(
                busMin, busMax,
                RouteMotion.METRIC_LANE_INNER - 0.95, RouteMotion.METRIC_LANE_INNER + 0.95, 0.0),
                "Bus at midpoint 4.165m must overlap inner lane 2.38m");
        require(RouteMotion.sweptIntervalsOverlap(
                busMin, busMax,
                RouteMotion.METRIC_LANE_MIDDLE - 0.95, RouteMotion.METRIC_LANE_MIDDLE + 0.95, 0.0),
                "Bus at midpoint 4.165m must overlap middle lane 5.95m");

        for (WorldProfile profile : new WorldProfile[]{WorldProfile.LAGOS, WorldProfile.NYC}) {
            JourneySimulation sim = new JourneySimulation(profile);
            sim.setMotionMetricV2(true);
            sim.setTrafficDemand(1.8);
            TrafficSimulation traffic = sim.trafficSimulation();

            for (int step = 0; step < 360; step++) {
                sim.advance(0.5, false, 70);
                List<TrafficSimulation.Vehicle> cars = traffic.vehicles();
                for (int i = 0; i < cars.size(); i++) {
                    TrafficSimulation.Vehicle a = cars.get(i);
                    if (a.crossing()) {
                        continue;
                    }
                    double mA = traffic.metricLateral(a);
                    for (int j = i + 1; j < cars.size(); j++) {
                        TrafficSimulation.Vehicle b = cars.get(j);
                        if (b.crossing() || a.kind != b.kind) {
                            continue;
                        }
                        double longGap = Math.abs(a.z - b.z) - (a.halfLength() + b.halfLength());
                        double latGap = RouteMotion.metricClearance(mA, a.halfWidth(), traffic.metricLateral(b), b.halfWidth());
                        if (longGap < -0.05 && latGap < -0.05) {
                            throw new AssertionError(profile.id + " overlap at step=" + step
                                    + " id=" + a.id + "/" + b.id + " longGap=" + longGap + " latGap=" + latGap);
                        }
                    }
                }
            }
        }
    }

    private static void verifyCornerBraking() throws IOException {
        requireNear(RouteMotion.cornerSpeedLimit(0.05, 1.8, 11.0), 6.0, 1e-12, "Corner speed limit k=0.05");
        requireNear(RouteMotion.cornerSpeedLimit(0.0, 1.8, 11.0), 11.0, 1e-12, "Zero curvature preserves cap");

        String json = new String(
                Files.readAllBytes(resolveFile("assets/routes/lagos/ikoyi_lekki_link.v2.json")),
                StandardCharsets.UTF_8
        );
        PackResult res = CityPack.load(json);
        require(res.isLoaded(), "Failed to load ikoyi_lekki_link.v2.json: " + res.reason());

        JourneySimulation sim = new JourneySimulation(WorldProfile.LAGOS);
        sim.setMotionMetricV2(true);
        sim.setFares(false);
        sim.setChapterPlan(new PackChapterPlan(res.pack()));

        double minRoundaboutSpeed = Double.POSITIVE_INFINITY;
        double maxStraightSpeed = 0.0;
        for (int step = 0; step < 1200 && !sim.isChapterComplete(); step++) {
            sim.advance(0.5, false, 70);
            double localK = Math.abs(sim.curvature(sim.position()));
            if (localK > 0.035 && sim.speed() > 0.1 && !sim.waiting()) {
                minRoundaboutSpeed = Math.min(minRoundaboutSpeed, sim.speed());
            } else if (localK < 0.002 && sim.speed() > 0.1) {
                maxStraightSpeed = Math.max(maxStraightSpeed, sim.speed());
            }
        }
        require(Double.isFinite(minRoundaboutSpeed) && minRoundaboutSpeed < 7.0,
                "Expected corner braking on Ikoyi roundabouts (< 7.0 m/s), got " + minRoundaboutSpeed);
        require(maxStraightSpeed > minRoundaboutSpeed + 1.0,
                "Expected faster straightaway speed than roundabout speed: straight=" + maxStraightSpeed
                        + " roundabout=" + minRoundaboutSpeed);
    }

    private static void verifyTickDeterminism() {
        double[] dts = {1.0 / 20.0, 1.0 / 30.0, 1.0 / 120.0};
        int[] steps = {600, 900, 3600}; // All represent exactly 30.0s
        JourneySimulation[] sims = new JourneySimulation[dts.length];
        for (int k = 0; k < dts.length; k++) {
            sims[k] = new JourneySimulation(WorldProfile.LAGOS);
            sims[k].setMotionMetricV2(true);
            sims[k].setFares(false);
            for (int s = 0; s < steps[k]; s++) {
                sims[k].advance(dts[k], false, 65);
            }
            require(sims[k].canonicalTicks() == 3600L,
                    "Expected 3600 ticks at rate index " + k + ", got " + sims[k].canonicalTicks());
        }

        JourneySimulation ref = sims[0];
        for (int k = 1; k < sims.length; k++) {
            require(Double.doubleToLongBits(sims[k].time()) == Double.doubleToLongBits(ref.time()),
                    "time mismatch vs 20Hz at index " + k);
            require(Double.doubleToLongBits(sims[k].position()) == Double.doubleToLongBits(ref.position()),
                    "position mismatch vs 20Hz at index " + k);
            require(Double.doubleToLongBits(sims[k].speed()) == Double.doubleToLongBits(ref.speed()),
                    "speed mismatch vs 20Hz at index " + k);
            require(Double.doubleToLongBits(sims[k].lateral()) == Double.doubleToLongBits(ref.lateral()),
                    "lateral mismatch vs 20Hz at index " + k);
            require(Double.doubleToLongBits(sims[k].metricLateral()) == Double.doubleToLongBits(ref.metricLateral()),
                    "metricLateral mismatch vs 20Hz at index " + k);
            require(sims[k].traffic().size() == ref.traffic().size(),
                    "traffic count mismatch vs 20Hz at index " + k);
        }
    }

    private static void verifyStopKindArbiter() {
        JourneySimulation sim = new JourneySimulation(WorldProfile.LAGOS);
        sim.setMotionMetricV2(true);
        sim.setFares(true);
        long initialFares = sim.fareCount();
        double stopTarget = sim.position() + 90.0;

        // 1. PLUGGED_KERB preempts competing FARE_KERB and pulls to KERB (12.9m) without altering fareCount
        require(sim.requestStop(StopKind.PLUGGED_KERB, stopTarget), "PLUGGED_KERB request must succeed");
        require(sim.activeStopKind() == StopKind.PLUGGED_KERB, "Expected activeStopKind=PLUGGED_KERB");
        require(!sim.requestStop(StopKind.FARE_KERB, sim.position() + 140.0),
                "FARE_KERB must be rejected while PLUGGED_KERB is active");
        require(StopKind.PLUGGED_KERB.isKerbStop() && !StopKind.PLUGGED_KERB.altersFareCount(),
                "PLUGGED_KERB metadata contract mismatch");

        boolean reachedKerbStop = false;
        double maxMetricDuringPlug = 0.0;
        for (int step = 0; step < 300; step++) {
            sim.advance(0.2, true, 70);
            maxMetricDuringPlug = Math.max(maxMetricDuringPlug, sim.metricLateral());
            if (sim.service() == JourneySimulation.Service.KERB_STOP) {
                reachedKerbStop = true;
            }
        }
        require(reachedKerbStop, "Expected PLUGGED_KERB to reach KERB_STOP");
        requireNear(maxMetricDuringPlug, RouteMotion.METRIC_KERB_BAY, 0.05, "PLUGGED_KERB max metric lateral");
        require(sim.fareCount() == initialFares, "PLUGGED_KERB must never alter fareCount");

        // Unplug and confirm clean departure to lane center on exact fixed-tick boundary
        for (int step = 0; step < 3000 && sim.service() != JourneySimulation.Service.DRIVING; step++) {
            sim.advance(JourneySimulation.FIXED_TICK, false, 70);
        }
        require(sim.service() == JourneySimulation.Service.DRIVING, "Expected DRIVING after unplugging");
        require(sim.activeStopKind() == StopKind.NONE, "Expected activeStopKind=NONE immediately after departing, got " + sim.activeStopKind());
        requireNear(sim.metricLateral(), RouteMotion.METRIC_LANE_MIDDLE, 0.05, "Returned to middle lane");
        require(sim.fareCount() == initialFares, "Unplug departure must not alter fareCount");

        // 2. CHARGE_BAY rejects competing FARE_KERB
        require(sim.requestStop(StopKind.CHARGE_BAY, sim.position() + 120.0), "CHARGE_BAY request must succeed");
        require(!sim.requestStop(StopKind.FARE_KERB, sim.position() + 180.0),
                "FARE_KERB must be rejected while CHARGE_BAY is active");
        sim.clearStopRequest();
        require(sim.activeStopKind() == StopKind.NONE, "clearStopRequest resets to NONE");
    }

    private static void verifySimulationProfile(WorldProfile profile, boolean expressway) {
        JourneySimulation sim = new JourneySimulation(profile);
        TrafficSimulation traffic = sim.trafficSimulation();
        StreetLifeSimulation street = sim.streetLife();

        requireNear(sim.metricLaneCenter(1), expressway ? 5.95 : 2.6, 1e-12, profile.id + " lane center 1");

        double maxMetricLateral = 0.0;
        int checkedCars = 0;
        int checkedPeople = 0;
        for (int step = 0; step < 240; step++) {
            boolean plugged = step >= 60 && step < 140;
            sim.advance(0.5, plugged, plugged ? 65 : 50);

            double heroLogical = sim.lateral();
            double heroMetric = sim.metricLateral();
            requireNear(heroMetric, RouteMotion.toMetricX(heroLogical, expressway), 1e-12,
                    profile.id + " hero metricLateral step=" + step);
            requireNear(sim.logicalFromMetricLateral(heroMetric), heroLogical, 1e-11,
                    profile.id + " hero logical round-trip step=" + step);
            requireNear(sim.metricLateralPos().meters(), heroMetric, 1e-12,
                    profile.id + " hero MetricX step=" + step);
            maxMetricLateral = Math.max(maxMetricLateral, Math.abs(heroMetric));

            List<TrafficSimulation.Vehicle> cars = traffic.vehicles();
            for (int c = 0; c < cars.size(); c++) {
                TrafficSimulation.Vehicle car = cars.get(c);
                double cm = traffic.metricLateral(car);
                double ct = traffic.metricTargetLateral(car);
                double cd = traffic.metricDriftVelocity(car);
                require(Double.isFinite(cm) && Double.isFinite(ct) && Double.isFinite(cd),
                        profile.id + " non-finite car metric values");
                requireNear(traffic.metricPosition(car).meters(), cm, 1e-12, "car MetricX");
                checkedCars++;
            }

            List<StreetLifeSimulation.Person> people = street.people();
            for (int p = 0; p < people.size(); p++) {
                StreetLifeSimulation.Person person = people.get(p);
                double pm = street.metricLateral(person);
                require(Double.isFinite(pm), profile.id + " non-finite person metricLateral");
                requireNear(street.metricPosition(person).meters(), pm, 1e-12, "person MetricX");
                checkedPeople++;
            }
        }
        require(maxMetricLateral >= (expressway ? 5.95 : 2.6),
                profile.id + " expected lateral excursion, got max=" + maxMetricLateral);
        require(checkedCars > 0 && checkedPeople > 0, profile.id + " expected non-empty traffic & pedestrians");
    }

    private static void verifyBodyResponsePhysics() {
        requireNear(BodyResponse.axleContactOffsetM(), 0.0, 1e-12, "Unsprung wheel contact offset must stay 0");

        BodyResponse.State state = new BodyResponse.State();
        // Hard braking (-6 m/s^2) -> positive nose dive pitch bounded inside (0, MAX_PITCH_DEG]
        for (int i = 0; i < 30; i++) {
            state.step(1.0 / 30.0, -6.0, 0.0, 8.0, i * 0.25, BodyResponse.Profile.SEDAN);
        }
        double brakePitch = state.pitchDeg();
        require(brakePitch > 1.0 && brakePitch <= BodyResponse.MAX_PITCH_DEG,
                "Hard braking should produce positive nose-dive pitch <= MAX_PITCH_DEG, got " + brakePitch);

        // Hard acceleration (+4 m/s^2) -> negative squat pitch inside [-MAX_PITCH_DEG, 0)
        state.reset();
        for (int i = 0; i < 30; i++) {
            state.step(1.0 / 30.0, 4.0, 0.0, 6.0, i * 0.2, BodyResponse.Profile.SUV);
        }
        double accelPitch = state.pitchDeg();
        require(accelPitch < -0.5 && accelPitch >= -BodyResponse.MAX_PITCH_DEG,
                "Hard acceleration should produce negative squat pitch >= -MAX_PITCH_DEG, got " + accelPitch);

        // Turning corner roll (left/right symmetry + bounded)
        state.reset();
        double v = 10.0;
        double latAccelLeft = v * v * 0.025; // +2.5 m/s^2
        for (int i = 0; i < 45; i++) {
            state.step(1.0 / 30.0, 0.0, latAccelLeft, v, i * 0.3, BodyResponse.Profile.HEAVY);
        }
        double rollLeft = state.rollDeg();
        require(rollLeft > 1.0 && rollLeft <= BodyResponse.MAX_ROLL_DEG,
                "Left turn lateral accel must produce outward roll > 0, got " + rollLeft);

        state.reset();
        for (int i = 0; i < 45; i++) {
            state.step(1.0 / 30.0, 0.0, -latAccelLeft, v, i * 0.3, BodyResponse.Profile.HEAVY);
        }
        requireNear(state.rollDeg(), -rollLeft, 1e-12, "Symmetric opposite corner roll");

        // Extreme / non-finite torture inputs stay strictly finite and clamped (large dt substepping included)
        state.step(0.5, -99.0, 99.0, 40.0, 12.3, BodyResponse.Profile.HEAVY);
        require(Double.isFinite(state.pitchDeg()) && Math.abs(state.pitchDeg()) <= BodyResponse.MAX_PITCH_DEG,
                "Extreme pitch out of bounds: " + state.pitchDeg());
        require(Double.isFinite(state.rollDeg()) && Math.abs(state.rollDeg()) <= BodyResponse.MAX_ROLL_DEG,
                "Extreme roll out of bounds: " + state.rollDeg());
        require(Double.isFinite(state.heaveM()) && Math.abs(state.heaveM()) <= BodyResponse.MAX_HEAVE_M,
                "Extreme heave out of bounds: " + state.heaveM());

        state.step(0.1, Double.NaN, Double.POSITIVE_INFINITY, Double.NaN, Double.NaN, null);
        require(Double.isFinite(state.pitchDeg()) && Double.isFinite(state.rollDeg()) && Double.isFinite(state.heaveM()),
                "NaN/Infinity inputs must never poison BodyResponse.State");
    }

    private static void verifyLiveTrafficBodyResponse() throws IOException {
        String json = new String(
                Files.readAllBytes(resolveFile("assets/routes/lagos/ikoyi_lekki_link.v2.json")),
                StandardCharsets.UTF_8
        );
        PackResult res = CityPack.load(json);
        require(res.isLoaded(), "Failed to load ikoyi_lekki_link.v2.json: " + res.reason());

        JourneySimulation sim = new JourneySimulation(WorldProfile.LAGOS);
        sim.setChapterPlan(new PackChapterPlan(res.pack()));
        sim.setMotionMetricV2(true);
        sim.setTrafficDemand(1.6);

        boolean sawPitch = false;
        boolean sawRoll = false;
        boolean sawHeave = false;
        java.util.HashMap<Long, Integer> brakeStreaks = new java.util.HashMap<>();
        for (int i = 0; i < 600; i++) {
            sim.advance(0.1, false, 70);
            for (TrafficSimulation.Vehicle car : sim.traffic()) {
                require(Double.isFinite(car.pitchDeg()) && Math.abs(car.pitchDeg()) <= BodyResponse.MAX_PITCH_DEG,
                        "Traffic pitch out of bounds: " + car.pitchDeg());
                require(Double.isFinite(car.rollDeg()) && Math.abs(car.rollDeg()) <= BodyResponse.MAX_ROLL_DEG,
                        "Traffic roll out of bounds: " + car.rollDeg());
                require(Double.isFinite(car.heaveM()) && Math.abs(car.heaveM()) <= BodyResponse.MAX_HEAVE_M,
                        "Traffic heave out of bounds: " + car.heaveM());
                if (car.braking && car.longitudinalAccel() < -0.5) {
                    int streak = brakeStreaks.getOrDefault(car.id, 0) + 1;
                    brakeStreaks.put(car.id, streak);
                    if (streak >= 4) {
                        require(car.pitchDeg() > 0.0,
                                "Sustained braking (" + streak + " ticks) must pitch nose-down (> 0), got " + car.pitchDeg());
                        sawPitch = true;
                    }
                } else {
                    brakeStreaks.put(car.id, 0);
                }
                if (Math.abs(car.rollDeg()) > 0.02) {
                    sawRoll = true;
                }
                if (Math.abs(car.heaveM()) > 0.001) {
                    sawHeave = true;
                }
            }
        }
        require(sawPitch && sawRoll && sawHeave,
                "Expected live Ikoyi traffic to exhibit pitch=" + sawPitch + ", roll=" + sawRoll + ", heave=" + sawHeave);

        // Verify exact canonical tick parity (30 Hz vs 120 Hz) for traffic BodyResponse
        JourneySimulation s30 = new JourneySimulation(WorldProfile.LAGOS);
        JourneySimulation s120 = new JourneySimulation(WorldProfile.LAGOS);
        s30.setMotionMetricV2(true);
        s120.setMotionMetricV2(true);
        for (int step = 0; step < 300; step++) {
            s30.advance(1.0 / 30.0, false, 75);
            for (int sub = 0; sub < 4; sub++) {
                s120.advance(1.0 / 120.0, false, 75);
            }
        }
        List<TrafficSimulation.Vehicle> c30 = s30.traffic();
        List<TrafficSimulation.Vehicle> c120 = s120.traffic();
        require(!c30.isEmpty() && c30.size() == c120.size(), "Traffic count mismatch across 30/120 Hz");
        for (int i = 0; i < c30.size(); i++) {
            requireNear(c30.get(i).pitchDeg(), c120.get(i).pitchDeg(), 1e-11, "30/120 Hz traffic pitch parity");
            requireNear(c30.get(i).rollDeg(), c120.get(i).rollDeg(), 1e-11, "30/120 Hz traffic roll parity");
            requireNear(c30.get(i).heaveM(), c120.get(i).heaveM(), 1e-11, "30/120 Hz traffic heave parity");
        }
    }

    private static void verifyVehicleModelsConsolidationAndTiers() throws IOException {
        String vmSrc = new String(
                Files.readAllBytes(resolveFile("core/src/main/java/com/sprocky/longwayhome/core/VehicleModels.java")),
                StandardCharsets.UTF_8
        );
        require(vmSrc.contains("class DynamicBucket") && vmSrc.contains("flushDynamicBucket("),
                "VehicleModels must consolidate non-door dynamic-material parts via DynamicBucket");
        require(vmSrc.contains("sprungBody.id = \"sprung_body\";")
                && vmSrc.contains("car.sprungBody.rotation.setEulerAngles(0.0F, pitchDeg, rollDeg);"),
                "VehicleModels must isolate sprung_body for pitch/roll while keeping wheel roots grounded");
        require(vmSrc.contains("\"wheels_static\"") && vmSrc.contains("\"lamps_static\"")
                && vmSrc.contains("TIER_NEAR") && vmSrc.contains("TIER_MID") && vmSrc.contains("TIER_FAR"),
                "VehicleModels must implement consolidated 3-tier distance LOD (wheels_static + lamps_static)");
        require(vmSrc.contains("final ColorAttribute headlightEmissive;")
                && vmSrc.contains("final ColorAttribute brakeEmissive;"),
                "VehicleModels.Car must pre-cache dynamic material ColorAttributes (zero per-frame getMaterial lookup)");

        String appSrc = new String(
                Files.readAllBytes(resolveFile("core/src/main/java/com/sprocky/longwayhome/core/JourneyApplication.java")),
                StandardCharsets.UTF_8
        );
        require(appSrc.contains("BodyResponse.State heroBody") && appSrc.contains("this.vehicles.lastFrameDrawCalls()"),
                "JourneyApplication must drive hero BodyResponse and expose vehicleDrawCalls diagnostics");
    }
}
