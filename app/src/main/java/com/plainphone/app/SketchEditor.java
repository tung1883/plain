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
    private static final String[] TOOLS = {SketchView.HAND, SketchView.SELECT, SketchView.PEN, SketchView.RECT,
            SketchView.ELLIPSE, SketchView.ARROW, SketchView.TEXT, SketchView.ERASER};
    private static final String[] ICONS = {StageIcon.HAND, StageIcon.CURSOR, StageIcon.PENCIL, StageIcon.RECT,
            StageIcon.ELLIPSE, StageIcon.ARROW_DIAG, StageIcon.TYPE, StageIcon.ERASER};

    private final SketchView canvas;
    private final LinearLayout bar;
    private final Runnable onChanged;
    private boolean minimal;

    private final String title;
    private final Runnable onBack;
    private final LinearLayout header;
    private final FrameLayout overlay;
    /** The zoom, shown once the canvas was moved; a tap brings the whole drawing back. */
    private final TextView zoom;

    SketchEditor(Context ctx, String title, String json, Runnable onChanged, Runnable onBack) {
        super(ctx);
        this.onChanged = onChanged;
        this.title = title;
        this.onBack = onBack;
        setOrientation(VERTICAL);
        canvas = new SketchView(ctx);
        canvas.load(json);
        canvas.setListener(new SketchView.Listener() {
            @Override public void onChanged() { SketchEditor.this.onChanged.run(); rebuild(); }
            @Override public void onTextRequest(float x, float y) {
                if (!(ctx instanceof Activity)) return;
                UiKit.textPrompt((Activity) ctx, "Text", "", "Add", words -> canvas.addText(x, y, words));
            }
            @Override public void onViewMoved() { showZoom(); }
        });
        header = new LinearLayout(ctx);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(Tone.pale(0xFFF1F2F8));
        addView(header, new LayoutParams(-1, -2));
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-1, -1);
        FrameLayout holder = new FrameLayout(ctx);
        holder.addView(canvas, cp);
        overlay = new FrameLayout(ctx);
        holder.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        zoom = StageViews.text(ctx, "", 12.5f, Tone.pale(0xFF1B2030), 700);
        zoom.setGravity(Gravity.CENTER);
        zoom.setPadding(dp(12), 0, dp(12), 0);
        zoom.setBackground(StageViews.pressable(ctx, Tone.pale(0xF2FFFFFF), Tone.pale(0x24283250), 17));
        zoom.setContentDescription("Show the whole drawing");
        zoom.setOnClickListener(v -> canvas.showAll());
        zoom.setVisibility(GONE);
        FrameLayout.LayoutParams zp = new FrameLayout.LayoutParams(-2, dp(34), Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        zp.topMargin = dp(9);
        holder.addView(zoom, zp);
        addView(holder, new LayoutParams(-1, 0, 1f));
        bar = new LinearLayout(ctx);
        bar.setOrientation(VERTICAL);
        bar.setGravity(Gravity.CENTER_HORIZONTAL);
        addView(bar, new LayoutParams(-1, -2));
        rebuild();
    }

    String json() { return canvas.toJson(); }

    private FrameLayout round(String icon, String label, Runnable run, boolean enabled) {
        Context c = getContext();
        FrameLayout b = StageViews.iconButton(c, icon, enabled ? Tone.pale(0xFF1B2030) : Tone.pale(0x55283250), 17, label, () -> { if (enabled) run.run(); });
        b.setBackground(StageUi.glass(c, Tone.pale(0xF2FFFFFF), Tone.pale(0x24283250), 17));
        b.setElevation(StageViews.dp(c, 3));
        return b;
    }

    /** Draws the sketch into a picture and sends it. */
    private void share() {
        Context c = getContext();
        if (!(c instanceof android.app.Activity)) return;
        try {
            android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(1080, 1480, android.graphics.Bitmap.Config.ARGB_8888);
            SketchView.drawThumb(new android.graphics.Canvas(bmp), canvas.toJson(), new android.graphics.RectF(0, 0, 1080, 1480));
            java.io.File f = new java.io.File(c.getCacheDir(), "sketch-" + System.currentTimeMillis() + ".png");
            try (java.io.OutputStream os = new java.io.FileOutputStream(f)) {
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, os);
            }
            Sharing.sendFiles((android.app.Activity) c, java.util.Collections.singletonList(
                    PlainFileProvider.uriFor(c.getPackageName() + ".files", f)), "image/png", "Send sketch");
        } catch (Exception ignored) { }
    }

    private void buildTop() {
        Context c = getContext();
        header.removeAllViews();
        overlay.removeAllViews();
        if (!minimal) {
            header.setVisibility(VISIBLE);
            header.setPadding(StageViews.dp(c, 6), StageViews.dp(c, 6), StageViews.dp(c, 8), StageViews.dp(c, 4));
            header.addView(StageViews.iconButton(c, StageIcon.BACK, Tone.pale(0xFF1B2030), 20, "Back", onBack),
                    new LayoutParams(StageViews.dp(c, 44), StageViews.dp(c, 44)));
            header.addView(StageViews.line(c, title, 15, Tone.pale(0xFF1B2030), 700), new LayoutParams(0, -2, 1f));
            for (Object[] a : new Object[][]{{StageIcon.UNDO, "Undo", canvas.canUndo()}, {StageIcon.REDO, "Redo", canvas.canRedo()}}) {
                final boolean undo = a[1].equals("Undo");
                FrameLayout b = StageViews.iconButton(c, (String) a[0], (boolean) a[2] ? Tone.pale(0xFF1B2030) : Tone.pale(0x55283250), 17, (String) a[1],
                        () -> { if (undo) canvas.undo(); else canvas.redo(); });
                header.addView(b, new LayoutParams(StageViews.dp(c, 38), StageViews.dp(c, 38)));
            }
            header.addView(StageViews.iconButton(c, StageIcon.LAYOUT_SINGLE, Tone.pale(0xFF1B2030), 17, "Minimal view", () -> { minimal = true; rebuild(); }),
                    new LayoutParams(StageViews.dp(c, 38), StageViews.dp(c, 38)));
            header.addView(StageViews.iconButton(c, StageIcon.SHARE, Tone.pale(0xFF1B2030), 17, "Share", this::share),
                    new LayoutParams(StageViews.dp(c, 38), StageViews.dp(c, 38)));
        } else {
            header.setVisibility(GONE);
            FrameLayout.LayoutParams back = new FrameLayout.LayoutParams(StageViews.dp(c, 36), StageViews.dp(c, 36), Gravity.START | Gravity.TOP);
            back.setMargins(StageViews.dp(c, 8), StageViews.dp(c, 8), 0, 0);
            overlay.addView(round(StageIcon.BACK, "Back", onBack, true), back);
            LinearLayout right = new LinearLayout(c);
            right.addView(round(StageIcon.UNDO, "Undo", canvas::undo, canvas.canUndo()), new LayoutParams(StageViews.dp(c, 36), StageViews.dp(c, 36)));
            LayoutParams mp = new LayoutParams(StageViews.dp(c, 36), StageViews.dp(c, 36));
            mp.leftMargin = StageViews.dp(c, 6);
            right.addView(round(StageIcon.MORE, "Full toolbar", () -> { minimal = false; rebuild(); }, true), mp);
            FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.TOP);
            rp.setMargins(0, StageViews.dp(c, 8), StageViews.dp(c, 8), 0);
            overlay.addView(right, rp);
        }
    }

    private void showZoom() {
        zoom.setVisibility(canvas.viewAtStart() ? GONE : VISIBLE);
        zoom.setText(canvas.zoomPercent() + "%  ·  Show all");
    }

    private int dp(float v) { return StageViews.dp(getContext(), v); }

    private void rebuild() {
        Context c = getContext();
        buildTop();
        bar.removeAllViews();
        bar.setVisibility(minimal ? GONE : VISIBLE);
        bar.setPadding(dp(8), dp(8), dp(8), dp(10));
        bar.setBackgroundColor(Tone.pale(0xFFF1F2F8));

        LinearLayout tools = new LinearLayout(c);
        tools.setGravity(Gravity.CENTER);
        tools.setBackground(StageUi.glass(c, Tone.pale(0xFFFFFFFF), Tone.pale(0x24283250), 16));
        tools.setPadding(dp(4), dp(4), dp(4), dp(4));
        for (int i = 0; i < TOOLS.length; i++) {
            final String tool = TOOLS[i];
            boolean on = tool.equals(canvas.tool());
            FrameLayout b = StageViews.iconButton(c, ICONS[i], on ? 0xFFFFFFFF : Tone.pale(0xFF1B2030), 18, tool, () -> {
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
            g.setStroke(dp(2), Tone.pale(0xFFFFFFFF));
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
            FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
            tl.bottomMargin = StageViews.dp(c, 14);
            tools.setElevation(StageViews.dp(c, 4));
            overlay.addView(tools, tl);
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
            g.setStroke(dp(ink == canvas.color() ? 3 : 1), ink == canvas.color() ? StageUi.VIOLET : Tone.pale(0x40000000));
            sw.setBackground(g);
            sw.setOnClickListener(v -> { canvas.setColor(ink); rebuild(); });
            LayoutParams sp = new LayoutParams(dp(24), dp(24));
            sp.rightMargin = dp(8);
            row.addView(sw, sp);
        }
        for (float w : new float[]{2, 4, 7}) {
            TextView t = StageViews.text(c, w == 2 ? "—" : w == 4 ? "━" : "▬", 13, Tone.pale(0xFF1B2030), 700);
            t.setGravity(Gravity.CENTER);
            t.setBackground(StageViews.pressable(c, canvas.width() == w ? Tone.pale(0x226D5EF5) : Tone.pale(0x0F000000), canvas.width() == w ? StageUi.VIOLET : Tone.pale(0x14000000), 9));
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
        addAction(row2, StageIcon.TRASH, canvas.hasSelection() ? "Delete selected" : "Clear all", true, () -> canvas.clearOrDelete());
        bar.addView(row2, r2);
    }

    private void addAction(LinearLayout row, String icon, String label, boolean enabled, Runnable run) {
        Context c = getContext();
        FrameLayout b = StageViews.iconButton(c, icon, enabled ? Tone.pale(0xFF1B2030) : Tone.pale(0x55283250), 17, label, () -> { if (enabled) run.run(); });
        b.setBackground(StageViews.pressable(c, Tone.pale(0x0F000000), Tone.pale(0x14000000), 10));
        LayoutParams p = new LayoutParams(dp(40), dp(34));
        p.leftMargin = dp(4);
        p.rightMargin = dp(4);
        row.addView(b, p);
    }
}
