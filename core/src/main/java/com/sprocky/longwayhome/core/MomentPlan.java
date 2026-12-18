package com.sprocky.longwayhome.core;

/**
 * Pure-JDK immutable description of a planned roadside or city moment candidate
 * arbitrated across visible chunks by {@link MomentArbiter}.
 */
public final class MomentPlan {
    public enum Layer {
        NARRATIVE,
        AMBIENT
    }

    public enum Kind {
        LEGACY_PARTY,
        LEGACY_MATCH,
        LEGACY_ROADWORKS,
        LEGACY_FAIR,
        LEGACY_CARLOT,
        LEGACY_FUNFAIR,
        LAGOS_HAWKER,
        LAGOS_UP_NEPA,
        LAGOS_MAI_SUYA,
        NYC_STEAM_VENT,
        NYC_SUBWAY_GRATE,
        NYC_STOOP_TRIO
    }

    private final String id;
    private final String cityId;
    private final int chunkId;
    private final double localZ;
    private final double worldZ;
    private final Layer layer;
    private final Kind kind;
    private final int priority;
    private final int legacyEventIndex;
    private final String bubbleTag;
    private final boolean mutatesHeroStop;

    public MomentPlan(
            String id,
            String cityId,
            int chunkId,
            double localZ,
            double worldZ,
            Layer layer,
            Kind kind,
            int priority,
            int legacyEventIndex,
            String bubbleTag,
            boolean mutatesHeroStop
    ) {
        this.id = id == null ? "" : id;
        this.cityId = cityId == null ? "" : cityId;
        this.chunkId = chunkId;
        this.localZ = localZ;
        this.worldZ = worldZ;
        this.layer = layer == null ? Layer.AMBIENT : layer;
        this.kind = kind == null ? Kind.LEGACY_PARTY : kind;
        this.priority = priority;
        this.legacyEventIndex = legacyEventIndex;
        this.bubbleTag = bubbleTag == null ? "" : bubbleTag;
        this.mutatesHeroStop = mutatesHeroStop;
    }

    public String id() {
        return this.id;
    }

    public String cityId() {
        return this.cityId;
    }

    public int chunkId() {
        return this.chunkId;
    }

    public double localZ() {
        return this.localZ;
    }

    public double worldZ() {
        return this.worldZ;
    }

    public Layer layer() {
        return this.layer;
    }

    public Kind kind() {
        return this.kind;
    }

    public int priority() {
        return this.priority;
    }

    public int legacyEventIndex() {
        return this.legacyEventIndex;
    }

    public String bubbleTag() {
        return this.bubbleTag;
    }

    public boolean mutatesHeroStop() {
        return this.mutatesHeroStop;
    }
}
