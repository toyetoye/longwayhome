package com.sprocky.longwayhome.core;

/**
 * Pure-JDK immutable 24h showroom model trial state with a monotonic high-water mark
 * to defeat device clock rollback.
 */
public final class Trial {
    public static final Trial NONE = new Trial(-1, 0L, 0L, 0L);

    private final int carModel;
    private final long startedEpochMs;
    private final long expiresEpochMs;
    private final long highWaterEpochMs;

    public Trial(int carModel, long startedEpochMs, long expiresEpochMs, long highWaterEpochMs) {
        this.carModel = carModel < 0 ? -1 : carModel;
        this.startedEpochMs = Math.max(0L, startedEpochMs);
        this.expiresEpochMs = Math.max(0L, expiresEpochMs);
        this.highWaterEpochMs = Math.max(0L, highWaterEpochMs);
    }

    public int carModel() {
        return this.carModel;
    }

    public long startedEpochMs() {
        return this.startedEpochMs;
    }

    public long expiresEpochMs() {
        return this.expiresEpochMs;
    }

    public long highWaterEpochMs() {
        return this.highWaterEpochMs;
    }

    public boolean isActive(long nowEpochMs) {
        return this.carModel >= 0
                && this.expiresEpochMs > this.startedEpochMs
                && nowEpochMs >= this.startedEpochMs
                && nowEpochMs < this.expiresEpochMs
                && this.highWaterEpochMs < this.expiresEpochMs;
    }

    public Trial advanceHighWater(long nowEpochMs) {
        long nextHighWater = Math.max(this.highWaterEpochMs, Math.max(0L, nowEpochMs));
        if (nextHighWater == this.highWaterEpochMs) {
            return this;
        }
        return new Trial(this.carModel, this.startedEpochMs, this.expiresEpochMs, nextHighWater);
    }

    public boolean grantsCarModel(int model, long nowEpochMs) {
        return this.isActive(nowEpochMs) && this.carModel == model;
    }
}
