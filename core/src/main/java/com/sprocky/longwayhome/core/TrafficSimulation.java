package com.sprocky.longwayhome.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small persistent traffic population in world coordinates. Cars are born and
 * retired beyond the maximum supported camera envelope, never recycled in view. */
public final class TrafficSimulation {
    public static final double ROAD_RANGE = 500, CROSS_RANGE = 320;
    public static final int MAX_VEHICLES = 48;
    private static final double BODY = 5.1, GAP = 2.4, ACCEL = 2.1, BRAKE = 4;
    private static final String[] COLORS = {"799b96", "b7bdaf", "b17b5c", "587780", "e6d4a8", "799371"};

    /** Public fields are read-only to callers; only this simulation mutates them. */
    public static final class Vehicle {
        public final long id;
        public final int kind, chunkId, modelIndex;
        public final String color;
        public final double yaw, cruise;
        public double x, z, speed, distance;
        public boolean braking;
        private int committed = -1;
        // kind: 0 = main road, facing -Z; 1 = cross east, +X; 2 = cross west, -X.
        private Vehicle(long id, int kind, int chunkId, int modelIndex, double cruise,
                        double x, double z, double speed, double distance, int committed) {
            this.id = id; this.kind = kind; this.chunkId = chunkId; this.modelIndex = modelIndex;
            this.cruise = cruise; this.x = x; this.z = z; this.speed = speed; this.distance = distance;
            this.committed = committed; this.yaw = kind == 0 ? 180 : kind == 1 ? 90 : -90;
            this.color = COLORS[(int) Math.floorMod(id, COLORS.length)];
        }
        public boolean crossing() { return kind != 0; }
        public boolean enteredJunction() { return kind != 0 && committed == chunkId; }
    }
    private static final class Junction {
        final JourneySimulation.Chunk chunk;
        double nextEast, nextWest;
        Junction(JourneySimulation.Chunk chunk, double nextEast, double nextWest) {
            this.chunk = chunk; this.nextEast = nextEast; this.nextWest = nextWest;
        }
    }

    private final JourneySimulation world;
    private final ArrayList<Vehicle> cars = new ArrayList<>();
    private final List<Vehicle> readOnlyCars = Collections.unmodifiableList(cars);
    private final Map<Integer, Junction> junctions = new HashMap<>();
    private long nextId = 1;
    private double nextRoad, lastSync = -1000;
    private final double[] oldCoordinates = new double[MAX_VEHICLES];

    TrafficSimulation(JourneySimulation world) { this.world = world; reset(); }
    public List<Vehicle> vehicles() { return readOnlyCars; }
    public int activeJunctionCount() { return junctions.size(); }

