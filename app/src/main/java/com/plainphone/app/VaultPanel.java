package com.plainphone.app;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.util.List;

/**
 * A vault window: vault notes + recordings, rendered like the launcher. Covered
 * by a {@link LockGate} whenever the vault is locked; re-gates live when the
 * vault auto-locks (a {@link VaultSession.Listener}).
 */
final class VaultPanel implements PanelContent, VaultSession.Listener, StageLight, SelBarHost {

    private Context ctx;
    private FrameLayout root;
    private SectionListView list;
    private LockGate gate;
    private boolean registered;

    // Stage: browse inside the window
    private LinearLayout browser;
    private TextView crumb;
    private EditText searchBox;
    private GridView grid;
    private SelectionBar selBar;
    private TextView note;
    private final java.util.ArrayList<String[]> trail = new java.util.ArrayList<>(); // {docId, name}
    private final java.util.LinkedHashSet<String> picked = new java.util.LinkedHashSet<>();
    private java.util.List<VaultStore.Entry> shown = new java.util.ArrayList<>();
    private String query = "";
    private StagePalette pal = StagePalette.DARK;

    @Override public String kind() { return "vault"; }
    @Override public String title() { return "Vault"; }

    @Override
    public View[] titleButtons(Context ctx) {
        if (!Skin.cur().stage) return null;
        return new View[]{StageViews.gearButton(ctx, "Vault settings",
                () -> ctx.startActivity(new Intent(ctx, VaultSettingsActivity.class)))};
    }

