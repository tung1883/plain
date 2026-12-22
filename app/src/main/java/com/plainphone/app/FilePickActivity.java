package com.plainphone.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * An invisible screen that lets the user choose one file and leaves its bytes in {@link #pending}
 * for the window that asked. Windows in Stage cannot receive an activity result, so they take
 * the file from here when they get focus back.
 */
public class FilePickActivity extends Activity {

    static final String EXTRA_MIME = "mime";
    private static final long MAX = 20L * 1024 * 1024;

    static volatile byte[] pending;
    static volatile String pendingName;
    static volatile String pendingTag;

    static final class Picked {
        final byte[] bytes;
        final String name;
        Picked(byte[] bytes, String name) { this.bytes = bytes; this.name = name; }
    }

    /** Takes the file chosen for {@code tag}, or null if none is waiting for it. */
    static Picked take(String tag) {
        byte[] b = pending;
        if (b == null || !tag.equals(pendingTag)) return null;
        Picked p = new Picked(b, pendingName);
        pending = null;
        pendingName = null;
        pendingTag = null;
        return p;
    }

    static void start(android.content.Context c, String tag, String mime) {
        c.startActivity(new Intent(c, FilePickActivity.class)
                .putExtra("tag", tag).putExtra(EXTRA_MIME, mime));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) return;
        String mime = getIntent().getStringExtra(EXTRA_MIME);
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(mime == null ? "*/*" : mime)
                .addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(pick, 1);
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(this, "No file picker found", Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        Uri uri = resultCode == RESULT_OK && data != null ? data.getData() : null;
        if (uri == null) { finish(); return; }
        String tag = getIntent().getStringExtra("tag");
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > MAX) throw new java.io.IOException("too large");
            }
            pendingName = uri.getLastPathSegment();
            pendingTag = tag;
            pending = out.toByteArray();
        } catch (Exception e) {
            Toast.makeText(this, "Could not read that file", Toast.LENGTH_SHORT).show();
        }
        finish();
    }
}
