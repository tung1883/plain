package com.plainphone.app;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** A notes window: the note list (home-section style) with an inline editor. */
final class NotesPanel extends PluginPanel implements StageLight {

    private LinearLayout editor;
    private EditText body;
    private SketchEditor sketch;
    private FrameLayout sketchSlot;
    private EditText search;
    private TextView scopeChip;
    private String editingId;
    private final Handler save = new Handler();

    @Override public String kind() { return "notes"; }
    @Override public String title() { return "Notes"; }
    @Override HomeMode section() { return HomeMode.NOTES; }
    @Override Class<?> settingsPage() { return NoteSettingsActivity.class; }

    @Override void renderNormal(List<Object> rows) { NotesSection.render(this, this::openInline, rows); }
    @Override void renderSelectionRows(List<Object> rows) { NotesSection.renderSelection(this, rows); }
    @Override String selectionIdOf(Object payload) { return NotesSection.selectionId(payload); }

    @Override
    void afterRoot() {
        editor = new LinearLayout(ctx);
        editor.setOrientation(LinearLayout.VERTICAL);
        editor.setBackgroundColor(Skin.cur().bg);
        editor.setVisibility(View.GONE);

        TextView back = new TextView(ctx);
        back.setText("←  Notes");
        back.setTextColor(Color.WHITE);
        back.setTextSize(14);
        back.setTypeface(Fonts.current(ctx));
        back.setPadding(dp(20), dp(14), dp(20), dp(14));
        back.setOnClickListener(v -> closeInline());
        if (Skin.cur().stage) {
            back.setText("Notes");
            back.setGravity(Gravity.CENTER_VERTICAL);
            StageIcon arrow = new StageIcon(StageIcon.BACK, Skin.cur().ink, 2.2f);
            arrow.setBounds(0, 0, dp(18), dp(18));
            back.setCompoundDrawables(arrow, null, null, null);
            back.setCompoundDrawablePadding(dp(10));
        }
        editor.addView(back, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View hair = new View(ctx);
        hair.setBackgroundColor(Skin.cur().hair);
        editor.addView(hair, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));

        body = new EditText(ctx);
        body.setGravity(Gravity.TOP | Gravity.START);
        body.setBackground(null);
        body.setTextColor(Color.WHITE);
        body.setTextSize(16);
        body.setTypeface(Fonts.current(ctx));
        body.setPadding(dp(20), dp(16), dp(20), dp(20));
        body.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                save.removeCallbacksAndMessages(null);
                save.postDelayed(NotesPanel.this::persist, 400);
            }
            public void afterTextChanged(Editable s) {}
        });
        editor.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        sketchSlot = new FrameLayout(ctx);
        sketchSlot.setVisibility(View.GONE);
        editor.addView(sketchSlot, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        if (Skin.cur().stage) addSearchBox();

        root.addView(editor, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /** Stage: a search box above the cards. */
    private void addSearchBox() {
        NotesSection.query = "";
        search = new EditText(ctx);
        search.setHint("Search notes");
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTypeface(StageUi.font(ctx, 500));
        search.setTextColor(StagePalette.DARK.ink);
        search.setHintTextColor(StagePalette.DARK.dim);
        search.setBackground(StageUi.glass(ctx, 0x24FFFFFF, 0x38FFFFFF, 14));
        search.setPadding(dp(14), dp(10), dp(14), dp(10));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                NotesSection.query = s.toString();
                list.refresh();
            }
            public void afterTextChanged(Editable s) {}
        });
        NotesSection.scope = "all";
        scopeChip = StageViews.text(ctx, "All ▾", 12.5f, StagePalette.DARK.ink, 700);
        scopeChip.setGravity(Gravity.CENTER);
        scopeChip.setPadding(dp(12), dp(8), dp(12), dp(8));
        scopeChip.setBackground(StageUi.glass(ctx, 0x24FFFFFF, 0x38FFFFFF, 14));
        scopeChip.setOnClickListener(v -> {
            android.widget.PopupMenu pop = new android.widget.PopupMenu(ctx, scopeChip);
            pop.getMenu().add(0, 0, 0, "All");
            pop.getMenu().add(0, 1, 1, "Pinned");
            pop.getMenu().add(0, 2, 2, "Sketches");
            pop.setOnMenuItemClickListener(item -> {
                String[] ids = {"all", "pinned", "sketches"};
                String[] names = {"All ▾", "Pinned ▾", "Sketches ▾"};
                NotesSection.scope = ids[item.getItemId()];
                scopeChip.setText(names[item.getItemId()]);
                list.refresh();
                return true;
            });
            pop.show();
        });
        LinearLayout searchLine = new LinearLayout(ctx);
        searchLine.setGravity(Gravity.CENTER_VERTICAL);
        searchLine.addView(search, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipLp.leftMargin = dp(8);
        searchLine.addView(scopeChip, chipLp);
        LinearLayout col = (LinearLayout) list.getParent();
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(dp(10), dp(8), dp(10), dp(2));
        col.addView(searchLine, 1, p);
    }

    @Override
    public void useLightWindow() {
        if (search != null) {
            scopeChip.setTextColor(StagePalette.LIGHT.ink);
            scopeChip.setBackground(StageUi.glass(ctx, 0xFFFFFFFF, 0x24283250, 14));
            search.setTextColor(StagePalette.LIGHT.ink);
            search.setHintTextColor(StagePalette.LIGHT.dim);
            search.setBackground(StageUi.glass(ctx, 0xFFFFFFFF, 0x24283250, 14));
        }
        editor.setBackgroundColor(0xFFF1F2F8);
        TextView back = (TextView) editor.getChildAt(0);
        back.setTextColor(StagePalette.LIGHT.dim);
        if (back.getCompoundDrawables()[0] instanceof StageIcon) {
            ((StageIcon) back.getCompoundDrawables()[0]).setColor(StagePalette.LIGHT.dim);
        }
        editor.getChildAt(1).setBackgroundColor(StagePalette.LIGHT.hair);
        body.setTextColor(StagePalette.LIGHT.ink);
    }

    @Override
    public void onShow() {
        if (editingId != null) return; // stay in the editor
        super.onShow();
    }

    @Override public void onLeave() { persist(); super.onLeave(); }
    @Override public void onClose() { persist(); super.onClose(); }

    private void openInline(String id) {
        editingId = id;
        Note n = Note.findById(Config.getNotes(ctx), id);
        sketchSlot.removeAllViews();
        sketch = null;
        if (n != null && n.isSketch()) {
            body.setVisibility(View.GONE);
            sketchSlot.setVisibility(View.VISIBLE);
            sketch = new SketchEditor(ctx, n.sketch, () -> {
                save.removeCallbacksAndMessages(null);
                save.postDelayed(NotesPanel.this::persist, 400);
            });
            sketchSlot.addView(sketch, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            editor.setVisibility(View.VISIBLE);
            editor.bringToFront();
            return;
        }
        body.setVisibility(View.VISIBLE);
        sketchSlot.setVisibility(View.GONE);
        body.setText(n != null ? n.text : "");
        editor.setVisibility(View.VISIBLE);
        editor.bringToFront();
        body.requestFocus();
    }

    private void closeInline() {
        persist();
        editingId = null;
        editor.setVisibility(View.GONE);
        list.refresh();
    }

    private void persist() {
        if (editingId == null) return;
        List<Note> all = Config.getNotes(ctx);
        Note n = Note.findById(all, editingId);
        if (n == null) return;
        String before = n.isSketch() ? n.sketch : n.text;
        if (n.isSketch() && sketch != null) n.sketch = sketch.json();
        else if (!n.isSketch()) n.text = body.getText().toString();
        if (!java.util.Objects.equals(before, n.isSketch() ? n.sketch : n.text)) n.updatedAt = System.currentTimeMillis();
        Config.setNotes(ctx, all);
    }

    private int dp(float v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }
}
