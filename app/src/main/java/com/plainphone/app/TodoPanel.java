package com.plainphone.app;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** A to-do window: the full home To-do section, in a panel. */
final class TodoPanel extends PluginPanel implements StageLight {

    private static final String[] VIEWS = {"List", "Projects", "Calendar", "Day"};
    private int view;
    private LinearLayout tabs;
    private FrameLayout alt;
    private LinearLayout listHead;
    private LinearLayout chips;


    @Override public String kind() { return "todo"; }
    @Override public String title() { return "To-do"; }
    @Override HomeMode section() { return HomeMode.TODOS; }
    @Override Class<?> settingsPage() { return TodoSettingsActivity.class; }

    @Override void renderNormal(List<Object> rows) { TodoSection.render(this, rows); if (chips != null) chips.post(this::buildChips); }
    @Override void renderSelectionRows(List<Object> rows) { TodoSection.renderSelection(this, rows); }
    @Override String selectionIdOf(Object payload) { return TodoSection.selectionId(payload); }

    /** Stage: List, Projects, Calendar and Day, all over the same tasks. */
    @Override
    void afterRoot() {
        if (!Skin.cur().stage) return;
        LinearLayout col = (LinearLayout) list.getParent();
        tabs = new LinearLayout(ctx);
        tabs.setPadding(dp(8), dp(6), dp(8), dp(4));
        col.addView(tabs, 1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        alt = new FrameLayout(ctx);
        alt.setVisibility(View.GONE);
        col.addView(alt, 2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        // The add line and the project chips, above the list.
        listHead = new LinearLayout(ctx);
        listHead.setOrientation(LinearLayout.VERTICAL);
        android.widget.EditText add = new android.widget.EditText(ctx);
        add.setHint("Add: buy milk +home @shop due:fri");
        add.setSingleLine(true);
        add.setTextSize(14);
        add.setTypeface(StageUi.font(ctx, 500));
        add.setTextColor(StagePalette.LIGHT.ink);
        add.setHintTextColor(StagePalette.LIGHT.dim);
        add.setBackground(StageUi.glass(ctx, 0xFFFFFFFF, 0x24283250, 14));
        add.setPadding(dp(14), dp(10), dp(14), dp(10));
        add.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        add.setOnEditorActionListener((v, id, e) -> {
            String text = add.getText().toString().trim();
            if (!text.isEmpty()) { Todos.quickAdd(ctx, text); add.setText(""); refresh(); }
            return true;
        });
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ap.setMargins(dp(10), dp(6), dp(10), dp(2));
        listHead.addView(add, ap);
        chips = new LinearLayout(ctx);
        android.widget.HorizontalScrollView chipScroll = new android.widget.HorizontalScrollView(ctx);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.addView(chips);
        chipScroll.setPadding(dp(10), dp(6), dp(10), dp(4));
        listHead.addView(chipScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(listHead, 2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        showView(0);
    }

    private void buildChips() {
        chips.removeAllViews();
        java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>();
        for (Todo t : Todos.load(ctx)) {
            if (t.done) continue;
            names.addAll(t.projects());
            names.addAll(t.contexts());
        }
        names.remove("");
        addChip("All", "");
        for (String n : names) addChip(n, n);
    }

    private void addChip(String label, String value) {
        boolean on = TodoSection.project.equals(value);
        String shown = value.isEmpty() ? label : label;
        TextView c = StageViews.text(ctx, shown, 12.5f, on ? 0xFFFFFFFF : 0xFF283250, 700);
        c.setPadding(dp(13), dp(7), dp(13), dp(7));
        c.setBackground(StageViews.pressable(ctx, on ? StageUi.VIOLET : 0xFFFFFFFF, on ? StageUi.VIOLET : 0x24283250, 15));
        c.setOnClickListener(v -> { TodoSection.project = value; refresh(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(6);
        chips.addView(c, lp);
    }

    @Override
    public void useLightWindow() {
        if (alt != null) alt.setBackgroundColor(0xFFF1F2F8);
        showView(view);
    }

    private int dp(float v) { return StageViews.dp(ctx, v); }

    private void showView(int index) {
        if (tabs == null) return;
        view = index;
        tabs.removeAllViews();
        for (int i = 0; i < VIEWS.length; i++) {
            final int at = i;
            TextView t = StageViews.text(ctx, VIEWS[i], 12.5f, i == index ? 0xFFFFFFFF : 0xFF283250, 700);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(8), 0, dp(8));
            if (i == index) t.setBackground(StageViews.pressable(ctx, StageUi.VIOLET, StageUi.VIOLET, 10));
            t.setOnClickListener(v -> showView(at));
            tabs.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        rebuildAlt();
    }

    private void rebuildAlt() {
        if (alt == null) return;
        boolean custom = view != 0;
        if (listHead != null) listHead.setVisibility(custom ? View.GONE : View.VISIBLE);
        list.setVisibility(custom ? View.GONE : View.VISIBLE);
        alt.setVisibility(custom ? View.VISIBLE : View.GONE);
        alt.removeAllViews();
        if (!custom) { refresh(); return; }
        Runnable again = this::rebuildAlt;
        View v = view == 1 ? TodoViews.projects(ctx, again) : view == 2 ? TodoViews.calendar(ctx, again) : TodoViews.day(ctx, again);
        alt.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }
}
