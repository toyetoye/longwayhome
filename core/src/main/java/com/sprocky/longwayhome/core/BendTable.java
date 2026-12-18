package com.sprocky.longwayhome.core;

import java.util.Arrays;
import java.util.List;

/**
 * Pure-JDK pre-integrated horizontal polyline lookup table and smooth multi-span
 * elevation profile for Schema v2 corridors and legacy procedural roads.
 */
public final class BendTable {
    public static final double DEFAULT_STEP_M = 0.25;
    public static final double DEFAULT_HALF_RAMP_M = 20.0;
    public static final double DEFAULT_DECK_HALF_WIDTH_M = 12.2;

    @FunctionalInterface
    public interface CurvatureSource {
        double curvatureAt(double s);
    }

    /**
     * Smooth C1 multi-span elevation and deck-width profile for Schema v2 packs.
     */
    public static final class ElevationProfile {
        private static final class Transition {
            final double boundaryS;
            final double startS;
            final double endS;
            final double zBefore;
            final double zAfter;

            Transition(double boundaryS, double startS, double endS, double zBefore, double zAfter) {
                this.boundaryS = boundaryS;
                this.startS = startS;
                this.endS = endS;
                this.zBefore = zBefore;
                this.zAfter = zAfter;
            }
        }

        private final CityPack.Span[] spans;
        private final CityPack.LaneSegment[] lanes;
        private final Transition[] transitions;
        private final Transition wrapTransition;
        private final double totalLength;
        private final boolean closed;

        private ElevationProfile(
                List<CityPack.Span> spanList,
                List<CityPack.LaneSegment> laneList,
                double totalLength,
                boolean closed,
                double halfRampM
        ) {
            int n = spanList == null ? 0 : spanList.size();
            this.spans = new CityPack.Span[n];
            for (int i = 0; i < n; i++) {
                this.spans[i] = spanList.get(i);
            }
            int ln = laneList == null ? 0 : laneList.size();
            this.lanes = new CityPack.LaneSegment[ln];
            for (int i = 0; i < ln; i++) {
                this.lanes[i] = laneList.get(i);
            }
            this.closed = closed;
            double len = totalLength;
            if (!(len > 0.0) && n > 0) {
                len = this.spans[n - 1].s1;
            }
            this.totalLength = Math.max(0.0, len);

            double hr = Math.max(0.5, halfRampM);
            Transition[] trans = n > 1 ? new Transition[n - 1] : new Transition[0];
            for (int i = 0; i < n - 1; i++) {
                CityPack.Span a = this.spans[i];
                CityPack.Span b = this.spans[i + 1];
                if (a.deckZ != b.deckZ) {
                    double lA = Math.max(0.0, a.s1 - a.s0);
                    double lB = Math.max(0.0, b.s1 - b.s0);
                    double h = Math.min(hr, Math.min(0.45 * lA, 0.45 * lB));
                    if (h > 1e-6) {
                        double boundary = a.s1;
                        trans[i] = new Transition(boundary, boundary - h, boundary + h, a.deckZ, b.deckZ);
                    }
                }
            }
            this.transitions = trans;

            Transition wrap = null;
            if (closed && n >= 2 && this.totalLength > 0.0) {
                CityPack.Span last = this.spans[n - 1];
                CityPack.Span first = this.spans[0];
                if (last.deckZ != first.deckZ) {
                    double lLast = Math.max(0.0, last.s1 - last.s0);
                    double lFirst = Math.max(0.0, first.s1 - first.s0);
                    double h = Math.min(hr, Math.min(0.45 * lLast, 0.45 * lFirst));
                    if (h > 1e-6) {
                        wrap = new Transition(0.0, -h, h, last.deckZ, first.deckZ);
                    }
                }
            }
            this.wrapTransition = wrap;
        }

        public static ElevationProfile fromPack(CityPack pack) {
            return new ElevationProfile(
                    pack.spans(),
                    pack.lanes(),
                    pack.length(),
                    pack.closed(),
                    DEFAULT_HALF_RAMP_M
            );
        }

