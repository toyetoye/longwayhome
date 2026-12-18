package com.sprocky.longwayhome.desktop;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Crash-safe atomic UTF-8 persistence using PID-scoped sibling temp files
 * ({@code <name>.new.<pid>}) and bounded Windows move retry backoff.
 */
final class AtomicCheckpoint {
    static final int MAX_RETRIES = 5;
    static final long RETRY_BACKOFF_MS = 15L;

    private AtomicCheckpoint() {
    }

    static void writeUtf8(Path target, String content) throws IOException {
        if (target == null || content == null) {
            return;
        }
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        long pid = ProcessHandle.current().pid();
        Path tmp = target.resolveSibling(target.getFileName() + ".new." + pid);
        try {
            Files.write(tmp, content.getBytes(StandardCharsets.UTF_8));
            IOException lastFailure = null;
            for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {
                try {
                    try {
                        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                    } catch (IOException atomicUnsupported) {
                        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                    return;
                } catch (IOException moveError) {
                    lastFailure = moveError;
                    try {
                        Thread.sleep(RETRY_BACKOFF_MS);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw moveError;
                    }
                }
            }
            if (lastFailure != null) {
                throw lastFailure;
            }
        } finally {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
            }
        }
    }

    static String readUtf8(Path target, long maxBytes) {
        try {
            if (target != null && Files.isRegularFile(target) && Files.size(target) < maxBytes) {
                return new String(Files.readAllBytes(target), StandardCharsets.UTF_8);
            }
        } catch (IOException ignored) {
        }
        return "";
    }

    static int cleanupOrphanTemps(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return 0;
        }
        int deleted = 0;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.new.*")) {
            for (Path candidate : stream) {
                try {
                    if (Files.deleteIfExists(candidate)) {
                        deleted++;
                    }
                } catch (IOException ignored) {
                }
            }
        } catch (IOException ignored) {
        }
        return deleted;
    }
}