    void reset() {
        cars.clear(); junctions.clear(); nextId = 1;
        nextRoad = world.time() + 8; lastSync = -1000;
        // A new/restored old-format journey starts with an already-populated world.
        // This runs before its first frame. Subsequent arrivals enter outside view.
        spawnRoad(world.position() + 125);
        spawnRoad(world.position() + 310);
        syncJunctions(true);
    }
    private Vehicle vehicle(int kind, int chunkId, double x, double z) {
        long id = nextId++;
        int model = (int) Math.floorMod(id + chunkId, 3);
        double speed = kind == 0 ? 8.1 + JourneySimulation.noise(id * 17 + world.profile().seed) * 1.4 : 6.5;
        return new Vehicle(id, kind, chunkId, model, speed, x, z, speed, 0, -1);
    }
    private void spawnRoad(double z) {
        if (cars.size() < MAX_VEHICLES) cars.add(vehicle(0, -1, -2.6, z));
    }
    private void spawnCross(Junction junction, int kind, boolean initial) {
        if (cars.size() >= MAX_VEHICLES) return;
        int direction = kind == 1 ? 1 : -1;
        double from = initial ? (kind == 1 ? 45 : 78) : CROSS_RANGE;
        double x = -direction * from;
        for (Vehicle car : cars) if (car.kind == kind && car.chunkId == junction.chunk.id && Math.abs(car.x - x) < 15) return;
        cars.add(vehicle(kind, junction.chunk.id, x, junction.chunk.stopLine() + 10 - direction * 2.6));
    }
    private void syncJunctions(boolean initial) {
        double now = world.time(), p = world.position();
        for (JourneySimulation.Chunk c : world.chunksNear(ROAD_RANGE, ROAD_RANGE)) {
            if (c.terrain != JourneySimulation.Terrain.TOWN || Math.abs(c.stopLine() + 10 - p) > ROAD_RANGE) continue;
            if (!junctions.containsKey(c.id)) {
                Junction j = new Junction(c, now + 20 + JourneySimulation.noise(c.seed) * 7,
                        now + 25 + JourneySimulation.noise(c.seed + 17) * 8);
                junctions.put(c.id, j); spawnCross(j, 1, initial); spawnCross(j, 2, initial);
            }
        }
        Iterator<Junction> iterator = junctions.values().iterator();
        while (iterator.hasNext()) {
            Junction j = iterator.next();
            if (Math.abs(j.chunk.stopLine() + 10 - p) > ROAD_RANGE + 80) iterator.remove();
        }
        lastSync = now;
    }
    boolean hasCrossing(int id) {
        for (Vehicle car : cars) if (car.kind != 0 && car.chunkId == id && Math.abs(car.x) < 28) return true;
        return false;
    }
    boolean blocksMain(JourneySimulation.Chunk chunk) {
        for (Vehicle car : cars) if (car.kind != 0 && car.chunkId == chunk.id
                && car.committed == chunk.id && Math.abs(car.x) < 13.8) return true;
        return false;
    }
    private boolean mainClear(JourneySimulation.Chunk chunk) {
        double center = chunk.stopLine() + 10;
        if (Math.abs(world.lateral()) < 7 && Math.abs(world.position() - center) < 11.3) return false;
        for (Vehicle car : cars) if (car.kind == 0 && Math.abs(car.z - center) < 11.3) return false;
        return true;
    }
    void advance(double dt) {
        double now = world.time(), hero = world.position();
        if (now - lastSync >= .5) syncJunctions(false);
        if (now >= nextRoad) {
            spawnRoad(hero + ROAD_RANGE);
            nextRoad = now + 12 + JourneySimulation.noise(nextId * 29 + world.profile().seed) * 5;
        }
        for (Junction j : junctions.values()) {
            if (now >= j.nextEast) { spawnCross(j, 1, false); j.nextEast = now + 33 + JourneySimulation.noise(j.chunk.seed + nextId * 7) * 7; }
            if (now >= j.nextWest) { spawnCross(j, 2, false); j.nextWest = now + 35 + JourneySimulation.noise(j.chunk.seed + nextId * 13) * 7; }
        }
        // Using previous-neighbour positions is conservative: a follower never relies
        // on its leader advancing during the same step to maintain its safe gap.
        for (int i = 0; i < cars.size(); i++) oldCoordinates[i] = cars.get(i).kind == 0 ? -cars.get(i).z : cars.get(i).x * (cars.get(i).kind == 1 ? 1 : -1);
        for (int i = 0; i < cars.size(); i++) {
            Vehicle car = cars.get(i);
            double target = car.cruise, distanceLimit = Double.POSITIVE_INFINITY;
            if (car.kind == 0) {
                // An occupied zebra remains an obstacle even after an amber
                // commitment or an unusually late pedestrian clearance.
                distanceLimit = world.streetLife().distanceLimit(car.z, -1, car.x);
                JourneySimulation.Chunk signal = world.signalAhead(car.z, -1, car.committed);
                if (signal != null) {
                    double gap = car.z - JourneySimulation.FRONT - (signal.stopLine() + 19) - .8;
                    JourneySimulation.Phase phase = world.phase(signal);
                    boolean blocked = blocksMain(signal) || world.streetLife().blocksMain(signal);
                    if (phase == JourneySimulation.Phase.AMBER && gap < car.speed * car.speed / (2 * BRAKE) + 1 && !blocked) car.committed = signal.id;
                    else if (phase != JourneySimulation.Phase.GREEN || blocked) distanceLimit = Math.min(distanceLimit, Math.max(0, gap));
                }
            } else {
                Junction junction = junctions.get(car.chunkId);
                if (junction != null && car.committed != car.chunkId) {
                    int direction = car.kind == 1 ? 1 : -1;
                    double gap = -10 - JourneySimulation.FRONT - .8 - car.x * direction;
                    double cycle = world.cycle(junction.chunk);
                    boolean green = cycle >= 4 && cycle < 6.5 && mainClear(junction.chunk);
                    boolean amber = cycle >= 6.5 && cycle < 7.1 && mainClear(junction.chunk);
                    if ((green && gap <= .03) || (amber && gap < car.speed * car.speed / (2 * BRAKE) + .3)) car.committed = car.chunkId;
                    else if (!green) distanceLimit = Math.max(0, gap);
                    if (gap < -.02 && green) car.committed = car.chunkId;
                }
            }
            for (int j = 0; j < cars.size(); j++) {
                if (i == j) continue;
                Vehicle other = cars.get(j);
                if (other.kind != car.kind || (car.kind != 0 && other.chunkId != car.chunkId)) continue;
                double ahead = oldCoordinates[j] - oldCoordinates[i];
                if (ahead > 0) distanceLimit = Math.min(distanceLimit, Math.max(0, ahead - BODY - GAP));
            }
            if (Double.isFinite(distanceLimit)) target = Math.min(target, Math.sqrt(2 * 3.25 * Math.max(0, distanceLimit - .012)));
            double previous = car.speed;
            car.speed = Math.max(0, car.speed + JourneySimulation.clamp(target - car.speed, -BRAKE * dt, ACCEL * dt));
            double move = (previous + car.speed) * .5 * dt;
            if (move > distanceLimit) { move = Math.max(0, distanceLimit); car.speed = 0; }
            car.braking = car.speed < previous - 1e-5 || car.speed < .05;
            car.distance += move;
            if (car.kind == 0) car.z -= move; else car.x += move * (car.kind == 1 ? 1 : -1);
        }
        Iterator<Vehicle> iterator = cars.iterator();
        while (iterator.hasNext()) {
            Vehicle car = iterator.next();
            boolean gone = car.kind == 0 ? car.z < hero - ROAD_RANGE
                    : Math.abs(car.z - hero) > ROAD_RANGE + 80 || car.x * (car.kind == 1 ? 1 : -1) > CROSS_RANGE;
            if (gone) iterator.remove();
        }
    }
    String toJsonFields() {
        StringBuilder out = new StringBuilder(4096);
        out.append("\"trafficVersion\":1,\"trafficNextId\":").append(nextId)
                .append(",\"trafficNextRoad\":").append(nextRoad)
                .append(",\"trafficLastSync\":").append(lastSync).append(",\"trafficVehicles\":[");
        for (int i = 0; i < cars.size(); i++) {
            Vehicle c = cars.get(i); if (i > 0) out.append(',');
            out.append("{\"vId\":").append(c.id).append(",\"vKind\":").append(c.kind)
                    .append(",\"vChunk\":").append(c.chunkId).append(",\"vModel\":").append(c.modelIndex)
                    .append(",\"vCruise\":").append(c.cruise).append(",\"vX\":").append(c.x)
                    .append(",\"vZ\":").append(c.z).append(",\"vSpeed\":").append(c.speed)
                    .append(",\"vDistance\":").append(c.distance).append(",\"vCommitted\":").append(c.committed).append('}');
        }
        out.append("],\"trafficJunctions\":[");
        boolean comma = false;
        ArrayList<Integer> ids = new ArrayList<>(junctions.keySet()); Collections.sort(ids);
        for (Integer id : ids) {
            Junction j = junctions.get(id); if (comma) out.append(','); comma = true;
            out.append("{\"jId\":").append(j.chunk.id).append(",\"jZ\":").append(j.chunk.start)
                    .append(",\"jEast\":").append(j.nextEast).append(",\"jWest\":").append(j.nextWest).append('}');
        }
        return out.append(']').toString();
    }
    boolean restore(String json) {
        if (JourneySimulation.number(json, "trafficVersion", -1) != 1) return false;
        ArrayList<Vehicle> restored = new ArrayList<>();
        Map<Integer, Junction> restoredJunctions = new HashMap<>();
        // ICU on Android requires both object delimiters to be literal, including the closing brace.
        Matcher entries = Pattern.compile(Pattern.quote("{\"vId\":") + "[^{}]+" + Pattern.quote("}")).matcher(json);
        long highest = 0;
        while (entries.find()) {
            if (restored.size() >= MAX_VEHICLES) return false;
            String e = entries.group();
            long id = (long) JourneySimulation.number(e, "vId", -1);
            int kind = (int) JourneySimulation.number(e, "vKind", -1), chunk = (int) JourneySimulation.number(e, "vChunk", -1);
            double x = JourneySimulation.number(e, "vX", Double.NaN), z = JourneySimulation.number(e, "vZ", Double.NaN);
            double cruise = JourneySimulation.number(e, "vCruise", -1), distance = JourneySimulation.number(e, "vDistance", -1);
            if (id < 1 || kind < 0 || kind > 2 || !Double.isFinite(x) || !Double.isFinite(z)
                    || Math.abs(z - world.position()) > ROAD_RANGE + 100 || Math.abs(x) > CROSS_RANGE + 10
                    || cruise < 1 || cruise > 12 || distance < 0) return false;
            for (Vehicle c : restored) if (c.id == id) return false;
            highest = Math.max(highest, id);
            restored.add(new Vehicle(id, kind, chunk, (int) JourneySimulation.clamp(JourneySimulation.number(e, "vModel", 0), 0, 2),
                    cruise, x, z, JourneySimulation.clamp(JourneySimulation.number(e, "vSpeed", 0), 0, cruise), distance,
                    (int) JourneySimulation.number(e, "vCommitted", -1)));
        }
        entries = Pattern.compile(Pattern.quote("{\"jId\":") + "[^{}]+" + Pattern.quote("}")).matcher(json);
        while (entries.find()) {
            if (restoredJunctions.size() > 16) return false;
            String e = entries.group(); int id = (int) JourneySimulation.number(e, "jId", -1);
            double at = JourneySimulation.number(e, "jZ", -1);
            if (at < 0 || Math.abs(at + 62 - world.position()) > ROAD_RANGE + 100) return false;
            JourneySimulation.Chunk chunk = world.chunkAt(at + .01);
            if (chunk.id != id || chunk.terrain != JourneySimulation.Terrain.TOWN) return false;
            restoredJunctions.put(id, new Junction(chunk, JourneySimulation.number(e, "jEast", world.time() + 20),
                    JourneySimulation.number(e, "jWest", world.time() + 25)));
        }
        for (Vehicle car : restored) if (car.kind != 0 && !restoredJunctions.containsKey(car.chunkId)) return false;
        cars.clear(); cars.addAll(restored); junctions.clear(); junctions.putAll(restoredJunctions);
        nextId = Math.max(highest + 1, (long) JourneySimulation.number(json, "trafficNextId", highest + 1));
        nextRoad = Math.max(world.time(), JourneySimulation.number(json, "trafficNextRoad", world.time() + 12));
        lastSync = JourneySimulation.number(json, "trafficLastSync", world.time() - 1);
        return true;
    }
}
