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


    @Override public String kind() { return "todo"; }
    @Override public String title() { return "To-do"; }
    @Override HomeMode section() { return HomeMode.TODOS; }
    @Override Class<?> settingsPage() { return TodoSettingsActivity.class; }

    @Override void renderNormal(List<Object> rows) { TodoSection.render(this, rows); }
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
        showView(0);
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
        list.setVisibility(custom ? View.GONE : View.VISIBLE);
        alt.setVisibility(custom ? View.VISIBLE : View.GONE);
        alt.removeAllViews();
        if (!custom) { refresh(); return; }
        Runnable again = this::rebuildAlt;
        View v = view == 1 ? TodoViews.projects(ctx, again) : view == 2 ? TodoViews.calendar(ctx, again) : TodoViews.day(ctx, again);
        alt.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }
}
