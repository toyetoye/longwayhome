package com.sprocky.longwayhome.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/** Persistent pavement walkers and signal-controlled zebra crossings. Actors are
 * created outside the camera envelope, then move in continuous world coordinates. */
public final class StreetLifeSimulation {
    public static final int MAX_PEOPLE = 48;
    public static final double ACTIVE_RANGE = 650, RETIRE_RANGE = 720;
    private static final double CURB = 7.5, OUTER_WALK = 8.4, PERSON_GAP = .72;
    private static final double CROSS_MARGIN = .9, TWO_PI = Math.PI * 2;
    public enum State { WALKING, WAITING, CROSSING }

    /** Fields are read-only to callers; only this simulation changes motion. */
    public static final class Person {
        public final long id;
        public final int chunkId, style;
        public final double cruise;
        public double x, z, heading, walkingPhase, speed;
        public State state;
        private final double crossingZ;
        private double homeZ, readyAt, crossingStarted;
        private int side, visits;
        private boolean towardCrosswalk;

        private Person(long id, int chunkId, int style, double cruise, double crossingZ,
                       int side, double x, double z, double homeZ) {
            this.id = id; this.chunkId = chunkId; this.style = style; this.cruise = cruise;
            this.crossingZ = crossingZ; this.side = side; this.x = x; this.z = z; this.homeZ = homeZ;
            state = State.WALKING; towardCrosswalk = true;
        }
        public double crosswalkZ() { return crossingZ; }
        public boolean waitingToCross() { return state == State.WAITING && towardCrosswalk; }
        public double crossingStartedAt() { return crossingStarted; }
        private double curbZ() { return crossingZ + side * .36; }
    }
    private static final class Zone {
        final JourneySimulation.Chunk chunk;
        Zone(JourneySimulation.Chunk chunk) { this.chunk = chunk; }
    }

    private final JourneySimulation world;
    private final ArrayList<Person> people = new ArrayList<>();
    private final List<Person> view = Collections.unmodifiableList(people);
    private final ArrayList<Zone> zones = new ArrayList<>();
    private long nextId = 1;
    private double lastSync = -1000;

    StreetLifeSimulation(JourneySimulation world) { this.world = world; reset(); }
    public List<Person> people() { return view; }
    public int activeZoneCount() { return zones.size(); }
    void reset() { people.clear(); zones.clear(); nextId = 1; lastSync = -1000; sync(); }

    private double variation(long id, int salt) {
        return JourneySimulation.noise(world.profile().seed + id * 131 + salt * 977L);
    }
    private Zone zone(int id) {
        for (Zone zone : zones) if (zone.chunk.id == id) return zone;
        return null;
    }
    private void sync() {
        double position = world.position();
        for (JourneySimulation.Chunk chunk : world.chunksNear(ACTIVE_RANGE, ACTIVE_RANGE)) {
            double crossing = chunk.stopLine() + 3;
            if (chunk.terrain != JourneySimulation.Terrain.TOWN
                    || Math.abs(crossing - position) > ACTIVE_RANGE || zone(chunk.id) != null) continue;
            Zone zone = new Zone(chunk); zones.add(zone);
            int count = 4 + (int) (JourneySimulation.noise(chunk.seed + 201) * 3);
            for (int i = 0; i < count && people.size() < MAX_PEOPLE; i++) {
                long id = nextId++;
                int side = i % 2 == 0 ? 1 : -1;
                double home = crossing - 14 - variation(id, 7) * 27;
                double z = i == 0 ? crossing + side * .36 - .7
                        : Math.max(chunk.start + 10, crossing - 8 - i * 7 + variation(id, 2) * 3);
                Person person = new Person(id, chunk.id, (int) (variation(id, 3) * 6),
                        1.6 + variation(id, 4) * .4, crossing, side, side * CURB, z, home);
                person.readyAt = world.time();
                person.walkingPhase = variation(id, 8) * TWO_PI;
                people.add(person);
            }
        }
        Iterator<Zone> iterator = zones.iterator();
        while (iterator.hasNext()) {
            Zone zone = iterator.next();
            if (Math.abs(zone.chunk.stopLine() + 3 - position) <= RETIRE_RANGE) continue;
            for (int i = people.size() - 1; i >= 0; i--)
                if (people.get(i).chunkId == zone.chunk.id) people.remove(i);
            iterator.remove();
        }
        lastSync = world.time();
    }

