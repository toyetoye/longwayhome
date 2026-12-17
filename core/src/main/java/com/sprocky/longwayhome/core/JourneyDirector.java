package com.sprocky.longwayhome.core;

/** Seeded route planning. Each chunk carries an immutable planning cursor, so
 * looking ahead or rebuilding an old stretch cannot consume shared randomness. */
public final class JourneyDirector {
    public static final int VERSION = 1;
    public enum Region { TOWN, SUBURB, COUNTRY, RIVERSIDE, WOODLAND, HILLS }

    static final class State {
        final Region region, recent, older;
        final int run, length, offset, structureAt, ruralRuns;
        State(Region region, Region recent, Region older, int run, int length,
              int offset, int structureAt, int ruralRuns) {
            this.region = region; this.recent = recent; this.older = older;
            this.run = run; this.length = length; this.offset = offset;
            this.structureAt = structureAt; this.ruralRuns = ruralRuns;
        }
    }
    static final class Step {
        final State state;
        final JourneySimulation.Terrain terrain;
        final double length;
        Step(State state, JourneySimulation.Terrain terrain, double length) {
            this.state = state; this.terrain = terrain; this.length = length;
        }
    }

    private final long seed;
    JourneyDirector(long seed) { this.seed = seed; }

    State initial() { return new State(Region.TOWN, null, null, 0, 1, 0, -1, 0); }
    State afterLegacy(Region region) {
        return new State(region, null, null, 0, 1, 0, -1, region == Region.TOWN ? 0 : 1);
    }
    static Region legacyRegion(JourneySimulation.Terrain terrain) {
        switch (terrain) {
            case TOWN: return Region.TOWN;
            case BRIDGE: return Region.RIVERSIDE;
            case TUNNEL: return Region.HILLS;
            default: return Region.COUNTRY;
        }
    }
    private double sample(long salt) {
        long n = seed ^ salt;
        n = (n ^ (n >>> 30)) * 0xbf58476d1ce4e5b9L;
        n = (n ^ (n >>> 27)) * 0x94d049bb133111ebL;
        return ((n ^ (n >>> 31)) >>> 11) * 0x1.0p-53;
    }
    private Region choose(State previous, int id) {
        Region[] candidates;
        switch (previous.region) {
            case TOWN: return Region.SUBURB;
            case SUBURB:
                // A settlement has outskirts on both the way in and the way out.
                return previous.recent == Region.TOWN ? Region.COUNTRY : Region.TOWN;
            case COUNTRY:
                if (previous.ruralRuns >= 5) return Region.SUBURB;
                candidates = new Region[] {Region.SUBURB, Region.RIVERSIDE, Region.WOODLAND, Region.HILLS};
                break;
            case RIVERSIDE: candidates = new Region[] {Region.COUNTRY, Region.WOODLAND}; break;
            case HILLS: candidates = new Region[] {Region.COUNTRY, Region.WOODLAND}; break;
            default: candidates = new Region[] {Region.COUNTRY, Region.RIVERSIDE, Region.HILLS};
        }
        // After a long rural section, return through open country toward a town.
        if (previous.ruralRuns >= 5) return Region.COUNTRY;
        double total = 0;
        for (Region candidate : candidates) total += weight(candidate, previous);
        double pick = sample(id * 0x632be59bd9b4e019L + previous.run * 0x9e3779b97f4a7c15L) * total;
        for (Region candidate : candidates) {
            pick -= weight(candidate, previous);
            if (pick < 0) return candidate;
        }
        return candidates[candidates.length - 1];
    }
    private static double weight(Region region, State previous) {
        double weight = region == Region.SUBURB ? .8 : 1;
        if (region == previous.recent) weight *= .12;
        if (region == previous.older) weight *= .4;
        return weight;
    }
    Step next(State previous, int id) {
        State state;
        if (previous.offset + 1 < previous.length) {
            state = new State(previous.region, previous.recent, previous.older, previous.run,
                    previous.length, previous.offset + 1, previous.structureAt, previous.ruralRuns);
        } else {
            Region region = choose(previous, id);
            int minimum, choices;
            switch (region) {
                case TOWN: minimum = 2; choices = 3; break;
                case SUBURB: minimum = 2; choices = 2; break;
                case COUNTRY: minimum = 2; choices = 3; break;
                case RIVERSIDE: case HILLS: minimum = 3; choices = 3; break;
                default: minimum = 2; choices = 4;
            }
            int run = previous.run + 1;
            long salt = id * 0xd1b54a32d192ed03L + run * 0x94d049bb133111ebL;
            int length = minimum + (int) (sample(salt + 11) * choices);
            int structure = -1;
            if ((region == Region.RIVERSIDE || region == Region.HILLS) && sample(salt + 29) < .82)
                structure = 1 + (int) (sample(salt + 43) * (length - 2));
            state = new State(region, previous.region, previous.recent, run, length, 0, structure,
                    region == Region.TOWN ? 0 : previous.ruralRuns + 1);
        }
        JourneySimulation.Terrain terrain = state.region == Region.TOWN
                ? JourneySimulation.Terrain.TOWN : JourneySimulation.Terrain.COUNTRY;
        if (state.offset == state.structureAt) terrain = state.region == Region.RIVERSIDE
                ? JourneySimulation.Terrain.BRIDGE : JourneySimulation.Terrain.TUNNEL;
        double length = 146 + Math.floor(sample(id * 0x9e3779b97f4a7c15L + 101) * 88);
        return new Step(state, terrain, length);
    }

    static double settlement(Region region) {
        switch (region) {
            case TOWN: return 1;
            case SUBURB: return .46;
            case COUNTRY: return .09;
            case RIVERSIDE: return .05;
            case WOODLAND: return .015;
            default: return .025;
        }
    }
    static double woodland(Region region) {
        switch (region) {
            case TOWN: return .1;
            case SUBURB: return .3;
            case COUNTRY: return .22;
            case RIVERSIDE: return .56;
            case WOODLAND: return 1;
            default: return .67;
        }
    }
}
