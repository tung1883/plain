package com.plainphone.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.widget.Toast;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * No screen of its own: asks where to put vault files, then writes them there. Started by the Stage
 * Vault window, which cannot receive a picker's answer itself. {@code mode} is "export" (a folder to
 * copy into) or "zip" (one zip file).
 */
public class VaultExportActivity extends Activity {

    static final String EXTRA_IDS = "ids";
    static final String EXTRA_MODE = "mode";
    private static final int REQ = 7141;

    private ArrayList<String> ids;
    private boolean zip;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ids = getIntent().getStringArrayListExtra(EXTRA_IDS);
        zip = "zip".equals(getIntent().getStringExtra(EXTRA_MODE));
        if (ids == null || ids.isEmpty() || !VaultSession.get().isUnlocked()) { finish(); return; }
        if (zip) {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/zip").putExtra(Intent.EXTRA_TITLE, "vault-files.zip"), REQ);
        } else {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQ);
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        Uri uri = res == RESULT_OK && data != null ? data.getData() : null;
        if (uri == null) { finish(); return; }
        if (zip) {
            Toast.makeText(this, "Zipping…", Toast.LENGTH_SHORT).show();
            final android.content.Context app = getApplicationContext();
            new Thread(() -> {
                boolean ok = true;
                try (OutputStream raw = app.getContentResolver().openOutputStream(uri);
                     ZipOutputStream out = new ZipOutputStream(raw)) {
                    for (String id : ids) add(app, out, id, "");
                } catch (Exception e) {
                    ok = false;
                }
                final boolean done = ok;
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                        Toast.makeText(app, done ? "Zip saved" : "Could not write the zip", Toast.LENGTH_LONG).show());
            }).start();
        } else {
            try {
                getContentResolver().takePersistableUriPermission(uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (SecurityException ignored) { }
            VaultJobs.startExportTree(this, ids, uri, "Exporting " + ids.size() + " item(s)");
            Toast.makeText(this, "Export queued", Toast.LENGTH_SHORT).show();
        }
        finish();
    }

    private static void add(android.content.Context c, ZipOutputStream out, String docId, String prefix) throws Exception {
        VaultStore.Entry e = VaultStore.stat(c, docId);
        if (e.isDir) {
            List<VaultStore.Entry> kids = VaultStore.list(c, docId);
            for (VaultStore.Entry k : kids) add(c, out, k.docId, prefix + e.name + "/");
            return;
        }
        out.putNextEntry(new ZipEntry(prefix + e.name));
        VaultStore.exportStream(c, docId, out);
        out.closeEntry();
    }
}