        public static ElevationProfile of(
                List<CityPack.Span> spans,
                List<CityPack.LaneSegment> lanes,
                double totalLength,
                boolean closed,
                double halfRampM
        ) {
            return new ElevationProfile(spans, lanes, totalLength, closed, halfRampM);
        }

        public double totalLength() {
            return this.totalLength;
        }

        public boolean closed() {
            return this.closed;
        }

        private double normalizeS(double worldS) {
            if (!Double.isFinite(worldS) || this.spans.length == 0) {
                return 0.0;
            }
            if (!this.closed || !(this.totalLength > 0.0)) {
                return worldS;
            }
            double w = worldS % this.totalLength;
            return w < 0.0 ? w + this.totalLength : w;
        }

        public double elevationAt(double worldS) {
            if (this.spans.length == 0 || !Double.isFinite(worldS)) {
                return 0.0;
            }
            if (!this.closed) {
                if (worldS <= 0.0) {
                    return this.spans[0].deckZ;
                }
                if (this.totalLength > 0.0 && worldS >= this.totalLength) {
                    return this.spans[this.spans.length - 1].deckZ;
                }
            }
            double s = normalizeS(worldS);
            if (this.wrapTransition != null) {
                if (s < this.wrapTransition.endS) {
                    return evalTransition(this.wrapTransition, s);
                }
                double fromEnd = s - this.totalLength;
                if (fromEnd > this.wrapTransition.startS) {
                    return evalTransition(this.wrapTransition, fromEnd);
                }
            }
            for (int i = 0; i < this.transitions.length; i++) {
                Transition tr = this.transitions[i];
                if (tr != null && s >= tr.startS && s <= tr.endS) {
                    return evalTransition(tr, s);
                }
            }
            return spanForNormalized(s).deckZ;
        }

        public double slopeAt(double worldS) {
            if (this.spans.length == 0 || !Double.isFinite(worldS)) {
                return 0.0;
            }
            if (!this.closed) {
                if (worldS <= 0.0 || (this.totalLength > 0.0 && worldS >= this.totalLength)) {
                    return 0.0;
                }
            }
            double s = normalizeS(worldS);
            if (this.wrapTransition != null) {
                if (s < this.wrapTransition.endS) {
                    return evalTransitionSlope(this.wrapTransition, s);
                }
                double fromEnd = s - this.totalLength;
                if (fromEnd > this.wrapTransition.startS) {
                    return evalTransitionSlope(this.wrapTransition, fromEnd);
                }
            }
            for (int i = 0; i < this.transitions.length; i++) {
                Transition tr = this.transitions[i];
                if (tr != null && s >= tr.startS && s <= tr.endS) {
                    return evalTransitionSlope(tr, s);
                }
            }
            return 0.0;
        }

        public double deckHalfWidthAt(double worldS) {
            if (this.lanes.length == 0) {
                return DEFAULT_DECK_HALF_WIDTH_M;
            }
            double w;
            if (!this.closed) {
                w = Math.max(0.0, this.totalLength > 0.0 ? Math.min(this.totalLength, worldS) : worldS);
            } else {
                w = normalizeS(worldS);
            }
            CityPack.LaneSegment match = this.lanes[this.lanes.length - 1];
            for (int i = 0; i < this.lanes.length; i++) {
                CityPack.LaneSegment ln = this.lanes[i];
                if (w >= ln.s0 && (w < ln.s1 || i == this.lanes.length - 1)) {
                    match = ln;
                    break;
                }
            }
            int totalLanes = Math.max(0, match.forward + match.backward);
            double derived = totalLanes * 1.85 + 2.5;
            return Math.max(DEFAULT_DECK_HALF_WIDTH_M, derived);
        }

