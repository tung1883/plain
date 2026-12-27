package com.plainphone.app;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The cards that float over the Stage home: the computer list under the menu bar, and the bottom
 * cards that ask which computer or what to do with a window. One at a time.
 */
final class StagePopups {

    private static final int TILE_COLUMNS = 4;

    private final FrameLayout host;
    private FrameLayout open;

    /** Told whenever a card opens or closes. */
    private Runnable changed = () -> {};

    StagePopups(FrameLayout host) {
        this.host = host;
    }

    void onChange(Runnable changed) {
        this.changed = changed;
    }

    boolean isOpen() {
        return open != null;
    }

    /** @return true when there was something to close. */
    boolean dismiss() {
        if (open == null) return false;
        host.removeView(open);
        open = null;
        changed.run();
        return true;
    }

    /** A card sitting above the dock, with a heading. */
    Card bottom(String heading, String aside) {
        Context c = host.getContext();
        Card card = new Card(c);
        card.heading(heading, aside);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP, Gravity.BOTTOM);
        p.leftMargin = p.rightMargin = dp(11);
        p.bottomMargin = dp(86);
        p.topMargin = dp(44);
        show(card, p, 0x80080C1C);
        return card;
    }

    /** A card in the middle of the screen, led by a picture and a name: the menu of one thing. */
    Card center(View face, CharSequence name) {
        Context c = host.getContext();
        Card card = new Card(c);
        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(9), dp(7), dp(9), dp(9));
        if (face != null) head.addView(face, new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView title = StageViews.line(c, name, 15, card.ink, 700);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f);
        if (face != null) tp.leftMargin = dp(11);
        head.addView(title, tp);
        card.rows.addView(head);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(260), StageViews.WRAP, Gravity.CENTER);
        p.topMargin = p.bottomMargin = dp(16);
        show(card, p, 0x9E080C1C);
        return card;
    }

    /** A card in the middle of the screen with a heading and an x, no wider than {@code maxWidthDp}. */
    Card middle(String heading, int maxWidthDp) {
        Context c = host.getContext();
        Card card = new Card(c);
        LinearLayout line = card.heading(heading, null);
        line.setPadding(dp(9), 0, 0, 0);
        line.addView(StageViews.iconButton(c, StageIcon.CLOSE, Tone.text(0xB3FFFFFF), 14, "Close", this::dismiss),
                new LinearLayout.LayoutParams(dp(42), dp(42)));
        int across = host.getWidth() > 0 ? host.getWidth() : c.getResources().getDisplayMetrics().widthPixels;
        int room = across - host.getPaddingLeft() - host.getPaddingRight() - 2 * dp(11);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Math.min(room, dp(maxWidthDp)), StageViews.WRAP, Gravity.CENTER);
        p.topMargin = p.bottomMargin = dp(8);
        show(card, p, 0x80080C1C);
        return card;
    }

    /** A card dropping from the menu bar. */
    Card drop(String heading, int topPx) {
        Context c = host.getContext();
        Card card = new Card(c);
        card.heading(heading, null);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP, Gravity.TOP);
        p.leftMargin = p.rightMargin = dp(10);
        p.topMargin = topPx;
        p.bottomMargin = dp(16);
        show(card, p, 0x590A0E1E);
        return card;
    }

    private void show(Card card, FrameLayout.LayoutParams p, int dim) {
        dismiss();
        Context c = host.getContext();
        FrameLayout layer = new FrameLayout(c);
        layer.setBackgroundColor(Tone.scrim(dim));
        layer.setOnClickListener(v -> dismiss());
        ScrollView scroll = new ScrollView(c);
        scroll.setBackground(card.background());
        scroll.setClipToOutline(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(card.rows);
        card.rows.setClickable(true);   // taps between rows must not fall through to the scrim
        layer.addView(scroll, p);
        host.addView(layer, new FrameLayout.LayoutParams(StageViews.MATCH, StageViews.MATCH));
        open = layer;
        changed.run();
        layer.setAlpha(0f);
        layer.animate().alpha(1f).setDuration(140).start();
    }

    /** The rows of an open card. Tapping a row closes the card and then runs its action. */
    final class Card {
        final LinearLayout rows;
        /** Where new rows go: the card itself, or a part of it that can be rebuilt. */
        private LinearLayout dest;
        private final boolean light = Skin.cur().light;
        private final int ink;
        private final int dim;

        private Card(Context c) {
            this.ink = Skin.cur().ink;
            this.dim = Skin.cur().dim;
            rows = new LinearLayout(c);
            rows.setOrientation(LinearLayout.VERTICAL);
            rows.setPadding(dp(9), dp(9), dp(9), dp(9));
            dest = rows;
        }

        /** A part of the card that can be emptied and filled again; later rows go into it. */
        LinearLayout section() {
            LinearLayout part = new LinearLayout(host.getContext());
            part.setOrientation(LinearLayout.VERTICAL);
            rows.addView(part);
            dest = part;
            return part;
        }

        /** A search box under the heading; {@code onQuery} runs on every change. */
        void searchBox(String hint, java.util.function.Consumer<String> onQuery) {
            Context c = host.getContext();
            android.widget.EditText box = new android.widget.EditText(c);
            box.setHint(hint);
            box.setSingleLine(true);
            box.setTextSize(14.5f);
            box.setTypeface(StageUi.font(c, 500));
            box.setTextColor(ink);
            box.setHintTextColor(dim);
            box.setBackground(StageUi.glass(c, light ? 0x0F000000 : 0x24FFFFFF, light ? 0x1F000000 : 0x38FFFFFF, 14));
            box.setPadding(dp(14), dp(10), dp(14), dp(10));
            box.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int n) {}
                public void onTextChanged(CharSequence s, int a, int b, int n) { onQuery.accept(s.toString().trim()); }
                public void afterTextChanged(android.text.Editable s) {}
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP);
            lp.setMargins(dp(4), 0, dp(4), dp(6));
            rows.addView(box, lp);
        }

        private Drawable background() {
            return StageUi.popup(host.getContext(), 22);
        }

        private LinearLayout heading(String heading, String aside) {
            Context c = host.getContext();
            LinearLayout line = new LinearLayout(c);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(dp(9), dp(6), dp(9), dp(8));
            line.addView(StageViews.line(c, heading, 12.5f, dim, 700),
                    new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f));
            if (aside != null) line.addView(StageViews.line(c, aside, 11, dim, 500));
            rows.addView(line);
            return line;
        }

        /** A computer: tile, name, address, state. */
        void computer(String name, String detail, String state, boolean connected, int[] colours, Runnable click) {
            Context c = host.getContext();
            LinearLayout row = row(click);
            row.addView(StageViews.tile(c, colours[0], colours[1], StageIcon.SERVER, 38));
            LinearLayout words = words(name, detail, ink);
            row.addView(words, wordsParams());
            row.addView(StageViews.dot(c, connected ? StageViews.LIVE : StageViews.OFFLINE, 8),
                    new LinearLayout.LayoutParams(dp(8), dp(8)));
            if (state != null) {
                TextView s = StageViews.line(c, state, 11, dim, 500);
                s.setTypeface(StageUi.mono(c, 500));
                s.setPadding(dp(6), 0, 0, 0);
                row.addView(s);
            }
            dest.addView(row);
        }

        /** A plain action with an icon. */
        void action(String icon, String label, String detail, boolean destructive, Runnable click) {
            Context c = host.getContext();
            LinearLayout row = row(click);
            int colour = destructive ? (light ? 0xFFB9283A : 0xFFFF8A8A) : ink;
            row.addView(StageViews.icon(c, icon, colour, 2.1f, 18), new LinearLayout.LayoutParams(dp(18), dp(18)));
            row.addView(words(label, detail, colour), wordsParams());
            dest.addView(row);
        }

        /** A row led by a window kind's tile. */
        void window(StageKind kind, String detail, Runnable click) {
            Context c = host.getContext();
            LinearLayout row = row(click);
            row.addView(StageViews.tile(c, kind.top, kind.bottom, kind.icon, 32));
            row.addView(words(kind.label, detail, ink), wordsParams());
            dest.addView(row);
        }

        /** A small caption over a group of rows or tiles. */
        void label(String text) {
            TextView t = StageViews.line(host.getContext(), text, 11.5f, dim, 800);
            t.setPadding(dp(9), dp(10), dp(9), dp(4));
            dest.addView(t);
        }

        /** Windows as a grid of tiles with their names under them, in equal columns that fill the card. */
        void tiles(java.util.List<StageKind> kinds, java.util.function.Consumer<StageKind> click) {
            Context c = host.getContext();
            LinearLayout row = null;
            for (int i = 0; i < kinds.size(); i++) {
                StageKind k = kinds.get(i);
                if (i % TILE_COLUMNS == 0) {
                    row = new LinearLayout(c);
                    LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP);
                    if (i > 0) rp.topMargin = dp(6);
                    dest.addView(row, rp);
                }
                LinearLayout cell = new LinearLayout(c);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setPadding(dp(4), dp(6), dp(4), dp(6));
                cell.setBackground(StageViews.pressable(c, 0, 0, 13));
                cell.addView(StageViews.tile(c, k.top, k.bottom, k.icon, 46), new LinearLayout.LayoutParams(dp(46), dp(46)));
                TextView name = StageViews.line(c, k.label, 11, ink, 600);
                name.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(StageViews.MATCH, StageViews.WRAP);
                np.topMargin = dp(5);
                cell.addView(name, np);
                cell.setOnClickListener(v -> { dismiss(); click.accept(k); });
                row.addView(cell, new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f));
            }
            // Empty cells keep a short last row in line with the columns above it.
            for (int i = kinds.size(); row != null && i % TILE_COLUMNS != 0; i++) {
                row.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
            }
        }

        void divider() {
            View line = new View(host.getContext());
            line.setBackgroundColor(light ? 0x1F000000 : 0x24FFFFFF);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(StageViews.MATCH, 1);
            p.setMargins(dp(7), dp(7), dp(7), dp(7));
            dest.addView(line, p);
        }

        private LinearLayout row(Runnable click) {
            Context c = host.getContext();
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(46));
            row.setPadding(dp(9), dp(6), dp(9), dp(6));
            row.setBackground(StageViews.pressable(c, 0, 0, 13));
            row.setOnClickListener(v -> {
                dismiss();
                click.run();
            });
            return row;
        }

        private LinearLayout words(String label, String detail, int colour) {
            Context c = host.getContext();
            LinearLayout words = new LinearLayout(c);
            words.setOrientation(LinearLayout.VERTICAL);
            words.addView(StageViews.line(c, label, 15, colour, 700));
            if (detail != null) {
                TextView d = StageViews.line(c, detail, 11.5f, dim, 500);
                d.setPadding(0, dp(3), 0, 0);
                words.addView(d);
            }
            return words;
        }

        private LinearLayout.LayoutParams wordsParams() {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, StageViews.WRAP, 1f);
            p.leftMargin = p.rightMargin = dp(11);
            return p;
        }
    }

    private int dp(float v) {
        return StageViews.dp(host.getContext(), v);
    }
}
