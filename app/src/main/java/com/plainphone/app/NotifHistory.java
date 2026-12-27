package com.plainphone.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Notification history, one sealed file per day under {@code files/notif/} ({@link SecretBox}), so
 * a new notification rewrites only today's small file, and keeping "30 days" is deleting files.
 * Entries held back for the digest are marked {@code held} until it is posted.
 */
final class NotifHistory {

    private NotifHistory() {}

    static final class Entry {
        String id = UUID.randomUUID().toString();
        String pkg = "";
        String app = "";
        String title = "";
        String text = "";
        long time;
        boolean held;
    }

    // --- pure -----------------------------------------------------------------------------------

    static String toJson(List<Entry> entries) throws JSONException {
        JSONArray a = new JSONArray();
        for (Entry e : entries) a.put(new JSONObject().put("id", e.id).put("pkg", e.pkg).put("app", e.app)
                .put("title", e.title).put("text", e.text).put("time", e.time).put("held", e.held));
        return new JSONObject().put("v", 1).put("e", a).toString();
    }

    static List<Entry> fromJson(String json) throws JSONException {
        List<Entry> out = new ArrayList<>();
        JSONArray a = new JSONObject(json).optJSONArray("e");
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Entry e = new Entry();
            e.id = o.optString("id", e.id);
            e.pkg = o.optString("pkg");
            e.app = o.optString("app");
            e.title = o.optString("title");
            e.text = o.optString("text");
            e.time = o.optLong("time");
            e.held = o.optBoolean("held");
            out.add(e);
        }
        return out;
    }

    static String dayKey(long time, ZoneId zone) {
        return Instant.ofEpochMilli(time).atZone(zone).toLocalDate().toString();
    }

    /** The day keys (yyyy-MM-dd) older than {@code days} days before {@code today}, from a list of file day keys. */
    static List<String> expired(List<String> dayKeys, LocalDate today, int days) {
        List<String> out = new ArrayList<>();
        LocalDate cutoff = today.minusDays(days);
        for (String k : dayKeys) {
            try { if (LocalDate.parse(k).isBefore(cutoff)) out.add(k); } catch (RuntimeException ignored) { }
        }
        return out;
    }

    /** Entries whose app, title or text contain every word of {@code query}, newest first. */
    static List<Entry> search(List<Entry> all, String query) {
        String[] words = query == null ? new String[0] : TextMatch.fold(query).trim().split("\\s+");
        List<Entry> out = new ArrayList<>();
        for (Entry e : all) {
            String hay = TextMatch.fold(e.app + " " + e.title + " " + e.text);
            boolean ok = true;
            for (String w : words) if (!w.isEmpty() && !hay.contains(w)) { ok = false; break; }
            if (ok) out.add(e);
        }
        out.sort((a, b) -> Long.compare(b.time, a.time));
        return out;
    }

    // --- files --------------------------------------------------------------------------------------

    private static File dir(Context c) {
        File d = new File(c.getFilesDir(), "notif");
        d.mkdirs();
        return d;
    }

    private static File dayFile(Context c, String key) { return new File(dir(c), key + ".bin"); }

    private static List<Entry> readDay(Context c, String key) {
        File f = dayFile(c, key);
        if (!f.exists()) return new ArrayList<>();
        try {
            byte[] sealed = java.nio.file.Files.readAllBytes(f.toPath());
            return fromJson(new String(SecretBox.open(sealed), StandardCharsets.UTF_8));
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private static boolean writeDay(Context c, String key, List<Entry> entries) {
        try {
            File f = dayFile(c, key);
            File tmp = new File(f.getPath() + ".tmp");
            java.nio.file.Files.write(tmp.toPath(), SecretBox.seal(toJson(entries).getBytes(StandardCharsets.UTF_8)));
            return tmp.renameTo(f) || (f.delete() && tmp.renameTo(f));
        } catch (Exception e) {
            return false;
        }
    }

    static synchronized void add(Context c, Entry e) {
        String key = dayKey(e.time, ZoneId.systemDefault());
        List<Entry> day = readDay(c, key);
        for (Entry x : day) if (x.id.equals(e.id)) return;
        day.add(e);
        if (day.size() > 1500) day = new ArrayList<>(day.subList(day.size() - 1500, day.size()));
        writeDay(c, key, day);
    }

    /** All entries kept, newest first. */
    static synchronized List<Entry> all(Context c) {
        List<Entry> out = new ArrayList<>();
        for (String k : dayKeys(c)) out.addAll(readDay(c, k));
        out.sort((a, b) -> Long.compare(b.time, a.time));
        return out;
    }

    static synchronized List<Entry> held(Context c) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : all(c)) if (e.held) out.add(e);
        return out;
    }

    /** Marks every held entry as delivered; returns how many there were. */
    static synchronized int releaseHeld(Context c) {
        int n = 0;
        for (String k : dayKeys(c)) {
            List<Entry> day = readDay(c, k);
            boolean changed = false;
            for (Entry e : day) if (e.held) { e.held = false; changed = true; n++; }
            if (changed) writeDay(c, k, day);
        }
        return n;
    }

    static synchronized void clear(Context c) {
        File[] files = dir(c).listFiles();
        if (files != null) for (File f : files) f.delete();
    }

    static synchronized void prune(Context c, int days) {
        for (String k : expired(dayKeys(c), LocalDate.now(), days)) dayFile(c, k).delete();
    }

    private static List<String> dayKeys(Context c) {
        List<String> keys = new ArrayList<>();
        File[] files = dir(c).listFiles();
        if (files != null) for (File f : files) {
            String n = f.getName();
            if (n.endsWith(".bin")) keys.add(n.substring(0, n.length() - 4));
        }
        return keys;
    }

    static boolean sealable() {
        try { SecretBox.seal(new byte[]{1}); return true; } catch (GeneralSecurityException e) { return false; }
    }

    static String lower(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT); }
}