        public boolean hasNonZeroElevation(double startS, double endS) {
            if (this.spans.length == 0) {
                return false;
            }
            double lo = Math.min(startS, endS);
            double hi = Math.max(startS, endS);
            if (!this.closed) {
                for (int i = 0; i < this.spans.length; i++) {
                    CityPack.Span sp = this.spans[i];
                    if (Math.abs(sp.deckZ) > 1e-5) {
                        double spStart = i == 0 ? Double.NEGATIVE_INFINITY : sp.s0 - DEFAULT_HALF_RAMP_M;
                        double spEnd = i == this.spans.length - 1 ? Double.POSITIVE_INFINITY : sp.s1 + DEFAULT_HALF_RAMP_M;
                        if (spEnd >= lo && spStart <= hi) {
                            return true;
                        }
                    }
                }
                return false;
            }
            for (int i = 0; i < this.spans.length; i++) {
                if (Math.abs(this.spans[i].deckZ) > 1e-5) {
                    if (hi - lo >= this.totalLength) {
                        return true;
                    }
                    double wLo = normalizeS(lo);
                    double wHi = normalizeS(hi);
                    CityPack.Span sp = this.spans[i];
                    double spStart = sp.s0 - DEFAULT_HALF_RAMP_M;
                    double spEnd = sp.s1 + DEFAULT_HALF_RAMP_M;
                    if (wLo <= wHi) {
                        if (spEnd >= wLo && spStart <= wHi) {
                            return true;
                        }
                    } else {
                        if (spEnd >= wLo || spStart <= wHi) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }

        public float bakeVertexY(double worldS, float localY) {
            return (float) (localY + elevationAt(worldS));
        }

        public void bakeVertexElevations(double[] worldS, float[] yInOut) {
            if (worldS == null || yInOut == null) {
                return;
            }
            int count = Math.min(worldS.length, yInOut.length);
            for (int i = 0; i < count; i++) {
                yInOut[i] = (float) (yInOut[i] + elevationAt(worldS[i]));
            }
        }

        private CityPack.Span spanForNormalized(double s) {
            for (int i = 0; i < this.spans.length; i++) {
                CityPack.Span sp = this.spans[i];
                if (s >= sp.s0 && (s < sp.s1 || i == this.spans.length - 1)) {
                    return sp;
                }
            }
            return this.spans[this.spans.length - 1];
        }

        private static double evalTransition(Transition tr, double s) {
            double u = Math.max(0.0, Math.min(1.0, (s - tr.startS) / (tr.endS - tr.startS)));
            double t = u * u * (3.0 - 2.0 * u);
            return tr.zBefore + (tr.zAfter - tr.zBefore) * t;
        }

        private static double evalTransitionSlope(Transition tr, double s) {
            double width = tr.endS - tr.startS;
            if (!(width > 0.0)) {
                return 0.0;
            }
            double u = Math.max(0.0, Math.min(1.0, (s - tr.startS) / width));
            return (tr.zAfter - tr.zBefore) * (6.0 * u * (1.0 - u)) / width;
        }
    }

    public static double smoothSpanElevation(
            List<CityPack.Span> spans,
            double totalLength,
            boolean closed,
            double halfRampM,
            double worldS
    ) {
        return ElevationProfile.of(spans, null, totalLength, closed, halfRampM).elevationAt(worldS);
    }

    private double[] xs = new double[0];
    private double[] zs = new double[0];
    private double[] headings = new double[0];
    private double[] ks = new double[0];
    private int count;
    private double startS;
    private double endS;
    private double stepM = DEFAULT_STEP_M;
    private boolean closed;
    private boolean openEnded;
    private double openMinS;
    private double openMaxS;
    private double lapDx;
    private double lapDz;
    private double lapDh;
    private boolean anyCurvature;
    private final double[] sampleScratch = new double[4];

    public static BendTable forPack(CityPack pack) {
        BendTable table = new BendTable();
        double len = Math.max(DEFAULT_STEP_M, pack.length());
        table.rebuildInternal(0.0, len, DEFAULT_STEP_M, pack.closed(), !pack.closed(), 0.0, pack.length(), pack::curvatureAt);
        return table;
    }

    public void rebuild(
            double startS,
            double endS,
            double stepM,
            boolean openEnded,
            double openMinS,
            double openMaxS,
            CurvatureSource source
    ) {
        rebuildInternal(startS, endS, stepM, false, openEnded, openMinS, openMaxS, source);
    }

    public void rebuildClosed(double length, double stepM, CurvatureSource source) {
        rebuildInternal(0.0, Math.max(stepM, length), stepM, true, false, 0.0, length, source);
    }

    private void rebuildInternal(
            double startS,
            double endS,
            double stepM,
            boolean closed,
            boolean openEnded,
            double openMinS,
            double openMaxS,
            CurvatureSource source
    ) {
        double safeStep = stepM > 1e-6 ? stepM : DEFAULT_STEP_M;
        double s0 = Math.min(startS, endS);
        double s1 = Math.max(s0 + safeStep, endS);
        int needed = Math.max(2, (int) Math.ceil((s1 - s0) / safeStep) + 1);
        ensureCapacity(needed);

        this.startS = s0;
        this.stepM = safeStep;
        this.count = needed;
        this.endS = s0 + (needed - 1) * safeStep;
        this.closed = closed;
        this.openEnded = openEnded;
        this.openMinS = Math.min(openMinS, openMaxS);
        this.openMaxS = Math.max(openMinS, openMaxS);
        this.anyCurvature = false;

        double x = 0.0;
        double z = 0.0;
        double h = 0.0;
        double k0 = evalSource(source, s0, openEnded, this.openMinS, this.openMaxS);
        if (Math.abs(k0) > 1e-12) {
            this.anyCurvature = true;
        }
        this.xs[0] = 0.0;
        this.zs[0] = 0.0;
        this.headings[0] = 0.0;
        this.ks[0] = k0;

        int substeps = Math.max(1, (int) Math.ceil(safeStep / 0.01));
        double hStep = safeStep / substeps;
        for (int i = 0; i < needed - 1; i++) {
            double segStart = s0 + i * safeStep;
            double kSub = k0;
            for (int sub = 0; sub < substeps; sub++) {
                double subStart = segStart + sub * hStep;
                double subMid = subStart + 0.5 * hStep;
                double subEnd = subStart + hStep;
                double km = evalSource(source, subMid, openEnded, this.openMinS, this.openMaxS);
                double k1 = evalSource(source, subEnd, openEnded, this.openMinS, this.openMaxS);
                if (Math.abs(km) > 1e-12 || Math.abs(k1) > 1e-12) {
                    this.anyCurvature = true;
                }

                // RK4 integration of dh/ds = k(s), dx/ds = sin(h), dz/ds = cos(h)
                double dx1 = Math.sin(h);
                double dz1 = Math.cos(h);
                double h2 = h + 0.5 * hStep * kSub;
                double dx2 = Math.sin(h2);
                double dz2 = Math.cos(h2);
                double h3 = h + 0.5 * hStep * km;
                double dx3 = Math.sin(h3);
                double dz3 = Math.cos(h3);
                double h4 = h + hStep * km;
                double dx4 = Math.sin(h4);
                double dz4 = Math.cos(h4);

                x += (hStep / 6.0) * (dx1 + 2.0 * dx2 + 2.0 * dx3 + dx4);
                z += (hStep / 6.0) * (dz1 + 2.0 * dz2 + 2.0 * dz3 + dz4);
                h += (hStep / 6.0) * (kSub + 4.0 * km + k1);
                kSub = k1;
            }

            this.xs[i + 1] = x;
            this.zs[i + 1] = z;
            this.headings[i + 1] = h;
            this.ks[i + 1] = kSub;
            k0 = kSub;
        }

        if (closed) {
            double loopLen = s1 - s0;
            sampleOpenInterior(s0 + loopLen, this.sampleScratch);
            this.lapDx = this.sampleScratch[0];
            this.lapDz = this.sampleScratch[1];
            this.lapDh = this.sampleScratch[2];
        } else {
            this.lapDx = 0.0;
            this.lapDz = 0.0;
            this.lapDh = 0.0;
        }
    }

    private static double evalSource(
            CurvatureSource source,
            double s,
            boolean openEnded,
            double openMinS,
            double openMaxS
    ) {
        if (source == null) {
            return 0.0;
        }
        if (openEnded && (s < openMinS || s > openMaxS)) {
            return 0.0;
        }
        double k = source.curvatureAt(s);
        return Double.isFinite(k) ? k : 0.0;
    }

    private void ensureCapacity(int needed) {
        if (this.xs.length >= needed) {
            return;
        }
        int cap = Math.max(needed, this.xs.length == 0 ? 256 : this.xs.length * 2);
        this.xs = new double[cap];
        this.zs = new double[cap];
        this.headings = new double[cap];
        this.ks = new double[cap];
    }

    public boolean isBuilt() {
        return this.count >= 2;
    }

    public boolean hasCurvature() {
        return this.anyCurvature;
    }

    public double startS() {
        return this.startS;
    }

    public double endS() {
        return this.endS;
    }

    public double stepM() {
        return this.stepM;
    }

    public int count() {
        return this.count;
    }

    public boolean covers(double minS, double maxS) {
        if (this.count < 2) {
            return false;
        }
        if (this.closed) {
            return true;
        }
        if (this.openEnded) {
            return this.startS <= this.openMinS && this.endS >= this.openMaxS;
        }
        double clampedMin = Math.max(0.0, minS);
        double clampedMax = Math.max(clampedMin, maxS);
        return clampedMin >= this.startS && clampedMax <= this.endS;
    }

    public double headingAt(double s) {
        sampleAt(s, this.sampleScratch);
        return this.sampleScratch[2];
    }

    public void sampleAt(double s, double[] out4) {
        if (this.count < 2) {
            Arrays.fill(out4, 0.0);
            out4[1] = s;
            return;
        }
        if (this.closed) {
            double loopLen = this.openMaxS - this.openMinS;
            if (loopLen > 0.0) {
                long lap = (long) Math.floor((s - this.startS) / loopLen);
                double rem = s - lap * loopLen;
                sampleOpenInterior(rem, out4);
                if (lap != 0L) {
                    applyLapTransform(lap, out4);
                }
                return;
            }
        }
        if (s < this.startS) {
            double delta = s - this.startS;
            double h0 = this.headings[0];
            out4[0] = this.xs[0] + delta * Math.sin(h0);
            out4[1] = this.zs[0] + delta * Math.cos(h0);
            out4[2] = h0;
            out4[3] = 0.0;
            return;
        }
        double maxDomain = this.openEnded ? Math.min(this.endS, this.openMaxS) : this.endS;
        if (s > maxDomain) {
            sampleOpenInterior(maxDomain, out4);
            double delta = s - maxDomain;
            double hEnd = out4[2];
            out4[0] += delta * Math.sin(hEnd);
            out4[1] += delta * Math.cos(hEnd);
            out4[3] = 0.0;
            return;
        }
        sampleOpenInterior(s, out4);
    }

    private void sampleOpenInterior(double s, double[] out4) {
        double clamped = Math.max(this.startS, Math.min(this.endS, s));
        double rel = (clamped - this.startS) / this.stepM;
        int idx = Math.min(this.count - 2, Math.max(0, (int) Math.floor(rel)));
        double segS = this.startS + idx * this.stepM;
        double dt = clamped - segS;
        double x = this.xs[idx];
        double z = this.zs[idx];
        double h = this.headings[idx];
        double k0 = this.ks[idx];
        double k1 = this.ks[idx + 1];
        if (dt <= 1e-12) {
            out4[0] = x;
            out4[1] = z;
            out4[2] = h;
            out4[3] = (this.openEnded && (clamped < this.openMinS || clamped > this.openMaxS)) ? 0.0 : k0;
            return;
        }
        double frac = Math.max(0.0, Math.min(1.0, dt / this.stepM));
        double ksAtS = k0 + (k1 - k0) * frac;
        double kMid = 0.5 * (k0 + ksAtS);

        double dx1 = Math.sin(h);
        double dz1 = Math.cos(h);
        double h2 = h + 0.5 * dt * k0;
        double dx2 = Math.sin(h2);
        double dz2 = Math.cos(h2);
        double h3 = h + 0.5 * dt * kMid;
        double dx3 = Math.sin(h3);
        double dz3 = Math.cos(h3);
        double h4 = h + dt * kMid;
        double dx4 = Math.sin(h4);
        double dz4 = Math.cos(h4);

        out4[0] = x + (dt / 6.0) * (dx1 + 2.0 * dx2 + 2.0 * dx3 + dx4);
        out4[1] = z + (dt / 6.0) * (dz1 + 2.0 * dz2 + 2.0 * dz3 + dz4);
        out4[2] = h + 0.5 * (k0 + ksAtS) * dt;
        out4[3] = (this.openEnded && (clamped < this.openMinS || clamped > this.openMaxS)) ? 0.0 : ksAtS;
    }

    private void applyLapTransform(long lap, double[] out4) {
        double bx;
        double bz;
        double bh;
        if (lap > 0L) {
            bx = this.lapDx;
            bz = this.lapDz;
            bh = this.lapDh;
        } else {
            lap = -lap;
            double sn = Math.sin(this.lapDh);
            double cs = Math.cos(this.lapDh);
            bx = -(this.lapDx * cs - this.lapDz * sn);
            bz = -(this.lapDx * sn + this.lapDz * cs);
            bh = -this.lapDh;
        }

        double totalX = 0.0;
        double totalZ = 0.0;
        double totalH = 0.0;
        long exp = lap;
        double powX = bx;
        double powZ = bz;
        double powH = bh;
        while (exp > 0L) {
            if ((exp & 1L) != 0L) {
                double sn = Math.sin(totalH);
                double cs = Math.cos(totalH);
                totalX += powX * cs + powZ * sn;
                totalZ += -powX * sn + powZ * cs;
                totalH += powH;
            }
            exp >>>= 1;
            if (exp > 0L) {
                double sn = Math.sin(powH);
                double cs = Math.cos(powH);
                double nextX = powX + powX * cs + powZ * sn;
                double nextZ = powZ - powX * sn + powZ * cs;
                powX = nextX;
                powZ = nextZ;
                powH += powH;
            }
        }

        double sn = Math.sin(totalH);
        double cs = Math.cos(totalH);
        double remX = out4[0];
        double remZ = out4[1];
        out4[0] = totalX + remX * cs + remZ * sn;
        out4[1] = totalZ - remX * sn + remZ * cs;
        out4[2] += totalH;
    }

    /**
     * Fills {@code knotsOut} (4 floats per knot: x, z, heading, curvature) in the local
     * frame anchored at {@code heroPos}, with zero per-call heap allocations.
     *
     * @return {@code true} if any knot or segment within the window has non-zero curvature
     */
    public boolean fillKnots(double heroPos, float firstOffset, float spacing, int knotCount, float[] knotsOut) {
        sampleAt(heroPos, this.sampleScratch);
        double x0 = this.sampleScratch[0];
        double z0 = this.sampleScratch[1];
        double h0 = this.sampleScratch[2];
        double kHero = this.sampleScratch[3];
        double sn = Math.sin(h0);
        double cs = Math.cos(h0);
        boolean curved = Math.abs(kHero) > 1e-12;

        for (int knot = 0; knot < knotCount; knot++) {
            double worldS = heroPos + firstOffset + (double) knot * spacing;
            sampleAt(worldS, this.sampleScratch);
            double dx = this.sampleScratch[0] - x0;
            double dz = this.sampleScratch[1] - z0;
            double dh = this.sampleScratch[2] - h0;
            double k = (knot == 0 || knot == knotCount - 1) ? 0.0 : this.sampleScratch[3];
            if (Math.abs(k) > 1e-12 || Math.abs(dh) > 1e-9 || Math.abs(this.sampleScratch[3]) > 1e-12) {
                curved = true;
            }
            int i = knot * 4;
            knotsOut[i] = (float) (dx * cs - dz * sn);
            knotsOut[i + 1] = (float) (dx * sn + dz * cs);
            knotsOut[i + 2] = (float) dh;
            knotsOut[i + 3] = (float) k;
        }
        return curved;
    }
}
