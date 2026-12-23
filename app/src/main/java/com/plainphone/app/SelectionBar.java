package com.plainphone.app;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/**
 * The two-row multi-select bar: {@code ✕ / "N selected" / SELECT ALL|NONE}, then
 * a scrollable action row. Shared by the home screen and workspace panels; a
 * caller {@link #bind}s it every render.
 */
final class SelectionBar extends LinearLayout implements StageLight {

    /** Actions go in a bar under the list (Stage windows only); null keeps them on top. */
    private LinearLayout bottom;
    private StagePalette pal;
    private String caption;

    /** A line under "N selected" (for example the total length); cleared by passing null. */
    void setCaption(String text) { caption = text; }
    private SelBarHost lastHost;
    private List<String> lastIds;
    private List<BarAction> lastActions;

    SelectionBar(Context ctx) {
        super(ctx);
        setOrientation(VERTICAL);
        setBackgroundColor(Skin.cur().bg);
        setVisibility(GONE);
    }

    /** Stage windows call this and add {@link #bottomBar()} under their list. */
    void useBottomActions() {
        if (!Skin.cur().stage || bottom != null) return;
        bottom = new LinearLayout(getContext());
        bottom.setOrientation(HORIZONTAL);
        bottom.setVisibility(GONE);
    }

    View bottomBar() { return bottom; }

    @Override
    public void setVisibility(int v) {
        super.setVisibility(v);
        if (bottom != null) bottom.setVisibility(v);
    }

    @Override
    public void useLightWindow() {
        pal = StagePalette.LIGHT;
        if (lastHost != null) bind(lastHost, lastIds, lastActions);
    }

    private static String iconFor(String label) {
        String l = label.toLowerCase(Locale.US);
        if (l.contains("vault")) return StageIcon.LOCK;
        if (l.startsWith("move out")) return StageIcon.ARROW_UP;
        if (l.contains("export") || l.contains("share")) return StageIcon.SHARE;
        if (l.contains("pin")) return StageIcon.PIN;
        if (l.contains("rename")) return StageIcon.PENCIL;
        if (l.contains("delete")) return StageIcon.TRASH;
        if (l.contains("complete") || l.contains("reopen")) return StageIcon.CHECK;
        if (l.contains("folder")) return StageIcon.FOLDER;
        return StageIcon.CHECK_CIRCLE;
    }