    @Override
    public View onCreate(Context ctx) {
        this.ctx = ctx;
        root = new FrameLayout(ctx);
        list = new SectionListView(ctx);
        list.setProvider(this::fill);
        root.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (Skin.cur().stage) {
            buildBrowser();
            list.setVisibility(View.GONE);
            root.addView(browser, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        gate = new LockGate(ctx, "Tap to unlock Vault", () ->
                ctx.startActivity(new Intent(ctx, VaultActivity.class)
                        .putExtra(VaultActivity.EXTRA_UNLOCK_ONLY, true)));
        gate.setVisibility(View.GONE);
        root.addView(gate, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        refreshGate();
        return root;
    }

    @Override
    public void onShow() {
        if (!registered) { VaultSession.get().addListener(this); registered = true; }
        refreshGate();
    }

    @Override public void onHide() { unregister(); }
    @Override public void onLeave() { unregister(); }
    @Override public void onClose() { unregister(); }

    private void unregister() {
        if (registered) { VaultSession.get().removeListener(this); registered = false; }
    }

    @Override
    public void onVaultLockStateChanged() {
        if (root != null) root.post(this::refreshGate);
    }

    private void refreshGate() {
        boolean open = VaultSession.get().isUnlocked();
        gate.setVisibility(open ? View.GONE : View.VISIBLE);
        if (open) {
            list.refresh();
            if (browser != null) { trail.clear(); picked.clear(); load(); }
        } else {
            picked.clear();
        }
    }

    private void fill(List<Object> rows) {
        rows.add(new SearchResult(SearchResult.Kind.VAULT, "Open vault browser", null, -1,
                () -> ctx.startActivity(new Intent(ctx, VaultActivity.class))));
        if (Skin.cur().stage) {
            rows.add(new SearchResult(SearchResult.Kind.VAULT, "Lock vault now", null, -1, () ->
                    PluginLock.requestLock((android.app.Activity) ctx,
                            java.util.EnumSet.of(HomeMode.VAULT), this::refreshGate)));
            rows.add(new SearchResult(SearchResult.Kind.VAULT, "Vault settings", null, -1,
                    () -> ctx.startActivity(new Intent(ctx, VaultSettingsActivity.class))));
        }
        for (Note n : Notes.vaultNotes(ctx)) {
            final String id = n.id;
            rows.add(new SearchResult(SearchResult.Kind.VAULT, n.title(), n.preview(), -1,
                    () -> ctx.startActivity(new Intent(ctx, VaultTextViewerActivity.class)
                            .putExtra("docId", Notes.docIdOf(id))
                            .putExtra("name", Notes.vaultNoteName(ctx, id)))));
        }
        for (Recording r : Recorder.vaultRecordings(ctx)) {
            final String id = r.id;
            rows.add(new SearchResult(SearchResult.Kind.VAULT, r.displayName(), r.subtitle(), -1,
                    () -> {
                        String name = Recorder.vaultRecordingName(ctx, id);
                        int dot = name.lastIndexOf('.');
                        ctx.startActivity(new Intent(ctx, RecordingPlayerActivity.class)
                                .putExtra("docId", Recorder.docIdOf(id))
                                .putExtra("name", dot > 0 ? name.substring(0, dot) : name)
                                .putExtra("format", dot >= 0 ? name.substring(dot + 1).toLowerCase() : "m4a"));
                    }));
        }
    }

    // --- Stage browser ----------------------------------------------

    private int dp(float v) { return StageViews.dp(ctx, v); }

    @Override
    public void useLightWindow() {
        pal = StagePalette.LIGHT;
        if (browser != null) {
            browser.setBackgroundColor(0xFFF1F2F8);
            crumb.setTextColor(pal.dim);
            searchBox.setTextColor(pal.ink);
            searchBox.setHintTextColor(pal.dim);
            searchBox.setBackground(StageUi.glass(ctx, 0xFFFFFFFF, 0x24283250, 14));
            note.setTextColor(pal.dim);
            load();
        }
    }

    private void buildBrowser() {
        browser = new LinearLayout(ctx);
        browser.setOrientation(LinearLayout.VERTICAL);

        LinearLayout strip = new LinearLayout(ctx);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setPadding(dp(14), dp(8), dp(14), dp(8));
        strip.setBackgroundColor(0x226D5EF5);
        strip.addView(StageViews.icon(ctx, StageIcon.LOCK, StageUi.VIOLET, 2f, 15), new LinearLayout.LayoutParams(dp(15), dp(15)));
        int auto = Config.getVaultAutoLockSeconds(ctx);
        TextView state = StageViews.text(ctx, auto > 0 ? "Unlocked · locks after " + (auto % 60 == 0 ? (auto / 60) + " min" : auto + " s") : "Unlocked", 12.5f, StageUi.VIOLET, 700);
        state.setPadding(dp(8), 0, 0, 0);
        strip.addView(state, new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f));
        TextView lockNow = StageViews.text(ctx, "Lock now", 12.5f, StageUi.VIOLET, 700);
        lockNow.setPaintFlags(lockNow.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        lockNow.setOnClickListener(v -> PluginLock.requestLock((android.app.Activity) ctx,
                java.util.EnumSet.of(HomeMode.VAULT), this::refreshGate));
        strip.addView(lockNow);
        browser.addView(strip);

        selBar = new SelectionBar(ctx);
        selBar.useBottomActions();
        browser.addView(selBar);

        searchBox = new EditText(ctx);
        searchBox.setHint("Search the vault");
        searchBox.setSingleLine(true);
        searchBox.setTextSize(14);
        searchBox.setTypeface(StageUi.font(ctx, 500));
        searchBox.setTextColor(StagePalette.DARK.ink);
        searchBox.setHintTextColor(StagePalette.DARK.dim);
        searchBox.setBackground(StageUi.glass(ctx, 0x24FFFFFF, 0x38FFFFFF, 14));
        searchBox.setPadding(dp(14), dp(10), dp(14), dp(10));
        searchBox.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { query = s.toString().trim(); load(); }
            public void afterTextChanged(Editable s) {}
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP);
        sp.setMargins(dp(10), dp(8), dp(10), dp(2));
        browser.addView(searchBox, sp);

        crumb = StageViews.text(ctx, "Overview", 12.5f, StagePalette.DARK.dim, 700);
        crumb.setPadding(dp(14), dp(8), dp(14), dp(4));
        crumb.setOnClickListener(v -> { if (!trail.isEmpty()) { trail.remove(trail.size() - 1); load(); } });
        browser.addView(crumb);

        grid = new GridView(ctx);
        grid.setNumColumns(3);
        grid.setVerticalSpacing(dp(8));
        grid.setHorizontalSpacing(dp(8));
        grid.setPadding(dp(10), dp(4), dp(10), dp(10));
        grid.setClipToPadding(false);
        grid.setSelector(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        grid.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int i) { return shown.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View v, ViewGroup parent) { return tile(shown.get(i)); }
        });
        grid.setOnItemClickListener((p, v, i, id) -> tap(shown.get(i)));
        grid.setOnItemLongClickListener((p, v, i, id) -> {
            toggle(shown.get(i).docId);
            return true;
        });
        FrameLayout gridBox = new FrameLayout(ctx);
        gridBox.addView(grid, new FrameLayout.LayoutParams(StageViews.MATCH, StageViews.MATCH));
        FrameLayout fab = new FrameLayout(ctx);
        fab.setBackground(StageUi.glass(ctx, StageUi.VIOLET, StageUi.VIOLET, 16));
        fab.setElevation(dp(6));
        fab.addView(StageViews.icon(ctx, StageIcon.PLUS, 0xFFFFFFFF, 2.4f, 22),
                new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        fab.setOnClickListener(v -> StageMenu.show(fab, new String[]{"Add files", "Add folder", "New folder"}, i -> {
            if (i == 2) {
                UiKit.textPrompt((android.app.Activity) ctx, "New folder", "", "Create", name -> {
                    try {
                        VaultStore.createDocument(ctx, here(), name.isEmpty() ? "New Folder" : name,
                                android.provider.DocumentsContract.Document.MIME_TYPE_DIR);
                    } catch (Exception ignored) { }
                    load();
                });
            } else {
                ctx.startActivity(new Intent(ctx, VaultActivity.class).putExtra("startDocId", here())
                        .putExtra("addKind", i == 0 ? "files" : "folder"));
            }
        }));
        FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.END | Gravity.BOTTOM);
        fl.setMargins(0, 0, dp(14), dp(14));
        gridBox.addView(fab, fl);
        browser.addView(gridBox, new LinearLayout.LayoutParams(StageViews.MATCH, 0, 1f));

        note = StageViews.text(ctx, "", 12, StagePalette.DARK.dim, 500);
        note.setPadding(dp(14), dp(10), dp(14), dp(10));
        note.setVisibility(View.GONE);
        browser.addView(note);
        browser.addView(selBar.bottomBar());
    }

