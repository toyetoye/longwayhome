package com.sprocky.longwayhome;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import com.sprocky.longwayhome.core.CapturePlatform;
import com.sprocky.longwayhome.core.CaptureRequest;
import com.sprocky.longwayhome.core.PersonalArt;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Isolated {@code :capture} process activity for one-take offline 720x1280
 * city postcard generation and FileProvider sharing without interrupting the
 * live wallpaper GL surface in the primary process.
 */
public final class PostcardCaptureActivity extends Activity {
    public static final String EXTRA_REQUEST_JSON = "capture_request_json";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String rawJson = getIntent() != null ? getIntent().getStringExtra(EXTRA_REQUEST_JSON) : null;
        CaptureRequest request = CaptureRequest.fromJson(rawJson);
        CapturePlatform platform = new CapturePlatform(request);

        try {
            File postcardDir = new File(getCacheDir(), "postcards");
            if (!postcardDir.isDirectory() && !postcardDir.mkdirs()) {
                throw new IOException("Could not create postcard cache directory");
            }
            Path target = request.resolveOutputFile(postcardDir.toPath());
            byte[] pngBytes = PersonalArt.encodeOpaquePng(
                    request.width(),
                    request.height(),
                    request.renderPreviewRgba()
            );
            Path tmp = Files.createTempFile(postcardDir.toPath(), "postcard-", ".tmp");
            try {
                Files.write(tmp, pngBytes);
                try {
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (IOException atomicUnsupported) {
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(tmp);
            }

            Uri uri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    target.toFile()
            );
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("image/png");
            share.putExtra(Intent.EXTRA_STREAM, uri);
            share.putExtra(Intent.EXTRA_TEXT, "A postcard from " + platform.city().toUpperCase() + " — The Long Way Home");
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share, "Share city postcard"));
        } catch (IOException | RuntimeException e) {
            Toast.makeText(this, "Could not create city postcard.", Toast.LENGTH_SHORT).show();
        }
        finish();
    }
}
