package com.plainphone.app;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Base for the home-plugin windows (Notes / To-do / Recorder). Renders the whole
 * home section via {@code *Section.render}, covers it with a {@link LockGate}
 * when the plugin's PIN lock is active, and supports the same long-press
 * multi-select as the home screen (its own {@link SelectionBar}).
 */
abstract class PluginPanel implements PanelContent, SelectionHost {

    Context ctx;
    FrameLayout root;
    SectionListView list;
    private LockGate gate;
    private SelectionBar bar;
    private boolean settingsOpen;

    private final LinkedHashSet<String> sel = new LinkedHashSet<>();
    private boolean selecting;

    abstract HomeMode section();

    abstract void renderNormal(List<Object> rows);

    abstract void renderSelectionRows(List<Object> rows);

    /** The selection id for a non-selection row's payload (or null if not selectable). */
    abstract String selectionIdOf(Object payload);

    void afterRoot() {}

    /** The settings page of this window, or null; Stage shows it as a gear in the title bar. */
    Class<?> settingsPage() { return null; }

    @Override
    public View[] titleButtons(Context ctx) {
        Class<?> page = settingsPage();
        if (page == null || !Skin.cur().stage) return null;
        return new View[]{StageViews.iconButton(ctx, StageIcon.GEAR, 0xFF9FB0CF, 15, "Settings",
                () -> ctx.startActivity(new android.content.Intent(ctx, page)))};
    }

    private Lock lock() {
        HomeMode s = section();
        if (s == null) return null;
        switch (s) {
            case NOTES: return Lock.NOTES;
            case TODOS: return Lock.TODOS;
            case RECORDER: return Lock.RECORDER;
            default: return null;
        }
    }

    @Override
    public View onCreate(Context ctx) {
        this.ctx = ctx;
        root = new FrameLayout(ctx);

        list = new SectionListView(ctx);
        list.setLongPress(row -> {
            String id = selectionIdOf(row.payload);
            if (id == null) return false;
            selecting = true;
            sel.add(id);
            list.refresh();
            return true;
        });
        // Column like the home screen: selection bar on top (under the header), list below it.
        bar = new SelectionBar(ctx);
        bar.useBottomActions();
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        if (bar.bottomBar() != null) col.addView(bar.bottomBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        Lock lk = lock();
        gate = new LockGate(ctx, "Tap to unlock " + title(), () -> {
            if (lk != null && ctx instanceof android.app.Activity) ctx.startActivity(lk.pinGate(ctx));
        });
        gate.setVisibility(View.GONE);
        root.addView(gate, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        afterRoot();
        list.setProvider(this::fill); // triggers the first fill() - bar/gate must exist by now
        refreshGate();
        return root;
    }

    private void fill(List<Object> rows) {
        if (selecting) {
            bar.setVisibility(View.VISIBLE);
            renderSelectionRows(rows);
        } else {
            bar.setVisibility(View.GONE);
            renderNormal(rows);
        }
    }

    @Override public void onShow() {
        refreshGate();
        if (section() == HomeMode.RECORDER) recorderTickHandler.post(recorderTick);
    }

    @Override public void onLeave() {
        exitSelection();
        recorderTickHandler.removeCallbacks(recorderTick);
    }

    @Override public void onClose() {
        exitSelection();
        recorderTickHandler.removeCallbacks(recorderTick);
    }

    private final android.os.Handler recorderTickHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable recorderTick = new Runnable() {
        @Override
        public void run() {
            // Skipped mid multi-select — a full list rebuild every second while the user is
            // picking rows to delete reset scroll/checked state under them, looking like flicker.
            if (RecorderService.isActive(ctx) && !selecting) {
                refresh();
            }
            recorderTickHandler.postDelayed(this, 1000);
        }
    };

    void refreshGate() {
        Lock lk = lock();
        if (lk != null && lk.gateActive(ctx)) {
            if (selecting) exitSelection();
            gate.setVisibility(View.VISIBLE);
        } else {
            if (lk != null) lk.keepUnlocked(ctx);
            gate.setVisibility(View.GONE);
            list.refresh();
        }
    }

    // --- SectionHost / SelectionHost -------------------------------

    @Override public android.app.Activity activity() { return (android.app.Activity) ctx; }
    @Override public void refresh() { if (list != null) list.refresh(); }
    @Override public boolean settingsOpen(HomeMode s) { return settingsOpen; }
    @Override public void setSettingsOpen(HomeMode s, boolean open) { settingsOpen = open; }
    @Override public void pickImport(HomeMode s, String mime) {
        SectionImports.pickImport(activity(), s, mime);
    }
    @Override public void pickTodoFile() {
        Todos.showFileOptions(activity(), SectionImports.TODO_FILE, this::refresh);
    }
    @Override public void pickNotesFolder() {
        Notes.showFolderOptions(activity(), SectionImports.NOTES_FOLDER, this::refresh);
    }
    @Override public void unlockVault() {
        activity().startActivity(new android.content.Intent(activity(), VaultActivity.class)
                .putExtra(VaultActivity.EXTRA_UNLOCK_ONLY, true));
    }

    @Override public Set<String> selection() { return sel; }
    @Override public SelectionBar selectionBar() { return bar; }
    @Override public void toggle(String id) {
        if (!sel.remove(id)) sel.add(id);
        list.refresh();
    }
    @Override public void setSelected(Collection<String> ids) {
        sel.clear();
        sel.addAll(ids);
        list.refresh();
    }
    @Override public void exitSelection() {
        selecting = false;
        sel.clear();
        if (bar != null) bar.setVisibility(View.GONE);
        if (list != null) list.refresh();
    }
}
