package com.plainphone.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;

/**
 * Turns a notification into a bookkeeping suggestion, from patterns the owner writes: a bank's
 * wording with {@code {amount}} where the money figure sits, for example {@code "paid {amount} to"}.
 * There are no built-in bank patterns: each bank words its notifications its own way, and a
 * pattern is only added from a real sample. A match never records anything by itself: it goes to
 * the "To confirm" list ({@link Pending}).
 */
final class NotifParsers {

    private NotifParsers() {}

    /** A suggestion waiting for a tap. */
    static final class Pending {
        String id = UUID.randomUUID().toString();
        String direction = "spend";   // spend | subscription
        long amount;
        String note = "";
        long time = System.currentTimeMillis();
        String pkg = "";
    }

    private static final String AMOUNT = "{amount}";

    /** The pattern as a regex, or null if the template does not hold exactly one {amount}. */
    static java.util.regex.Pattern compile(String template) {
        if (template == null) return null;
        int at = template.indexOf(AMOUNT);
        if (at < 0 || template.indexOf(AMOUNT, at + 1) >= 0) return null;
        String before = template.substring(0, at).trim();
        String after = template.substring(at + AMOUNT.length()).trim();
        if (before.isEmpty() && after.isEmpty()) return null;
        StringBuilder re = new StringBuilder();
        re.append(literal(before));
        if (!before.isEmpty()) re.append("\\s*");
        re.append("([0-9][0-9.,]*[0-9]|[0-9])");
        if (!after.isEmpty()) re.append("\\s*").append(literal(after));
        try {
            return java.util.regex.Pattern.compile(re.toString(), java.util.regex.Pattern.CASE_INSENSITIVE
                    | java.util.regex.Pattern.UNICODE_CASE);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String literal(String s) {
        StringBuilder sb = new StringBuilder();
        for (String word : s.split("\\s+")) {
            if (word.isEmpty()) continue;
            if (sb.length() > 0) sb.append("\\s+");
            sb.append(java.util.regex.Pattern.quote(word));
        }
        return sb.toString();
    }

    /** The first pattern for {@code pkg} that fits, or null. */
    static Pending match(List<NotifRules.Pattern> patterns, String pkg, String title, String text) {
        String hay = ((title == null ? "" : title) + " " + (text == null ? "" : text)).trim();
        for (NotifRules.Pattern p : patterns) {
            if (!p.pkg.equals(pkg)) continue;
            java.util.regex.Pattern re = compile(p.template);
            if (re == null) continue;
            Matcher m = re.matcher(hay);
            if (!m.find()) continue;
            long amount = MoneyAmount.parse(m.group(1));
            if (amount <= 0) continue;
            Pending out = new Pending();
            out.direction = p.direction;
            out.amount = amount;
            out.pkg = pkg;
            String note = title == null || title.isEmpty() ? hay : title;
            out.note = note.length() > 60 ? note.substring(0, 60) : note;
            return out;
        }
        return null;
    }

    // --- the "To confirm" list ------------------------------------------------------------------------

    private static File file(Context c) { return new File(c.getFilesDir(), "money_pending.json"); }

    static synchronized List<Pending> pending(Context c) {
        List<Pending> out = new ArrayList<>();
        try {
            File f = file(c);
            if (!f.exists()) return out;
            JSONArray a = new JSONObject(new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8))
                    .optJSONArray("p");
            if (a != null) for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Pending p = new Pending();
                p.id = o.optString("id", p.id);
                p.direction = o.optString("d", "spend");
                p.amount = o.optLong("amount");
                p.note = o.optString("note");
                p.time = o.optLong("time");
                p.pkg = o.optString("pkg");
                if (p.amount > 0) out.add(p);
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static void write(Context c, List<Pending> list) {
        try {
            JSONArray a = new JSONArray();
            for (Pending p : list) a.put(new JSONObject().put("id", p.id).put("d", p.direction).put("amount", p.amount)
                    .put("note", p.note).put("time", p.time).put("pkg", p.pkg));
            File f = file(c);
            File tmp = new File(f.getPath() + ".tmp");
            java.nio.file.Files.write(tmp.toPath(), new JSONObject().put("p", a).toString().getBytes(StandardCharsets.UTF_8));
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
        } catch (java.io.IOException | JSONException ignored) { }
    }

    static synchronized void add(Context c, Pending p) {
        List<Pending> all = pending(c);
        all.add(p);
        if (all.size() > 100) all = new ArrayList<>(all.subList(all.size() - 100, all.size()));
        write(c, all);
    }

    static synchronized void remove(Context c, String id) {
        List<Pending> all = pending(c);
        if (all.removeIf(p -> p.id.equals(id))) write(c, all);
    }

    /** Accepting a suggestion: the spending is recorded (or the subscription added) and the suggestion removed. */
    static synchronized void accept(Context c, Pending p) {
        if ("subscription".equals(p.direction)) {
            Subscriptions.Sub s = new Subscriptions.Sub();
            s.name = p.note;
            s.price = p.amount;
            s.day = java.time.Instant.ofEpochMilli(p.time).atZone(java.time.ZoneId.systemDefault()).getDayOfMonth();
            Subscriptions.add(c, s);
            SubReminder.schedule(c);
        } else {
            Ledger.add(c, p.amount, p.note, null, "notification");
        }
        remove(c, p.id);
    }
}
