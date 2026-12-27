package com.plainphone.app;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * One Cloud window for every connected service. A banner counts what needs you; under it each
 * account is a tile with its health, its headline number and a small trend. A tile opens that
 * account's page.
 */
final class CloudPanel implements PanelContent {

    private Context ctx;
    private LinearLayout column;
    /** The account whose page is open inside the window; null shows the tiles. */
    private String openId;
    private String firstBad;
    private int lastCols = 2;
    private final Runnable changed = this::render;

    @Override public String kind() { return "cloud"; }
    @Override public String title() { return "Cloud"; }

    @Override
    public View[] titleButtons(Context c) {
        if (!Skin.cur().stage) return null;
        android.widget.FrameLayout gear = StageViews.gearButton(c, "Cloud settings", () -> {});
        gear.setOnClickListener(v -> StageMenu.show(gear, new String[]{"Add a service", "Alerts and all services"}, i ->
                c.startActivity(new Intent(c, i == 0 ? CloudAddActivity.class : CloudActivity.class))));
        return new View[]{gear};
    }

    @Override
    public View onCreate(Context ctx) {
        this.ctx = ctx;
        ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);
        column = new LinearLayout(ctx);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(10), dp(10), dp(10), dp(14));
        scroll.addView(column);
        scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int cols = (r - l) >= dp(560) ? 3 : 2;
            if (cols != lastCols) { lastCols = cols; render(); }
        });
        render();
        return scroll;
    }

    @Override
    public void onShow() {
        CloudStore.addListener(changed);
        for (DevAccount a : DevAccount.all(ctx)) CloudStore.refresh(ctx, a, false);
        render();
    }

    @Override public void onHide() { CloudStore.removeListener(changed); }
    @Override public void onLeave() { CloudStore.removeListener(changed); }
    @Override public void onClose() { CloudStore.removeListener(changed); }

    private int dp(float v) { return StageViews.dp(ctx, v); }

    private void render() {
        if (column == null) return;
        column.post(() -> {
            column.removeAllViews();
            List<DevAccount> accounts = DevAccount.all(ctx);
            if (openId != null) {
                DevAccount shown = null;
                for (DevAccount a : accounts) if (a.id.equals(openId)) shown = a;
                if (shown != null) { renderDetail(shown); return; }
                openId = null;
            }
            int need = 0;
            String first = null;
            firstBad = null;
            for (DevAccount a : accounts) {
                CloudReport r = CloudStore.entry(a.id).report;
                if (r == null) continue;
                for (CloudReport.Issue i : r.issues) {
                    if (i.health == CloudReport.Health.WARN || i.health == CloudReport.Health.BAD) {
                        need++;
                        if (first == null) { first = i.title; firstBad = a.id; }
                    }
                }
            }
            column.addView(banner(need, first, accounts.isEmpty()));
            LinearLayout line = null;
            int n = 0;
            int cols = column.getWidth() >= dp(560) ? 3 : 2;
            for (DevAccount a : accounts) {
                if (n++ % cols == 0) {
                    line = new LinearLayout(ctx);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP);
                    lp.topMargin = dp(8);
                    column.addView(line, lp);
                }
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f);
                tp.leftMargin = (n - 1) % cols == 0 ? 0 : dp(8);
                line.addView(tile(a), tp);
            }
            for (int pad = n % cols; line != null && pad != 0 && pad < cols; pad++) line.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));
            TextView add = StageViews.text(ctx, "+  Add a service", 13, StagePalette.cur().dim, 700);
            add.setGravity(Gravity.CENTER);
            add.setPadding(0, dp(16), 0, dp(16));
            GradientDrawable dash = new GradientDrawable();
            dash.setCornerRadius(dp(14));
            dash.setStroke(dp(1), Tone.fill(0x55FFFFFF), dp(5), dp(4));
            add.setBackground(dash);
            add.setOnClickListener(v -> ctx.startActivity(new Intent(ctx, CloudAddActivity.class)));
            LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP);
            ap.topMargin = dp(8);
            column.addView(add, ap);
        });
    }


    // --- one account, inside the window --------------------------------

    private TextView sectionHead(String label) {
        TextView h = StageViews.text(ctx, label, 11, StagePalette.cur().dim, 800);
        h.setPadding(dp(4), dp(16), 0, dp(6));
        return h;
    }

    private void renderDetail(DevAccount a) {
        CloudStore.Entry e = CloudStore.entry(a.id);
        CloudReport r = e.report;
        CloudReport.Health h = r == null ? CloudReport.Health.UNKNOWN : r.health();

        TextView back = StageViews.text(ctx, a.displayKind() + "  ·  " + a.label, 14, Tone.text(0xFFFFFFFF), 700);
        back.setGravity(Gravity.CENTER_VERTICAL);
        StageIcon arrow = new StageIcon(StageIcon.BACK, Tone.text(0xFFFFFFFF), 2.2f);
        arrow.setBounds(0, 0, dp(18), dp(18));
        back.setCompoundDrawables(arrow, null, null, null);
        back.setCompoundDrawablePadding(dp(10));
        back.setPadding(dp(4), dp(4), dp(4), dp(10));
        back.setOnClickListener(v -> { openId = null; render(); });
        column.addView(back);

        if (r == null) {
            column.addView(StageViews.text(ctx, e.error != null ? "Could not load: " + e.error : "Loading…", 13, StagePalette.cur().dim, 500));
            return;
        }

        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(14), dp(12), dp(14), dp(12));
        head.setBackground(StageUi.glass(ctx, Tone.fill(0x24FFFFFF), h == CloudReport.Health.BAD ? 0xFFFF6B6B : h == CloudReport.Health.WARN ? 0xFFFFB347 : Tone.fill(0x38FFFFFF), 14));
        LinearLayout top = new LinearLayout(ctx);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(StageViews.text(ctx, r.value, 30, Tone.text(0xFFFFFFFF), 800), new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f));
        top.addView(CloudUi.status(ctx, h, 20));
        head.addView(top);
        head.addView(StageViews.text(ctx, r.label, 12.5f, StagePalette.cur().dim, 500));
        if (r.trend != null && r.trend.length > 1) {
            Trend tr = new Trend(ctx, r.trend, 0xFF8F9BFF);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(StageViews.MATCH, dp(34));
            p.topMargin = dp(10);
            head.addView(tr, p);
        }
        column.addView(head);

        int need = 0;
        for (CloudReport.Issue i : r.issues) if (i.health == CloudReport.Health.WARN || i.health == CloudReport.Health.BAD) need++;
        if (need > 0) {
            column.addView(sectionHead("NEEDS YOU · " + need));
            for (CloudReport.Issue i : r.issues) {
                if (i.health != CloudReport.Health.WARN && i.health != CloudReport.Health.BAD) continue;
                LinearLayout row = new LinearLayout(ctx);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(4), dp(9), dp(4), dp(9));
                row.addView(StageViews.dot(ctx, i.health == CloudReport.Health.BAD ? 0xFFFF6B6B : StageViews.WARN, 10), new LinearLayout.LayoutParams(dp(10), dp(10)));
                LinearLayout words = new LinearLayout(ctx);
                words.setOrientation(LinearLayout.VERTICAL);
                words.addView(StageViews.line(ctx, i.title, 14, Tone.text(0xFFFFFFFF), 700));
                if (i.detail != null && !i.detail.isEmpty()) words.addView(StageViews.line(ctx, i.detail, 11.5f, StagePalette.cur().dim, 500));
                LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f);
                wp.leftMargin = dp(12);
                row.addView(words, wp);
                if (i.url != null) row.setOnClickListener(v -> CloudUi.open(ctx, i.url));
                column.addView(row);
            }
        }

        if (!r.kpis.isEmpty()) {
            column.addView(sectionHead("NUMBERS"));
            LinearLayout line = null;
            for (int k = 0; k < r.kpis.size(); k++) {
                if (k % 2 == 0) {
                    line = new LinearLayout(ctx);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP);
                    lp.bottomMargin = dp(8);
                    column.addView(line, lp);
                }
                CloudReport.Kpi kpi = r.kpis.get(k);
                LinearLayout cell = new LinearLayout(ctx);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setPadding(dp(12), dp(10), dp(12), dp(10));
                cell.setBackground(StageUi.glass(ctx, StagePalette.cur().box, StagePalette.cur().edge, 12));
                cell.addView(StageViews.line(ctx, kpi.value, 17, Tone.text(0xFFFFFFFF), 800));
                cell.addView(StageViews.line(ctx, kpi.label, 11, StagePalette.cur().dim, 500));
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f);
                cp.leftMargin = k % 2 == 1 ? dp(8) : 0;
                line.addView(cell, cp);
            }
        }

        if (!r.meters.isEmpty()) {
            column.addView(sectionHead("USAGE"));
            for (CloudReport.Meter m : r.meters) {
                LinearLayout box = new LinearLayout(ctx);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setPadding(dp(4), dp(4), dp(4), dp(8));
                LinearLayout label = new LinearLayout(ctx);
                label.addView(StageViews.line(ctx, m.label, 12.5f, Tone.text(0xFFFFFFFF), 600), new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f));
                label.addView(StageViews.line(ctx, m.value, 12.5f, StagePalette.cur().dim, 600));
                box.addView(label);
                LinearLayout track = new LinearLayout(ctx);
                track.setBackground(StageUi.glass(ctx, Tone.fill(0x24FFFFFF), 0x00000000, 4));
                View fill = new View(ctx);
                fill.setBackground(StageUi.glass(ctx, m.part >= CloudReport.NEARLY_FULL ? 0xFFFFB347 : 0xFF8F9BFF, 0, 4));
                track.addView(fill, new LinearLayout.LayoutParams(0, dp(7), (float) Math.max(0.001, m.part)));
                track.addView(new View(ctx), new LinearLayout.LayoutParams(0, dp(7), (float) Math.max(0.001, 1 - m.part)));
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(StageViews.MATCH, dp(7));
                tp.topMargin = dp(5);
                box.addView(track, tp);
                column.addView(box);
            }
        }

        if (!r.events.isEmpty()) {
            column.addView(sectionHead("ACTIVITY"));
            for (int k = 0; k < Math.min(8, r.events.size()); k++) column.addView(CloudUi.eventRow(ctx, r.events.get(k)));
        }

        TextView more = StageViews.text(ctx, "Logs and actions  ›", 13, Tone.text(0xFFFFFFFF), 700);
        more.setGravity(Gravity.CENTER);
        more.setPadding(0, dp(12), 0, dp(12));
        more.setBackground(StageUi.glass(ctx, StagePalette.cur().box, StagePalette.cur().edge, 14));
        more.setOnClickListener(v -> CloudUi.openService(ctx, a));
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP);
        mp.topMargin = dp(16);
        column.addView(more, mp);
    }

    private View banner(int need, String first, boolean empty) {
        LinearLayout b = new LinearLayout(ctx);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(dp(14), dp(12), dp(14), dp(12));
        b.setBackground(StageUi.glass(ctx, StagePalette.cur().box, StagePalette.cur().edge, 14));
        View dot = StageViews.dot(ctx, need > 0 ? StageViews.WARN : StageViews.LIVE, 12);
        b.addView(dot, new LinearLayout.LayoutParams(dp(12), dp(12)));
        LinearLayout words = new LinearLayout(ctx);
        words.setOrientation(LinearLayout.VERTICAL);
        String head = empty ? "No services yet" : need == 0 ? "All clear" : need == 1 ? "1 thing needs you" : need + " things need you";
        words.addView(StageViews.text(ctx, head, 14.5f, StagePalette.cur().ink, 700));
        String sub = empty ? "Add GitHub, Vercel, Supabase and more" : need == 0 ? "Nothing failing right now" : first;
        TextView s = StageViews.line(ctx, sub, 12, StagePalette.cur().dim, 500);
        s.setPadding(0, dp(3), 0, 0);
        words.addView(s);
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f);
        wp.leftMargin = dp(12);
        b.addView(words, wp);
        if (need > 0 && firstBad != null) {
            TextView open = StageViews.text(ctx, "Open", 13, Tone.text(0xFFFFFFFF), 700);
            open.setGravity(Gravity.CENTER);
            open.setPadding(dp(14), dp(8), dp(14), dp(8));
            open.setBackground(StageViews.pressable(ctx, Tone.fill(0x33FFFFFF), Tone.fill(0x40FFFFFF), 15));
            open.setOnClickListener(v -> { openId = firstBad; render(); });
            b.addView(open);
        }
        return b;
    }

    private View tile(DevAccount a) {
        CloudStore.Entry e = CloudStore.entry(a.id);
        CloudReport r = e.report;
        CloudReport.Health h = r == null ? CloudReport.Health.UNKNOWN : r.health();
        int ring = h == CloudReport.Health.BAD ? 0xFFFF6B6B : h == CloudReport.Health.WARN ? 0xFFFFB347 : Tone.fill(0x38FFFFFF);
        LinearLayout t = new LinearLayout(ctx);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(12), dp(11), dp(12), dp(10));
        GradientDrawable back = StageUi.glass(ctx, Tone.fill(0x24FFFFFF), ring, 14);
        if (h == CloudReport.Health.BAD || h == CloudReport.Health.WARN) back.setStroke(dp(2), ring);
        t.setBackground(back);
        LinearLayout head = new LinearLayout(ctx);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(StageViews.line(ctx, a.displayKind(), 13, StagePalette.cur().ink, 700),
                new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f));
        head.addView(CloudUi.status(ctx, h, 14));
        t.addView(head);
        TextView who = StageViews.line(ctx, a.label, 11, StagePalette.cur().dim, 500);
        who.setPadding(0, dp(2), 0, dp(6));
        t.addView(who);
        String value = r == null ? (e.error != null ? "offline" : "…") : r.value;
        t.addView(StageViews.line(ctx, value, 22, StagePalette.cur().ink, 800));
        t.addView(StageViews.line(ctx, r == null ? (e.error != null ? "tap to retry" : "loading") : r.label, 11.5f, StagePalette.cur().dim, 500));
        if (r != null && r.trend != null && r.trend.length > 1) {
            Trend tr = new Trend(ctx, r.trend, h == CloudReport.Health.BAD ? 0xFFFF6B6B : 0xFF8F9BFF);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(StageViews.MATCH, dp(22));
            p.topMargin = dp(8);
            t.addView(tr, p);
        }
        t.setOnClickListener(v -> {
            if (e.report == null) CloudStore.refresh(ctx, a, true);
            else { openId = a.id; render(); }
        });
        return t;
    }

    /** A row of thin bars for the headline's history. */
    private static final class Trend extends View {
        private final double[] v;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Trend(Context c, double[] v, int colour) {
            super(c);
            this.v = v;
            p.setColor(colour);
        }
        @Override protected void onDraw(Canvas c) {
            double max = 0;
            for (double d : v) max = Math.max(max, d);
            if (max <= 0) max = 1;
            int n = v.length;
            float gap = 3, w = (getWidth() - gap * (n - 1)) / n;
            for (int i = 0; i < n; i++) {
                float h = (float) Math.max(0.08, v[i] / max) * getHeight();
                c.drawRoundRect(i * (w + gap), getHeight() - h, i * (w + gap) + w, getHeight(), 3, 3, p);
            }
        }
    }
}
