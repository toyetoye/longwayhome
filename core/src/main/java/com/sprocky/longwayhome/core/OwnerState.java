package com.sprocky.longwayhome.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.Objects;

/**
 * Pure-JDK versioned personalization state separated from driving checkpoints.
 * Caches a SHA-256 {@link #appearanceDigest()} over effective appearance inputs so
 * render caches invalidate deterministically on effective state or trial changes
 * without a mutable version counter.
 */
public final class OwnerState {
    public static final int SCHEMA_VERSION = 1;
    public static final int MAX_SIGN_CHARS = 24;
    private static final OwnerState DEFAULTS = new Builder().build();

    private final int schemaVersion;
    private final int carModel;
    private final int carColor;
    private final String carPlate;
    private final String plateStyle;
    private final String roofCargo;
    private final String paintFinish;
    private final String headlightOptics;
    private final String cornerSignText;
    private final boolean homeWindowEnabled;
    private final int trialRevision;
    private final String appearanceDigest;

    private OwnerState(Builder b) {
        this.schemaVersion = SCHEMA_VERSION;
        this.carModel = normalizeModel(b.carModel);
        this.carColor = b.carColor < 0 ? -1 : (b.carColor & 0xFFFFFF);
        this.carPlate = PlateArt.normalise(b.carPlate);
        this.plateStyle = Compat.normalizePlateStyle(b.plateStyle);
        this.roofCargo = Compat.normalizeCargo(b.roofCargo);
        this.paintFinish = Compat.normalizeFinish(b.paintFinish);
        this.headlightOptics = Compat.normalizeOptics(b.headlightOptics);
        this.cornerSignText = normalizeSignText(b.cornerSignText);
        this.homeWindowEnabled = b.homeWindowEnabled;
        this.trialRevision = Math.max(0, b.trialRevision);
        this.appearanceDigest = computeAppearanceDigest(
                this.carModel,
                this.carColor,
                this.carPlate,
                this.plateStyle,
                this.roofCargo,
                this.paintFinish,
                this.headlightOptics,
                this.cornerSignText,
                this.homeWindowEnabled
        );
    }

    public static OwnerState defaults() {
        return DEFAULTS;
    }

    public static OwnerState fromLegacy(int carModel, int carColor, String carPlate) {
        return new Builder()
                .carModel(carModel)
                .carColor(carColor)
                .carPlate(carPlate)
                .build();
    }

    public int schemaVersion() {
        return this.schemaVersion;
    }

    public int carModel() {
        return this.carModel;
    }

    public int carColor() {
        return this.carColor;
    }

    public String carPlate() {
        return this.carPlate;
    }

    public String plateStyle() {
        return this.plateStyle;
    }

    public String roofCargo() {
        return this.roofCargo;
    }

    public String paintFinish() {
        return this.paintFinish;
    }

    public String headlightOptics() {
        return this.headlightOptics;
    }

    public String cornerSignText() {
        return this.cornerSignText;
    }

    public boolean homeWindowEnabled() {
        return this.homeWindowEnabled;
    }

    public int trialRevision() {
        return this.trialRevision;
    }

