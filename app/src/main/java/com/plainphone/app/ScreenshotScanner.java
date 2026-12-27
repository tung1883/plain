package com.plainphone.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Looks at new screenshots, reads them on the phone with ML Kit text recognition and, for one that
 * shows a finished transfer, adds a line to "To confirm" in Money. Off until switched on; only
 * screenshots taken after that (or in the last 30 days, if asked) are read, each once. Nothing is
 * recorded without a tap.
 */
final class ScreenshotScanner {

    private ScreenshotScanner() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("money", Context.MODE_PRIVATE);
    }

    static boolean enabled(Context c) { return prefs(c).getBoolean("shots_on", false); }

    /** Switching on starts from now, or from 30 days ago when {@code backfill}. */
    static void setEnabled(Context c, boolean on, boolean backfill) {
        long since = System.currentTimeMillis() / 1000 - (backfill ? 30L * 86400 : 0);
        prefs(c).edit().putBoolean("shots_on", on).putLong("shots_since", since).apply();
    }

    static long since(Context c) { return prefs(c).getLong("shots_since", System.currentTimeMillis() / 1000); }

    /** Screenshots live in a folder called Screenshots (or Screenshot) on every phone maker's gallery. */
    static boolean isScreenshotPath(String path) {
        if (path == null) return false;
        String p = path.toLowerCase(java.util.Locale.ROOT);
        return p.contains("/screenshots/") || p.contains("/screenshot/");
    }

    private static File doneFile(Context c) { return new File(c.getFilesDir(), "shots_done.txt"); }

    private static Set<String> done(Context c) {
        Set<String> s = new HashSet<>();
        try {
            File f = doneFile(c);
            if (f.exists()) for (String l : java.nio.file.Files.readAllLines(f.toPath())) s.add(l);
        } catch (java.io.IOException ignored) { }
        return s;
    }

    private static void markDone(Context c, String key) {
        try {
            java.nio.file.Files.write(doneFile(c).toPath(), (key + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (java.io.IOException ignored) { }
    }

    /** {path, modified seconds} of screenshots since the switch-on time, newest first. */
    static List<String[]> candidates(Context c) {
        List<String[]> out = new ArrayList<>();
        String[] cols = {MediaStore.Images.Media.DATA, MediaStore.Images.Media.DATE_MODIFIED};
        try (Cursor cur = c.getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cols,
                MediaStore.Images.Media.DATE_MODIFIED + " >= ?", new String[]{Long.toString(since(c))},
                MediaStore.Images.Media.DATE_MODIFIED + " DESC")) {
            if (cur == null) return out;
            while (cur.moveToNext()) {
                String path = cur.getString(0);
                if (isScreenshotPath(path)) out.add(new String[]{path, Long.toString(cur.getLong(1))});
            }
        } catch (RuntimeException e) {
            android.util.Log.w("Shots", "media library not readable", e);
        }
        return out;
    }

    interface Control { boolean cancelled(); }

    static int run(Context c, Control ctl) {
        if (!enabled(c)) return 0;
        Set<String> seen = done(c);
        int found = 0;
        for (String[] p : candidates(c)) {
            if (ctl.cancelled()) break;
            String key = p[0] + "|" + p[1];
            if (seen.contains(key)) continue;
            try {
                String text = Tasks.await(TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                        .process(InputImage.fromFilePath(c, Uri.fromFile(new File(p[0])))), 20, TimeUnit.SECONDS).getText();
                ReceiptParser.Receipt r = ReceiptParser.parse(text);
                if (r != null) {
                    NotifParsers.Pending pending = new NotifParsers.Pending();
                    pending.direction = "spend";
                    pending.amount = r.amount;
                    pending.note = ReceiptParser.describe(r);
                    pending.time = Long.parseLong(p[1]) * 1000;
                    pending.pkg = "screenshot";
                    NotifParsers.add(c, pending);
                    found++;
                }
                markDone(c, key);
            } catch (Exception e) {
                android.util.Log.w("Shots", "could not read " + p[0], e);
                markDone(c, key);   // do not try a bad file on every run
            }
        }
        return found;
    }
}
