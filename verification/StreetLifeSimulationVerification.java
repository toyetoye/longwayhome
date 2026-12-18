package verification;

import com.sprocky.longwayhome.core.GaitPose;
import com.sprocky.longwayhome.core.JourneySimulation;
import com.sprocky.longwayhome.core.RouteMotion;
import com.sprocky.longwayhome.core.StreetLifeSimulation;
import com.sprocky.longwayhome.core.TrafficSimulation;
import com.sprocky.longwayhome.core.WorldProfile;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Renderer-independent behaviour checks using the actual journey and traffic. */
public final class StreetLifeSimulationVerification {
    private static int passed;
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    private static void check(String name, Runnable body) {
        body.run(); passed++; System.out.println("PASS " + name);
    }
    private static void advance(JourneySimulation world, double seconds) {
        for (double left = seconds; left > 1e-9; left -= 1.0 / 60)
            world.advance(Math.min(left, 1.0 / 60), false, 50);
    }
    private static void noCarOverlap(JourneySimulation world) {
        for (StreetLifeSimulation.Person person : world.pedestrians()) {
            require(Math.abs(person.x - world.lateral()) >= 1.4
                            || Math.abs(person.z - world.position()) >= JourneySimulation.FRONT + .3,
                    "Pedestrian overlaps hero at t=" + world.time() + " person=" + person.id);
            for (TrafficSimulation.Vehicle car : world.traffic()) {
                double halfX = car.kind == 0 ? 1.4 : JourneySimulation.FRONT + .3;
                double halfZ = car.kind == 0 ? JourneySimulation.FRONT + .3 : 1.4;
                require(Math.abs(person.x - car.x) >= halfX || Math.abs(person.z - car.z) >= halfZ,
                        "Pedestrian overlaps car at t=" + world.time() + " person=" + person.id + " car=" + car.id);
            }
        }
    }
    private static String number(String json, String key, double value) {
        String token = '"' + key + "\":";
        int start = json.indexOf(token) + token.length();
        require(start >= token.length(), "Missing fixture key " + key);
        int end = start;
        while (end < json.length() && "0123456789.eE+-".indexOf(json.charAt(end)) >= 0) end++;
        return json.substring(0, start) + value + json.substring(end);
    }
    private static String firstRoadCar(String json, double z, double speed) {
        int start = json.indexOf("{\"vId\":");
        int end = json.indexOf('}', start) + 1;
        require(start >= 0 && end > start, "Road car fixture missing");
        String car = json.substring(start, end);
        car = number(car, "vZ", z); car = number(car, "vSpeed", speed); car = number(car, "vCommitted", 0);
        return json.substring(0, start) + car + json.substring(end);
    }

