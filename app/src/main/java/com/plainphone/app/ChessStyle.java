package com.plainphone.app;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

/**
 * The boxes and type of the chess screens in either home style. They are written in dark Minimal's
 * terms (black fills, thin grey outlines, white for the chosen one); in Stage those become frosted
 * cards and violet.
 */
final class ChessStyle {

    private ChessStyle() {}

    private static final float RADIUS = 12;

    static Typeface font(Context c) {
        return Skin.cur().stage ? StageUi.font(c, 600) : Fonts.current(c);
    }

    /** The page behind everything: plain, or clear so the wallpaper shows. */
    static int ground() {
        return Skin.cur().bg;
    }

    /** Text on the chosen box. */
    static int onAccent() {
        return Skin.cur().onAccent;
    }

    /** Stage: lay the first, back, forward and last move buttons out as four equal pills. */
    static void transport(android.view.ViewGroup row) {
        if (!Skin.cur().stage) return;
        Context c = row.getContext();
        int side = UiKit.dp(c, 10);
        row.setPadding(side, UiKit.dp(c, 8), side, UiKit.dp(c, 8));
        for (int i = 0; i < row.getChildCount(); i++) {
            android.view.View button = row.getChildAt(i);   // a glyph, or an icon button
            button.setTranslationX(0);
            if (button instanceof android.widget.TextView) {
                android.widget.TextView glyph = (android.widget.TextView) button;
                glyph.setGravity(android.view.Gravity.CENTER);
                glyph.setTypeface(StageUi.mono(c, 700));
                glyph.setTextSize(15);
            }
            button.setBackground(StageViews.pressable(c, Skin.cur().card, Skin.cur().outline, 12));
            android.widget.LinearLayout.LayoutParams p =
                    (android.widget.LinearLayout.LayoutParams) button.getLayoutParams();
            p.leftMargin = p.rightMargin = UiKit.dp(c, 3);
            button.setLayoutParams(p);
        }
    }

    /** What stands before a pickable row's name. */
    static String mark(boolean picked) {
        if (Skin.cur().stage) return picked ? "◉  " : "○  ";
        return picked ? "[x] " : "[ ] ";
    }

    /** Stage: the rows of a chess list on one card, clear of the screen's edges. */
    static void listCard(android.widget.ListView list) {
        if (!Skin.cur().stage) return;
        list.setBackground(StageCards.listCard(list));
        list.setClipToOutline(true);
        list.post(() -> {   // once the page has given the list its place
            if (!(list.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams)) return;
            int side = UiKit.dp(list.getContext(), 12);
            ((android.view.ViewGroup.MarginLayoutParams) list.getLayoutParams()).setMargins(side, 0, side, side);
            list.requestLayout();
        });
    }

    static Drawable box(Context c, int fill, int stroke, float strokeWidth, float radius) {
        if (!Skin.cur().stage) return UiKit.rounded(c, Tone.fill(fill), Tone.fill(stroke), strokeWidth, radius);
        if (fill == Color.BLACK && stroke == Color.WHITE) {   // somewhere to type: a clearer edge
            return UiKit.rounded(c, Skin.cur().card, Tone.fill(0x80FFFFFF), 2f, RADIUS);
        }
        if (fill == Color.WHITE) return UiKit.rounded(c, StageUi.VIOLET, 0, 0f, RADIUS);
        return UiKit.rounded(c, fill == Color.BLACK || fill == Color.TRANSPARENT ? Skin.cur().card : Tone.fill(fill),
                Skin.cur().outline, 1f, RADIUS);
    }

    static Drawable press(Context c, int fill, int pressed, int stroke, float strokeWidth, float radius) {
        if (!Skin.cur().stage) return UiKit.pressable(c, Tone.fill(fill), Tone.fill(pressed), Tone.fill(stroke), strokeWidth, radius);
        if (fill == Color.TRANSPARENT) {   // a bare icon: only the press shows
            return UiKit.pressable(c, fill, Tone.fill(0x40FFFFFF), 0, 0f, radius);
        }
        return UiKit.pressable(c, fill == Color.WHITE ? StageUi.VIOLET : Skin.cur().card, StageUi.VIOLET,
                Skin.cur().outline, 1f, RADIUS);
    }
}
