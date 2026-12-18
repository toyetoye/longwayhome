package com.sprocky.longwayhome.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Pure-JDK {@link ChapterPlan} reproducing the legacy procedural
 * {@link JourneyDirector}, expressway route, side-street, venue, event-host,
 * and {@link MapCorridor} behaviors identically.
 */
public final class LegacyChapterPlan implements ChapterPlan {
    private static final JourneySimulation.Terrain[] EXPRESSWAY_ROUTE = {
            JourneySimulation.Terrain.TOWN,
            JourneySimulation.Terrain.COUNTRY,
            JourneySimulation.Terrain.TOWN,
            JourneySimulation.Terrain.COUNTRY,
            JourneySimulation.Terrain.TUNNEL,
            JourneySimulation.Terrain.COUNTRY,
            JourneySimulation.Terrain.BRIDGE,
            JourneySimulation.Terrain.BRIDGE,
            JourneySimulation.Terrain.BRIDGE,
            JourneySimulation.Terrain.COUNTRY,
            JourneySimulation.Terrain.TOWN,
            JourneySimulation.Terrain.COUNTRY,
            JourneySimulation.Terrain.BRIDGE,
            JourneySimulation.Terrain.COUNTRY,
            JourneySimulation.Terrain.TOWN,
            JourneySimulation.Terrain.COUNTRY
    };
    private static final int EXPRESSWAY_LAP = EXPRESSWAY_ROUTE.length;
    private static final int[] EVENT_HOSTS = {1, 10, 3, 14, 9, 2, 11};

    private final WorldProfile profile;
    private final MapCorridor corridor;
    private final JourneyDirector director;
    private final double directorFrontier;

    public LegacyChapterPlan(WorldProfile profile, MapCorridor corridor) {
        this(profile, corridor, 0.0);
    }

    public LegacyChapterPlan(WorldProfile profile, MapCorridor corridor, double directorFrontier) {
        this.profile = Objects.requireNonNull(profile, "WorldProfile required");
        this.corridor = corridor;
        this.director = new JourneyDirector(profile.seed);
        this.directorFrontier = directorFrontier;
    }

    @Override
    public String cityId() {
        return this.profile.id;
    }

    @Override
    public String chapterId() {
        return "legacy";
    }

    @Override
    public boolean isPackBacked() {
        return false;
    }

    @Override
    public PlannedChunk firstChunk() {
        if (this.directorFrontier > 0.0) {
            JourneySimulation.Chunk c = new JourneySimulation.Chunk(
                    0, 0.0, 174.0, JourneySimulation.Terrain.TOWN, this.profile.seed
            );
            return new PlannedChunk(c, null, false);
        }
        JourneyDirector.State initState = this.director.initial();
        JourneySimulation.Chunk c = new JourneySimulation.Chunk(
                0, 0.0, 174.0, JourneySimulation.Terrain.TOWN, this.profile.seed,
                JourneyDirector.Region.TOWN, initState
        );
        return new PlannedChunk(c, initState, false);
    }

    @Override
    public PlannedChunk following(PlannedChunk previous, JourneySimulation.Terrain last2) {
        if (previous == null) {
            return firstChunk();
        }
        JourneySimulation.Chunk prevChunk = previous.chunk;
        if (prevChunk.end() < this.directorFrontier) {
            return legacyFollowing(prevChunk, last2);
        }
        int id = prevChunk.id + 1;
        JourneyDirector.State state = previous.directorState == null
                ? this.director.afterLegacy(prevChunk.region)
                : previous.directorState;
        JourneyDirector.Step next = this.director.next(state, id);
        JourneySimulation.Terrain terrain = this.profile.expressway
                ? EXPRESSWAY_ROUTE[Math.floorMod(id, EXPRESSWAY_LAP)]
                : next.terrain;
        JourneySimulation.Chunk c = new JourneySimulation.Chunk(
                id, prevChunk.end(), next.length, terrain, this.profile.seed + id * 103L,
                next.state.region, next.state
        );
        return new PlannedChunk(c, next.state, false);
    }

