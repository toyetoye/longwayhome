package com.sprocky.longwayhome.core;

import java.util.Locale;

/**
 * Pure-JDK Commit-on-Done 256x64 opaque RGBA8888 corner shop-fascia rasterizer.
 *
 * <p>Every emitted pixel guarantees opaque {@code alpha == 255} via
 * {@link PersonalArt#ensureOpaqueAlpha(int[])} and preserves horizontal mirror
 * parity with {@link CityKit#isMirrored()}.
 */
public final class SignWriter {
    public static final int WIDTH = 256;
    public static final int HEIGHT = 64;
    public static final int MAX_LENGTH = OwnerState.MAX_SIGN_CHARS;

    private static final String EXTRA_SYMBOLS = ".'&/";
    private static final String[] EXTRA_GLYPHS = {
        "00000000000000000000000000011000110", // .
        "00110001100010000000000000000000000", // '
        "01100100101010001000101011001001101", // &
        "00001000100010000100010000100010000"  // /
    };

    private SignWriter() {
    }

    public static String normalise(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder filtered = new StringBuilder();
        boolean lastSpace = false;
        String trimmed = raw.trim();
        for (int i = 0; i < trimmed.length() && filtered.length() < MAX_LENGTH; i++) {
            char c = trimmed.charAt(i);
            if (Character.isWhitespace(c)) {
                if (filtered.length() > 0 && !lastSpace) {
                    filtered.append(' ');
                    lastSpace = true;
                }
            } else if (isSupportedChar(c)) {
                filtered.append(c);
                lastSpace = false;
            }
        }
        return filtered.toString().trim();
    }

    private static boolean isSupportedChar(char c) {
        char upper = Character.toUpperCase(c);
        return PlateArt.dot(upper, 0, 0) || "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-".indexOf(upper) >= 0
                || EXTRA_SYMBOLS.indexOf(upper) >= 0;
    }

    static boolean dot(char c, int column, int row) {
        char upper = Character.toUpperCase(c);
        if ("ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-".indexOf(upper) >= 0) {
            return PlateArt.dot(upper, column, row);
        }
        int extra = EXTRA_SYMBOLS.indexOf(upper);
        return extra >= 0 && EXTRA_GLYPHS[extra].charAt(row * 5 + column) == '1';
    }

    public static int[] rasterOpaque(String text, boolean mirrored) {
        return rasterOpaque(text, "lagos", mirrored);
    }

    public static int[] rasterOpaque(String text, String cityId, boolean mirrored) {
        String label = normalise(text);
        int[] pixels = new int[WIDTH * HEIGHT];

        boolean nyc = "nyc".equalsIgnoreCase(cityId);
        int boardBg = nyc ? 0x2A323DFF : 0x1D4A3CFF;
        int trimEdge = nyc ? 0xC6A25EFF : 0xE7D59BFF;
        int innerRule = nyc ? 0x8F723EFF : 0x9C8A58FF;
        int creamInk = 0xF7F3E6FF;

        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                boolean outerFrame = x < 4 || x >= WIDTH - 4 || y < 4 || y >= HEIGHT - 4;
                boolean innerFrame = !outerFrame && (x == 6 || x == WIDTH - 7 || y == 6 || y == HEIGHT - 7);
                int color = outerFrame ? trimEdge : (innerFrame ? innerRule : boardBg);
                pixels[y * WIDTH + x] = color;
            }
        }

        int count = label.length();
        if (count > 0) {
            int scale = count <= 10 ? 4 : (count <= 16 ? 3 : 2);
            int glyphW = 5 * scale;
            int glyphH = 7 * scale;
            int gap = Math.max(2, scale);
            int step = glyphW + gap;
            int totalW = count * glyphW + (count - 1) * gap;
            int maxSpan = WIDTH - 20;
            if (totalW > maxSpan) {
                scale = Math.max(1, scale - 1);
                glyphW = 5 * scale;
                glyphH = 7 * scale;
                gap = 2;
                step = glyphW + gap;
                totalW = count * glyphW + (count - 1) * gap;
            }
            int startX = Math.max(10, (WIDTH - totalW) / 2);
            int startY = (HEIGHT - glyphH) / 2;

            for (int i = 0; i < count; i++) {
                char c = label.charAt(i);
                if (c == ' ') {
                    continue;
                }
                int charX = startX + i * step;
                for (int row = 0; row < 7; row++) {
                    for (int col = 0; col < 5; col++) {
                        if (dot(c, col, row)) {
                            fillGlyphBlock(pixels, charX + col * scale, startY + row * scale, scale, creamInk);
                        }
                    }
                }
            }
        }

        if (mirrored) {
            int[] flipped = new int[pixels.length];
            for (int y = 0; y < HEIGHT; y++) {
                int rowOffset = y * WIDTH;
                for (int x = 0; x < WIDTH; x++) {
                    flipped[rowOffset + (WIDTH - 1 - x)] = pixels[rowOffset + x];
                }
            }
            pixels = flipped;
        }

        PersonalArt.ensureOpaqueAlpha(pixels);
        return pixels;
    }

    private static void fillGlyphBlock(int[] pixels, int x0, int y0, int scale, int rgba) {
        for (int dy = 0; dy < scale; dy++) {
            int py = y0 + dy;
            if (py < 0 || py >= HEIGHT) {
                continue;
            }
            for (int dx = 0; dx < scale; dx++) {
                int px = x0 + dx;
                if (px >= 0 && px < WIDTH) {
                    pixels[py * WIDTH + px] = rgba;
                }
            }
        }
    }
}
