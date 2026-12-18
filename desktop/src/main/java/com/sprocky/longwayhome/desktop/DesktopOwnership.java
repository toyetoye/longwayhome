package com.sprocky.longwayhome.desktop;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

/**
 * Unified single-instance process lock backed by {@code longwayhome.lock} with
 * bounded {@code --handoff} polling so Wallpaper/Preview/Diorama restarts transfer
 * desktop ownership cleanly without race conditions or dual-process contention.
 */
final class DesktopOwnership implements AutoCloseable {
    static final String LOCK_FILE = "longwayhome.lock";
    static final long DEFAULT_HANDOFF_TIMEOUT_MS = 5000L;
    static final long POLL_INTERVAL_MS = 25L;

    private final FileChannel channel;
    private FileLock lock;

    private DesktopOwnership(FileChannel channel, FileLock lock) {
        this.channel = channel;
        this.lock = lock;
    }

    static DesktopOwnership tryAcquire(Path home, boolean handoff, long timeoutMs, String modeLabel) throws IOException {
        Files.createDirectories(home);
        Path lockPath = home.resolve(LOCK_FILE);
        FileChannel ch = FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        long deadline = System.nanoTime() + Math.max(0L, timeoutMs) * 1_000_000L;
        FileLock acquired = tryLockOnce(ch);
        while (acquired == null && handoff && System.nanoTime() < deadline) {
            try {
                Thread.sleep(POLL_INTERVAL_MS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                break;
            }
            acquired = tryLockOnce(ch);
        }
        if (acquired == null) {
            ch.close();
            return null;
        }
        String marker = "pid=" + ProcessHandle.current().pid() + "\nmode=" + (modeLabel == null ? "wallpaper" : modeLabel) + "\n";
        byte[] bytes = marker.getBytes(StandardCharsets.UTF_8);
        ch.truncate(0L);
        ch.position(0L);
        ByteBuffer buf = ByteBuffer.wrap(bytes);
        while (buf.hasRemaining()) {
            ch.write(buf);
        }
        ch.force(true);
        return new DesktopOwnership(ch, acquired);
    }

    private static FileLock tryLockOnce(FileChannel ch) throws IOException {
        try {
            return ch.tryLock();
        } catch (OverlappingFileLockException ignored) {
            return null;
        }
    }

    static String readOwnerMode(Path home) {
        if (home == null) {
            return "";
        }
        Path lockPath = home.resolve(LOCK_FILE);
        if (!Files.isRegularFile(lockPath)) {
            return "";
        }
        try {
            List<String> lines = Files.readAllLines(lockPath, StandardCharsets.UTF_8);
            for (String line : lines) {
                if (line.startsWith("mode=")) {
                    return line.substring("mode=".length()).trim();
                }
            }
        } catch (IOException ignored) {
        }
        return "";
    }

    @Override
    public synchronized void close() throws IOException {
        if (this.lock != null) {
            try {
                if (this.lock.isValid()) {
                    this.lock.release();
                }
            } finally {
                this.lock = null;
            }
        }
        if (this.channel.isOpen()) {
            this.channel.close();
        }
    }
}