    public static void main(String[] args) {
        check("Walk to the curb, start on early red, finish before main green", () -> {
            JourneySimulation world = new JourneySimulation();
            Map<Long, StreetLifeSimulation.State> previous = new HashMap<>();
            int starts = 0, finishes = 0;
            double walked = 0;
            for (int i = 0; i < 120 * 90; i++) {
                world.advance(1.0 / 120, false, 50);
                for (StreetLifeSimulation.Person person : world.pedestrians()) {
                    StreetLifeSimulation.State old = previous.put(person.id, person.state);
                    if (person.state == StreetLifeSimulation.State.WALKING) walked += person.speed / 120;
                    if (person.state == StreetLifeSimulation.State.CROSSING && old != person.state) {
                        JourneySimulation.Chunk chunk = world.chunkAt(person.crosswalkZ());
                        require(world.phase(chunk) == JourneySimulation.Phase.RED && world.cycle(chunk) <= 1.01,
                                "Crossing started outside its admission window");
                        require(Math.abs(person.z - person.crosswalkZ()) <= .361, "Person missed the actual zebra");
                        starts++;
                    }
                    if (old == StreetLifeSimulation.State.CROSSING && person.state != old) {
                        require(Math.abs(Math.abs(person.x) - 7.5) < .0001, "Crossing ended before the opposite curb");
                        require(world.time() - person.crossingStartedAt() < 9.4, "Crossing exceeded its reserved clearance time");
                        JourneySimulation.Chunk chunk = world.chunkAt(person.crosswalkZ());
                        require(world.cycle(chunk) < 11.01, "Crossing did not clear before main green");
                        finishes++;
                    }
                }
                noCarOverlap(world);
            }
            require(starts >= 3 && finishes >= 3 && walked > 100, "Street life did not exercise real walking and crossings");
        });

        check("Occupied zebra blocks committed hero and oncoming car after the phase changes", () -> {
            JourneySimulation base = new JourneySimulation();
            advance(base, .7);
            require(base.pedestrians().stream().anyMatch(p -> p.chunkId == 0 && p.state == StreetLifeSimulation.State.CROSSING),
                    "Early-red fixture did not contain a crossing");
            String save = number(base.toJson(), "position", 48.6);
            save = number(save, "speed", 0); save = number(save, "time", 16); save = number(save, "committed", 0);
            save = firstRoadCar(save, 61, 0);
            JourneySimulation late = new JourneySimulation();
            require(late.restore(save), "Late-crossing checkpoint rejected");
            require(late.nextSignal() == null || late.nextSignal().id != 0, "Fixture did not bypass normal signal handling");
            boolean heroStopped = false, oncomingStopped = false, released = false;
            for (int i = 0; i < 120 * 11; i++) {
                late.advance(1.0 / 120, false, 50);
                boolean occupied = late.streetLife().blocksMain(late.chunkAt(55));
                if (occupied) {
                    require(late.front() < 55, "Committed hero drove into occupied zebra");
                    for (TrafficSimulation.Vehicle car : late.traffic()) if (car.id == 1) {
                        require(car.z - JourneySimulation.FRONT > 55.4, "Committed oncoming car entered occupied zebra");
                        if (car.speed < .03 && late.time() > 18) oncomingStopped = true;
                    }
                    if (late.speed() < .03 && late.time() > 18) heroStopped = true;
                } else if (late.speed() > 1) released = true;
                noCarOverlap(late);
            }
            require(heroStopped && oncomingStopped && released, "Late crossing did not stop and then release both lanes");
        });

        check("Pedestrians wait when committed vehicles cannot clear or stop safely", () -> {
            JourneySimulation base = new JourneySimulation();
            String save = number(base.toJson(), "position", 49);
            save = number(save, "speed", 8); save = number(save, "committed", 0);
            save = firstRoadCar(save, 61, 8);
            JourneySimulation occupied = new JourneySimulation();
            require(occupied.restore(save), "Approaching-vehicle fixture rejected");
            for (int i = 0; i < 120 * 2; i++) {
                occupied.advance(1.0 / 120, false, 50);
                for (StreetLifeSimulation.Person person : occupied.pedestrians())
                    if (person.chunkId == 0) require(person.state != StreetLifeSimulation.State.CROSSING,
                            "A pedestrian stepped into vehicles already committed to the zebra");
                noCarOverlap(occupied);
            }
            require(occupied.pedestrians().stream().anyMatch(p -> p.chunkId == 0 && p.waitingToCross()),
                    "Pedestrian did not wait at the curb for a later safe window");
        });

        check("Checkpoint resumes the exact actors, walking phase and future motion", () -> {
            JourneySimulation first = new JourneySimulation();
            advance(first, 3.7);
            require(first.pedestrians().stream().anyMatch(p -> p.state == StreetLifeSimulation.State.CROSSING), "Mid-crossing fixture missing");
            String checkpoint = first.toJson();
            JourneySimulation second = new JourneySimulation();
            require(second.restore(checkpoint), "Populated checkpoint rejected");
            require(second.toJson().equals(checkpoint), "Restored actors or checkpoint frontier changed");
            for (int i = 0; i < 60 * 140; i++) {
                first.advance(1.0 / 60, false, 50); second.advance(1.0 / 60, false, 50);
                if (i % 120 == 0) require(first.toJson().equals(second.toJson()), "Resumed street life diverged at " + first.time());
            }
            String paused = second.toJson();
            second.advance(0, false, 50);
            require(paused.equals(second.toJson()), "Zero elapsed time moved persistent people");
        });

        check("Streaming remains bounded with no visible actor births, removals or jumps", () -> {
            JourneySimulation world = new JourneySimulation();
            Map<Long, double[]> previous = new HashMap<>();
            int born = 0, retired = 0, maximum = 0;
            for (StreetLifeSimulation.Person person : world.pedestrians()) previous.put(person.id, new double[]{person.x, person.z});
            for (int i = 0; i < 60 * 720; i++) {
                world.advance(1.0 / 60, false, 50);
                Map<Long, double[]> now = new HashMap<>();
                Set<Long> ids = new HashSet<>();
                for (StreetLifeSimulation.Person person : world.pedestrians()) {
                    require(ids.add(person.id), "Duplicate pedestrian id");
                    require(Double.isFinite(person.x + person.z + person.walkingPhase + person.speed), "Nonfinite pedestrian state");
                    double[] old = previous.remove(person.id);
                    if (old == null) {
                        require(Math.abs(person.z - world.position()) > 500, "Pedestrian appeared inside camera buffer"); born++;
                    } else require(Math.hypot(person.x - old[0], person.z - old[1]) <= 2.01 / 60,
                            "Pedestrian teleported or exceeded walk speed");
                    now.put(person.id, new double[]{person.x, person.z});
                }
                for (double[] gone : previous.values()) {
                    require(Math.abs(gone[1] - world.position()) > 600, "Pedestrian disappeared inside camera buffer"); retired++;
                }
                previous = now;
                maximum = Math.max(maximum, now.size());
                require(now.size() <= StreetLifeSimulation.MAX_PEOPLE, "Unbounded street population");
                if (i % 6 == 0) noCarOverlap(world);
            }
            require(born >= 8 && retired >= 4 && maximum > 4, "Long-run test did not exercise population streaming: born="
                    + born + " retired=" + retired + " maximum=" + maximum + " position=" + world.position());
            System.out.println("Streaming evidence: " + born + " births, " + retired + " removals, max " + maximum
                    + " people across " + Math.round(world.position()) + " world units");
        });

        check("Appearance, walking speeds and visits vary while remaining deterministic", () -> {
            JourneySimulation first = new JourneySimulation(), second = new JourneySimulation();
            require(first.toJson().equals(second.toJson()), "Same route seed created inconsistent initial actors");
            Set<Integer> styles = new HashSet<>(); Set<Double> speeds = new HashSet<>();
            for (StreetLifeSimulation.Person p : first.pedestrians()) { styles.add(p.style); speeds.add(p.cruise); }
            require(styles.size() >= 3 && speeds.size() >= 4, "Pedestrian variation is missing");
            advance(first, 30); advance(second, 30);
            require(first.toJson().equals(second.toJson()), "Seeded street evolution is nondeterministic");
        });

        check("Malformed pedestrian checkpoints recover to a bounded pavement population", () -> {
            JourneySimulation original = new JourneySimulation(); advance(original, 3.7);
            String corrupt = number(original.toJson(), "pX", 1000);
            JourneySimulation recovered = new JourneySimulation();
            require(recovered.restore(corrupt), "Recoverable street data invalidated the whole journey");
            require(!recovered.pedestrians().isEmpty() && recovered.pedestrians().size() <= StreetLifeSimulation.MAX_PEOPLE,
                    "Street checkpoint fallback lost its population bound");
            for (StreetLifeSimulation.Person p : recovered.pedestrians())
                require(Math.abs(p.x) >= 7.5 && p.state != StreetLifeSimulation.State.CROSSING,
                        "Corrupt street checkpoint spawned a pedestrian into the road");
            noCarOverlap(recovered);
        });

        check("Metric v2 width footprints maintain clear car separation", () -> {
            JourneySimulation metricWorld = new JourneySimulation(WorldProfile.LAGOS);
            metricWorld.setMotionMetricV2(true);
            TrafficSimulation traffic = metricWorld.trafficSimulation();
            StreetLifeSimulation street = metricWorld.streetLife();
            for (int i = 0; i < 60; i++) {
                metricWorld.advance(0.5, false, 70);
                for (StreetLifeSimulation.Person person : metricWorld.pedestrians()) {
                    double pm = street.metricLateral(person);
                    require(Math.abs(pm - metricWorld.metricLateral()) >= 1.35
                                    || Math.abs(person.z - metricWorld.position()) >= JourneySimulation.FRONT + 0.2,
                            "Metric pedestrian overlaps hero at t=" + metricWorld.time() + " person=" + person.id);
                    for (TrafficSimulation.Vehicle car : metricWorld.traffic()) {
                        double cm = traffic.metricLateral(car);
                        double halfX = !car.crossing() ? (car.halfWidth() + 0.35) : (car.halfLength() + 0.3);
                        double halfZ = !car.crossing() ? (car.halfLength() + 0.3) : 1.35;
                        require(Math.abs(pm - cm) >= halfX || Math.abs(person.z - car.z) >= halfZ,
                                "Metric pedestrian overlaps car at t=" + metricWorld.time()
                                        + " person=" + person.id + " car=" + car.id);
                    }
                }
            }
        });

        check("G06: Blocked and waiting walkers have zero walkingPhase advance", () -> {
            for (WorldProfile profile : new WorldProfile[]{WorldProfile.RIVERSIDE, WorldProfile.LAGOS}) {
                JourneySimulation sim = new JourneySimulation(profile);
                Map<Long, Double> prevPhase = new HashMap<>();
                Map<Long, StreetLifeSimulation.State> prevState = new HashMap<>();
                int stationaryObserved = 0;
                int movingObserved = 0;
                double substep = 1.0 / 120.0;
                for (int step = 0; step < 2400; step++) {
                    sim.advance(substep, false, 70);
                    for (StreetLifeSimulation.Person p : sim.pedestrians()) {
                        Double before = prevPhase.get(p.id);
                        StreetLifeSimulation.State was = prevState.get(p.id);
                        if (before != null && was != null) {
                            if (p.speed == 0.0 && was == p.state) {
                                require(Double.doubleToLongBits(p.walkingPhase) == Double.doubleToLongBits(before),
                                        profile.id + " blocked/waiting walker phase changed: was=" + was + " now=" + p.state
                                                + " before=" + before + " after=" + p.walkingPhase);
                                require(p.lastMetricStep == 0.0, profile.id + " stationary walker had non-zero metric step");
                                stationaryObserved++;
                            } else if (p.speed > 0.0) {
                                require(p.lastMetricStep > 0.0, profile.id + " moving walker missing metric step");
                                movingObserved++;
                            }
                        }
                        prevPhase.put(p.id, p.walkingPhase);
                        prevState.put(p.id, p.state);
                    }
                }
                require(stationaryObserved > 100 && movingObserved > 100,
                        profile.id + " insufficient observations: stationary=" + stationaryObserved + " moving=" + movingObserved);
            }
        });

        check("G06: Distance-driven foot-locked gait keeps planted stance foot drift <= 2 cm", () -> {
            GaitPose pose = new GaitPose();
            double thigh = 0.43;
            double shin = 0.42;
            double[] stanceAnchorWorld = {Double.NaN, Double.NaN};
            boolean[] wasStance = {false, false};
            double maxFootDrift = 0.0;

            double bodyDist = 0.0;
            double phase = 0.0;
            double dt = 1.0 / 60.0;
            for (int step = 0; step < 600; step++) {
                // Vary walking speed realistically across pavement and crossing warp
                double speed = (step < 300) ? 1.65 : (1.85 + 0.35 * Math.sin(step * 0.07));
                double ds = speed * dt;
                bodyDist += ds;
                phase = (phase + ds * GaitPose.PHASE_PER_METER) % (Math.PI * 2.0);
                pose.evaluate(phase, 1.0, thigh, shin);

                for (int k = 0; k < 2; k++) {
                    double thighLenActual = Math.hypot(pose.kneeY[k] - pose.hipY, pose.kneeZ[k]);
                    double shinLenActual = Math.hypot(pose.footY[k] - pose.kneeY[k], pose.footZ[k] - pose.kneeZ[k]);
                    require(Math.abs(thighLenActual - thigh) < 1.0e-3,
                            "Thigh bone stretch detected: " + thighLenActual);
                    require(Math.abs(shinLenActual - shin) < 1.0e-3,
                            "Shin bone stretch detected: " + shinLenActual);
                    require(pose.kneeZ[k] >= Math.min(0.0, pose.footZ[k]) - 1.0e-4,
                            "Backward knee snap detected: kneeZ=" + pose.kneeZ[k]);

                    if (pose.stance[k]) {
                        double worldFootZ = bodyDist + pose.footZ[k];
                        if (!wasStance[k]) {
                            stanceAnchorWorld[k] = worldFootZ;
                        } else {
                            double drift = Math.abs(worldFootZ - stanceAnchorWorld[k]);
                            if (drift > maxFootDrift) {
                                maxFootDrift = drift;
                            }
                            require(drift <= 0.02, "Stance foot drift exceeded 2cm: " + drift + "m at step=" + step);
                        }
                        wasStance[k] = true;
                    } else {
                        wasStance[k] = false;
                        stanceAnchorWorld[k] = Double.NaN;
                    }
                }
            }
            require(maxFootDrift <= 0.005, "Expected sub-5mm stance foot lock, got " + maxFootDrift);
        });

        check("G06: Singularity-free vertical limb basis is orthonormal and continuous through (0,-1,0)", () -> {
            float[] m = new float[9];
            float[][] dirs = {
                    {0f, -1f, 0f}, {0f, 1f, 0f}, {1f, 0f, 0f}, {-1f, 0f, 0f},
                    {0f, 0f, 1f}, {0f, 0f, -1f}, {0.3f, -0.92f, 0.25f}, {-0.96f, 0.2f, 0.19f}
            };
            for (float[] d : dirs) {
                require(GaitPose.buildLimbBasis(d[0], d[1], d[2], m), "buildLimbBasis returned false");
                assertOrthonormalBasis(m, d[0], d[1], d[2]);
            }

            // Sweep smoothly through straight-down (0, -1, 0) and assert continuous basis X with zero flip
            float prevXx = 0f;
            for (int deg = -180; deg <= 180; deg += 2) {
                double rad = Math.toRadians(deg);
                float dy = (float) -Math.cos(rad);
                float dz = (float) Math.sin(rad);
                require(GaitPose.buildLimbBasis(0f, dy, dz, m), "Sweep basis failed at deg=" + deg);
                assertOrthonormalBasis(m, 0f, dy, dz);
                if (deg > -180) {
                    require(Math.abs(m[0] - prevXx) < 1.0e-4f, "Basis flip at deg=" + deg);
                }
                prevXx = m[0];
            }
        });
        System.out.println("Street life verification: " + passed + " groups PASS");
    }