    private void bindStage(SelBarHost host, List<String> allIds, List<BarAction> actions) {
        Context c = getContext();
        StagePalette p = pal != null ? pal : StagePalette.DARK;
        removeAllViews();
        bottom.removeAllViews();
        setBackgroundColor(p.light ? 0xFFEBEEFA : 0x33000000);
        int n = host.selection().size();
        boolean all = !allIds.isEmpty() && n == allIds.size();

        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(StageViews.dp(c, 12), StageViews.dp(c, 8), StageViews.dp(c, 12), StageViews.dp(c, 8));
        FrameLayout close = StageViews.iconButton(c, StageIcon.CLOSE, p.ink, 15, "Cancel selection",
                host::exitSelection);
        android.graphics.drawable.GradientDrawable round = new android.graphics.drawable.GradientDrawable();
        round.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        round.setColor(p.soft);
        close.setBackground(round);
        top.addView(close, new LayoutParams(StageViews.dp(c, 34), StageViews.dp(c, 34)));
        TextView count = StageViews.text(c, n + " selected", 14.5f, p.ink, 700);
        LinearLayout countBox = new LinearLayout(c);
        countBox.setOrientation(VERTICAL);
        countBox.addView(count);
        if (caption != null && n > 0) countBox.addView(StageViews.text(c, caption, 11.5f, p.dim, 500));
        LayoutParams cp = new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cp.leftMargin = StageViews.dp(c, 12);
        top.addView(countBox, cp);
        LinearLayout chip = new LinearLayout(c);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(StageViews.dp(c, 10), StageViews.dp(c, 6), StageViews.dp(c, 12), StageViews.dp(c, 6));
        android.graphics.drawable.GradientDrawable chipBack = new android.graphics.drawable.GradientDrawable();
        chipBack.setColor(all ? StageUi.VIOLET : p.soft);
        chipBack.setCornerRadius(StageViews.dp(c, 16));
        chip.setBackground(chipBack);
        TextView mark = new TextView(c);
        UiKit.mark(mark, all);
        chip.addView(mark, new LayoutParams(StageViews.dp(c, 18), StageViews.dp(c, 18)));
        TextView allText = StageViews.text(c, "All", 12.5f, all ? 0xFFFFFFFF : p.ink, 700);
        allText.setPadding(StageViews.dp(c, 6), 0, 0, 0);
        chip.addView(allText);
        chip.setOnClickListener(v -> host.setSelected(all ? java.util.Collections.emptyList() : allIds));
        top.addView(chip);
        addView(top);

        bottom.setBackgroundColor(p.light ? 0xFFF8F9FD : 0xE610141B);
        bottom.setPadding(StageViews.dp(c, 4), StageViews.dp(c, 4), StageViews.dp(c, 4), StageViews.dp(c, 6));
        boolean enabled = n > 0;
        for (BarAction a : actions) {
            boolean danger = a.label.toLowerCase(Locale.US).contains("delete");
            int ink = !enabled ? (p.light ? 0x55283250 : 0x66FFFFFF) : danger ? 0xFFE0445A : p.ink;
            LinearLayout cell = new LinearLayout(c);
            cell.setOrientation(VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(0, StageViews.dp(c, 6), 0, StageViews.dp(c, 4));
            ImageView icon = StageViews.icon(c, iconFor(a.label), ink, 1.9f, 20);
            cell.addView(icon, new LayoutParams(StageViews.dp(c, 20), StageViews.dp(c, 20)));
            TextView label = StageViews.line(c, a.label, 11, ink, 600);
            label.setGravity(Gravity.CENTER);
            LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = StageViews.dp(c, 3);
            cell.addView(label, lp);
            if (enabled) cell.setOnClickListener(v -> a.run.run());
            bottom.addView(cell, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    void bind(SelBarHost host, List<String> allIds, List<BarAction> actions) {
        lastHost = host;
        lastIds = allIds;
        lastActions = actions;
        if (bottom != null) {
            bindStage(host, allIds, actions);
            return;
        }
        Context c = getContext();
        Typeface font = Fonts.current(c);
        removeAllViews();

        int n = host.selection().size();
        boolean all = !allIds.isEmpty() && n == allIds.size();

        LinearLayout top = new LinearLayout(c);
        top.setOrientation(HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(40, 28, 40, 14);

        TextView close = new TextView(c);
        close.setText("✕");
        close.setTextColor(Skin.cur().ink);
        close.setTextSize(16);
        close.setTypeface(font);
        close.setPadding(8, 8, 28, 8);
        close.setOnClickListener(v -> host.exitSelection());
        top.addView(close);

        TextView count = new TextView(c);
        count.setText(n + " selected");
        count.setTextColor(Skin.cur().ink);
        count.setTextSize(14);
        count.setTypeface(font);
        top.addView(count, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        TextView selAll = new TextView(c);
        selAll.setText(all ? "SELECT NONE" : "SELECT ALL");
        selAll.setTextColor(Skin.cur().dim);
        selAll.setTextSize(12);
        selAll.setLetterSpacing(0.1f);
        selAll.setTypeface(font);
        selAll.setPadding(16, 8, 8, 8);
        selAll.setOnClickListener(v ->
                host.setSelected(all ? java.util.Collections.emptyList() : allIds));
        top.addView(selAll);
        addView(top);

        LinearLayout actionRow = new LinearLayout(c);
        actionRow.setOrientation(HORIZONTAL);
        actionRow.setPadding(40, 6, 40, 22);
        boolean enabled = n > 0;
        for (BarAction a : actions) {
            TextView t = new TextView(c);
            t.setText(a.label.toUpperCase(Locale.US));
            t.setTextColor(enabled ? Skin.cur().ink : Skin.pick(0xFF555555, 0x66FFFFFF));
            t.setTextSize(12);
            t.setLetterSpacing(0.08f);
            t.setTypeface(font);
            t.setPadding(0, 10, 44, 10);
            if (enabled) t.setOnClickListener(v -> a.run.run());
            actionRow.addView(t);
        }
        HorizontalScrollView scroller = new HorizontalScrollView(c);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.addView(actionRow);
        addView(scroller);

        View divider = new View(c);
        divider.setBackgroundColor(Skin.cur().hair);
        addView(divider, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
    }
}
