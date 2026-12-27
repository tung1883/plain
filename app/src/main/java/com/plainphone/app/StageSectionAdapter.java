package com.plainphone.app;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * The Stage drawing of a section's rows (notes, to-dos, recordings and the rest). The sections
 * build the same {@link SearchResult} rows as for the Minimal list; here, plain actions become a
 * strip of pills and each kind of item gets its own layout.
 */
final class StageSectionAdapter extends BaseAdapter {

    /** Consecutive actions, drawn as one strip. */
    private static final class Actions {
        final List<SearchResult> rows = new ArrayList<>();
    }

    /** The to-do progress line. */
    private static final class Progress {
        int done;
        int total;
    }

    private final Context context;
    private final List<Object> source;
    private final List<Object> shown = new ArrayList<>();
    private StagePalette palette = StagePalette.cur();
    private SectionListView.OnLongPress longPress;
    /** Note cards per row: two in a narrow window, three in a wide one. */
    private int columns = 2;

    void setWidthPx(int px) {
        int wanted = px >= dp(560) ? 3 : 2;
        if (wanted != columns) { columns = wanted; notifyDataSetChanged(); }
    }

    void setLongPress(SectionListView.OnLongPress l) { longPress = l; }

    /** Notes, two to a row. */
    private static final class Cards {
        final List<SearchResult> rows = new ArrayList<>();
    }

    StageSectionAdapter(Context context, List<Object> source) {
        this.context = context;
        this.source = source;
    }

    void setPalette(StagePalette palette) {
        this.palette = palette;
        notifyDataSetChanged();
    }

    /** The result at a list position, or null for strips and headers (their pills handle taps). */
    SearchResult resultAt(int position) {
        Object row = position < shown.size() ? shown.get(position) : null;
        return row instanceof SearchResult ? (SearchResult) row : null;
    }

    private static boolean isAction(Object row) {
        if (!(row instanceof SearchResult)) return false;
        SearchResult r = (SearchResult) row;
        return r.payload == null && r.subtitle == null && !r.liveDot && !r.showCheck;
    }

    @Override
    public void notifyDataSetChanged() {
        shown.clear();
        Progress progress = new Progress();
        Actions strip = null;
        for (Object row : source) {
            if (isAction(row)) {
                if (strip == null) {
                    strip = new Actions();
                    shown.add(strip);
                }
                strip.rows.add((SearchResult) row);
                continue;
            }
            strip = null;
            if (row instanceof SearchResult && ((SearchResult) row).payload instanceof Note) {
                Object last = shown.isEmpty() ? null : shown.get(shown.size() - 1);
                if (last instanceof Cards && ((Cards) last).rows.size() < columns) ((Cards) last).rows.add((SearchResult) row);
                else { Cards c = new Cards(); c.rows.add((SearchResult) row); shown.add(c); }
                continue;
            }
            if (row instanceof SearchResult && ((SearchResult) row).payload instanceof Todos.Item) {
            }
            shown.add(row);
        }
        super.notifyDataSetChanged();
    }