    public String appearanceDigest() {
        return this.appearanceDigest;
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    public String toJson() {
        StringBuilder sb = new StringBuilder(256);
        sb.append("{\"schema\":").append(this.schemaVersion)
                .append(",\"carModel\":").append(this.carModel)
                .append(",\"carColor\":").append(this.carColor)
                .append(",\"carPlate\":\"");
        appendEscaped(sb, this.carPlate);
        sb.append("\",\"plateStyle\":\"");
        appendEscaped(sb, this.plateStyle);
        sb.append("\",\"roofCargo\":\"");
        appendEscaped(sb, this.roofCargo);
        sb.append("\",\"paintFinish\":\"");
        appendEscaped(sb, this.paintFinish);
        sb.append("\",\"headlightOptics\":\"");
        appendEscaped(sb, this.headlightOptics);
        sb.append("\",\"cornerSignText\":\"");
        appendEscaped(sb, this.cornerSignText);
        sb.append("\",\"homeWindowEnabled\":").append(this.homeWindowEnabled)
                .append(",\"trialRevision\":").append(this.trialRevision)
                .append('}');
        return sb.toString();
    }

    public static OwnerState fromJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return DEFAULTS;
        }
        try {
            Map<String, Object> obj = CorridorJson.parseObject(json);
            return new Builder()
                    .carModel(CorridorJson.optionalInt(obj, "carModel", 0))
                    .carColor(CorridorJson.optionalInt(obj, "carColor", -1))
                    .carPlate(CorridorJson.optionalString(obj, "carPlate", ""))
                    .plateStyle(CorridorJson.optionalString(obj, "plateStyle", Compat.PLATE_PLAIN))
                    .roofCargo(CorridorJson.optionalString(obj, "roofCargo", Compat.CARGO_NONE))
                    .paintFinish(CorridorJson.optionalString(obj, "paintFinish", Compat.FINISH_STANDARD))
                    .headlightOptics(CorridorJson.optionalString(obj, "headlightOptics", Compat.OPTICS_HALOGEN))
                    .cornerSignText(CorridorJson.optionalString(obj, "cornerSignText", ""))
                    .homeWindowEnabled(CorridorJson.optionalBoolean(obj, "homeWindowEnabled", false))
                    .trialRevision(CorridorJson.optionalInt(obj, "trialRevision", 0))
                    .build();
        } catch (RuntimeException ignored) {
            return DEFAULTS;
        }
    }

    private static int normalizeModel(int model) {
        return (model >= 0 && model <= 12) ? model : 0;
    }

    private static String normalizeSignText(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim().replaceAll("\\s+", " ");
        return trimmed.length() > MAX_SIGN_CHARS ? trimmed.substring(0, MAX_SIGN_CHARS) : trimmed;
    }

    private static void appendEscaped(StringBuilder sb, String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') {
                sb.append('\\').append(c);
            } else if (c >= ' ') {
                sb.append(c);
            }
        }
    }

    private static String computeAppearanceDigest(
            int carModel,
            int carColor,
            String carPlate,
            String plateStyle,
            String roofCargo,
            String paintFinish,
            String headlightOptics,
            String cornerSignText,
            boolean homeWindowEnabled
    ) {
        String canonical = SCHEMA_VERSION
                + "|" + carModel
                + "|" + carColor
                + "|" + carPlate
                + "|" + plateStyle
                + "|" + roofCargo
                + "|" + paintFinish
                + "|" + headlightOptics
                + "|" + cornerSignText
                + "|" + homeWindowEnabled;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(32);
            for (int i = 0; i < 16 && i < bytes.length; i++) {
                int v = bytes[i] & 0xFF;
                if (v < 16) {
                    hex.append('0');
                }
                hex.append(Integer.toHexString(v));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof OwnerState)) {
            return false;
        }
        OwnerState other = (OwnerState) o;
        return this.schemaVersion == other.schemaVersion
                && this.carModel == other.carModel
                && this.carColor == other.carColor
                && this.homeWindowEnabled == other.homeWindowEnabled
                && this.trialRevision == other.trialRevision
                && this.carPlate.equals(other.carPlate)
                && this.plateStyle.equals(other.plateStyle)
                && this.roofCargo.equals(other.roofCargo)
                && this.paintFinish.equals(other.paintFinish)
                && this.headlightOptics.equals(other.headlightOptics)
                && this.cornerSignText.equals(other.cornerSignText);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                this.schemaVersion,
                this.carModel,
                this.carColor,
                this.carPlate,
                this.plateStyle,
                this.roofCargo,
                this.paintFinish,
                this.headlightOptics,
                this.cornerSignText,
                this.homeWindowEnabled,
                this.trialRevision
        );
    }

    public static final class Builder {
        private int carModel = 0;
        private int carColor = -1;
        private String carPlate = "";
        private String plateStyle = Compat.PLATE_PLAIN;
        private String roofCargo = Compat.CARGO_NONE;
        private String paintFinish = Compat.FINISH_STANDARD;
        private String headlightOptics = Compat.OPTICS_HALOGEN;
        private String cornerSignText = "";
        private boolean homeWindowEnabled = false;
        private int trialRevision = 0;

        public Builder() {
        }

        private Builder(OwnerState src) {
            this.carModel = src.carModel;
            this.carColor = src.carColor;
            this.carPlate = src.carPlate;
            this.plateStyle = src.plateStyle;
            this.roofCargo = src.roofCargo;
            this.paintFinish = src.paintFinish;
            this.headlightOptics = src.headlightOptics;
            this.cornerSignText = src.cornerSignText;
            this.homeWindowEnabled = src.homeWindowEnabled;
            this.trialRevision = src.trialRevision;
        }

        public Builder carModel(int carModel) {
            this.carModel = carModel;
            return this;
        }

        public Builder carColor(int carColor) {
            this.carColor = carColor;
            return this;
        }

        public Builder carPlate(String carPlate) {
            this.carPlate = carPlate;
            return this;
        }

        public Builder plateStyle(String plateStyle) {
            this.plateStyle = plateStyle;
            return this;
        }

        public Builder roofCargo(String roofCargo) {
            this.roofCargo = roofCargo;
            return this;
        }

        public Builder paintFinish(String paintFinish) {
            this.paintFinish = paintFinish;
            return this;
        }

        public Builder headlightOptics(String headlightOptics) {
            this.headlightOptics = headlightOptics;
            return this;
        }

        public Builder cornerSignText(String cornerSignText) {
            this.cornerSignText = cornerSignText;
            return this;
        }

        public Builder homeWindowEnabled(boolean homeWindowEnabled) {
            this.homeWindowEnabled = homeWindowEnabled;
            return this;
        }

        public Builder trialRevision(int trialRevision) {
            this.trialRevision = trialRevision;
            return this;
        }

        public OwnerState build() {
            return new OwnerState(this);
        }
    }
}
