package com.plainphone.app;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

/**
 * A small dropdown in Stage's own look (dark frosted card, white text, round corners) for the
 * ⋯ and "New" buttons, in place of Android's default popup menu.
 */
final class StageMenu {

    private StageMenu() {}

    /** Puts {@code win} under {@code anchor}, its right edge on the anchor's and never past the screen. */
    private static void place(PopupWindow win, View content, View anchor) {
        Context c = anchor.getContext();
        View root = anchor.getRootView();
        content.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int screen = root.getWidth() > 0 ? root.getWidth() : c.getResources().getDisplayMetrics().widthPixels;
        int w = Math.min(content.getMeasuredWidth(), screen - StageViews.dp(c, 16));
        // Window coordinates, not screen ones: the two differ by the status bar, which showed as a gap.
        int[] at = new int[2];
        anchor.getLocationInWindow(at);
        int x = Math.max(StageViews.dp(c, 8), Math.min(at[0] + anchor.getWidth() - w, screen - w - StageViews.dp(c, 8)));
        win.setWidth(w);
        win.showAtLocation(root, Gravity.TOP | Gravity.START, x, at[1] + anchor.getHeight() + StageViews.dp(c, 6));
    }

    /** True when {@code v} sits in a pale Stage window: its menus follow it. */
    private static boolean paleAround(View v) {
        for (android.view.ViewParent p = v.getParent(); p != null; p = p.getParent()) {
            if (p instanceof StageWindowView) return ((StageWindowView) p).isLight();
        }
        return false;
    }

    /** A small pill of window tiles under {@code anchor}; tapping one picks it. */
    static void tiles(View anchor, java.util.List<StageKind> kinds, java.util.function.Consumer<StageKind> pick) {
        Context c = anchor.getContext();
        FlowLayout flow = new FlowLayout(c, StageViews.dp(c, 8), StageViews.dp(c, 8));
        flow.setPadding(StageViews.dp(c, 10), StageViews.dp(c, 10), StageViews.dp(c, 10), StageViews.dp(c, 10));
        flow.setBackground(paleAround(anchor) ? StageUi.glass(c, 0xFFFFFFFF, 0x24283250, 16) : StageUi.glass(c, 0xF21C2238, 0x44FFFFFF, 16));
        PopupWindow win = new PopupWindow(flow, StageViews.dp(c, 4 * 46 + 3 * 8 + 20), ViewGroup.LayoutParams.WRAP_CONTENT, true);
        win.setBackgroundDrawable(new ColorDrawable(0));
        win.setElevation(StageViews.dp(c, 10));
        for (StageKind k : kinds) {
            View t = StageViews.tile(c, k.top, k.bottom, k.icon, 46);
            t.setContentDescription(k.label);
            t.setOnClickListener(v -> { win.dismiss(); pick.accept(k); });
            flow.addView(t, new ViewGroup.LayoutParams(StageViews.dp(c, 46), StageViews.dp(c, 46)));
        }
        place(win, flow, anchor);
    }

    /** Shows {@code labels} under {@code anchor}; {@code pick} gets the tapped index. */
    static void show(View anchor, String[] labels, java.util.function.IntConsumer pick) {
        Context c = anchor.getContext();
        boolean pale = paleAround(anchor);
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(StageViews.dp(c, 6), StageViews.dp(c, 6), StageViews.dp(c, 6), StageViews.dp(c, 6));
        card.setBackground(pale ? StageUi.glass(c, 0xFFFFFFFF, 0x24283250, 16) : StageUi.glass(c, 0xF21C2238, 0x44FFFFFF, 16));
        PopupWindow win = new PopupWindow(card, ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, true);
        win.setBackgroundDrawable(new ColorDrawable(0));
        win.setElevation(StageViews.dp(c, 10));
        for (int i = 0; i < labels.length; i++) {
            final int at = i;
            TextView row = StageViews.text(c, labels[i], 14.5f, pale ? 0xFF1B2030 : 0xFFFFFFFF, 600);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinWidth(StageViews.dp(c, 170));
            row.setMinHeight(StageViews.dp(c, 44));
            row.setPadding(StageViews.dp(c, 14), StageViews.dp(c, 8), StageViews.dp(c, 18), StageViews.dp(c, 8));
            row.setBackground(StageViews.pressable(c, 0, 0, 11));
            if (pale) row.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x226D5EF5), null, new ColorDrawable(0xFFFFFFFF)));
            row.setOnClickListener(v -> {
                win.dismiss();
                pick.accept(at);
            });
            card.addView(row);
        }
        place(win, card, anchor);
    }
}