    private String here() { return trail.isEmpty() ? VaultStore.ROOT_DOC_ID : trail.get(trail.size() - 1)[0]; }

    private void load() {
        if (browser == null || !VaultSession.get().isUnlocked()) return;
        try {
            shown = query.isEmpty() ? VaultStore.list(ctx, here()) : VaultStore.searchAll(ctx, query);
        } catch (java.io.FileNotFoundException e) {
            shown = new java.util.ArrayList<>();
        }
        StringBuilder path = new StringBuilder("Overview");
        for (String[] t : trail) path.append("  /  ").append(t[1]);
        crumb.setText(query.isEmpty() ? path : shown.size() + (shown.size() == 1 ? " result" : " results")
                + " for “" + query + "”");
        note.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        note.setText(query.isEmpty() ? "This folder is empty." : "Nothing matches. Names only; contents stay encrypted.");
        ((BaseAdapter) grid.getAdapter()).notifyDataSetChanged();
        updateBar();
    }

    private View tile(VaultStore.Entry e) {
        boolean on = picked.contains(e.docId);
        LinearLayout t = new LinearLayout(ctx);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(dp(6), dp(10), dp(6), dp(8));
        GradientDrawable back = StageUi.glass(ctx, on ? 0x226D5EF5 : (pal.light ? 0xFFFFFFFF : 0x24FFFFFF),
                on ? StageUi.VIOLET : (pal.light ? 0x1F283250 : 0x38FFFFFF), 14);
        if (on) back.setStroke(dp(2), StageUi.VIOLET);
        t.setBackground(back);
        String mime = e.mimeType == null ? "" : e.mimeType;
        String icon = e.isDir ? StageIcon.FOLDER : mime.startsWith("image/") ? StageIcon.IMAGE
                : mime.startsWith("audio/") ? StageIcon.MIC : StageIcon.FILE;
        int tint = e.isDir ? 0xFF6D5EF5 : mime.startsWith("image/") ? 0xFF1A8F93 : mime.startsWith("audio/") ? 0xFFD83A4A : 0xFF5B6A9A;
        FrameLayout ic = new FrameLayout(ctx);
        ic.setBackground(StageUi.glass(ctx, tint, tint, 12));
        ic.addView(StageViews.icon(ctx, icon, 0xFFFFFFFF, 2f, 22), new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        t.addView(ic, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView name = StageViews.text(ctx, e.name, 11.5f, pal.ink, 600);
        name.setMaxLines(2);
        name.setGravity(Gravity.CENTER);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP);
        np.topMargin = dp(8);
        t.addView(name, np);
        if (!picked.isEmpty()) {
            TextView mark = new TextView(ctx);
            UiKit.mark(mark, on);
            t.setMinimumHeight(dp(96));
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(dp(20), dp(20));
            mp.topMargin = dp(4);
            t.addView(mark, mp);
        }
        return t;
    }

    private void tap(VaultStore.Entry e) {
        if (!picked.isEmpty()) { toggle(e.docId); return; }
        if (e.isDir) {
            trail.add(new String[]{e.docId, e.name});
            searchBox.setText("");
            query = "";
            load();
            return;
        }
        String mime = e.mimeType == null ? "" : e.mimeType;
        Class<?> viewer = mime.startsWith("image/") ? VaultImageViewerActivity.class : VaultTextViewerActivity.class;
        if (mime.startsWith("audio/")) {
            int dot = e.name.lastIndexOf('.');
            ctx.startActivity(new Intent(ctx, RecordingPlayerActivity.class)
                    .putExtra("docId", e.docId)
                    .putExtra("name", dot > 0 ? e.name.substring(0, dot) : e.name)
                    .putExtra("format", dot >= 0 ? e.name.substring(dot + 1).toLowerCase() : "m4a"));
            return;
        }
        ctx.startActivity(new Intent(ctx, viewer).putExtra("docId", e.docId).putExtra("name", e.name));
    }

    private void toggle(String id) {
        if (!picked.remove(id)) picked.add(id);
        load();
    }

    private void updateBar() {
        if (selBar == null) return;
        if (picked.isEmpty()) { selBar.setVisibility(View.GONE); return; }
        selBar.setVisibility(View.VISIBLE);
        java.util.List<String> ids = new java.util.ArrayList<>();
        for (VaultStore.Entry e : shown) ids.add(e.docId);
        java.util.List<BarAction> actions = new java.util.ArrayList<>();
        actions.add(new BarAction("Export", () -> startExport("export")));
        if (picked.size() > 1 || anyFolder()) actions.add(new BarAction("Zip", () -> startExport("zip")));
        actions.add(new BarAction("Move", this::pickFolder));
        if (picked.size() == 1) actions.add(new BarAction("Rename", this::renameOne));
        actions.add(new BarAction("Delete", () -> VaultUi.confirm((android.app.Activity) ctx,
                "Delete " + picked.size() + (picked.size() == 1 ? " item?" : " items?"), null, "Delete", () -> {
                    for (String id : new java.util.ArrayList<>(picked)) {
                        try { VaultStore.delete(ctx, id); } catch (java.io.IOException ignored) { }
                    }
                    exitSelection();
                }, "Cancel", null)));
        selBar.bind(this, ids, actions);
        selBar.useLightWindow();
    }

    private boolean anyFolder() {
        for (VaultStore.Entry e : shown) if (e.isDir && picked.contains(e.docId)) return true;
        return false;
    }

    private void startExport(String mode) {
        ctx.startActivity(new Intent(ctx, VaultExportActivity.class)
                .putStringArrayListExtra(VaultExportActivity.EXTRA_IDS, new java.util.ArrayList<>(picked))
                .putExtra(VaultExportActivity.EXTRA_MODE, mode));
        exitSelection();
    }

    private void renameOne() {
        String id = picked.iterator().next();
        String current = "";
        for (VaultStore.Entry e : shown) if (e.docId.equals(id)) current = e.name;
        UiKit.textPrompt((android.app.Activity) ctx, "Rename", current, "Save", name -> {
            try { VaultStore.rename(ctx, id, name); } catch (java.io.IOException ignored) { }
            exitSelection();
        });
    }

    private void pickFolder() {
        java.util.List<VaultStore.Entry> folders = VaultStore.allFolders(ctx);
        java.util.List<String> labels = new java.util.ArrayList<>();
        java.util.List<String> ids = new java.util.ArrayList<>();
        labels.add("Vault (top level)");
        ids.add(VaultStore.ROOT_DOC_ID);
        for (VaultStore.Entry f : folders) { labels.add(f.name); ids.add(f.docId); }
        VaultUi.Choice[] go = new VaultUi.Choice[ids.size()];
        for (int i = 0; i < go.length; i++) {
            final String dest = ids.get(i);
            go[i] = () -> {
                for (String id : new java.util.ArrayList<>(picked)) {
                    try { VaultStore.move(ctx, id, dest); } catch (java.io.IOException ignored) { }
                }
                exitSelection();
            };
        }
        VaultUi.menu((android.app.Activity) ctx, "Move to", labels.toArray(new String[0]), go);
    }

    @Override public java.util.Set<String> selection() { return picked; }
    @Override public void setSelected(java.util.Collection<String> ids) { picked.clear(); picked.addAll(ids); load(); }
    @Override public void exitSelection() { picked.clear(); load(); }
}
