package com.plainphone.app;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The To-do window's other views, over the same todo.txt tasks as the list: Projects (a card per
 * project with its progress), Calendar (a month with a dot on each day something is due) and Day
 * (a schedule with start times and lengths, kept as {@code at:HHMM} and {@code len:MIN} tags).
 */
final class TodoViews {

    private static final int[] PROJECT_COLOURS = {0xFF6D5EF5, 0xFF1971C2, 0xFF2FCB8E, 0xFFF08C00, 0xFFE03131, 0xFF38D0C7};

    private static YearMonth month = YearMonth.now();
    private static LocalDate selected = LocalDate.now();
    private static LocalDate day = LocalDate.now();
    private static final java.util.Set<String> expanded = new java.util.HashSet<>();
    private static int openRow = -1;

    private TodoViews() {}

    private static int dp(Context c, float v) { return StageViews.dp(c, v); }

    private static ScrollView scroll(Context c, LinearLayout column) {
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        column.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 16));
        sv.addView(column);
        return sv;
    }

    private static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private static LocalDate dueOf(Todo t) {
        String d = t.dueDate();
        if (d == null) return null;
        try { return LocalDate.parse(d); } catch (Exception e) { return null; }
    }

    private static TextView tick(Context c, boolean done, Runnable toggle) {
        TextView v = StageViews.text(c, done ? "✓" : "", 12, 0xFFFFFFFF, 800);
        v.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        if (done) g.setColor(StageViews.LIVE); else g.setStroke(dp(c, 2), StagePalette.cur().dim);
        v.setBackground(g);
        v.setOnClickListener(x -> toggle.run());
        return v;
    }

    private static String projectOf(Todo t) {
        for (String p : t.projects()) return p;
        for (String p : t.contexts()) return "@" + p;
        return "No project";
    }

    // --- Projects ----------------------------------------------------

    static View projects(Context c, Runnable refresh) {
        LinearLayout col = column(c);
        List<Todo> all = Todos.load(c);
        Map<String, List<Integer>> by = new LinkedHashMap<>();
        for (int i = 0; i < all.size(); i++) by.computeIfAbsent(projectOf(all.get(i)), k -> new ArrayList<>()).add(i);
        int open = 0;
        for (Todo t : all) if (!t.done) open++;
        TextView head = StageViews.text(c, by.size() + (by.size() == 1 ? " project" : " projects") + " · " + open + " open", 13, StagePalette.cur().dim, 700);
        head.setPadding(dp(c, 4), 0, 0, dp(c, 8));
        col.addView(head);
        int n = 0;
        for (Map.Entry<String, List<Integer>> e : by.entrySet()) {
            int colour = PROJECT_COLOURS[n++ % PROJECT_COLOURS.length];
            List<Integer> idx = e.getValue();
            int done = 0;
            for (int i : idx) if (all.get(i).done) done++;
            int pct = idx.isEmpty() ? 0 : done * 100 / idx.size();
            LinearLayout card = new LinearLayout(c);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
            card.setBackground(StageUi.glass(c, Tone.pale(0xFFFFFFFF), Tone.pale(0x1F283250), 14));
            LinearLayout top = new LinearLayout(c);
            top.setGravity(Gravity.CENTER_VERTICAL);
            View bar = new View(c);
            bar.setBackground(StageUi.glass(c, colour, colour, 3));
            top.addView(bar, new LinearLayout.LayoutParams(dp(c, 5), dp(c, 34)));
            LinearLayout words = column(c);
            words.addView(StageViews.text(c, e.getKey(), 14.5f, StagePalette.cur().ink, 700));
            words.addView(StageViews.text(c, done + " of " + idx.size() + " done", 11.5f, StagePalette.cur().dim, 500));
            LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            wp.leftMargin = dp(c, 10);
            top.addView(words, wp);
            top.addView(StageViews.text(c, pct + "%", 13, StagePalette.cur().ink, 700));
            card.addView(top);
            LinearLayout track = new LinearLayout(c);
            track.setBackground(StageUi.glass(c, Tone.pale(0x1A283250), Tone.pale(0x00000000), 4));
            View fill = new View(c);
            fill.setBackground(StageUi.glass(c, colour, colour, 4));
            track.addView(fill, new LinearLayout.LayoutParams(0, dp(c, 7), Math.max(0.001f, pct)));
            track.addView(new View(c), new LinearLayout.LayoutParams(0, dp(c, 7), Math.max(0.001f, 100 - pct)));
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 7));
            tp.topMargin = dp(c, 10);
            card.addView(track, tp);
            boolean open2 = expanded.contains(e.getKey());
            if (open2) {
                for (int i : idx) {
                    Todo t = all.get(i);
                    LinearLayout row = new LinearLayout(c);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(0, dp(c, 8), 0, 0);
                    final int index = i;
                    row.addView(tick(c, t.done, () -> { Todos.toggleDone(c, index); refresh.run(); }),
                            new LinearLayout.LayoutParams(dp(c, 20), dp(c, 20)));
                    TextView title = StageViews.text(c, t.displayText(), 13.5f, t.done ? StagePalette.cur().dim : StagePalette.cur().ink, 600);
                    if (t.done) title.setPaintFlags(title.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    lp.leftMargin = dp(c, 10);
                    row.addView(title, lp);
                    String due = t.dueDate();
                    if (due != null) row.addView(StageViews.text(c, due, 11, StagePalette.cur().dim, 600));
                    card.addView(row);
                }
            }
            card.setOnClickListener(v -> {
                if (!expanded.remove(e.getKey())) expanded.add(e.getKey());
                refresh.run();
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.topMargin = dp(c, 8);
            col.addView(card, cp);
        }
        if (by.isEmpty()) col.addView(StageViews.text(c, "No tasks yet.", 13, StagePalette.cur().dim, 500));
        return scroll(c, col);
    }

    // --- Calendar ----------------------------------------------------

    static View calendar(Context c, Runnable refresh) {
        LinearLayout col = column(c);
        List<Todo> all = Todos.load(c);

        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = StageViews.text(c, month.getMonth().getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + month.getYear(), 16, StagePalette.cur().ink, 800);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(nav(c, "‹", () -> { month = month.minusMonths(1); refresh.run(); }), new LinearLayout.LayoutParams(dp(c, 36), dp(c, 36)));
        TextView today = StageViews.text(c, "Today", 12.5f, StagePalette.cur().ink, 700);
        today.setGravity(Gravity.CENTER);
        today.setPadding(dp(c, 12), dp(c, 7), dp(c, 12), dp(c, 7));
        today.setBackground(StageUi.glass(c, StagePalette.cur().box, StagePalette.cur().edge, 14));
        today.setOnClickListener(v -> { month = YearMonth.now(); selected = LocalDate.now(); refresh.run(); });
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.leftMargin = dp(c, 6);
        tp.rightMargin = dp(c, 6);
        head.addView(today, tp);
        head.addView(nav(c, "›", () -> { month = month.plusMonths(1); refresh.run(); }), new LinearLayout.LayoutParams(dp(c, 36), dp(c, 36)));
        col.addView(head);

        LinearLayout names = new LinearLayout(c);
        for (String d : new String[]{"M", "T", "W", "T", "F", "S", "S"}) {
            TextView t = StageViews.text(c, d, 11, StagePalette.cur().dim, 700);
            t.setGravity(Gravity.CENTER);
            names.addView(t, new LinearLayout.LayoutParams(0, dp(c, 24), 1f));
        }
        col.addView(names);

        LocalDate first = month.atDay(1);
        int offset = first.getDayOfWeek().getValue() - 1;
        int cells = ((offset + month.lengthOfMonth() + 6) / 7) * 7;
        LinearLayout row = null;
        for (int i = 0; i < cells; i++) {
            if (i % 7 == 0) {
                row = new LinearLayout(c);
                col.addView(row);
            }
            int dayNo = i - offset + 1;
            if (dayNo < 1 || dayNo > month.lengthOfMonth()) {
                row.addView(new View(c), new LinearLayout.LayoutParams(0, dp(c, 46), 1f));
                continue;
            }
            LocalDate date = month.atDay(dayNo);
            boolean on = date.equals(selected), isToday = date.equals(LocalDate.now());
            LinearLayout cell = new LinearLayout(c);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(0, dp(c, 6), 0, 0);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(c, 12));
            if (on) g.setColor(StageUi.VIOLET);
            else if (isToday) g.setStroke(dp(c, 2), StageUi.VIOLET);
            cell.setBackground(g);
            TextView number = StageViews.text(c, String.valueOf(dayNo), 13, on ? 0xFFFFFFFF : StagePalette.cur().ink, isToday || on ? 800 : 500);
            number.setGravity(Gravity.CENTER);
            cell.addView(number);
            LinearLayout dots = new LinearLayout(c);
            dots.setGravity(Gravity.CENTER);
            int shown = 0;
            for (Todo t : all) {
                if (t.done || !date.equals(dueOf(t)) || shown >= 3) continue;
                shown++;
                View dot = new View(c);
                dot.setBackground(StageUi.glass(c, on ? 0xFFFFFFFF : StageUi.VIOLET, 0, 3));
                LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(dp(c, 5), dp(c, 5));
                dp.leftMargin = dp.rightMargin = dp(c, 1);
                dots.addView(dot, dp);
            }
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(c, 7));
            dlp.topMargin = dp(c, 3);
            cell.addView(dots, dlp);
            cell.setOnClickListener(v -> { selected = date; refresh.run(); });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, dp(c, 46), 1f);
            cl.setMargins(dp(c, 1), dp(c, 1), dp(c, 1), dp(c, 1));
            row.addView(cell, cl);
        }

        TextView sec = StageViews.text(c, (selected.equals(LocalDate.now()) ? "TODAY · " : "") + selected.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.getDefault()).toUpperCase(Locale.getDefault())
                + " " + selected.getDayOfMonth() + " " + selected.getMonth().getDisplayName(TextStyle.SHORT, Locale.getDefault()).toUpperCase(Locale.getDefault()), 11.5f, StagePalette.cur().dim, 800);
        sec.setPadding(dp(c, 4), dp(c, 14), 0, dp(c, 4));
        col.addView(sec);
        int count = 0;
        for (int i = 0; i < all.size(); i++) {
            Todo t = all.get(i);
            if (!selected.equals(dueOf(t))) continue;
            count++;
            final int index = i;
            LinearLayout line = new LinearLayout(c);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(0, dp(c, 9), 0, dp(c, 9));
            line.addView(tick(c, t.done, () -> { Todos.toggleDone(c, index); refresh.run(); }), new LinearLayout.LayoutParams(dp(c, 20), dp(c, 20)));
            TextView tt = StageViews.text(c, t.displayText(), 14, t.done ? StagePalette.cur().dim : StagePalette.cur().ink, 600);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = dp(c, 10);
            line.addView(tt, lp);
            col.addView(line);
        }
        if (count == 0) col.addView(StageViews.text(c, "Nothing due. Add due:" + selected + " to a task.", 12.5f, StagePalette.cur().dim, 500));
        return scroll(c, col);
    }

    private static TextView nav(Context c, String glyph, Runnable go) {
        TextView t = StageViews.text(c, glyph, 22, StagePalette.cur().ink, 700);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(v -> go.run());
        return t;
    }

    // --- Day (rail) --------------------------------------------------

    private static final Pattern RANGE = Pattern.compile("^(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm)?\\s*(?:-|–|—|to)\\s*(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm)?\\s+(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern START = Pattern.compile("^(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm)?\\s+(.+)$", Pattern.CASE_INSENSITIVE);

    private static int atMinutes(Todo t) {
        String at = t.tag("at");
        if (at == null || at.length() < 3) return -1;
        try { return Integer.parseInt(at.substring(0, at.length() - 2)) * 60 + Integer.parseInt(at.substring(at.length() - 2)); }
        catch (NumberFormatException e) { return -1; }
    }

    private static int lenMinutes(Todo t) {
        String len = t.tag("len");
        try { return len == null ? 30 : Math.max(15, Integer.parseInt(len)); } catch (NumberFormatException e) { return 30; }
    }

    private static String clock(int minutes) {
        int m = ((minutes % 1440) + 1440) % 1440;
        return String.format(Locale.US, "%d:%02d", m / 60, m % 60);
    }

    private static String hhmm(int minutes) { return String.format(Locale.US, "%02d%02d", minutes / 60, minutes % 60); }

    private static String length(int min) {
        return min >= 60 ? (min / 60) + " h" + (min % 60 == 0 ? "" : " " + (min % 60) + " min") : min + " min";
    }

    private static int toMinutes(String h, String m, String ap) {
        int v = Integer.parseInt(h) * 60 + (m == null ? 0 : Integer.parseInt(m));
        if (ap != null && ap.equalsIgnoreCase("pm") && v < 12 * 60) v += 12 * 60;
        if (ap != null && ap.equalsIgnoreCase("am") && v >= 12 * 60 && v < 13 * 60) v -= 12 * 60;
        return v;
    }

    static View day(Context c, Runnable refresh) {
        LinearLayout col = column(c);
        List<Todo> all = Todos.load(c);
        boolean today = day.equals(LocalDate.now());
        int nowMin = java.time.LocalTime.now().getHour() * 60 + java.time.LocalTime.now().getMinute();

        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        String label = (today ? "Today · " : "") + day.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.getDefault()) + " " + day.getDayOfMonth() + " " + day.getMonth().getDisplayName(TextStyle.SHORT, Locale.getDefault());
        head.addView(StageViews.text(c, label, 16, StagePalette.cur().ink, 800), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(nav(c, "‹", () -> { day = day.minusDays(1); openRow = -1; refresh.run(); }), new LinearLayout.LayoutParams(dp(c, 36), dp(c, 36)));
        TextView t0 = StageViews.text(c, "Today", 12.5f, StagePalette.cur().ink, 700);
        t0.setGravity(Gravity.CENTER);
        t0.setPadding(dp(c, 12), dp(c, 7), dp(c, 12), dp(c, 7));
        t0.setBackground(StageUi.glass(c, StagePalette.cur().box, StagePalette.cur().edge, 14));
        t0.setOnClickListener(v -> { day = LocalDate.now(); openRow = -1; refresh.run(); });
        LinearLayout.LayoutParams t0p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        t0p.leftMargin = t0p.rightMargin = dp(c, 6);
        head.addView(t0, t0p);
        head.addView(nav(c, "›", () -> { day = day.plusDays(1); openRow = -1; refresh.run(); }), new LinearLayout.LayoutParams(dp(c, 36), dp(c, 36)));
        col.addView(head);

        EditText add = new EditText(c);
        add.setHint("14:00-15:00 study   ·   7:30 run (30 min)");
        add.setSingleLine(true);
        add.setTextSize(13.5f);
        add.setTypeface(StageUi.font(c, 500));
        add.setTextColor(StagePalette.cur().ink);
        add.setHintTextColor(StagePalette.cur().dim);
        add.setBackground(StageUi.glass(c, StagePalette.cur().box, StagePalette.cur().edge, 14));
        add.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10));
        add.setImeOptions(EditorInfo.IME_ACTION_DONE);
        add.setInputType(InputType.TYPE_CLASS_TEXT);
        add.setOnEditorActionListener((v, id, e) -> {
            String text = add.getText().toString().trim();
            Matcher r = RANGE.matcher(text);
            int st, en;
            String what;
            if (r.matches()) {
                st = toMinutes(r.group(1), r.group(2), r.group(3));
                en = toMinutes(r.group(4), r.group(5), r.group(6) != null ? r.group(6) : r.group(3));
                if (en <= st && en < 12 * 60) en += 12 * 60;
                what = r.group(7);
            } else {
                Matcher s = START.matcher(text);
                if (!s.matches()) return true;
                st = toMinutes(s.group(1), s.group(2), s.group(3));
                en = st + 30;
                what = s.group(4);
            }
            if (en <= st) return true;
            Todos.quickAdd(c, what + " due:" + day + " at:" + hhmm(st) + " len:" + (en - st));
            refresh.run();
            return true;
        });
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ap.topMargin = dp(c, 6);
        ap.bottomMargin = dp(c, 8);
        col.addView(add, ap);

        List<Integer> scheduled = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            Todo t = all.get(i);
            if (day.equals(dueOf(t)) && atMinutes(t) >= 0) scheduled.add(i);
        }
        scheduled.sort((a, b) -> Integer.compare(atMinutes(all.get(a)), atMinutes(all.get(b))));
        boolean nowDone = !today;
        int prevEnd = -1;
        for (int i : scheduled) {
            Todo t = all.get(i);
            int st = atMinutes(t), len = lenMinutes(t);
            if (!nowDone && nowMin <= st) { col.addView(nowLine(c, nowMin)); nowDone = true; }
            col.addView(railRow(c, i, t, st, len, st - prevEnd, refresh));
            prevEnd = Math.max(prevEnd, st + len);
        }
        if (!nowDone) col.addView(nowLine(c, nowMin));
        if (scheduled.isEmpty()) {
            TextView none = StageViews.text(c, "Nothing planned. Type a time above.", 12.5f, StagePalette.cur().dim, 500);
            none.setPadding(dp(c, 4), dp(c, 8), 0, 0);
            col.addView(none);
        }

        List<Integer> unscheduled = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            Todo t = all.get(i);
            LocalDate due = dueOf(t);
            if (t.done || atMinutes(t) >= 0) continue;
            if (due != null && due.isAfter(day.plusDays(7))) continue;
            unscheduled.add(i);
        }
        unscheduled.sort((a, b) -> {
            LocalDate x = dueOf(all.get(a)), y = dueOf(all.get(b));
            if (x == null) return y == null ? 0 : 1;
            if (y == null) return -1;
            return x.compareTo(y);
        });
        if (!unscheduled.isEmpty()) {
            TextView sec = StageViews.text(c, "NOT SCHEDULED · SUGGESTED", 11, StagePalette.cur().dim, 800);
            sec.setPadding(dp(c, 4), dp(c, 16), 0, dp(c, 4));
            col.addView(sec);
            List<int[]> taken = new ArrayList<>();
            for (int i : scheduled) taken.add(new int[]{atMinutes(all.get(i)), atMinutes(all.get(i)) + lenMinutes(all.get(i))});
            for (int i : unscheduled) {
                int from = today ? Math.max(8 * 60, ((nowMin + 14) / 15) * 15) : 8 * 60;
                int slot = -1;
                for (int m = from; m + 60 <= 20 * 60; m += 15) {
                    boolean clash = false;
                    for (int[] u : taken) if (m < u[1] && m + 60 > u[0]) { clash = true; break; }
                    if (!clash) { slot = m; break; }
                }
                if (slot >= 0) taken.add(new int[]{slot, slot + 60});
                col.addView(suggestion(c, i, all.get(i), slot, refresh));
            }
        }
        return scroll(c, col);
    }

    private static View nowLine(Context c, int nowMin) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(0, dp(c, 3), 0, dp(c, 3));
        l.addView(StageViews.text(c, "now", 11, Tone.pale(0xFFD83A4A), 800), new LinearLayout.LayoutParams(dp(c, 44), ViewGroup.LayoutParams.WRAP_CONTENT));
        View line = new View(c);
        line.setBackgroundColor(Tone.pale(0xFFD83A4A));
        l.addView(line, new LinearLayout.LayoutParams(0, dp(c, 2), 1f));
        return l;
    }

    private static View railRow(Context c, int index, Todo t, int st, int len, int gap, Runnable refresh) {
        boolean open = openRow == index;
        LinearLayout row = new LinearLayout(c);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.topMargin = gap > 0 && gap < 600 ? Math.min(dp(c, 36), gap / 4 * dp(c, 1)) : 0;
        row.setLayoutParams(rp);
        TextView time = StageViews.text(c, clock(st), 13, StagePalette.cur().dim, 500);
        time.setPadding(0, dp(c, 11), 0, 0);
        row.addView(time, new LinearLayout.LayoutParams(dp(c, 44), ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout rail = new FrameLayout(c);
        View lineV = new View(c);
        lineV.setBackgroundColor(Tone.pale(0x44283250));
        rail.addView(lineV, new FrameLayout.LayoutParams(dp(c, 2), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL));
        View dot = new View(c);
        dot.setBackground(StageUi.glass(c, t.done ? Tone.pale(0xFF8A94A6) : StageUi.VIOLET, Tone.pale(0xFFF1F2F8), 6));
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(dp(c, 11), dp(c, 11), Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        dlp.topMargin = dp(c, 14);
        rail.addView(dot, dlp);
        row.addView(rail, new LinearLayout.LayoutParams(dp(c, 14), ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout body = column(c);
        body.setPadding(dp(c, 12), dp(c, 8), 0, dp(c, 8));
        LinearLayout title = new LinearLayout(c);
        title.setGravity(Gravity.TOP);
        LinearLayout words = column(c);
        TextView tt = StageViews.text(c, t.displayText(), 14.5f, t.done ? StagePalette.cur().dim : StagePalette.cur().ink, 600);
        if (t.done) tt.setPaintFlags(tt.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        words.addView(tt);
        words.addView(StageViews.text(c, "until " + clock(st + len) + " · " + length(len), 11.5f, StagePalette.cur().dim, 500));
        title.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        title.addView(tick(c, t.done, () -> { Todos.toggleDone(c, index); refresh.run(); }), new LinearLayout.LayoutParams(dp(c, 22), dp(c, 22)));
        if (open) {
            android.widget.FrameLayout x = StageViews.iconButton(c, StageIcon.CLOSE, Tone.pale(0xFFD83A4A), 14, "Unschedule", () -> {
                Todos.setTag(c, index, "at", null);
                Todos.setTag(c, index, "len", null);
                openRow = -1;
                refresh.run();
            });
            LinearLayout.LayoutParams xp = new LinearLayout.LayoutParams(dp(c, 28), dp(c, 28));
            xp.leftMargin = dp(c, 6);
            title.addView(x, xp);
        }
        body.addView(title);
        if (open) {
            LinearLayout grid = new LinearLayout(c);
            grid.setOrientation(LinearLayout.VERTICAL);
            grid.setPadding(0, dp(c, 8), 0, 0);
            grid.addView(stepper(c, "Start", clock(st), () -> { Todos.setTag(c, index, "at", hhmm(Math.max(0, st - 15))); refresh.run(); },
                    () -> { Todos.setTag(c, index, "at", hhmm(Math.min(23 * 60 + 45, st + 15))); refresh.run(); }));
            grid.addView(stepper(c, "Length", length(len), () -> { Todos.setTag(c, index, "len", String.valueOf(Math.max(15, len - 15))); refresh.run(); },
                    () -> { Todos.setTag(c, index, "len", String.valueOf(len + 15)); refresh.run(); }));
            body.addView(grid);
        }
        row.addView(body, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setOnClickListener(v -> { openRow = open ? -1 : index; refresh.run(); });
        return row;
    }

    private static View stepper(Context c, String label, String value, Runnable minus, Runnable plus) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(0, dp(c, 3), 0, dp(c, 3));
        l.addView(StageViews.text(c, label, 12, StagePalette.cur().dim, 600), new LinearLayout.LayoutParams(dp(c, 54), ViewGroup.LayoutParams.WRAP_CONTENT));
        l.addView(step(c, "−", minus), new LinearLayout.LayoutParams(dp(c, 28), dp(c, 28)));
        TextView v = StageViews.text(c, value, 12.5f, StagePalette.cur().ink, 700);
        v.setGravity(Gravity.CENTER);
        l.addView(v, new LinearLayout.LayoutParams(dp(c, 76), ViewGroup.LayoutParams.WRAP_CONTENT));
        l.addView(step(c, "+", plus), new LinearLayout.LayoutParams(dp(c, 28), dp(c, 28)));
        return l;
    }

    private static TextView step(Context c, String s, Runnable run) {
        TextView t = StageViews.text(c, s, 15, StagePalette.cur().ink, 800);
        t.setGravity(Gravity.CENTER);
        t.setBackground(StageUi.glass(c, Tone.pale(0x14283250), Tone.pale(0x00000000), 8));
        t.setOnClickListener(v -> run.run());
        return t;
    }

    private static View suggestion(Context c, int index, Todo t, int slot, Runnable refresh) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 4), dp(c, 9), dp(c, 4), dp(c, 9));
        LinearLayout words = column(c);
        words.addView(StageViews.text(c, t.displayText(), 13.5f, StagePalette.cur().ink, 600));
        LocalDate due = dueOf(t);
        words.addView(StageViews.text(c, (due == null ? "no deadline" : "due " + due) + " · next free hour", 11, StagePalette.cur().dim, 500));
        row.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (slot < 0) {
            row.addView(StageViews.text(c, "no free hour", 11.5f, StagePalette.cur().dim, 500));
        } else {
            LinearLayout right = column(c);
            right.setGravity(Gravity.END);
            right.addView(StageViews.text(c, clock(slot) + "–" + clock(slot + 60), 12.5f, StageUi.VIOLET, 700));
            right.addView(StageViews.text(c, "add ▸", 11, StagePalette.cur().dim, 500));
            row.addView(right);
            row.setOnClickListener(v -> {
                Todos.setTag(c, index, "due", day.toString());
                Todos.setTag(c, index, "at", hhmm(slot));
                Todos.setTag(c, index, "len", "60");
                refresh.run();
            });
        }
        return row;
    }
}
