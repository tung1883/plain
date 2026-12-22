package com.plainphone.app;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The editor of a sketch note: the canvas, and under it a pill of tools, colours and widths. The
 * "minimal" switch hides all but a single row of tools so the drawing gets the whole window.
 */
final class SketchEditor extends LinearLayout {

    private static final int[] INKS = {0xFF1E1E1E, 0xFFE03131, 0xFF1971C2, 0xFF2F9E44, 0xFFF08C00};
    private static final String[] TOOLS = {SketchView.SELECT, SketchView.PEN, SketchView.RECT,
            SketchView.ELLIPSE, SketchView.ARROW, SketchView.TEXT, SketchView.ERASER};
    private static final String[] ICONS = {StageIcon.CURSOR, StageIcon.PENCIL, StageIcon.RECT,
            StageIcon.ELLIPSE, StageIcon.ARROW_DIAG, StageIcon.TYPE, StageIcon.ERASER};

    private final SketchView canvas;
    private final LinearLayout bar;
    private final Runnable onChanged;
    private boolean minimal;

    SketchEditor(Context ctx, String json, Runnable onChanged) {
        super(ctx);
        this.onChanged = onChanged;
        setOrientation(VERTICAL);
        canvas = new SketchView(ctx);
        canvas.load(json);
        canvas.setListener(new SketchView.Listener() {
            @Override public void onChanged() { SketchEditor.this.onChanged.run(); rebuild(); }
            @Override public void onTextRequest(float x, float y) {
                if (!(ctx instanceof Activity)) return;
                UiKit.textPrompt((Activity) ctx, "Text", "", "Add", words -> canvas.addText(x, y, words));
            }
        });
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-1, -1);
        FrameLayout holder = new FrameLayout(ctx);
        holder.addView(canvas, cp);
        addView(holder, new LayoutParams(-1, 0, 1f));
        bar = new LinearLayout(ctx);
        bar.setOrientation(VERTICAL);
        bar.setGravity(Gravity.CENTER_HORIZONTAL);
        addView(bar, new LayoutParams(-1, -2));
        rebuild();
    }

    String json() { return canvas.toJson(); }

    private int dp(float v) { return StageViews.dp(getContext(), v); }

    private void rebuild() {
        Context c = getContext();
        bar.removeAllViews();
        bar.setPadding(dp(8), dp(8), dp(8), dp(10));
        bar.setBackgroundColor(0xFFF1F2F8);

        LinearLayout tools = new LinearLayout(c);
        tools.setGravity(Gravity.CENTER);
        tools.setBackground(StageUi.glass(c, 0xFFFFFFFF, 0x24283250, 16));
        tools.setPadding(dp(4), dp(4), dp(4), dp(4));
        for (int i = 0; i < TOOLS.length; i++) {
            final String tool = TOOLS[i];
            boolean on = tool.equals(canvas.tool());
            FrameLayout b = StageViews.iconButton(c, ICONS[i], on ? 0xFFFFFFFF : 0xFF1B2030, 18, tool, () -> {
                canvas.setTool(tool);
                rebuild();
            });
            if (on) b.setBackground(StageViews.pressable(c, StageUi.VIOLET, StageUi.VIOLET, 11));
            tools.addView(b, new LayoutParams(dp(38), dp(38)));
        }
        if (minimal) {
            View dot = new View(c);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(canvas.color());
            g.setStroke(dp(2), 0xFFFFFFFF);
            dot.setBackground(g);
            dot.setOnClickListener(v -> {
                int at = 0;
                for (int i = 0; i < INKS.length; i++) if (INKS[i] == canvas.color()) at = i;
                canvas.setColor(INKS[(at + 1) % INKS.length]);
                rebuild();
            });
            LayoutParams dp = new LayoutParams(dp(24), dp(24));
            dp.leftMargin = dp(8);
            dp.rightMargin = dp(8);
            tools.addView(dot, dp);
            FrameLayout full = StageViews.iconButton(c, StageIcon.MORE, 0xFF1B2030, 18, "Full toolbar", () -> {
                minimal = false;
                rebuild();
            });
            tools.addView(full, new LayoutParams(dp(34), dp(34)));
            bar.addView(tools);
            return;
        }
        bar.addView(tools);

        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LayoutParams rp = new LayoutParams(-2, -2);
        rp.topMargin = dp(8);
        for (int ink : INKS) {
            View sw = new View(c);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(ink);
            g.setStroke(dp(ink == canvas.color() ? 3 : 1), ink == canvas.color() ? StageUi.VIOLET : 0x40000000);
            sw.setBackground(g);
            sw.setOnClickListener(v -> { canvas.setColor(ink); rebuild(); });
            LayoutParams sp = new LayoutParams(dp(24), dp(24));
            sp.rightMargin = dp(8);
            row.addView(sw, sp);
        }
        for (float w : new float[]{2, 4, 7}) {
            TextView t = StageViews.text(c, w == 2 ? "—" : w == 4 ? "━" : "▬", 13, 0xFF1B2030, 700);
            t.setGravity(Gravity.CENTER);
            t.setBackground(StageViews.pressable(c, canvas.width() == w ? 0x226D5EF5 : 0x0F000000, canvas.width() == w ? StageUi.VIOLET : 0x14000000, 9));
            t.setOnClickListener(v -> { canvas.setWidth(w); rebuild(); });
            LayoutParams wp = new LayoutParams(dp(32), dp(28));
            wp.rightMargin = dp(4);
            row.addView(t, wp);
        }
        bar.addView(row, rp);

        LinearLayout row2 = new LinearLayout(c);
        row2.setGravity(Gravity.CENTER);
        LayoutParams r2 = new LayoutParams(-2, -2);
        r2.topMargin = dp(6);
        addAction(row2, StageIcon.UNDO, "Undo", canvas.canUndo(), () -> { canvas.undo(); });
        addAction(row2, StageIcon.REDO, "Redo", canvas.canRedo(), () -> { canvas.redo(); });
        addAction(row2, StageIcon.TRASH, canvas.hasSelection() ? "Delete selected" : "Clear all", true, () -> canvas.clearOrDelete());
        addAction(row2, StageIcon.LAYOUT_SINGLE, "Minimal view", true, () -> { minimal = true; rebuild(); });
        bar.addView(row2, r2);
    }

    private void addAction(LinearLayout row, String icon, String label, boolean enabled, Runnable run) {
        Context c = getContext();
        FrameLayout b = StageViews.iconButton(c, icon, enabled ? 0xFF1B2030 : 0x55283250, 17, label, () -> { if (enabled) run.run(); });
        b.setBackground(StageViews.pressable(c, 0x0F000000, 0x14000000, 10));
        LayoutParams p = new LayoutParams(dp(40), dp(34));
        p.leftMargin = dp(4);
        p.rightMargin = dp(4);
        row.addView(b, p);
    }
}
