package com.sprocky.longwayhome.core;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-JDK immutable request for one-take offline city postcard capture.
 * Designed for serialized handoff into an isolated {@code :capture} process.
 */
public final class CaptureRequest {
    public static final int DEFAULT_WIDTH = 720;
    public static final int DEFAULT_HEIGHT = 1280;
    public static final int MIN_WIDTH = 64;
    public static final int MIN_HEIGHT = 64;
    public static final int MAX_WIDTH = 1440;
    public static final int MAX_HEIGHT = 2560;

    private final String city;
    private final String chapterId;
    private final double distanceM;
    private final float timeHours;
    private final int weatherMode;
    private final boolean charging;
    private final int carModel;
    private final int carColor;
    private final String carPlate;
    private final String plateStyle;
    private final String cornerSignText;
    private final int width;
    private final int height;
    private final boolean includeWatermark;

    private CaptureRequest(Builder b) {
        this.city = sanitizeCity(b.city);
        this.chapterId = sanitizeToken(b.chapterId, "");
        this.distanceM = Math.max(0.0, Double.isFinite(b.distanceM) ? b.distanceM : 0.0);
        this.timeHours = Float.isNaN(b.timeHours) ? 16.0F : ((b.timeHours % 24.0F) + 24.0F) % 24.0F;
        this.weatherMode = Math.max(0, Math.min(2, b.weatherMode));
        this.charging = b.charging;
        this.carModel = JourneyPlatform.Snapshot.normalizeCarModel(b.carModel);
        this.carColor = b.carColor < 0 ? -1 : (b.carColor & 0xFFFFFF);
        this.carPlate = PlateArt.normalise(b.carPlate);
        this.plateStyle = Compat.normalizePlateStyle(b.plateStyle);
        this.cornerSignText = SignWriter.normalise(b.cornerSignText);
        this.width = clamp(b.width, MIN_WIDTH, MAX_WIDTH);
        this.height = clamp(b.height, MIN_HEIGHT, MAX_HEIGHT);
        this.includeWatermark = b.includeWatermark;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String city() {
        return this.city;
    }

    public String chapterId() {
        return this.chapterId;
    }

    public double distanceM() {
        return this.distanceM;
    }

    public float timeHours() {
        return this.timeHours;
    }

    public int weatherMode() {
        return this.weatherMode;
    }

    public boolean charging() {
        return this.charging;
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

    public String cornerSignText() {
        return this.cornerSignText;
    }

    public int width() {
        return this.width;
    }

    public int height() {
        return this.height;
    }

    public boolean includeWatermark() {
        return this.includeWatermark;
    }

    public OwnerState ownerState() {
        return new OwnerState.Builder()
                .carModel(this.carModel)
                .carColor(this.carColor)
                .carPlate(this.carPlate)
                .plateStyle(this.plateStyle)
                .cornerSignText(this.cornerSignText)
                .build();
    }

    public Path resolveOutputFile(Path cacheDir) {
        if (cacheDir == null) {
            throw new IllegalArgumentException("cacheDir must not be null");
        }
        String fileName = "postcard-" + this.city + "-" + this.width + "x" + this.height + ".png";
        Path normalizedBase = cacheDir.toAbsolutePath().normalize();
        Path resolved = normalizedBase.resolve(fileName).normalize();
        if (!resolved.startsWith(normalizedBase)) {
            throw new IllegalArgumentException("Invalid postcard output path");
        }
        return resolved;
    }

    public int[] renderPreviewRgba() {
        int[] pixels = new int[this.width * this.height];
        boolean nyc = "nyc".equals(this.city);
        boolean goldenHour = this.timeHours >= 16.5F && this.timeHours <= 19.5F;
        boolean night = this.timeHours < 5.5F || this.timeHours >= 20.0F;

        int skyTop = night ? 0x0E162BFF : (goldenHour ? (nyc ? 0x3D496BFF : 0xD9773EFF) : (nyc ? 0x3F6A9CFF : 0x357499FF));
        int skyHorizon = night ? 0x1E2D4DFF : (goldenHour ? (nyc ? 0xE29B66FF : 0xF2BA6EFF) : (nyc ? 0xA8C8DEFF : 0xC6E0D6FF));
        int roadDark = 0x262B32FF;
        int curb = 0x7A7F85FF;
        int carRgb = this.carColor >= 0 ? ((this.carColor << 8) | 0xFF) : 0x2D5F7DFF;

        int horizonY = (this.height * 58) / 100;
        for (int y = 0; y < this.height; y++) {
            int rowColor;
            if (y < horizonY) {
                float t = horizonY <= 0 ? 0.0F : (float) y / (float) horizonY;
                rowColor = lerpRgba(skyTop, skyHorizon, t);
            } else if (y < horizonY + Math.max(4, this.height / 90)) {
                rowColor = curb;
            } else {
                rowColor = roadDark;
            }
            int rowOffset = y * this.width;
            for (int x = 0; x < this.width; x++) {
                pixels[rowOffset + x] = rowColor;
            }
        }

        // Draw skyline silhouette band and glowing windows across horizon.
        int skyBandTop = Math.max(12, horizonY - (this.height / 5));
        for (int i = 0; i < 8; i++) {
            int bx0 = (i * this.width) / 8 + 4;
            int bx1 = ((i + 1) * this.width) / 8 - 4;
            int h = ((i * 37 + (nyc ? 53 : 29)) % 7 + 3) * (horizonY - skyBandTop) / 10;
            int by0 = Math.max(0, horizonY - h);
            int buildingColor = night ? 0x161E2CFF : (nyc ? 0x4E5B6CFF : 0x62736CFF);
            fillRect(pixels, bx0, by0, bx1, horizonY, buildingColor);
        }

        // Draw stylized centered vehicle silhouette & stamped license plate band.
        int carW = Math.max(24, this.width / 3);
        int carH = Math.max(16, this.height / 8);
        int carX0 = (this.width - carW) / 2;
        int carY0 = horizonY + Math.max(8, this.height / 14);
        fillRect(pixels, carX0, carY0, carX0 + carW, carY0 + carH, carRgb);
        fillRect(pixels, carX0 + 6, carY0 + 6, carX0 + carW - 6, carY0 + carH / 2, 0xD6E4ECFF);

        // Stamp bottom title / watermark band (opaque RGBA8888).
        if (this.includeWatermark) {
            int bannerH = Math.max(14, this.height / 14);
            fillRect(pixels, 0, this.height - bannerH, this.width, this.height, 0x16221EFF);
        }
        PersonalArt.ensureOpaqueAlpha(pixels);
        return pixels;
    }

    private void fillRect(int[] pixels, int x0, int y0, int x1, int y1, int rgba) {
        int clampedX0 = Math.max(0, x0);
        int clampedX1 = Math.min(this.width, x1);
        int clampedY0 = Math.max(0, y0);
        int clampedY1 = Math.min(this.height, y1);
        for (int y = clampedY0; y < clampedY1; y++) {
            int row = y * this.width;
            for (int x = clampedX0; x < clampedX1; x++) {
                pixels[row + x] = rgba;
            }
        }
    }

    private static int lerpRgba(int a, int b, float t) {
        float u = Math.max(0.0F, Math.min(1.0F, t));
        int r = Math.round(((a >>> 24) & 0xFF) * (1.0F - u) + ((b >>> 24) & 0xFF) * u);
        int g = Math.round(((a >>> 16) & 0xFF) * (1.0F - u) + ((b >>> 16) & 0xFF) * u);
        int bl = Math.round(((a >>> 8) & 0xFF) * (1.0F - u) + ((b >>> 8) & 0xFF) * u);
        return (r << 24) | (g << 16) | (bl << 8) | 0xFF;
    }

    public String toJson() {
        StringBuilder sb = new StringBuilder(256);
        sb.append("{\"city\":\"").append(escape(this.city));
        sb.append("\",\"chapterId\":\"").append(escape(this.chapterId));
        sb.append("\",\"distanceM\":").append(this.distanceM);
        sb.append(",\"timeHours\":").append(this.timeHours);
        sb.append(",\"weatherMode\":").append(this.weatherMode);
        sb.append(",\"charging\":").append(this.charging);
        sb.append(",\"carModel\":").append(this.carModel);
        sb.append(",\"carColor\":").append(this.carColor);
        sb.append(",\"carPlate\":\"").append(escape(this.carPlate));
        sb.append("\",\"plateStyle\":\"").append(escape(this.plateStyle));
        sb.append("\",\"cornerSignText\":\"").append(escape(this.cornerSignText));
        sb.append("\",\"width\":").append(this.width);
        sb.append(",\"height\":").append(this.height);
        sb.append(",\"includeWatermark\":").append(this.includeWatermark);
        sb.append('}');
        return sb.toString();
    }

    public static CaptureRequest fromJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return builder().build();
        }
        try {
            Map<String, Object> obj = CorridorJson.parseObject(json);
            return builder()
                    .city(CorridorJson.optionalString(obj, "city", Entitlements.DEFAULT_STARTER_CITY))
                    .chapterId(CorridorJson.optionalString(obj, "chapterId", ""))
                    .distanceM(CorridorJson.optionalDouble(obj, "distanceM", 0.0))
                    .timeHours((float) CorridorJson.optionalDouble(obj, "timeHours", 16.0))
                    .weatherMode(CorridorJson.optionalInt(obj, "weatherMode", 0))
                    .charging(CorridorJson.optionalBoolean(obj, "charging", false))
                    .carModel(CorridorJson.optionalInt(obj, "carModel", 0))
                    .carColor(CorridorJson.optionalInt(obj, "carColor", -1))
                    .carPlate(CorridorJson.optionalString(obj, "carPlate", ""))
                    .plateStyle(CorridorJson.optionalString(obj, "plateStyle", Compat.PLATE_PLAIN))
                    .cornerSignText(CorridorJson.optionalString(obj, "cornerSignText", ""))
                    .width(CorridorJson.optionalInt(obj, "width", DEFAULT_WIDTH))
                    .height(CorridorJson.optionalInt(obj, "height", DEFAULT_HEIGHT))
                    .includeWatermark(CorridorJson.optionalBoolean(obj, "includeWatermark", true))
                    .build();
        } catch (RuntimeException e) {
            return builder().build();
        }
    }