    @Override public int getCount() { return shown.size(); }
    @Override public Object getItem(int position) { return shown.get(position); }
    @Override public long getItemId(int position) { return position; }
    @Override public boolean areAllItemsEnabled() { return true; }
    /** Rows are cheap and varied, so none are recycled. */
    @Override public int getItemViewType(int position) { return IGNORE_ITEM_VIEW_TYPE; }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        Object row = shown.get(position);
        if (row instanceof Actions) return actions((Actions) row);
        if (row instanceof Cards) return cards((Cards) row);
        if (row instanceof Progress) return progress((Progress) row);
        if (row instanceof SearchResultsAdapter.Header) return header((SearchResultsAdapter.Header) row);
        SearchResult r = (SearchResult) row;
        if (r.liveDot) return live(r);
        if (r.payload instanceof Todos.Item) return todo(r, (Todos.Item) r.payload);
        return item(r);
    }

    private View header(SearchResultsAdapter.Header header) {
        TextView t = StageViews.text(context, header.label != null ? header.label : header.kind.header,
                12, palette.dim, 700);
        t.setPadding(dp(14), dp(14), dp(14), dp(6));
        return t;
    }

    private View actions(Actions strip) {
        for (SearchResult r : strip.rows) {
            if (r.kind == SearchResult.Kind.RECORDING && r.title.equals("+ New recording")) return recorderHeader(strip);
            if (r.kind == SearchResult.Kind.NOTE && r.title.equals("+ New sketch")) return notesHeader(strip);
        }
        FlowLayout flow = new FlowLayout(context, dp(6), dp(6));
        flow.setPadding(dp(10), dp(8), dp(10), dp(6));
        for (SearchResult r : strip.rows) {
            String label = r.title.replace("▸", "").replace("▾", "").trim();
            boolean main = label.startsWith("+ New");
            if (label.startsWith("+ ")) label = label.substring(2);
            if (r.title.startsWith("▾")) label = label + "  ▴";
            else if (r.title.startsWith("▸")) label = label + "  ▾";
            TextView pill = StageViews.text(context, label, 12.5f, main ? 0xFFFFFFFF : palette.ink, 700);
            pill.setPadding(dp(13), dp(8), dp(13), dp(8));
            pill.setBackground(ripple(main ? StageUi.VIOLET : palette.soft, 15));
            pill.setOnClickListener(v -> r.activate());
            flow.addView(pill);
        }
        return flow;
    }

    /** Recorder: one wide "New recording" button and a ⋯ menu holding everything else. */
    private View recorderHeader(Actions strip) {
        LinearLayout line = new LinearLayout(context);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(dp(12), dp(10), dp(12), dp(6));
        SearchResult main = null;
        List<SearchResult> menu = new ArrayList<>();
        for (SearchResult r : strip.rows) {
            if (r.title.equals("+ New recording")) main = r;
            else menu.add(r);
        }
        final SearchResult start = main;
        TextView pill = StageViews.text(context, "●  New recording", 14, 0xFFFFFFFF, 700);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(14), dp(11), dp(14), dp(11));
        pill.setBackground(ripple(StageUi.VIOLET, 18));
        pill.setOnClickListener(v -> start.activate());
        line.addView(pill, new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f));
        FrameLayout more = StageViews.iconButton(context, StageIcon.MORE, palette.ink, 18, "More", () -> {});
        more.setBackground(ripple(palette.soft, 18));
        more.setOnClickListener(v -> {
            String[] names = new String[menu.size()];
            for (int i = 0; i < names.length; i++) {
                String t = menu.get(i).title;
                names[i] = t.startsWith("+ ") ? t.substring(2) : t;
            }
            StageMenu.show(more, names, i -> menu.get(i).activate());
        });
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(dp(40), dp(40));
        mp.leftMargin = dp(8);
        line.addView(more, mp);
        return line;
    }


    /** Notes: one "+ New" button (text note or sketch) and a ⋯ menu holding everything else. */
    private View notesHeader(Actions strip) {
        LinearLayout line = new LinearLayout(context);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(dp(12), dp(10), dp(12), dp(6));
        SearchResult text = null, sketch = null;
        List<SearchResult> menu = new ArrayList<>();
        for (SearchResult r : strip.rows) {
            if (r.title.equals("+ New note")) text = r;
            else if (r.title.equals("+ New sketch")) sketch = r;
            else menu.add(r);
        }
        final SearchResult asText = text, asSketch = sketch;
        TextView pill = StageViews.text(context, "+  New", 14, 0xFFFFFFFF, 700);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(14), dp(11), dp(14), dp(11));
        pill.setBackground(ripple(StageUi.VIOLET, 18));
        pill.setOnClickListener(v -> {
            StageMenu.show(pill, new String[]{"Text note", "Sketch"}, i -> (i == 0 ? asText : asSketch).activate());
        });
        line.addView(pill, new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f));
        FrameLayout more = StageViews.iconButton(context, StageIcon.MORE, palette.ink, 18, "More", () -> {});
        more.setBackground(ripple(palette.soft, 18));
        more.setOnClickListener(v -> {
            String[] names = new String[menu.size()];
            for (int i = 0; i < names.length; i++) {
                String t = menu.get(i).title;
                names[i] = t.startsWith("+ ") ? t.substring(2) : t;
            }
            StageMenu.show(more, names, i -> menu.get(i).activate());
        });
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(dp(40), dp(40));
        mp.leftMargin = dp(8);
        line.addView(more, mp);
        return line;
    }

    /** Two note cards side by side. */
    private View cards(Cards group) {
        LinearLayout line = new LinearLayout(context);
        line.setPadding(dp(10), dp(4), dp(10), dp(4));
        for (int i = 0; i < columns; i++) {
            if (i < group.rows.size()) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, StageViews.MATCH, 1f);
                lp.setMargins(dp(3), 0, dp(3), 0);
                line.addView(noteCard(group.rows.get(i)), lp);
            } else {
                line.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1f));
            }
        }
        return line;
    }

    private View noteCard(SearchResult r) {
        Note note = (Note) r.payload;
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(11), dp(12), dp(10));
        boolean on = r.showCheck && r.checked;
        GradientDrawable back = fill(on ? 0x226D5EF5 : palette.box, 14);
        back.setStroke(dp(2), on ? StageUi.VIOLET : note.pinned ? 0x806D5EF5 : palette.edge);
        card.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x336D5EF5), back, fill(0xFFFFFFFF, 14)));
        card.setMinimumHeight(dp(96));
        LinearLayout head = new LinearLayout(context);
        head.setGravity(Gravity.TOP);
        TextView title = StageViews.text(context, r.title, 13.5f, palette.ink, 700);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(title, new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f));
        if (r.showCheck) {
            TextView mark = new TextView(context);
            UiKit.mark(mark, r.checked);
            head.addView(mark, new LinearLayout.LayoutParams(dp(20), dp(20)));
        } else if (note.pinned) {
            head.addView(StageViews.icon(context, StageIcon.PIN, StageUi.VIOLET, 2f, 14), new LinearLayout.LayoutParams(dp(14), dp(14)));
        }
        card.addView(head);
        if (note.isSketch() && !r.showCheck || note.isSketch()) {
            card.addView(new SketchThumb(context, note.sketch), thumbParams());
        } else if (r.subtitle != null && !r.subtitle.isEmpty()) {
            TextView sub = StageViews.text(context, r.subtitle, 11.5f, palette.dim, 500);
            sub.setMaxLines(3);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sub.setPadding(0, dp(5), 0, 0);
            card.addView(sub, new LinearLayout.LayoutParams(StageViews.MATCH, 0, 1f));
        }
        CharSequence when = android.text.format.DateUtils.getRelativeTimeSpanString(note.updatedAt,
                System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS,
                android.text.format.DateUtils.FORMAT_ABBREV_RELATIVE);
        TextView age = StageViews.text(context, when, 10.5f, palette.dim, 600);
        age.setPadding(0, dp(6), 0, 0);
        card.addView(age);
        card.setOnClickListener(v -> r.activate());
        card.setOnLongClickListener(v -> longPress != null && longPress.onLongPress(r));
        return card;
    }

    private LinearLayout.LayoutParams thumbParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(StageViews.MATCH, 0, 1f);
        p.topMargin = dp(6);
        return p;
    }

    /** A sketch note's drawing, scaled to fit its card. */
    private static final class SketchThumb extends View {
        private final String json;
        SketchThumb(Context c, String json) { super(c); this.json = json; }
        @Override protected void onDraw(android.graphics.Canvas canvas) {
            android.graphics.RectF box = new android.graphics.RectF(0, 0, getWidth(), getHeight());
            SketchView.drawThumb(canvas, json, box);
        }
    }

    private View progress(Progress p) {
        LinearLayout line = new LinearLayout(context);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(dp(14), dp(8), dp(14), dp(8));
        line.addView(StageViews.text(context, String.valueOf(p.done), 28, palette.ink, 800));
        TextView of = StageViews.text(context, " of " + p.total, 12, palette.dim, 600);
        of.setPadding(0, dp(9), dp(12), 0);
        line.addView(of);
        LinearLayout bar = new LinearLayout(context);
        bar.setBackground(fill(palette.soft, 4));
        bar.setClipToOutline(true);
        View filled = new View(context);
        filled.setBackground(fill(StageViews.LIVE, 4));
        bar.addView(filled, new LinearLayout.LayoutParams(0, StageViews.MATCH, p.done));
        bar.addView(new View(context), new LinearLayout.LayoutParams(0, StageViews.MATCH, p.total - p.done));
        line.addView(bar, new LinearLayout.LayoutParams(0, dp(7), 1f));
        return line;
    }

    private View todo(SearchResult r, Todos.Item it) {
        LinearLayout row = row(r);
        row.addView(r.showCheck ? selectMark(r.checked) : ring(it.todo.done),
                new LinearLayout.LayoutParams(dp(20), dp(20)));
        String title = it.todo.displayText();
        List<String> tags = new ArrayList<>();
        for (String project : it.todo.projects()) tags.add("+" + project);
        for (String where : it.todo.contexts()) tags.add("@" + where);
        for (String tag : tags) title = title.replace(tag, "").trim().replaceAll("\\s{2,}", " ");
        if (it.todo.priority != 0 && !it.todo.done) {
            int colour = it.todo.priority == 'A' ? 0xFFE0445A : it.todo.priority == 'B' ? 0xFFE08A12 : 0xFF3D6FE0;
            TextView badge = StageViews.text(context, String.valueOf(it.todo.priority), 10.5f, palette.light ? Tone.readable(colour, Tone.LIGHT_GROUND) : colour, 800);
            badge.setPadding(dp(6), dp(3), dp(6), dp(3));
            badge.setBackground(fill(colour & 0x00FFFFFF | 0x24000000, 6));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(StageViews.WRAP, StageViews.WRAP);
            bp.leftMargin = dp(10);
            row.addView(badge, bp);
        }
        TextView text = StageViews.text(context, title, 14.5f, it.todo.done ? palette.dim : palette.ink, 600);
        text.setMaxLines(3);
        if (r.strike) text.setPaintFlags(text.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        String due = it.todo.dueDate();
        LinearLayout words = new LinearLayout(context);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(text);
        if (due != null) {
            TextView d = StageViews.text(context, "due " + due, 11.5f, palette.dim, 500);
            d.setPadding(0, dp(3), 0, 0);
            words.addView(d);
        }
        row.addView(words, grow(9));
        int shownTags = 0;
        for (String tag : tags) {
            if (shownTags++ == 2) break;
            boolean project = tag.startsWith("+");
            int colour = project ? (palette.light ? 0xFF4B3DCA : 0xFFC9C2FF)
                    : (palette.light ? 0xFF944A00 : StageViews.WARN);
            TextView chip = StageViews.line(context, tag, 10.5f, colour, 700);
            chip.setPadding(dp(8), dp(4), dp(8), dp(4));
            chip.setMaxWidth(dp(90));
            chip.setBackground(fill(colour & 0x00FFFFFF | 0x1F000000, 9));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(StageViews.WRAP, StageViews.WRAP);
            cp.leftMargin = dp(5);
            row.addView(chip, cp);
        }
        return divided(row);
    }

    private View item(SearchResult r) {
        LinearLayout row = row(r);
        if (r.showCheck) {
            row.addView(selectMark(r.checked), new LinearLayout.LayoutParams(dp(20), dp(20)));
        } else if (r.payload instanceof Recording) {
            // The mic tile selects the row; the round play button on the right plays it.
            FrameLayout mic = StageViews.tile(context, 0xFFFF6B6B, 0xFFD83A4A, StageIcon.MIC, 34);
            mic.setOnClickListener(v -> { if (longPress != null) longPress.onLongPress(r); });
            mic.setFocusable(false);
            row.addView(mic, new LinearLayout.LayoutParams(dp(34), dp(34)));
        }
        LinearLayout words = new LinearLayout(context);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(StageViews.line(context, r.title, 14.5f, r.strike ? palette.dim : palette.ink, 700));
        if (r.subtitle != null && !r.subtitle.isEmpty()) {
            TextView sub = StageViews.text(context, r.subtitle, 12, palette.dim, 500);
            sub.setMaxLines(r.subtitle.indexOf('\n') >= 0 ? 3 : 1);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sub.setPadding(0, dp(4), 0, 0);
            words.addView(sub);
        }
        row.addView(words, grow(r.showCheck || r.payload instanceof Recording ? 11 : 0));
        if (r.payload instanceof Recording && !r.showCheck) {
            TextView play = StageViews.text(context, "▶", 12, 0xFFFFFFFF, 700);
            play.setGravity(Gravity.CENTER);
            play.setBackground(fill(StageUi.VIOLET, 16));
            play.setOnClickListener(v -> r.activate());
            play.setFocusable(false);
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(dp(32), dp(32));
            pp.leftMargin = dp(8);
            row.addView(play, pp);
        }
        if (r.payload instanceof Note) {
            CharSequence when = android.text.format.DateUtils.getRelativeTimeSpanString(((Note) r.payload).updatedAt,
                    System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS,
                    android.text.format.DateUtils.FORMAT_ABBREV_RELATIVE);
            TextView age = StageViews.line(context, when, 10.5f, palette.dim, 600);
            age.setTypeface(StageUi.mono(context, 500));
            LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(StageViews.WRAP, StageViews.WRAP);
            ap.leftMargin = dp(8);
            row.addView(age, ap);
        }
        addButtons(row, r);
        return divided(row);
    }

    /** The recording or playback in progress, with its controls. */
    private View live(SearchResult r) {
        LinearLayout row = row(r);
        row.addView(StageViews.dot(context, 0xFFFF4D4F, 10), new LinearLayout.LayoutParams(dp(10), dp(10)));
        LinearLayout words = new LinearLayout(context);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(StageViews.line(context, r.title, 14.5f, palette.ink, 700));
        TextView time = StageViews.line(context, r.subtitle == null ? "" : r.subtitle, 18, palette.ink, 700);
        time.setTypeface(StageUi.mono(context, 700));
        time.setPadding(0, dp(4), 0, 0);
        words.addView(time);
        row.addView(words, grow(11));
        addButtons(row, r);
        LinearLayout wrap = new LinearLayout(context);
        wrap.setPadding(dp(8), dp(4), dp(8), dp(4));
        row.setBackground(ripple(0x24FF4D4F, 13));
        wrap.addView(row, new LinearLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP));
        return wrap;
    }

    private void addButtons(LinearLayout row, SearchResult r) {
        if (r.actionLabel != null) row.addView(button(r.actionLabel, r::runAction), buttonParams());
        if (r.actionLabel2 != null) row.addView(button(r.actionLabel2, r::runAction2), buttonParams());
    }

    private View button(String label, Runnable run) {
        TextView b = StageViews.text(context, label, 13, "■".equals(label) ? Tone.text(0xFFE0445A) : palette.ink, 700);
        b.setGravity(Gravity.CENTER);
        b.setBackground(ripple(palette.soft, 17));
        b.setOnClickListener(v -> run.run());
        // A focusable child would take the row's own tap away from the list.
        b.setFocusable(false);
        return b;
    }

    private LinearLayout.LayoutParams buttonParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(34), dp(34));
        p.leftMargin = dp(6);
        return p;
    }

    private LinearLayout row(SearchResult r) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(46));
        row.setPadding(dp(14), dp(10), dp(12), dp(10));
        row.setBackground(ripple(r.showCheck && r.checked ? 0x336D5EF5 : 0, 0));
        // The list handles the tap; the background still has to show the press.
        row.setDuplicateParentStateEnabled(true);
        return row;
    }

    /** {@code row} under a hairline. */
    private View divided(LinearLayout row) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        View hair = new View(context);
        hair.setBackgroundColor(palette.hair);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(StageViews.MATCH, 1);
        hp.leftMargin = hp.rightMargin = dp(10);
        box.addView(hair, hp);
        row.setDuplicateParentStateEnabled(true);
        box.addView(row);
        return box;
    }

    private View ring(boolean done) {
        TextView v = StageViews.text(context, done ? "✓" : "", 12, 0xFFFFFFFF, 800);
        v.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        if (done) g.setColor(StageViews.LIVE);
        else g.setStroke(dp(1.6f), palette.dim);
        v.setBackground(g);
        return v;
    }

    private View selectMark(boolean on) {
        TextView v = new TextView(context);
        UiKit.mark(v, on);
        return v;
    }

    private LinearLayout.LayoutParams grow(int leftDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f);
        p.leftMargin = dp(leftDp);
        return p;
    }

    private GradientDrawable fill(int colour, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(colour);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private android.graphics.drawable.Drawable ripple(int colour, float radiusDp) {
        return new RippleDrawable(android.content.res.ColorStateList.valueOf(0x336D5EF5),
                fill(colour, radiusDp), fill(0xFFFFFFFF, radiusDp));
    }

    private int dp(float v) {
        return StageViews.dp(context, v);
    }
}
