package com.plainphone.app;

import android.content.Intent;
import android.graphics.PixelFormat;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Tapping things in any app to tell a flow about them: several names to run once for each, or one
 * element to check. While selecting, the app under the finger never sees the touch.
 */
final class AutoPicker {

    static final class Request {
        final String scriptId;
        /** The input to fill with names, or null to pick one element. */
        final String input;
        /** Where the check for that element goes. */
        final int at;

        Request(String scriptId, String input, int at) {
            this.scriptId = scriptId;
            this.input = input;
            this.at = at;
        }
    }

    static final class Result {
        Request request;
        final List<String> names = new ArrayList<>();
        AutoScript.Target target;
        String app = "";
    }

    /** Waiting for the flow's page to take it. Held in memory only. */
    static Result result;

    private final AutomationService service;
    private final Result picked = new Result();
    private boolean selecting;
    private LinearLayout bar;
    private View catcher;
    private String words;
    /** How far up from the bottom the bar has been dragged, in pixels; -1 until first shown. */
    private int up = -1;

    AutoPicker(AutomationService service, Request request) {
        this.service = service;
        picked.request = request;
        words = request.input != null ? "Go to the list, tap Select" : "Go to the screen, tap Select";
    }

    void start() {
        result = null;
        showBar();
    }

    private void toggle() {
        selecting = !selecting;
        removeCatcher();
        if (selecting) {
            catcher = new View(service);
            catcher.setBackgroundColor(0x226D5EF5);
            catcher.setOnTouchListener((v, e) -> {
                if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    tapped((int) e.getRawX(), (int) e.getRawY());
                }
                return true;
            });
            window().addView(catcher, new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT));
            words = picked.request.input != null ? "Tap each one" : "Tap the element";
        }
        showBar();   // above the catcher
    }

    private void tapped(int x, int y) {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        String app = root == null || root.getPackageName() == null ? "" : root.getPackageName().toString();
        if (root == null || AutomationService.offLimits(service, app)) {
            say("Nothing can be picked there");
            return;
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) service.clearCache();
        List<AccessibilityNodeInfo> nodes = new ArrayList<>();
        List<AutoMatcher.Seen> seen = new ArrayList<>();
        for (AccessibilityNodeInfo w : service.windowsOf(app, root)) AutomationService.collect(w, nodes, seen);
        AutoMatcher.Seen hit = under(seen, x, y, picked.request.input == null);
        if (hit == null) {
            say("Nothing with a name there");
            return;
        }
        String name = AutoMatcher.title(hit.label.isEmpty() ? hit.desc : hit.label);
        if (picked.request.input == null) {
            AutoScript.Target t = new AutoScript.Target();
            t.id = hit.id;
            t.cls = hit.cls;
            t.x = (hit.left + hit.right) / 2;
            t.y = (hit.top + hit.bottom) / 2;
            picked.target = t;
            picked.app = app;
            picked.names.add(name);
            done();
            return;
        }
        boolean removed = picked.names.removeIf(n -> n.equalsIgnoreCase(name));
        if (!removed) {
            if (picked.names.size() >= AutomationService.MAX_REPEATS) {
                say("At most " + AutomationService.MAX_REPEATS);
                return;
            }
            picked.names.add(name);
        }
        say((removed ? "Removed " : "Added ") + name + " · " + picked.names.size());
    }

    /** The smallest named thing under the finger, pressable ones (rows, buttons) before bare text. */
    private static AutoMatcher.Seen under(List<AutoMatcher.Seen> seen, int x, int y, boolean element) {
        AutoMatcher.Seen best = null;
        long smallest = Long.MAX_VALUE;
        boolean presses = false;
        for (AutoMatcher.Seen s : seen) {
            // A check may look at anything, a field or a blank included; a name has to be one.
            if (!element && s.editable || x < s.left || x >= s.right || y < s.top || y >= s.bottom) continue;
            if (!element && AutoMatcher.title(s.label.isEmpty() ? s.desc : s.label).isEmpty()) continue;
            long area = (long) (s.right - s.left) * (s.bottom - s.top);
            if (s.presses && !presses || s.presses == presses && area < smallest) {
                best = s;
                smallest = area;
                presses = s.presses;
            }
        }
        return best;
    }

    private void done() {
        if (picked.names.isEmpty()) {
            say("Tap Select, then what you want");
            return;
        }
        close();
        result = picked;
        service.pickingEnded();
        service.startActivity(new Intent(service, AutoScriptActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                .putExtra(AutoScriptActivity.EXTRA_ID, picked.request.scriptId));
    }

    void cancel() {
        close();
        service.pickingEnded();
    }

    void close() {
        removeCatcher();
        if (bar != null) window().removeView(bar);
        bar = null;
    }

    private void say(String text) {
        words = text;
        showBar();
    }

    private WindowManager window() {
        return service.getSystemService(WindowManager.class);
    }

    private void removeCatcher() {
        if (catcher != null) window().removeView(catcher);
        catcher = null;
    }

    private void showBar() {
        if (bar != null) window().removeView(bar);
        float d = service.getResources().getDisplayMetrics().density;
        bar = new LinearLayout(service);
        // The words above the buttons: side by side they do not fit a narrow screen.
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setGravity(Gravity.CENTER_HORIZONTAL);
        bar.setBackground(UiKit.rounded(service, 0xF2101420, 0xFF6D5EF5, d, 22));
        bar.setPadding((int) (14 * d), (int) (6 * d), (int) (6 * d), (int) (6 * d));
        TextView text = new TextView(service);
        text.setTextColor(0xFFFFFFFF);
        text.setTextSize(13);
        text.setText(words);
        text.setMaxWidth((int) (260 * d));
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, (int) (2 * d), 0, (int) (8 * d));
        bar.addView(text);
        LinearLayout buttons = new LinearLayout(service);
        buttons.addView(button(selecting ? "Scroll" : "Select", 0xFF6D5EF5, this::toggle));
        if (picked.request.input != null) buttons.addView(button("Done", 0xFF2E9E6A, this::done));
        buttons.addView(button("Cancel", 0xFFE5484D, this::cancel));
        bar.addView(buttons);
        WindowManager.LayoutParams where = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        where.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        if (up < 0) up = (int) (90 * d);
        where.y = up;
        // Drag the words to move the bar off whatever it covers.
        text.setOnTouchListener(new View.OnTouchListener() {
            private float from;
            private int was;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    from = e.getRawY();
                    was = up;
                } else if (bar != null) {
                    up = Math.max(0, (int) (was - e.getRawY() + from));
                    where.y = up;
                    window().updateViewLayout(bar, where);
                }
                return true;
            }
        });
        window().addView(bar, where);
    }

    private TextView button(String label, int colour, Runnable click) {
        float d = service.getResources().getDisplayMetrics().density;
        TextView t = new TextView(service);
        t.setText(label);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(13);
        t.setPadding((int) (12 * d), (int) (9 * d), (int) (12 * d), (int) (9 * d));
        t.setBackground(UiKit.rounded(service, colour, 0, 0f, 18));
        t.setOnClickListener(v -> click.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.leftMargin = (int) (6 * d);
        t.setLayoutParams(p);
        return t;
    }
}