    private static void assertOrthonormalBasis(float[] m, float dx, float dy, float dz) {
        double len = Math.sqrt((double) dx * dx + (double) dy * dy + (double) dz * dz);
        double ux = dx / len;
        double uy = dy / len;
        double uz = dz / len;
        for (float v : m) {
            require(Float.isFinite(v), "Non-finite basis element");
        }
        // Columns X=[0..2], Y=[3..5], Z=[6..8]
        require(Math.abs(m[3] - ux) < 1e-5 && Math.abs(m[4] - uy) < 1e-5 && Math.abs(m[5] - uz) < 1e-5,
                "Y column does not match direction");
        for (int c = 0; c < 3; c++) {
            double norm = Math.hypot(m[c * 3], Math.hypot(m[c * 3 + 1], m[c * 3 + 2]));
            require(Math.abs(norm - 1.0) < 1e-5, "Column " + c + " not unit length: " + norm);
        }
        double dotXY = m[0] * m[3] + m[1] * m[4] + m[2] * m[5];
        double dotYZ = m[3] * m[6] + m[4] * m[7] + m[5] * m[8];
        double dotXZ = m[0] * m[6] + m[1] * m[7] + m[2] * m[8];
        require(Math.abs(dotXY) < 1e-5 && Math.abs(dotYZ) < 1e-5 && Math.abs(dotXZ) < 1e-5,
                "Columns not orthogonal");
        double det = m[0] * (m[4] * m[8] - m[5] * m[7])
                - m[3] * (m[1] * m[8] - m[2] * m[7])
                + m[6] * (m[1] * m[5] - m[2] * m[4]);
        require(Math.abs(det - 1.0) < 1e-5, "Basis determinant must be +1, got " + det);
    }
}