    public boolean blocksMain(JourneySimulation.Chunk chunk) {
        for (Person person : people)
            if (person.chunkId == chunk.id && person.state == State.CROSSING) return true;
        return false;
    }
    /** Forward travel permitted before an occupied crossing, independent of the
     * current light or an earlier amber commitment. Infinity means no obstacle. */
    public double distanceLimit(double centerZ, int direction, double laneX) {
        if (Math.abs(laneX) > 6.2) return Double.POSITIVE_INFINITY;
        double result = Double.POSITIVE_INFINITY;
        for (Person person : people) {
            if (person.state != State.CROSSING) continue;
            double ahead = (person.z - centerZ) * direction;
            if (ahead < -JourneySimulation.FRONT - CROSS_MARGIN) continue;
            result = Math.min(result, Math.max(0, ahead - JourneySimulation.FRONT - CROSS_MARGIN));
        }
        return result;
    }
    private boolean laneCanStop(double centerZ, double speed, int direction, double crossingZ) {
        double ahead = (crossingZ - centerZ) * direction;
        if (Math.abs(ahead) <= JourneySimulation.FRONT + CROSS_MARGIN) return false;
        return ahead <= 0 || ahead > JourneySimulation.FRONT + CROSS_MARGIN + 1.2
                + speed * speed / (2 * JourneySimulation.BRAKE);
    }
    private boolean canStart(Person person, Zone zone) {
        double cycle = world.cycle(zone.chunk);
        if (cycle < 0 || cycle > 1 || cycle + 2 * CURB / person.cruise > 11
                || blocksMain(zone.chunk)) return false;
        if (Math.abs(world.lateral()) < 6.2
                && !laneCanStop(world.position(), world.speed(), 1, person.z)) return false;
        for (TrafficSimulation.Vehicle car : world.traffic()) {
            if (car.kind == 0 && !laneCanStop(car.z, car.speed, -1, person.z)) return false;
            // Cross-road lanes are farther north than this zebra. Keep a body
            // clearance check as well, in case a saved scene places a car nearby.
            if (car.kind != 0 && Math.abs(car.z - person.z) < 1.5
                    && Math.abs(car.x) < CURB + JourneySimulation.FRONT + .4) return false;
        }
        return true;
    }
    private boolean carAt(double x, double z) {
        if (Math.abs(world.lateral() - x) < 1.5 && Math.abs(world.position() - z) < JourneySimulation.FRONT + .4)
            return true;
        for (TrafficSimulation.Vehicle car : world.traffic()) {
            double halfX = car.kind == 0 ? 1.5 : JourneySimulation.FRONT + .4;
            double halfZ = car.kind == 0 ? JourneySimulation.FRONT + .4 : 1.5;
            if (Math.abs(car.x - x) < halfX && Math.abs(car.z - z) < halfZ) return true;
        }
        return false;
    }
    private void move(Person person, double targetX, double targetZ, double dt, boolean queue) {
        double dx = targetX - person.x, dz = targetZ - person.z;
        double distance = Math.hypot(dx, dz);
        double step = Math.min(distance, person.cruise * dt);
        if (distance < 1e-9) { person.speed = 0; return; }
        if (queue && Math.abs(dx) < 1e-6) {
            int direction = dz >= 0 ? 1 : -1;
            for (Person other : people) {
                if (other == person || Math.abs(other.x - person.x) > .55) continue;
                double ahead = (other.z - person.z) * direction;
                if (ahead > 0) step = Math.min(step, Math.max(0, ahead - PERSON_GAP));
            }
        }
        double x = person.x + dx * step / distance, z = person.z + dz * step / distance;
        if (carAt(x, z)) step = 0;
        person.x += dx * step / distance; person.z += dz * step / distance;
        person.heading = Math.toDegrees(Math.atan2(dx, dz));
        person.speed = step / dt;
        person.walkingPhase = (person.walkingPhase + step * 4.8) % TWO_PI;
    }
    void advance(double dt) {
        if (!(dt > 0) || !Double.isFinite(dt)) return;
        if (world.time() - lastSync >= .5) sync();
        for (Person person : people) {
            Zone zone = zone(person.chunkId);
            if (zone == null) continue;
            if (person.state == State.WAITING) {
                person.speed = 0;
                if (world.time() < person.readyAt) continue;
                if (person.towardCrosswalk) {
                    if (!canStart(person, zone)) continue;
                    person.state = State.CROSSING; person.crossingStarted = world.time();
                    person.heading = person.side > 0 ? -90 : 90;
                } else { person.state = State.WALKING; person.towardCrosswalk = true; }
            }
            if (person.state == State.CROSSING) {
                move(person, -person.side * CURB, person.z, dt, false);
                if (Math.abs(person.x + person.side * CURB) < 1e-7) {
                    person.side = -person.side; person.towardCrosswalk = false;
                    person.visits++; person.homeZ = person.crossingZ - 14 - variation(person.id, 7 + person.visits) * 27;
                    person.state = State.WALKING;
                }
                continue;
            }
            double lane = person.side * (person.towardCrosswalk ? CURB : OUTER_WALK);
            double destination = person.towardCrosswalk ? person.curbZ() : person.homeZ;
            if (Math.abs(person.x - lane) > 1e-7) move(person, lane, person.z, dt, false);
            else move(person, lane, destination, dt, true);
            if (Math.abs(person.x - lane) < 1e-7 && Math.abs(person.z - destination) < 1e-7) {
                person.state = State.WAITING; person.speed = 0;
                person.readyAt = person.towardCrosswalk ? world.time()
                        : world.time() + 9 + variation(person.id, 60 + person.visits) * 45;
            }
        }
    }

