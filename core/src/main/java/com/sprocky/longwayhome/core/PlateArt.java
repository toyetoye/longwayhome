package com.sprocky.longwayhome.core;

import java.util.Locale;

public final class PlateArt {
   public static final int WIDTH = 256;
   public static final int HEIGHT = 64;
   public static final int MAX_LENGTH = 8;
   private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-";
   private static final String[] GLYPHS = new String[]{
      "01110100011000111111100011000110001",
      "11110100011000111110100011000111110",
      "01110100011000010000100001000101110",
      "11110100011000110001100011000111110",
      "11111100001000011110100001000011111",
      "11111100001000011110100001000010000",
      "01110100011000010111100011000101111",
      "10001100011000111111100011000110001",
      "01110001000010000100001000010001110",
      "00111000100001000010000101001001100",
      "10001100101010011000101001001010001",
      "10000100001000010000100001000011111",
      "10001110111010110101100011000110001",
      "10001110011010110011100011000110001",
      "01110100011000110001100011000101110",
      "11110100011000111110100001000010000",
      "01110100011000110001101011001001101",
      "11110100011000111110101001001010001",
      "01111100001000001110000010000111110",
      "11111001000010000100001000010000100",
      "10001100011000110001100011000101110",
      "10001100011000110001100010101000100",
      "10001100011000110101101011101110001",
      "10001100010101000100010101000110001",
      "10001100010101000100001000010000100",
      "11111000010001000100010001000011111",
      "01110100011001110101110011000101110",
      "00100011000010000100001000010001110",
      "01110100010000100010001000100011111",
      "11110000010000101110000010000111110",
      "00010001100101010010111110001000010",
      "11111100001111000001000011000101110",
      "00110010001000011110100011000101110",
      "11111000010001000100010000100001000",
      "01110100011000101110100011000101110",
      "01110100011000101111000010001001100",
      "00000000000000011111000000000000000"
   };

   private PlateArt() {
   }

   public static String normalise(String text) {
      if (text == null) {
         return "";
      } else {
         StringBuilder out = new StringBuilder();
         String upper = text.toUpperCase(Locale.ROOT);

         for (int i = 0; i < upper.length() && out.length() < 8; i++) {
            char c = upper.charAt(i);
            if (c == ' ' ? out.length() > 0 && out.charAt(out.length() - 1) != ' ' : "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-".indexOf(c) >= 0) {
               out.append(c);
            }
         }

         return out.toString().trim();
      }
   }

   static boolean dot(char c, int column, int row) {
      int index = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-".indexOf(c);
      return index >= 0 && GLYPHS[index].charAt(row * 5 + column) == '1';
   }

   public static int[] raster(String text, boolean mirrored) {
      String plate = normalise(text);
      int[] pixels = new int[16384];
      int paper = -202117889;
      int ink = 405159423;
      int edge = 589967615;

      for (int y = 0; y < 64; y++) {
         for (int x = 0; x < 256; x++) {
            pixels[y * 256 + x] = x >= 4 && y >= 4 && x < 252 && y < 60 ? paper : edge;
         }
      }

      int count = plate.length();
      if (count > 0) {
         int cell = Math.min(6, 228 / (count * 6 - 1));
         int left = (256 - (count * 6 - 1) * cell) / 2;
         int top = (64 - 7 * cell) / 2;

         for (int i = 0; i < count; i++) {
            for (int row = 0; row < 7; row++) {
               for (int column = 0; column < 5; column++) {
                  if (dot(plate.charAt(i), column, row)) {
                     int x0 = left + (i * 6 + column) * cell;
                     int y0 = top + row * cell;

                     for (int y = y0; y < y0 + cell; y++) {
                        for (int x = x0; x < x0 + cell; x++) {
                           pixels[y * 256 + x] = ink;
                        }
                     }
                  }
               }
            }
         }
      }

      if (mirrored) {
         for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 128; x++) {
               int a = y * 256 + x;
               int b = y * 256 + 256 - 1 - x;
               int swap = pixels[a];
               pixels[a] = pixels[b];
               pixels[b] = swap;
            }
         }
      }

      return pixels;
   }

   public static int[] rasterOpaque(String text, boolean mirrored) {
      int[] pixels = raster(text, mirrored);
      for (int i = 0; i < pixels.length; i++) {
         pixels[i] = (pixels[i] & 0xFFFFFF00) | 0xFF;
      }
      return pixels;
   }

   public static int[] rasterStyledOpaque(String text, String plateStyle, boolean mirrored) {
      String style = Compat.normalizePlateStyle(plateStyle);
      if (Compat.PLATE_PLAIN.equals(style)) {
         return rasterOpaque(text, mirrored);
      }

      String plate = normalise(text);
      int[] pixels = new int[WIDTH * HEIGHT];
      boolean lagos = Compat.PLATE_LAGOS.equals(style);
      int paper = lagos ? 0xF5F7F2FF : 0xF2A922FF;
      int band = lagos ? 0x137A3EFF : 0x173668FF;
      int ink = lagos ? 0x10336BFF : 0x13294BFF;
      int edge = lagos ? 0x224A2AFF : 0x13294BFF;

      for (int y = 0; y < HEIGHT; y++) {
         for (int x = 0; x < WIDTH; x++) {
            int color;
            if (x < 4 || y < 4 || x >= WIDTH - 4 || y >= HEIGHT - 4) {
               color = edge;
            } else if (y < 14) {
               color = lagos && x >= 112 && x < 144 ? 0xF7FAF5FF : band;
            } else {
               color = paper;
            }
            pixels[y * WIDTH + x] = color;
         }
      }

      int count = plate.length();
      if (count > 0) {
         int cell = Math.min(5, 228 / (count * 6 - 1));
         int left = (WIDTH - (count * 6 - 1) * cell) / 2;
         int top = 16 + ((HEIGHT - 20) - 7 * cell) / 2;

         for (int i = 0; i < count; i++) {
            for (int row = 0; row < 7; row++) {
               for (int column = 0; column < 5; column++) {
                  if (dot(plate.charAt(i), column, row)) {
                     int x0 = left + (i * 6 + column) * cell;
                     int y0 = top + row * cell;
                     for (int y = y0; y < y0 + cell; y++) {
                        for (int x = x0; x < x0 + cell; x++) {
                           pixels[y * WIDTH + x] = ink;
                        }
                     }
                  }
               }
            }
         }
      }

      if (mirrored) {
         for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH / 2; x++) {
               int a = y * WIDTH + x;
               int b = y * WIDTH + WIDTH - 1 - x;
               int swap = pixels[a];
               pixels[a] = pixels[b];
               pixels[b] = swap;
            }
         }
      }

      PersonalArt.ensureOpaqueAlpha(pixels);
      return pixels;
   }

   public static boolean allPixelsOpaque(int[] pixels) {
      if (pixels == null || pixels.length == 0) {
         return false;
      }
      for (int px : pixels) {
         if ((px & 0xFF) != 0xFF) {
            return false;
         }
      }
      return true;
   }
}
