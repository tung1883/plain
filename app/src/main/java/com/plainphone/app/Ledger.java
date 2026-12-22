package com.plainphone.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Bookkeeping: spending entries in {@code files/ledger.json}, and the sums the month view shows. */
final class Ledger {

    private Ledger() {}

    static final String[] CATEGORIES = {"Food & drink", "Transport", "Shopping", "Bills", "Health",
            "Fun", "Subscriptions", "Other"};

    static final class Entry {
        String id = UUID.randomUUID().toString();
        long amount;            // đồng, positive
        String category = "Other";
        String note = "";
        long time = System.currentTimeMillis();
        String source = "hand"; // hand | scan | search | keyboard | notification
    }

    /** A category guessed from words in the note; "Other" when nothing fits. */
    static String guessCategory(String note) {
        String n = java.text.Normalizer.normalize(note == null ? "" : note.toLowerCase(java.util.Locale.ROOT).replace('đ', 'd'),
                java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        String[][] table = {
                {"Food & drink", "coffee", "cafe", "ca phe", "tra sua", "an ", "com", "pho", "bun", "lunch", "dinner", "breakfast",
                        "food", "an sang", "an trua", "an toi", "bia", "nuoc", "banh", "highlands"},
                {"Transport", "grab", "be ", "taxi", "xang", "gas", "bus", "xe", "parking", "gui xe", "ve tau", "ve may bay"},
                {"Shopping", "shopee", "lazada", "mua", "shop", "ao ", "giay", "tiki"},
                {"Bills", "dien", "nuoc ", "internet", "wifi", "tien nha", "rent", "hoc phi", "bill", "dien thoai"},
                {"Health", "thuoc", "kham", "benh vien", "pharmacy", "gym", "doctor"},
                {"Fun", "phim", "cinema", "game", "du lich", "karaoke", "movie"},
                {"Subscriptions", "netflix", "spotify", "youtube", "icloud", "chatgpt", "claude"}};
        String padded = n + " ";
        for (String[] row : table) {
            for (int i = 1; i < row.length; i++) if (padded.contains(row[i])) return row[0];
        }
        return "Other";
    }

    // --- storage -------------------------------------------------------------------------

    private static File file(Context c) { return new File(c.getFilesDir(), "ledger.json"); }

    static synchronized List<Entry> load(Context c) {
        File f = file(c);
        if (!f.exists()) return new ArrayList<>();
        try {
            return fromJson(new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    static synchronized boolean save(Context c, List<Entry> entries) {
        try {
            File f = file(c);
            File tmp = new File(f.getPath() + ".tmp");
            java.nio.file.Files.write(tmp.toPath(), toJson(entries).getBytes(StandardCharsets.UTF_8));
            return tmp.renameTo(f) || (f.delete() && tmp.renameTo(f));
        } catch (Exception e) {
            return false;
        }
    }

    static synchronized Entry add(Context c, long amount, String note, String category, String source) {
        List<Entry> all = load(c);
        Entry e = new Entry();
        e.amount = amount;
        e.note = note == null ? "" : note;
        e.category = category != null ? category : guessCategory(e.note);
        e.source = source;
        all.add(e);
        save(c, all);
        return e;
    }

    static String toJson(List<Entry> entries) throws JSONException {
        JSONArray a = new JSONArray();
        for (Entry e : entries) {
            a.put(new JSONObject().put("id", e.id).put("amount", e.amount).put("category", e.category)
                    .put("note", e.note).put("time", e.time).put("source", e.source));
        }
        return new JSONObject().put("version", 1).put("entries", a).toString();
    }

    static List<Entry> fromJson(String json) throws JSONException {
        List<Entry> out = new ArrayList<>();
        JSONArray a = new JSONObject(json).optJSONArray("entries");
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Entry e = new Entry();
            e.id = o.optString("id", e.id);
            e.amount = o.optLong("amount");
            e.category = o.optString("category", "Other");
            e.note = o.optString("note");
            e.time = o.optLong("time");
            e.source = o.optString("source", "hand");
            if (e.amount > 0) out.add(e);
        }
        return out;
    }

    // --- the month view ------------------------------------------------------------------------

    static final class Month {
        final YearMonth month;
        long total;
        final long[] perDay;
        final Map<String, Long> perCategory = new LinkedHashMap<>();
        final List<Entry> entries = new ArrayList<>();   // newest first

        Month(YearMonth m) {
            month = m;
            perDay = new long[m.lengthOfMonth()];
        }
    }

    static Month month(List<Entry> all, YearMonth ym, ZoneId zone) {
        Month m = new Month(ym);
        for (Entry e : all) {
            LocalDate d = Instant.ofEpochMilli(e.time).atZone(zone).toLocalDate();
            if (!YearMonth.from(d).equals(ym)) continue;
            m.total += e.amount;
            m.perDay[d.getDayOfMonth() - 1] += e.amount;
            m.perCategory.merge(e.category, e.amount, Long::sum);
            m.entries.add(e);
        }
        m.entries.sort((a, b) -> Long.compare(b.time, a.time));
        return m;
    }

    // --- CSV ----------------------------------------------------------------------------------------

    static String csv(List<Entry> entries, ZoneId zone) {
        StringBuilder sb = new StringBuilder("time,amount_vnd,category,note,source\r\n");
        List<Entry> sorted = new ArrayList<>(entries);
        sorted.sort((a, b) -> Long.compare(a.time, b.time));
        for (Entry e : sorted) {
            sb.append(Instant.ofEpochMilli(e.time).atZone(zone).toLocalDateTime().withNano(0)).append(',')
                    .append(e.amount).append(',').append(cell(e.category)).append(',')
                    .append(cell(e.note)).append(',').append(cell(e.source)).append("\r\n");
        }
        return sb.toString();
    }

    private static String cell(String s) {
        // A leading = + - @ makes a spreadsheet run the cell as a formula: neutralise it.
        String t = s == null ? "" : s;
        if (!t.isEmpty() && "=+-@".indexOf(t.charAt(0)) >= 0) t = "'" + t;
        return t.contains(",") || t.contains("\"") || t.contains("\n") || t.contains("\r")
                ? "\"" + t.replace("\"", "\"\"") + "\"" : t;
    }
}