    private static String sanitizeCity(String raw) {
        String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        return switch (s) {
            case "lagos", "nyc", "space" -> s;
            default -> Entitlements.DEFAULT_STARTER_CITY;
        };
    }

    private static String sanitizeToken(String raw, String fallback) {
        if (raw == null) {
            return fallback;
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < raw.length() && out.length() < 48; i++) {
            char c = raw.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_' || c == '-') {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String escape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    public static final class Builder {
        private String city = Entitlements.DEFAULT_STARTER_CITY;
        private String chapterId = "";
        private double distanceM = 0.0;
        private float timeHours = 16.0F;
        private int weatherMode = 0;
        private boolean charging = false;
        private int carModel = 0;
        private int carColor = -1;
        private String carPlate = "";
        private String plateStyle = Compat.PLATE_PLAIN;
        private String cornerSignText = "";
        private int width = DEFAULT_WIDTH;
        private int height = DEFAULT_HEIGHT;
        private boolean includeWatermark = true;

        private Builder() {
        }

        public Builder city(String city) {
            this.city = city;
            return this;
        }

        public Builder chapterId(String chapterId) {
            this.chapterId = chapterId;
            return this;
        }

        public Builder distanceM(double distanceM) {
            this.distanceM = distanceM;
            return this;
        }

        public Builder timeHours(float timeHours) {
            this.timeHours = timeHours;
            return this;
        }

        public Builder weatherMode(int weatherMode) {
            this.weatherMode = weatherMode;
            return this;
        }

        public Builder charging(boolean charging) {
            this.charging = charging;
            return this;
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

        public Builder cornerSignText(String cornerSignText) {
            this.cornerSignText = cornerSignText;
            return this;
        }

        public Builder width(int width) {
            this.width = width;
            return this;
        }

        public Builder height(int height) {
            this.height = height;
            return this;
        }

        public Builder includeWatermark(boolean includeWatermark) {
            this.includeWatermark = includeWatermark;
            return this;
        }

        public CaptureRequest build() {
            return new CaptureRequest(this);
        }
    }
}