    private PlannedChunk legacyFollowing(JourneySimulation.Chunk previous, JourneySimulation.Terrain last2) {
        int id = previous.id + 1;
        ArrayList<JourneySimulation.Terrain> pool = new ArrayList<>();
        for (JourneySimulation.Terrain t : JourneySimulation.Terrain.values()) {
            boolean structures = (previous.terrain == JourneySimulation.Terrain.BRIDGE || previous.terrain == JourneySimulation.Terrain.TUNNEL)
                    && (t == JourneySimulation.Terrain.BRIDGE || t == JourneySimulation.Terrain.TUNNEL);
            if (t != previous.terrain && t != last2 && !structures) {
                pool.add(t);
            }
        }
        if (pool.isEmpty()) {
            pool.add(JourneySimulation.Terrain.COUNTRY);
        }
        JourneySimulation.Terrain tx = id == 1
                ? JourneySimulation.Terrain.COUNTRY
                : pool.get((int) (JourneySimulation.noise(this.profile.seed + id * 19L) * pool.size()));
        double len = 135.0 + Math.floor(JourneySimulation.noise(this.profile.seed + id * 73L) * 95.0);
        JourneySimulation.Chunk c = new JourneySimulation.Chunk(
                id, previous.end(), len, tx, this.profile.seed + id * 103L
        );
        return new PlannedChunk(c, null, false);
    }

    @Override
    public List<CityPack.Span> spansIn(double startS, double endS) {
        return Collections.emptyList();
    }

    @Override
    public CityPack.Span spanAt(double s) {
        return new CityPack.Span(Math.max(0.0, s), Math.max(0.0, s) + 1.0, "road", 0.0);
    }

    @Override
    public List<CityPack.Crossing> crossingsIn(double startS, double endS) {
        return Collections.emptyList();
    }

    @Override
    public List<CityPack.Stop> stopsIn(double startS, double endS) {
        return Collections.emptyList();
    }

    @Override
    public double streetFrom(JourneySimulation.Chunk chunk) {
        return this.profile.expressway ? JourneySimulation.streetStart(chunk) : Double.NaN;
    }

    @Override
    public int venue(JourneySimulation.Chunk chunk) {
        if (this.profile.expressway && chunk.id >= 1 && chunk.station() != null) {
            int lap = Math.floorMod(chunk.id, EXPRESSWAY_LAP);
            int site = lap == 2 ? 0 : (lap == 9 ? 1 : (lap == 14 ? 2 : -1));
            return site < 0 ? 0 : Math.floorMod(site + Math.floorDiv(chunk.id, EXPRESSWAY_LAP), 3);
        }
        return 0;
    }

    @Override
    public double fareSpot(JourneySimulation.Chunk chunk) {
        if (!this.profile.expressway || chunk.id < 1) {
            return Double.NaN;
        }
        JourneySimulation.Station s = chunk.station();
        if (venue(chunk) > 0 && s != null) {
            return s.position;
        }
        double z;
        if (chunk.terrain == JourneySimulation.Terrain.COUNTRY) {
            if (EXPRESSWAY_ROUTE[Math.floorMod(chunk.id - 1, EXPRESSWAY_LAP)] != JourneySimulation.Terrain.TOWN) {
                return Double.NaN;
            }
            z = chunk.start + 24.0;
            if (s != null && s.position - z < 55.0) {
                return Double.NaN;
            }
        } else {
            if (chunk.terrain != JourneySimulation.Terrain.TOWN) {
                return Double.NaN;
            }
            z = s == null ? chunk.stopLine() + 50.0 : s.position + 62.0;
        }
        double stop = JourneySimulation.busStop(chunk, 1);
        return !(z > chunk.end() - 32.0) && (!Double.isFinite(stop) || !(Math.abs(stop - z) < 17.0))
                ? z
                : Double.NaN;
    }

    @Override
    public boolean eventEligible(JourneySimulation.Chunk chunk) {
        if (!this.profile.expressway || chunk.id < 1) {
            return false;
        }
        int lap = Math.floorMod(chunk.id, EXPRESSWAY_LAP);
        for (int host : EVENT_HOSTS) {
            if (host == lap) {
                return true;
            }
        }
        return false;
    }

