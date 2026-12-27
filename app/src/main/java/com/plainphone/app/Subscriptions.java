package com.plainphone.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Subscriptions: name, price, period, renewal day; the monthly total, what is coming up and reminders. */
final class Subscriptions {

    private Subscriptions() {}

    enum Period { WEEKLY, MONTHLY, YEARLY }

    static final class Sub {
        String id = UUID.randomUUID().toString();
        String name = "";
        long price;                 // đồng per period
        Period period = Period.MONTHLY;
        int day = 1;                // day of month (monthly, yearly); 1 = Monday .. 7 = Sunday (weekly)
        int month = 1;              // yearly only
        int remindDays = 3;
        String lastRemindedFor = "";   // ISO date of the renewal already reminded
    }

    /** The next renewal on or after {@code from}. A day past the end of a short month falls on its last day. */
    static LocalDate next(Sub s, LocalDate from) {
        switch (s.period) {
            case WEEKLY: {
                int diff = (s.day - from.getDayOfWeek().getValue() + 7) % 7;
                return from.plusDays(diff);
            }
            case YEARLY: {
                LocalDate d = clamp(from.getYear(), s.month, s.day);
                return d.isBefore(from) ? clamp(from.getYear() + 1, s.month, s.day) : d;
            }
            default: {
                LocalDate d = clamp(from.getYear(), from.getMonthValue(), s.day);
                if (!d.isBefore(from)) return d;
                YearMonth n = YearMonth.from(from).plusMonths(1);
                return clamp(n.getYear(), n.getMonthValue(), s.day);
            }
        }
    }

    private static LocalDate clamp(int year, int month, int day) {
        YearMonth ym = YearMonth.of(year, month);
        return ym.atDay(Math.min(day, ym.lengthOfMonth()));
    }

    /** What the subscriptions cost per month, yearly ones spread over twelve months. */
    static long monthlyTotal(List<Sub> subs) {
        double total = 0;
        for (Sub s : subs) {
            switch (s.period) {
                case WEEKLY: total += s.price * 52d / 12d; break;
                case YEARLY: total += s.price / 12d; break;
                default: total += s.price;
            }
        }
        return Math.round(total);
    }

    /** Subscriptions renewing within {@code days}, soonest first. */
    static List<Sub> upcoming(List<Sub> subs, LocalDate today, int days) {
        List<Sub> out = new ArrayList<>();
        for (Sub s : subs) if (ChronoUnit.DAYS.between(today, next(s, today)) <= days) out.add(s);
        out.sort((a, b) -> next(a, today).compareTo(next(b, today)));
        return out;
    }

    /** Subscriptions to remind about today: renewing within their reminder window and not yet reminded for that renewal. */
    static List<Sub> dueReminders(List<Sub> subs, LocalDate today) {
        List<Sub> out = new ArrayList<>();
        for (Sub s : subs) {
            if (s.remindDays < 0) continue;
            LocalDate n = next(s, today);
            if (ChronoUnit.DAYS.between(today, n) <= s.remindDays && !n.toString().equals(s.lastRemindedFor)) out.add(s);
        }
        return out;
    }

    /** Parses "netflix 260k 15" into a monthly subscription; null if it does not fit. */
    static Sub parseCommand(String text) {
        if (text == null) return null;
        String[] w = text.trim().split("\\s+");
        if (w.length < 3) return null;
        int day;
        try { day = Integer.parseInt(w[w.length - 1]); } catch (NumberFormatException e) { return null; }
        if (day < 1 || day > 31) return null;
        long price = MoneyAmount.parse(w[w.length - 2]);
        if (price < 0) return null;
        StringBuilder name = new StringBuilder();
        for (int i = 0; i < w.length - 2; i++) name.append(i > 0 ? " " : "").append(w[i]);
        Sub s = new Sub();
        s.name = name.toString();
        s.price = price;
        s.day = day;
        return s;
    }

    // --- storage --------------------------------------------------------------------------------

    private static File file(Context c) { return new File(c.getFilesDir(), "subscriptions.json"); }

    static synchronized List<Sub> load(Context c) {
        File f = file(c);
        if (!f.exists()) return new ArrayList<>();
        try {
            return fromJson(new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    static synchronized boolean save(Context c, List<Sub> subs) {
        try {
            File f = file(c);
            File tmp = new File(f.getPath() + ".tmp");
            java.nio.file.Files.write(tmp.toPath(), toJson(subs).getBytes(StandardCharsets.UTF_8));
            return tmp.renameTo(f) || (f.delete() && tmp.renameTo(f));
        } catch (Exception e) {
            return false;
        }
    }

    static synchronized void add(Context c, Sub s) {
        List<Sub> all = load(c);
        all.add(s);
        save(c, all);
    }

    static String toJson(List<Sub> subs) throws JSONException {
        JSONArray a = new JSONArray();
        for (Sub s : subs) {
            a.put(new JSONObject().put("id", s.id).put("name", s.name).put("price", s.price)
                    .put("period", s.period.name()).put("day", s.day).put("month", s.month)
                    .put("remind", s.remindDays).put("reminded", s.lastRemindedFor));
        }
        return new JSONObject().put("version", 1).put("subs", a).toString();
    }

    static List<Sub> fromJson(String json) throws JSONException {
        List<Sub> out = new ArrayList<>();
        JSONArray a = new JSONObject(json).optJSONArray("subs");
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Sub s = new Sub();
            s.id = o.optString("id", s.id);
            s.name = o.optString("name");
            s.price = o.optLong("price");
            try { s.period = Period.valueOf(o.optString("period", "MONTHLY")); } catch (IllegalArgumentException e) { s.period = Period.MONTHLY; }
            s.day = Math.max(1, Math.min(31, o.optInt("day", 1)));
            s.month = Math.max(1, Math.min(12, o.optInt("month", 1)));
            s.remindDays = o.optInt("remind", 3);
            s.lastRemindedFor = o.optString("reminded");
            out.add(s);
        }
        return out;
    }
}
