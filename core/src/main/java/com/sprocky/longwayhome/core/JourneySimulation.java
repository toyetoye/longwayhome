package com.sprocky.longwayhome.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Deterministic, renderer-independent driving, route and persistent traffic. */
public final class JourneySimulation {
    public static final double FRONT = 2.55, CRUISE = 8.0, BRAKE = 4.0, ACCEL = 2.4;
    public enum Service { DRIVING, SEEKING, APPROACH, REFUELLING, DEPARTING }
    public enum Terrain { TOWN, COUNTRY, BRIDGE, TUNNEL }
    public enum Phase { RED, GREEN, AMBER }

    public static final class Station {
        public final int id, chunkId;
        public final double position;
        public final boolean legacy;
        Station(int id, int chunkId, double position, boolean legacy) {
            this.id = id; this.chunkId = chunkId; this.position = position; this.legacy = legacy;
        }
    }
    public static final class Chunk {
        public final int id;
        public final double start, length;
        public final Terrain terrain;
        public final long seed;
        public final JourneyDirector.Region region;
        private final JourneyDirector.State directorState;
        private final Station station;
        Chunk(int id, double start, double length, Terrain terrain, long seed) {
            this(id, start, length, terrain, seed, JourneyDirector.legacyRegion(terrain), null);
        }
        Chunk(int id, double start, double length, Terrain terrain, long seed,
              JourneyDirector.Region region, JourneyDirector.State directorState) {
            this.id = id; this.start = start; this.length = length; this.terrain = terrain; this.seed = seed;
            this.region = region; this.directorState = directorState;
            double stop = terrain == Terrain.TOWN ? start + 114 : start + length * .56;
            station = terrain == Terrain.TOWN || terrain == Terrain.COUNTRY
                    ? new Station(id, id, stop, false) : null;
        }
        public double end() { return start + length; }
        public double stopLine() { return start + 52; }
        public Station station() { return station; }
    }

    private final WorldProfile profile;
    private final JourneyDirector director;
    private final ArrayList<Chunk> chunks = new ArrayList<>();
    private final TrafficSimulation traffic;
    private final StreetLifeSimulation streetLife;
    private double position = 18, speed = 5, acceleration, time, lateral = 2.6, cameraZoom = 1;
    private double station = Double.NaN, startPosition, startLateral = 2.6;
    private Station legacyStation;
    private boolean charging, waiting;
    private Service service = Service.DRIVING;
    private int battery = 50, committed = -1;
    private double retainedDistance = 1200;
    /** Zero for new journeys; older saves keep their original road up to this boundary. */
    private double directorFrontier;

