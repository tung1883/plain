package com.plainphone.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * What the notification listener does, kept in {@code files/notif_rules.json}: which apps are
 * held for a digest (and which senders still get through), which apps are kept out of the
 * history, when the digest is posted, how long history is kept, bookkeeping patterns and triggers.
 * {@link #decide} is the pure rule for one notification.
 */
final class NotifRules {

    static final class Pattern {
        String id = UUID.randomUUID().toString();
        String pkg = "";
        /** Text with {amount} where the money figure is, e.g. "spent {amount} at". Matched loosely. */
        String template = "";
        /** "spend" or "subscription". */
        String direction = "spend";
    }

    static final class Trigger {
        String id = UUID.randomUUID().toString();
        String pkg = "";
        String sender = "";       // title must contain this; blank = any
        String flowId = "";
        int minGapMinutes = 10;   // rate limit
        long lastFired;
    }

    /** package -> sender words that are let through while the app is held. */
    final Map<String, List<String>> held = new LinkedHashMap<>();
    final List<String> noHistory = new ArrayList<>();
    /** Minutes after midnight when the digest is posted. */
    final List<Integer> digestTimes = new ArrayList<>();
    int retentionDays = 30;
    boolean historyOn = false;
    final List<Pattern> patterns = new ArrayList<>();
    final List<Trigger> triggers = new ArrayList<>();
    long lastDigestAt;

    NotifRules() {
        digestTimes.add(8 * 60);
        digestTimes.add(18 * 60);
    }

    enum Action { PASS, HOLD }

    /** What the listener may not touch, whatever the rules say. */
    static boolean neverHold(String category, boolean ongoing, boolean foregroundService, boolean noClear, boolean groupSummary) {
        if (ongoing || foregroundService || noClear) return true;
        if (groupSummary) return true;
        if (category == null) return false;
        switch (category) {
            case "call": case "alarm": case "navigation": case "progress": case "transport": case "sys": case "err":
                return true;
            default:
                return false;
        }
    }

    /** Hold the notification for the digest, or let it be. {@code sender} is the notification's title. */
    Action decide(String pkg, String sender, String category, boolean ongoing, boolean foregroundService,
                  boolean noClear, boolean groupSummary) {
        if (neverHold(category, ongoing, foregroundService, noClear, groupSummary)) return Action.PASS;
        List<String> allow = held.get(pkg);
        if (allow == null) return Action.PASS;
        String s = sender == null ? "" : sender.toLowerCase(Locale.ROOT);
        for (String a : allow) if (!a.isEmpty() && s.contains(a.toLowerCase(Locale.ROOT))) return Action.PASS;
        return Action.HOLD;
    }

    boolean keepsHistoryFor(String pkg) {
        return historyOn && !noHistory.contains(pkg);
    }

    // --- triggers -----------------------------------------------------------------------------

    /** Triggers this notification sets off, honouring each one's rate limit. Marks them fired at {@code now}. */
    List<Trigger> fire(String pkg, String sender, long now) {
        List<Trigger> out = new ArrayList<>();
        String s = sender == null ? "" : sender.toLowerCase(Locale.ROOT);
        for (Trigger t : triggers) {
            if (!t.pkg.equals(pkg) || t.flowId.isEmpty()) continue;
            if (!t.sender.isEmpty() && !s.contains(t.sender.toLowerCase(Locale.ROOT))) continue;
            if (now - t.lastFired < Math.max(1, t.minGapMinutes) * 60_000L) continue;
            t.lastFired = now;
            out.add(t);
        }
        return out;
    }

    // --- JSON ------------------------------------------------------------------------------------

    String toJson() throws JSONException {
        JSONObject o = new JSONObject();
        JSONObject h = new JSONObject();
        for (Map.Entry<String, List<String>> e : held.entrySet()) h.put(e.getKey(), new JSONArray(e.getValue()));
        o.put("held", h);
        o.put("noHistory", new JSONArray(noHistory));
        o.put("digestTimes", new JSONArray(digestTimes));
        o.put("retentionDays", retentionDays);
        o.put("historyOn", historyOn);
        o.put("lastDigestAt", lastDigestAt);
        JSONArray ps = new JSONArray();
        for (Pattern p : patterns) ps.put(new JSONObject().put("id", p.id).put("pkg", p.pkg)
                .put("template", p.template).put("direction", p.direction));
        o.put("patterns", ps);
        JSONArray ts = new JSONArray();
        for (Trigger t : triggers) ts.put(new JSONObject().put("id", t.id).put("pkg", t.pkg).put("sender", t.sender)
                .put("flowId", t.flowId).put("gap", t.minGapMinutes).put("last", t.lastFired));
        o.put("triggers", ts);
        return o.toString();
    }

    static NotifRules fromJson(String json) throws JSONException {
        NotifRules r = new NotifRules();
        JSONObject o = new JSONObject(json);
        JSONObject h = o.optJSONObject("held");
        if (h != null) {
            for (java.util.Iterator<String> i = h.keys(); i.hasNext(); ) {
                String k = i.next();
                List<String> senders = new ArrayList<>();
                JSONArray a = h.optJSONArray(k);
                if (a != null) for (int j = 0; j < a.length(); j++) senders.add(a.getString(j));
                r.held.put(k, senders);
            }
        }
        JSONArray nh = o.optJSONArray("noHistory");
        if (nh != null) for (int i = 0; i < nh.length(); i++) r.noHistory.add(nh.getString(i));
        JSONArray dt = o.optJSONArray("digestTimes");
        if (dt != null) {
            r.digestTimes.clear();
            for (int i = 0; i < dt.length(); i++) r.digestTimes.add(dt.getInt(i));
        }
        r.retentionDays = Math.max(1, o.optInt("retentionDays", 30));
        r.historyOn = o.optBoolean("historyOn", false);
        r.lastDigestAt = o.optLong("lastDigestAt");
        JSONArray ps = o.optJSONArray("patterns");
        if (ps != null) for (int i = 0; i < ps.length(); i++) {
            JSONObject p = ps.getJSONObject(i);
            Pattern x = new Pattern();
            x.id = p.optString("id", x.id);
            x.pkg = p.optString("pkg");
            x.template = p.optString("template");
            x.direction = p.optString("direction", "spend");
            r.patterns.add(x);
        }
        JSONArray ts = o.optJSONArray("triggers");
        if (ts != null) for (int i = 0; i < ts.length(); i++) {
            JSONObject t = ts.getJSONObject(i);
            Trigger x = new Trigger();
            x.id = t.optString("id", x.id);
            x.pkg = t.optString("pkg");
            x.sender = t.optString("sender");
            x.flowId = t.optString("flowId");
            x.minGapMinutes = Math.max(1, t.optInt("gap", 10));
            x.lastFired = t.optLong("last");
            r.triggers.add(x);
        }
        return r;
    }

    private static File file(Context c) { return new File(c.getFilesDir(), "notif_rules.json"); }

    static synchronized NotifRules load(Context c) {
        try {
            File f = file(c);
            if (f.exists()) return fromJson(new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
        return new NotifRules();
    }

    static synchronized void save(Context c, NotifRules r) {
        try {
            File f = file(c);
            File tmp = new File(f.getPath() + ".tmp");
            java.nio.file.Files.write(tmp.toPath(), r.toJson().getBytes(StandardCharsets.UTF_8));
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
        } catch (Exception e) {
            android.util.Log.w("Notif", "rules not saved", e);
        }
    }
}