    String toJsonFields() {
        StringBuilder out = new StringBuilder(4096);
        out.append("\"streetVersion\":1,\"streetNextId\":").append(nextId)
                .append(",\"streetLastSync\":").append(lastSync).append(",\"streetZones\":[");
        for (int i = 0; i < zones.size(); i++) {
            if (i > 0) out.append(',');
            JourneySimulation.Chunk chunk = zones.get(i).chunk;
            out.append("{\"sId\":").append(chunk.id).append(",\"sStart\":").append(chunk.start).append('}');
        }
        out.append("],\"streetPeople\":[");
        for (int i = 0; i < people.size(); i++) {
            if (i > 0) out.append(',');
            Person p = people.get(i);
            out.append("{\"pId\":").append(p.id).append(",\"pChunk\":").append(p.chunkId)
                    .append(",\"pStyle\":").append(p.style).append(",\"pCruise\":").append(p.cruise)
                    .append(",\"pX\":").append(p.x).append(",\"pZ\":").append(p.z)
                    .append(",\"pHeading\":").append(p.heading).append(",\"pPhase\":").append(p.walkingPhase)
                    .append(",\"pSpeed\":").append(p.speed).append(",\"pState\":").append(p.state.ordinal())
                    .append(",\"pSide\":").append(p.side).append(",\"pHome\":").append(p.homeZ)
                    .append(",\"pReady\":").append(p.readyAt).append(",\"pStarted\":").append(p.crossingStarted)
                    .append(",\"pVisits\":").append(p.visits).append(",\"pToward\":").append(p.towardCrosswalk ? 1 : 0).append('}');
        }
        return out.append(']').toString();
    }
    /** Reads only our bounded arrays of flat numeric objects. Literal delimiters
     * avoid introducing any platform-sensitive regular expressions. */
    private static List<String> entries(String json, String field, String firstKey, int maximum) {
        int begin = json.indexOf('"' + field + "\":[");
        if (begin < 0) return null;
        begin += field.length() + 4;
        int end = json.indexOf(']', begin);
        if (end < 0 || end - begin > 40000) return null;
        ArrayList<String> result = new ArrayList<>();
        int at = begin;
        while (at < end) {
            if (json.charAt(at) != '{' || !json.startsWith("{\"" + firstKey + "\":", at)) return null;
            int close = json.indexOf('}', at + 1);
            if (close < 0 || close >= end || json.indexOf('{', at + 1) >= 0 && json.indexOf('{', at + 1) < close) return null;
            if (result.size() >= maximum) return null;
            result.add(json.substring(at, close + 1)); at = close + 1;
            if (at < end) { if (json.charAt(at++) != ',' || at == end) return null; }
        }
        return result;
    }
    boolean restore(String json) {
        if (JourneySimulation.number(json, "streetVersion", -1) != 1) return false;
        List<String> zoneEntries = entries(json, "streetZones", "sId", 16);
        List<String> personEntries = entries(json, "streetPeople", "pId", MAX_PEOPLE);
        if (zoneEntries == null || personEntries == null) return false;
        ArrayList<Zone> restoredZones = new ArrayList<>();
        ArrayList<Person> restoredPeople = new ArrayList<>();
        for (String e : zoneEntries) {
            int id = (int) JourneySimulation.number(e, "sId", -1);
            double start = JourneySimulation.number(e, "sStart", -1);
            if (id < 0 || start < 0 || Math.abs(start + 55 - world.position()) > RETIRE_RANGE + 10) return false;
            JourneySimulation.Chunk chunk = world.chunkAt(start + .01);
            if (chunk.id != id || chunk.terrain != JourneySimulation.Terrain.TOWN || chunk.start != start) return false;
            for (Zone old : restoredZones) if (old.chunk.id == id) return false;
            restoredZones.add(new Zone(chunk));
        }
        long highest = 0;
        for (String e : personEntries) {
            long id = (long) JourneySimulation.number(e, "pId", -1);
            int chunkId = (int) JourneySimulation.number(e, "pChunk", -1);
            Zone found = null;
            for (Zone candidate : restoredZones) if (candidate.chunk.id == chunkId) found = candidate;
            if (found == null || id < 1) return false;
            for (Person old : restoredPeople) if (old.id == id) return false;
            double crossing = found.chunk.stopLine() + 3;
            double x = JourneySimulation.number(e, "pX", Double.NaN), z = JourneySimulation.number(e, "pZ", Double.NaN);
            double cruise = JourneySimulation.number(e, "pCruise", -1), home = JourneySimulation.number(e, "pHome", -1);
            int side = (int) JourneySimulation.number(e, "pSide", 0), state = (int) JourneySimulation.number(e, "pState", -1);
            int style = (int) JourneySimulation.number(e, "pStyle", -1);
            if (!Double.isFinite(x) || !Double.isFinite(z) || Math.abs(x) > OUTER_WALK + .01
                    || z < found.chunk.start + 8 || z > crossing + .4 || home < crossing - 42 || home > crossing - 13
                    || cruise < 1.6 || cruise > 2 || Math.abs(side) != 1 || state < 0 || state >= State.values().length
                    || style < 0 || style > 5) return false;
            Person p = new Person(id, chunkId, style, cruise, crossing, side, x, z, home);
            p.state = State.values()[state]; p.towardCrosswalk = JourneySimulation.number(e, "pToward", 1) == 1;
            if (p.state != State.CROSSING && (Math.abs(x) < CURB - .01 || x * side < 0)) return false;
            if (p.state == State.CROSSING && (Math.abs(z - (crossing + side * .36)) > .001 || Math.abs(x) > CURB + .01)) return false;
            p.heading = JourneySimulation.number(e, "pHeading", 0);
            p.walkingPhase = JourneySimulation.number(e, "pPhase", 0);
            p.speed = JourneySimulation.number(e, "pSpeed", 0);
            p.readyAt = JourneySimulation.number(e, "pReady", world.time());
            p.crossingStarted = JourneySimulation.number(e, "pStarted", world.time());
            p.visits = (int) JourneySimulation.number(e, "pVisits", 0);
            if (p.speed < 0 || p.speed > cruise + .001 || p.walkingPhase < 0 || p.walkingPhase >= TWO_PI
                    || p.visits < 0 || p.visits > 100000000) return false;
            highest = Math.max(highest, id); restoredPeople.add(p);
        }
        zones.clear(); zones.addAll(restoredZones); people.clear(); people.addAll(restoredPeople);
        nextId = Math.max(highest + 1, (long) JourneySimulation.number(json, "streetNextId", highest + 1));
        lastSync = JourneySimulation.number(json, "streetLastSync", world.time() - 1);
        return true;
    }
}