    public JourneySimulation() { this(WorldProfile.RIVERSIDE); }
    public JourneySimulation(WorldProfile profile) {
        if (profile == null) throw new IllegalArgumentException("World profile required");
        this.profile = profile;
        director = new JourneyDirector(profile.seed);
        chunks.add(firstChunk());
        ensure(1000);
        traffic = new TrafficSimulation(this);
        streetLife = new StreetLifeSimulation(this);
    }
    public WorldProfile profile() { return profile; }
    public static double noise(long n) {
        long x = n * 6364136223846793005L + 1442695040888963407L;
        x ^= x >>> 21; x ^= x << 35; x ^= x >>> 4;
        return (x & 0x1fffffffffffffL) / (double) 0x20000000000000L;
    }
    private Chunk firstChunk() {
        return directorFrontier > 0 ? new Chunk(0, 0, 174, Terrain.TOWN, profile.seed)
                : new Chunk(0, 0, 174, Terrain.TOWN, profile.seed, JourneyDirector.Region.TOWN, director.initial());
    }
    private Chunk following(Chunk previous, Terrain last2) {
        if (previous.end() < directorFrontier) return legacyFollowing(previous, last2);
        int id = previous.id + 1;
        JourneyDirector.State state = previous.directorState == null
                ? director.afterLegacy(previous.region) : previous.directorState;
        JourneyDirector.Step next = director.next(state, id);
        return new Chunk(id, previous.end(), next.length, next.terrain, profile.seed + id * 103L,
                next.state.region, next.state);
    }
    private Chunk legacyFollowing(Chunk previous, Terrain last2) {
        int id = previous.id + 1;
        ArrayList<Terrain> pool = new ArrayList<>();
        for (Terrain t : Terrain.values()) {
            boolean structures = (previous.terrain == Terrain.BRIDGE || previous.terrain == Terrain.TUNNEL)
                    && (t == Terrain.BRIDGE || t == Terrain.TUNNEL);
            if (t != previous.terrain && t != last2 && !structures) pool.add(t);
        }
        if (pool.isEmpty()) pool.add(Terrain.COUNTRY);
        Terrain t = id == 1 ? Terrain.COUNTRY
                : pool.get((int) (noise(profile.seed + id * 19L) * pool.size()));
        double length = 135 + Math.floor(noise(profile.seed + id * 73L) * 95);
        return new Chunk(id, previous.end(), length, t, profile.seed + id * 103L);
    }
    private double migrationFrontier(double at, double savedStation) {
        double horizon = at + 2400;
        if (savedStation >= at - 800 && savedStation <= at + 2000) horizon = Math.max(horizon, savedStation + 200);
        Chunk previous = new Chunk(0, 0, 174, Terrain.TOWN, profile.seed);
        Terrain before = null;
        while (previous.end() < horizon) {
            Chunk next = legacyFollowing(previous, before); before = previous.terrain; previous = next;
        }
        return previous.end();
    }
    public double directorFrontier() { return directorFrontier; }
    private void ensure(double until) {
        // Distant route inspection is replayed without growing the active render cache.
        until = Math.min(until, position + 2400);
        while (chunks.get(chunks.size() - 1).end() < until) {
            int size = chunks.size();
            chunks.add(following(chunks.get(size - 1), size > 1 ? chunks.get(size - 2).terrain : null));
            // Keep two preceding chunks so generation retains its exact history.
            while (chunks.size() > 3 && chunks.get(1).end() < position - retainedDistance) chunks.remove(0);
        }
    }
    private Chunk historicalChunk(double at) {
        Chunk previous = firstChunk();
        Terrain before = null;
        while (previous.end() <= at) {
            Chunk next = following(previous, before); before = previous.terrain; previous = next;
        }
        return previous;
    }
    public Chunk chunkAt(double at) {
        if (at > position + 2400) return historicalChunk(at);
        ensure(at + 300);
        if (at < chunks.get(0).start) return historicalChunk(at);
        int low = 0, high = chunks.size() - 1;
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (at < chunks.get(middle).end()) high = middle; else low = middle + 1;
        }
        return chunks.get(low);
    }
    public List<Chunk> chunksNear(double before, double after) {
        before = Math.max(0, before); after = Math.max(0, after);
        retainedDistance = Math.max(retainedDistance, Math.min(3000, before + 250));
        ensure(position + after);
        ArrayList<Chunk> result = new ArrayList<>();
        double lower = position - before, upper = position + after;
        if (lower < chunks.get(0).start) {
            Chunk previous = historicalChunk(Math.max(0, lower));
            Terrain last2 = previous.id == 0 ? null : historicalChunk(Math.max(0, previous.start - .01)).terrain;
            while (previous.start < chunks.get(0).start && previous.start < upper) {
                result.add(previous);
                Chunk next = following(previous, last2); last2 = previous.terrain; previous = next;
            }
        }
        for (Chunk c : chunks) if (c.end() > lower && c.start < upper) result.add(c);
        Chunk previous = chunks.get(chunks.size() - 1);
        Terrain last2 = chunks.size() > 1 ? chunks.get(chunks.size() - 2).terrain : null;
        while (previous.end() < upper) {
            Chunk next = following(previous, last2); last2 = previous.terrain; previous = next;
            if (previous.end() > lower) result.add(previous);
        }
        return Collections.unmodifiableList(result);
    }
    public List<Station> stationsNear(double before, double after) {
        ArrayList<Station> result = new ArrayList<>();
        double lower = position - Math.max(0, before), upper = position + Math.max(0, after);
        for (Chunk c : chunksNear(before, after)) {
            Station s = c.station;
            if (s != null && s.position >= lower && s.position <= upper
                    && (legacyStation == null || Math.abs(s.position - legacyStation.position) >= 35)) result.add(s);
        }
        if (legacyStation != null && legacyStation.position >= lower && legacyStation.position <= upper) {
            result.add(legacyStation);
        }
        return Collections.unmodifiableList(result);
    }
    /** Continuous regional densities; 72 world units blend across each boundary. */
    public double settlementAt(double at) { return densityAt(at, true); }
    public double woodlandAt(double at) { return densityAt(at, false); }
    private double densityAt(double at, boolean settlement) {
        at = Math.max(0, at);
        Chunk chunk = chunkAt(at);
        double value = density(chunk, settlement), width = 36;
        if (chunk.id > 0 && at - chunk.start < width) {
            double previous = density(chunkAt(chunk.start - .01), settlement);
            return previous + (value - previous) * smooth(.5 + (at - chunk.start) / (2 * width));
        }
        if (chunk.end() - at < width) {
            double next = density(chunkAt(chunk.end() + .01), settlement);
            return value + (next - value) * smooth(.5 + (at - chunk.end()) / (2 * width));
        }
        return value;
    }
    private static double density(Chunk chunk, boolean settlement) {
        return settlement ? JourneyDirector.settlement(chunk.region) : JourneyDirector.woodland(chunk.region);
    }
    public Chunk nextSignal() { return signalAhead(position, 1, committed); }
    Chunk signalAhead(double at, int direction, int alreadyCommitted) {
        ensure(Math.max(position, at) + 850);
        Chunk best = null;
        for (Chunk c : chunks) {
            if (c.terrain != Terrain.TOWN || c.id == alreadyCommitted) continue;
            double line = direction > 0 ? c.stopLine() : c.stopLine() + 19;
            if (direction > 0 && line >= at + FRONT - .01 && (best == null || line < best.stopLine())) best = c;
            if (direction < 0 && line <= at - FRONT + .01 && (best == null || line > best.stopLine() + 19)) best = c;
        }
        return best;
    }
    public Phase phase(Chunk c) { double cycle = cycle(c); return cycle < 12 ? Phase.RED : cycle < 25 ? Phase.GREEN : Phase.AMBER; }
    public double cycle(Chunk c) {
        double offset = c.id == 0 ? 0 : noise(c.seed + 71) * 28;
        return (time + offset) % 28;
    }
    /** Compatibility helper. Cross traffic now consists of persistent actors. */
    public boolean crossTraffic(Chunk c) { return traffic.hasCrossing(c.id); }
    public List<TrafficSimulation.Vehicle> traffic() { return traffic.vehicles(); }
    public StreetLifeSimulation streetLife() { return streetLife; }
    public List<StreetLifeSimulation.Person> pedestrians() { return streetLife.people(); }
    public int activeChunkCount() { return chunks.size(); }
    public int activeJunctionCount() { return traffic.activeJunctionCount(); }

    static double clamp(double v, double low, double high) { return Math.max(low, Math.min(high, v)); }
    private static double smooth(double t) { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    private Station nextStation() {
        double minimum = position + Math.max(42, speed * speed / (2 * BRAKE) + 25);
        for (Station s : stationsNear(0, 1600)) if (s.position >= minimum) return s;
        return null;
    }
    private void selectStation() {
        Station selected = nextStation();
        station = selected == null ? Double.NaN : selected.position;
        service = Service.SEEKING;
        waiting = false;
    }
    private boolean readyForApproach() {
        if (!Double.isFinite(station) || station - position > 44 || station < position) return false;
        Chunk here = chunkAt(position), there = chunkAt(station);
        if (here.id != there.id || (here.terrain != Terrain.TOWN && here.terrain != Terrain.COUNTRY)) return false;
        // Pass the entire junction before leaving the main lane for a town station.
        return here.terrain != Terrain.TOWN || position > here.stopLine() + 20;
    }
    private void beginStop() {
        service = Service.APPROACH; startPosition = position; startLateral = lateral; waiting = false;
    }
    public void advance(double seconds, boolean plugged, int batteryPercent) {
        battery = (int) clamp(batteryPercent, 0, 100);
        if (plugged && !charging) {
            if (service == Service.DEPARTING && Math.abs(lateral - 2.6) > .1) {
                // Finish the merge before selecting another permanent stop.
                charging = true;
            } else selectStation();
        }
        if (!plugged && charging) {
            if (service == Service.SEEKING) { service = Service.DRIVING; station = Double.NaN; }
            else if (service == Service.APPROACH || service == Service.REFUELLING) {
                service = Service.DEPARTING; startPosition = position; startLateral = lateral;
            }
        }
        charging = plugged;
        if (!Double.isFinite(seconds) || seconds < 0) seconds = 0;
        double left = clamp(seconds, 0, 120);
        while (left > 1e-9) {
            double dt = Math.min(left, 1.0 / 120); left -= dt; time += dt; waiting = false;
            double target = CRUISE, limit = Double.POSITIVE_INFINITY;
            if (service == Service.REFUELLING) { target = 0; limit = position; }
            else if (service == Service.APPROACH) {
                double gap = station - position;
                target = Math.min(4.4, Math.sqrt(2 * 3 * Math.max(0, gap - .012)));
                limit = station;
                lateral = startLateral + (15.5 - startLateral) * smooth((position - startPosition) / Math.max(.001, station - startPosition));
            } else if (service == Service.DEPARTING) {
                target = 4.8;
                lateral = startLateral + (2.6 - startLateral) * smooth((position - startPosition) / 24);
                if (position - startPosition >= 24) {
                    lateral = 2.6; service = Service.DRIVING;
                    if (charging) selectStation();
                }
            } else {
                if (service == Service.SEEKING && (!Double.isFinite(station) || station < position + .1)) selectStation();
                Chunk signal = nextSignal();
                if (signal != null) {
                    double gap = signal.stopLine() - front() - .8;
                    Phase phase = phase(signal);
                    boolean blocked = traffic.blocksMain(signal) || streetLife.blocksMain(signal);
                    if (phase == Phase.AMBER && gap < speed * speed / (2 * BRAKE) + 1 && !blocked) committed = signal.id;
                    else if (phase != Phase.GREEN || blocked) {
                        limit = signal.stopLine() - FRONT - .8;
                        target = Math.min(CRUISE, Math.sqrt(2 * 3.5 * Math.max(0, gap - .012)));
                        waiting = gap < .04 && speed < .1;
                    }
                }
                if (service == Service.SEEKING && readyForApproach()) beginStop();
            }
            double pedestrianGap = streetLife.distanceLimit(position, 1, lateral);
            if (Double.isFinite(pedestrianGap)) {
                limit = Math.min(limit, position + pedestrianGap);
                target = Math.min(target, Math.sqrt(2 * 3.5 * Math.max(0, pedestrianGap - .012)));
            }
            double old = speed;
            acceleration = clamp((target - speed) / dt, -BRAKE, ACCEL);
            speed = Math.max(0, speed + acceleration * dt);
            double move = (old + speed) * .5 * dt;
            if (position + move > limit) { move = Math.max(0, limit - position); speed = 0; }
            position += move;
            if (limit - position < .025 && speed < .000001) {
                acceleration = 0;
                if (service == Service.APPROACH) { service = Service.REFUELLING; lateral = 15.5; }
                else if (service == Service.DRIVING || service == Service.SEEKING) waiting = true;
            }
            double desired = waiting || service == Service.REFUELLING ? 1.23 : 1;
            cameraZoom += (desired - cameraZoom) * (1 - Math.exp(-dt * 1.5));
            if (Double.isFinite(station) && position - station > 180) station = Double.NaN;
            if (legacyStation != null && position - legacyStation.position > 800) legacyStation = null;
            ensure(position + 900);
            traffic.advance(dt);
            streetLife.advance(dt);
        }
    }
    public double position() { return position; }
    public double speed() { return speed; }
    public double acceleration() { return acceleration; }
    public double time() { return time; }
    public double lateral() { return lateral; }
    public double zoom() { return cameraZoom; }
    public double front() { return position + FRONT; }
    public double station() { return station; }
    public boolean waiting() { return waiting; }
    public boolean charging() { return charging; }
    public int battery() { return battery; }
    public Service service() { return service; }
    private double pathSlope() {
        if (service != Service.APPROACH && service != Service.DEPARTING) return 0;
        double length = service == Service.APPROACH ? Math.max(.001, station - startPosition) : 24;
        double offset = (service == Service.APPROACH ? 15.5 : 2.6) - startLateral;
        double t = clamp((position - startPosition) / length, 0, 1);
        return offset * 6 * t * (1 - t) / length;
    }
    /** Car body yaw follows the tangent of its actual forecourt path. */
    public double heading() { return Math.toDegrees(Math.atan(pathSlope())); }
    /** Approximate front-wheel angle from path curvature and a 2.8-unit wheelbase. */
    public double wheelSteering() {
        if (service != Service.APPROACH && service != Service.DEPARTING) return 0;
        double length = service == Service.APPROACH ? Math.max(.001, station - startPosition) : 24;
        double offset = (service == Service.APPROACH ? 15.5 : 2.6) - startLateral;
        double t = clamp((position - startPosition) / length, 0, 1);
        double slope = pathSlope();
        double curvature = offset * 6 * (1 - 2 * t) / (length * length * Math.pow(1 + slope * slope, 1.5));
        return clamp(Math.toDegrees(Math.atan(2.8 * curvature)), -28, 28);
    }
    public double steering() { return heading(); }
    public Terrain terrain() { return chunkAt(position).terrain; }
    public String status() {
        if (waiting) return "Waiting at the red light";
        if (service == Service.SEEKING) return "Heading to the next roadside station";
        if (service == Service.REFUELLING) return battery >= 100 ? "Full tank · ready to leave" : "Refuelling at the roadside station";
        if (service == Service.APPROACH) return "Pulling into the petrol station";
        if (service == Service.DEPARTING) return "Returning to the road";
        return terrain() == Terrain.TOWN ? "Town streets" : terrain() == Terrain.COUNTRY ? "Open countryside"
                : terrain() == Terrain.BRIDGE ? "River crossing" : "Mountain tunnel";
    }
    public String toJson() {
        return new StringBuilder(4096).append("{\"version\":3,\"seed\":").append(profile.seed)
                .append(",\"directorVersion\":").append(JourneyDirector.VERSION)
                .append(",\"directorFrontier\":").append(directorFrontier)
                .append(",\"position\":").append(position).append(",\"speed\":").append(speed)
                .append(",\"time\":").append(time).append(",\"lateral\":").append(lateral)
                .append(",\"station\":").append(Double.isNaN(station) ? -1 : station)
                .append(",\"startPosition\":").append(startPosition).append(",\"startLateral\":").append(startLateral)
                .append(",\"zoom\":").append(cameraZoom).append(",\"service\":").append(service.ordinal())
                .append(",\"charging\":").append(charging ? 1 : 0).append(",\"committed\":").append(committed)
                .append(",\"legacyStation\":").append(legacyStation == null ? -1 : legacyStation.position)
                .append(',').append(traffic.toJsonFields()).append(',').append(streetLife.toJsonFields()).append('}').toString();
    }
    static double number(String json, String key, double fallback) {
        Matcher m = Pattern.compile("\\\"" + key + "\\\"\\s*:\\s*(-?[0-9]+(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?)").matcher(json);
        if (!m.find()) return fallback;
        try { double v = Double.parseDouble(m.group(1)); return Double.isFinite(v) ? v : fallback; }
        catch (NumberFormatException error) { return fallback; }
    }
    public boolean restore(String json) {
        if (json == null) return false;
        int version = (int) number(json, "version", -1);
        if (version != 1 && version != 2 && version != 3) return false;
        double p = number(json, "position", -1), t = number(json, "time", -1);
        if (p < 0 || p > 10000000 || t < 0 || t > 1000000000
                || number(json, "seed", profile.seed) != profile.seed) return false;
        double frontier;
        if (version == 3) {
            frontier = number(json, "directorFrontier", -1);
            if (number(json, "directorVersion", -1) != JourneyDirector.VERSION
                    || frontier < 0 || frontier > p + 3000) return false;
        } else frontier = migrationFrontier(p, number(json, "station", -1));
        directorFrontier = frontier;
        position = p; time = t;
        speed = clamp(number(json, "speed", 0), 0, CRUISE);
        lateral = clamp(number(json, "lateral", 2.6), -4, 18);
        station = number(json, "station", -1); if (station < 0) station = Double.NaN;
        startPosition = clamp(number(json, "startPosition", position), 0, position);
        startLateral = clamp(number(json, "startLateral", 2.6), -4, 18);
        cameraZoom = clamp(number(json, "zoom", 1), 1, 1.23);
        int v = (int) number(json, "service", 0);
        service = Service.values()[Math.max(0, Math.min(v, Service.values().length - 1))];
        charging = number(json, "charging", 0) == 1;
        committed = (int) number(json, "committed", -1);
        waiting = false; acceleration = 0;
        chunks.clear(); chunks.add(firstChunk()); ensure(position + 1000);
        double savedLegacy = number(json, "legacyStation", -1);
        if (version == 1 && Double.isFinite(station)
                && (service == Service.APPROACH || service == Service.REFUELLING || service == Service.DEPARTING)) savedLegacy = station;
        legacyStation = savedLegacy >= 0 && savedLegacy >= position - 800 && savedLegacy <= position + 200
                ? new Station(-1, chunkAt(savedLegacy).id, savedLegacy, true) : null;
        if ((service == Service.APPROACH || service == Service.REFUELLING) && !Double.isFinite(station)) {
            service = charging ? Service.SEEKING : Service.DRIVING;
        }
        if (service == Service.SEEKING && !Double.isFinite(station)) selectStation();
        if (!traffic.restore(json)) traffic.reset();
        if (!streetLife.restore(json)) streetLife.reset();
        return true;
    }
}
