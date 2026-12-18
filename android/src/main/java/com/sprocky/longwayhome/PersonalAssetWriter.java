package com.sprocky.longwayhome;

import android.content.Context;
import com.sprocky.longwayhome.core.Compat;
import com.sprocky.longwayhome.core.PersonalArt;
import com.sprocky.longwayhome.core.PlateArt;
import com.sprocky.longwayhome.core.SignWriter;
import java.io.File;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Companion-only Commit-on-Done writer for file-backed opaque PNG personalization
 * artwork stored under {@code filesDir/personal_art/<sha256>.png}.
 *
 * <p>No files are written while the user is typing in the showroom; assets are
 * committed atomically only when the user confirms "Done".
 */
final class PersonalAssetWriter {
    private static final String SUBDIR = "personal_art";
    private static final String SIGNS_SUBDIR = "signs";

    private PersonalAssetWriter() {
    }

    static Path directory(Context context) {
        return new File(context.getFilesDir(), SUBDIR).toPath();
    }

    static Path signsDirectory(Context context) {
        return directory(context).resolve(SIGNS_SUBDIR);
    }

    static PersonalArt.CommitResult commitPlateDone(Context context, String plateText, boolean mirrored)
            throws IOException {
        return commitPlateDone(context, plateText, Compat.PLATE_PLAIN, mirrored);
    }

    static PersonalArt.CommitResult commitPlateDone(
            Context context, String plateText, String plateStyle, boolean mirrored) throws IOException {
        if (context == null) {
            return null;
        }
        String normalized = PlateArt.normalise(plateText);
        if (normalized.isEmpty()) {
            return null;
        }
        int[] pixels = PlateArt.rasterStyledOpaque(normalized, plateStyle, mirrored);
        Path dir = directory(context);
        PersonalArt.CommitResult result = PersonalArt.commitOpaquePng(dir, PlateArt.WIDTH, PlateArt.HEIGHT, pixels);
        pruneOtherFiles(dir, result.file);
        return result;
    }

    static PersonalArt.CommitResult commitCornerSignDone(Context context, String signText, boolean mirrored)
            throws IOException {
        return commitCornerSignDone(context, signText, "lagos", mirrored);
    }

    static PersonalArt.CommitResult commitCornerSignDone(Context context, String signText, String cityId, boolean mirrored)
            throws IOException {
        if (context == null) {
            return null;
        }
        String normalized = SignWriter.normalise(signText);
        Path dir = signsDirectory(context);
        if (normalized.isEmpty()) {
            pruneOtherFiles(dir, null);
            return null;
        }
        int[] pixels = SignWriter.rasterOpaque(normalized, cityId, mirrored);
        PersonalArt.CommitResult result = PersonalArt.commitOpaquePng(dir, SignWriter.WIDTH, SignWriter.HEIGHT, pixels);
        pruneOtherFiles(dir, result.file);
        return result;
    }

    private static void pruneOtherFiles(Path dir, Path keepFile) {
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.png")) {
            for (Path candidate : stream) {
                if (keepFile == null || !candidate.equals(keepFile)) {
                    Files.deleteIfExists(candidate);
                }
            }
        } catch (IOException ignored) {
        }
    }
}
