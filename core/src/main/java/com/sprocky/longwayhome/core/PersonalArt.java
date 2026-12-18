package com.sprocky.longwayhome.core;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.TextureData;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.function.Supplier;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Commit-on-Done atomic file-backed opaque PNG helper plus libGDX managed
 * {@link TextureData} wrapper (modeled on {@code RadialTextureData}) with
 * deterministic fallback regeneration across EGL context restores.
 *
 * <p>Every committed and restored pixel has {@code alpha == 255} ({@code 1.0})
 * to preserve {@code ScenicShaderProvider}'s alpha channel contract (walled glass
 * vs opaque wall/trim).
 */
public final class PersonalArt {
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private PersonalArt() {
    }

    public static final class DecodedImage {
        public final int width;
        public final int height;
        public final int[] rgba8888;

        public DecodedImage(int width, int height, int[] rgba8888) {
            this.width = width;
            this.height = height;
            this.rgba8888 = rgba8888;
        }
    }

    public static final class CommitResult {
        public final String digest;
        public final Path file;

        public CommitResult(String digest, Path file) {
            this.digest = digest;
            this.file = file;
        }
    }

    public static void ensureOpaqueAlpha(int[] rgba8888) {
        if (rgba8888 == null) {
            return;
        }
        for (int i = 0; i < rgba8888.length; i++) {
            rgba8888[i] = (rgba8888[i] & 0xFFFFFF00) | 0xFF;
        }
    }

    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(data);
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                int v = b & 0xFF;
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

