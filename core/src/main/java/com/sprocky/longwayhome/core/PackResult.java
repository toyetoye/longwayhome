package com.sprocky.longwayhome.core;

import java.util.Objects;

/**
 * Explicit outcome of loading a Schema v2 {@link CityPack}.
 * Always returns {@link Loaded} or {@link Rejected} — never {@code null}.
 */
public abstract class PackResult {
    PackResult() {
    }

    public abstract boolean isLoaded();

    public final boolean isRejected() {
        return !isLoaded();
    }

    public abstract CityPack pack();

    public abstract String code();

    public abstract String reason();

    public static Loaded loaded(CityPack pack) {
        return new Loaded(Objects.requireNonNull(pack, "pack must not be null"));
    }

    public static Rejected rejected(String code, String reason) {
        if (code == null || code.trim().isEmpty()) {
            throw new IllegalArgumentException("Rejection code must be non-empty");
        }
        if (reason == null || reason.trim().isEmpty()) {
            throw new IllegalArgumentException("Rejection reason must be non-empty");
        }
        return new Rejected(code, reason);
    }

    public static final class Loaded extends PackResult {
        public final CityPack pack;

        Loaded(CityPack pack) {
            this.pack = pack;
        }

        @Override
        public boolean isLoaded() {
            return true;
        }

        @Override
        public CityPack pack() {
            return this.pack;
        }

        @Override
        public String code() {
            return "";
        }

        @Override
        public String reason() {
            return "";
        }
    }

    public static final class Rejected extends PackResult {
        public final String code;
        public final String reason;

        Rejected(String code, String reason) {
            this.code = code;
            this.reason = reason;
        }

        @Override
        public boolean isLoaded() {
            return false;
        }

        @Override
        public CityPack pack() {
            throw new IllegalStateException("CityPack rejected [" + this.code + "]: " + this.reason);
        }

        @Override
        public String code() {
            return this.code;
        }

        @Override
        public String reason() {
            return this.reason;
        }
    }
}