    @Override
    public double curvatureAt(JourneySimulation.Chunk chunk, double s) {
        if (interchange(chunk) == 2) {
            double z = s - chunk.start;
            double end = JourneySimulation.turnEnd();
            double w = z <= 40.0 || z >= end ? 0.0
                    : (z < 60.0 ? smooth((z - 40.0) / 20.0)
                    : (z > end - 20.0 ? smooth((end - z) / 20.0) : 1.0));
            return w / 34.0;
        }
        double street = streetFrom(chunk);
        if (!Double.isNaN(street)) {
            double u = s - street;
            return !(u <= 0.0) && !(u >= 60.0)
                    ? JourneySimulation.streetSide(chunk) * 0.015707963267948967
                    * (u < 20.0 ? u / 20.0 : (u > 40.0 ? (60.0 - u) / 20.0 : 1.0))
                    : 0.0;
        }
        if (this.corridor != null) {
            return (chunk.terrain == JourneySimulation.Terrain.BRIDGE ? 0.45 : 1.0) * this.corridor.curvatureAt(s);
        }
        double peak = bend(chunk);
        if (peak == 0.0) {
            return 0.0;
        }
        double u = (s - chunk.start) / chunk.length;
        return peak * (u <= 0.0 || u >= 1.0 ? 0.0
                : (u < 0.25 ? smooth(u / 0.25) : (u > 0.75 ? smooth((1.0 - u) / 0.25) : 1.0)));
    }

    @Override
    public double elevationAt(JourneySimulation.Chunk chunk, double s) {
        if (interchange(chunk) != 1) {
            return 0.0;
        }
        double u = (s - chunk.start) / chunk.length;
        return 7.4 * smooth(clamp((u - 0.08) / 0.34, 0.0, 1.0)) * smooth(clamp((0.92 - u) / 0.34, 0.0, 1.0));
    }

    @Override
    public String streetNameAt(double s) {
        return this.corridor != null ? this.corridor.streetNameAt(s) : "";
    }

    @Override
    public Lookahead lookahead(double fromS, double distance) {
        double targetEnd = Math.max(0.0, fromS) + Math.max(0.0, distance);
        List<PlannedChunk> out = new ArrayList<>();
        PlannedChunk cur = firstChunk();
        JourneySimulation.Terrain last2 = null;
        while (cur.start() <= targetEnd) {
            if (cur.end() >= fromS) {
                out.add(cur);
            }
            PlannedChunk nxt = following(cur, last2);
            last2 = cur.terrain();
            cur = nxt;
        }
        return new Lookahead(
                out,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                false,
                null
        );
    }

    @Override
    public CityPack.NextChapter nextChapter() {
        return null;
    }

    private double bend(JourneySimulation.Chunk c) {
        if (this.profile.expressway && c.id >= 1 && Double.isNaN(JourneySimulation.streetStart(c))) {
            double radius;
            switch (Math.floorMod(c.id, EXPRESSWAY_LAP)) {
                case 1: radius = 300.0; break;
                case 2: radius = -340.0; break;
                case 3: radius = 280.0; break;
                case 9: radius = -300.0; break;
                case 10: radius = 320.0; break;
                case 11: radius = -280.0; break;
                case 14: radius = 340.0; break;
                case 15: return 0.0015625;
                default: return 0.0;
            }
            return (Math.floorMod(Math.floorDiv(c.id, EXPRESSWAY_LAP), 2) == 0 ? 1 : -1) / radius;
        }
        return 0.0;
    }

    private int interchange(JourneySimulation.Chunk c) {
        if (this.profile.expressway && c.id >= 1
                && c.terrain == JourneySimulation.Terrain.TUNNEL
                && Math.floorMod(c.id, EXPRESSWAY_LAP) == 4) {
            return Math.floorMod(Math.floorDiv(c.id, EXPRESSWAY_LAP), 2) == 0 ? 1 : 0;
        }
        return -1;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static double smooth(double t) {
        t = clamp(t, 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }
}