    public static byte[] encodeOpaquePng(int width, int height, int[] rgba8888) {
        if (width <= 0 || height <= 0 || rgba8888 == null || rgba8888.length != width * height) {
            throw new IllegalArgumentException("Invalid dimensions or pixel array length");
        }
        byte[] raw = new byte[height * (1 + width * 4)];
        int dst = 0;
        int src = 0;
        for (int y = 0; y < height; y++) {
            raw[dst++] = 0; // Filter type 0 (None)
            for (int x = 0; x < width; x++) {
                int px = rgba8888[src++];
                raw[dst++] = (byte) ((px >>> 24) & 0xFF);
                raw[dst++] = (byte) ((px >>> 16) & 0xFF);
                raw[dst++] = (byte) ((px >>> 8) & 0xFF);
                raw[dst++] = (byte) 0xFF; // Enforced alpha == 1.0
            }
        }
        byte[] idat = compressZlib(raw);
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream(64 + idat.length);
            baos.write(PNG_SIGNATURE);
            ByteArrayOutputStream ihdr = new ByteArrayOutputStream(13);
            DataOutputStream ihdrOut = new DataOutputStream(ihdr);
            ihdrOut.writeInt(width);
            ihdrOut.writeInt(height);
            ihdrOut.writeByte(8); // bit depth
            ihdrOut.writeByte(6); // RGBA color type
            ihdrOut.writeByte(0); // compression
            ihdrOut.writeByte(0); // filter
            ihdrOut.writeByte(0); // non-interlaced
            ihdrOut.flush();
            writeChunk(baos, "IHDR", ihdr.toByteArray());
            writeChunk(baos, "IDAT", idat);
            writeChunk(baos, "IEND", new byte[0]);
            return baos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("PNG encoding failed", e);
        }
    }

    public static DecodedImage decodePngRgba(byte[] pngBytes) {
        if (pngBytes == null || pngBytes.length < 33) {
            throw new IllegalArgumentException("PNG payload too small");
        }
        for (int i = 0; i < PNG_SIGNATURE.length; i++) {
            if (pngBytes[i] != PNG_SIGNATURE[i]) {
                throw new IllegalArgumentException("Invalid PNG signature");
            }
        }
        int pos = PNG_SIGNATURE.length;
        int width = 0;
        int height = 0;
        ByteArrayOutputStream idatAll = new ByteArrayOutputStream();
        boolean sawIhdr = false;
        boolean sawIend = false;
        while (pos + 12 <= pngBytes.length) {
            int len = readIntBE(pngBytes, pos);
            pos += 4;
            if (len < 0 || pos + 4 + (long) len + 4 > pngBytes.length) {
                throw new IllegalArgumentException("Truncated PNG chunk");
            }
            String type = new String(pngBytes, pos, 4, java.nio.charset.StandardCharsets.US_ASCII);
            CRC32 crc = new CRC32();
            crc.update(pngBytes, pos, 4 + len);
            pos += 4;
            int expectedCrc = (int) crc.getValue();
            int actualCrc = readIntBE(pngBytes, pos + len);
            if (expectedCrc != actualCrc) {
                throw new IllegalArgumentException("CRC mismatch in PNG chunk " + type);
            }
            if ("IHDR".equals(type)) {
                if (len != 13) {
                    throw new IllegalArgumentException("Invalid IHDR length");
                }
                width = readIntBE(pngBytes, pos);
                height = readIntBE(pngBytes, pos + 4);
                int bitDepth = pngBytes[pos + 8] & 0xFF;
                int colorType = pngBytes[pos + 9] & 0xFF;
                int interlace = pngBytes[pos + 12] & 0xFF;
                if (width <= 0 || height <= 0 || bitDepth != 8 || colorType != 6 || interlace != 0) {
                    throw new IllegalArgumentException("Unsupported PNG format");
                }
                sawIhdr = true;
            } else if ("IDAT".equals(type)) {
                idatAll.write(pngBytes, pos, len);
            } else if ("IEND".equals(type)) {
                sawIend = true;
                pos += len + 4;
                break;
            }
            pos += len + 4;
        }
        if (!sawIhdr || !sawIend) {
            throw new IllegalArgumentException("Incomplete PNG chunks");
        }
        int stride = width * 4;
        byte[] raw = decompressZlib(idatAll.toByteArray(), height * (1 + stride));
        int[] pixels = new int[width * height];
        byte[] prevRow = new byte[stride];
        byte[] curRow = new byte[stride];
        int src = 0;
        for (int y = 0; y < height; y++) {
            int filter = raw[src++] & 0xFF;
            for (int x = 0; x < stride; x++) {
                int rawByte = raw[src++] & 0xFF;
                int a = x >= 4 ? (curRow[x - 4] & 0xFF) : 0;
                int b = prevRow[x] & 0xFF;
                int c = x >= 4 ? (prevRow[x - 4] & 0xFF) : 0;
                int recon = switch (filter) {
                    case 0 -> rawByte;
                    case 1 -> (rawByte + a) & 0xFF;
                    case 2 -> (rawByte + b) & 0xFF;
                    case 3 -> (rawByte + ((a + b) >>> 1)) & 0xFF;
                    case 4 -> (rawByte + paeth(a, b, c)) & 0xFF;
                    default -> throw new IllegalArgumentException("Unsupported PNG filter " + filter);
                };
                curRow[x] = (byte) recon;
            }
            for (int x = 0; x < width; x++) {
                int off = x * 4;
                pixels[y * width + x] = ((curRow[off] & 0xFF) << 24)
                        | ((curRow[off + 1] & 0xFF) << 16)
                        | ((curRow[off + 2] & 0xFF) << 8)
                        | (curRow[off + 3] & 0xFF);
            }
            System.arraycopy(curRow, 0, prevRow, 0, stride);
        }
        return new DecodedImage(width, height, pixels);
    }

    public static CommitResult commitOpaquePng(Path directory, int width, int height, int[] rgba8888)
            throws IOException {
        byte[] png = encodeOpaquePng(width, height, rgba8888);
        String digest = sha256Hex(png);
        Files.createDirectories(directory);
        Path target = directory.resolve(digest + ".png");
        if (!Files.isRegularFile(target)) {
            Path tmp = directory.resolve(digest + ".png.tmp." + ProcessHandle.current().pid());
            Files.write(tmp, png);
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicUnsupported) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        return new CommitResult(digest, target);
    }

    public static TextureData managedRaster(int width, int height, Supplier<int[]> fallbackSupplier) {
        return new ManagedFileTextureData(null, width, height, fallbackSupplier);
    }

    public static TextureData managedFile(Path pngFile, int width, int height, Supplier<int[]> fallbackSupplier) {
        return new ManagedFileTextureData(pngFile, width, height, fallbackSupplier);
    }

    /**
     * Pure-JDK restore-capable image source that prefers a content-addressed file on
     * disk and falls back to procedural regeneration if the file is missing or corrupt.
     */
    public static final class FileBackedRasterSource {
        private final Path file;
        private final int width;
        private final int height;
        private final Supplier<int[]> fallbackSupplier;
        private int fileRestores;
        private int fallbackRestores;

        public FileBackedRasterSource(Path file, int width, int height, Supplier<int[]> fallbackSupplier) {
            this.file = file;
            this.width = width;
            this.height = height;
            this.fallbackSupplier = fallbackSupplier;
        }

        public int[] loadPixels() {
            if (this.file != null && Files.isRegularFile(this.file)) {
                try {
                    DecodedImage img = decodePngRgba(Files.readAllBytes(this.file));
                    if (img.width == this.width && img.height == this.height) {
                        ensureOpaqueAlpha(img.rgba8888);
                        this.fileRestores++;
                        return img.rgba8888;
                    }
                } catch (IOException | RuntimeException ignored) {
                }
            }
            int[] fallback = this.fallbackSupplier == null ? new int[this.width * this.height] : this.fallbackSupplier.get();
            ensureOpaqueAlpha(fallback);
            this.fallbackRestores++;
            return fallback;
        }

        public int fileRestores() {
            return this.fileRestores;
        }

        public int fallbackRestores() {
            return this.fallbackRestores;
        }
    }

    /**
     * Managed libGDX {@link TextureData} modeled directly on {@code RadialTextureData} so
     * personalized textures survive EGL context loss and reload cleanly with fallback.
     */
    public static final class ManagedFileTextureData implements TextureData {
        private final FileBackedRasterSource source;
        private final int width;
        private final int height;
        private Pixmap prepared;

        public ManagedFileTextureData(Path file, int width, int height, Supplier<int[]> fallbackSupplier) {
            this.source = new FileBackedRasterSource(file, width, height, fallbackSupplier);
            this.width = width;
            this.height = height;
        }

        @Override
        public TextureDataType getType() {
            return TextureDataType.Pixmap;
        }

        @Override
        public boolean isPrepared() {
            return this.prepared != null;
        }

        @Override
        public void prepare() {
            if (this.prepared == null) {
                int[] pixels = this.source.loadPixels();
                Pixmap map = new Pixmap(this.width, this.height, Pixmap.Format.RGBA8888);
                int idx = 0;
                for (int y = 0; y < this.height; y++) {
                    for (int x = 0; x < this.width; x++) {
                        int px = idx < pixels.length ? pixels[idx] : 0xFF;
                        map.drawPixel(x, y, (px & 0xFFFFFF00) | 0xFF);
                        idx++;
                    }
                }
                this.prepared = map;
            }
        }

        @Override
        public Pixmap consumePixmap() {
            if (this.prepared == null) {
                this.prepare();
            }
            Pixmap result = this.prepared;
            this.prepared = null;
            return result;
        }

        @Override
        public boolean disposePixmap() {
            return true;
        }

        @Override
        public void consumeCustomData(int target) {
        }

        @Override
        public int getWidth() {
            return this.width;
        }

        @Override
        public int getHeight() {
            return this.height;
        }

        @Override
        public Pixmap.Format getFormat() {
            return Pixmap.Format.RGBA8888;
        }

        @Override
        public boolean useMipMaps() {
            return false;
        }

        @Override
        public boolean isManaged() {
            return true;
        }
    }

    private static byte[] compressZlib(byte[] input) {
        Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION);
        try {
            deflater.setInput(input);
            deflater.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream(input.length / 2 + 16);
            byte[] buf = new byte[4096];
            while (!deflater.finished()) {
                int count = deflater.deflate(buf);
                if (count <= 0) {
                    break;
                }
                out.write(buf, 0, count);
            }
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }

    private static byte[] decompressZlib(byte[] compressed, int expectedLength) {
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(compressed);
            byte[] out = new byte[expectedLength];
            int offset = 0;
            while (offset < expectedLength && !inflater.finished()) {
                int count = inflater.inflate(out, offset, expectedLength - offset);
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) {
                        break;
                    }
                }
                offset += count;
            }
            if (offset != expectedLength) {
                throw new IllegalArgumentException("Unexpected PNG IDAT byte count: " + offset + " vs " + expectedLength);
            }
            return out;
        } catch (DataFormatException e) {
            throw new IllegalArgumentException("Corrupt PNG IDAT stream", e);
        } finally {
            inflater.end();
        }
    }

    private static void writeChunk(ByteArrayOutputStream out, String type, byte[] data) throws IOException {
        writeIntBE(out, data.length);
        byte[] typeBytes = type.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        out.write(typeBytes);
        out.write(data);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        writeIntBE(out, (int) crc.getValue());
    }

    private static void writeIntBE(ByteArrayOutputStream out, int v) {
        out.write((v >>> 24) & 0xFF);
        out.write((v >>> 16) & 0xFF);
        out.write((v >>> 8) & 0xFF);
        out.write(v & 0xFF);
    }

    private static int readIntBE(byte[] b, int off) {
        return ((b[off] & 0xFF) << 24)
                | ((b[off + 1] & 0xFF) << 16)
                | ((b[off + 2] & 0xFF) << 8)
                | (b[off + 3] & 0xFF);
    }

    private static int paeth(int a, int b, int c) {
        int p = a + b - c;
        int pa = Math.abs(p - a);
        int pb = Math.abs(p - b);
        int pc = Math.abs(p - c);
        if (pa <= pb && pa <= pc) {
            return a;
        }
        return pb <= pc ? b : c;
    }
}
