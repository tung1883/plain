package com.plainphone.app;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Small controls shared by the newer screens (authenticator, money, notification history,
 * viewer). They read {@link Skin#cur()}, so one screen looks right in Minimal and in Stage, and
 * the same content view is hosted by an Activity or by a Stage window.
 */
final class FeatureUi {

    private FeatureUi() {}

    static int dp(Context c, float v) { return UiKit.dp(c, v); }

    static TextView text(Context c, CharSequence s, float sp, int colour) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(colour);
        t.setTypeface(Fonts.current(c));
        return t;
    }

    static TextView caption(Context c, String s) {
        TextView t = text(c, s.toUpperCase(java.util.Locale.ROOT), 12, Skin.cur().dim);
        t.setLetterSpacing(0.15f);
        t.setPadding(dp(c, 16), dp(c, 16), dp(c, 16), dp(c, 6));
        return t;
    }

    /** A tappable row: title, optional dim second line, optional value on the right. */
    static LinearLayout row(Context c, String title, String detail, String value, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12));
        if (click != null) {
            StateListDrawable bg = new StateListDrawable();
            bg.addState(new int[]{android.R.attr.state_pressed}, UiKit.pressedFill());
            bg.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
            row.setBackground(bg);
            row.setOnClickListener(click);
        }
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(c, title, 16, Skin.cur().ink));
        if (detail != null && !detail.isEmpty()) col.addView(text(c, detail, 12.5f, Skin.cur().dim));
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (value != null) {
            TextView v = text(c, value, 15, Skin.cur().dim);
            v.setGravity(Gravity.END);
            v.setPadding(dp(c, 12), 0, 0, 0);
            row.addView(v);
        }
        return row;
    }

    /** A pill button; {@code primary} fills it with the accent. */
    static TextView button(Context c, String label, boolean primary, Runnable click) {
        TextView b = text(c, label, 14.5f, primary ? Skin.cur().onAccent : Skin.cur().ink);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 16), dp(c, 9), dp(c, 16), dp(c, 9));
        b.setBackground(UiKit.rounded(c, primary ? Skin.cur().accent : Color.TRANSPARENT,
                primary ? Skin.cur().accent : Skin.cur().stroke, 1f, UiKit.R_PILL));
        b.setOnClickListener(v -> click.run());
        return b;
    }

    static LinearLayout buttonBar(Context c, TextView... buttons) {
        LinearLayout bar = new LinearLayout(c);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(dp(c, 12), dp(c, 6), dp(c, 12), dp(c, 6));
        for (TextView b : buttons) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(c, 8);
            bar.addView(b, lp);
        }
        return bar;
    }

    static EditText input(Context c, String hint, android.text.TextWatcher watcher) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setTextColor(Skin.cur().ink);
        e.setHintTextColor(Skin.cur().dim);
        e.setTextSize(16);
        e.setTypeface(Fonts.current(c));
        e.setBackground(UiKit.rounded(c, Color.TRANSPARENT, Skin.cur().stroke, 1f, UiKit.R_SM));
        e.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        if (watcher != null) e.addTextChangedListener(watcher);
        return e;
    }

    static TextWatcher onChange(Runnable r) {
        return new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            public void onTextChanged(CharSequence s, int a, int b, int d) { r.run(); }
            public void afterTextChanged(Editable s) {}
        };
    }

    /** Copy text the user should not see in other apps' clipboard previews (Android 13 and up). */
    static void copySensitive(Context c, String label, String text) {
        android.content.ClipboardManager cm =
                (android.content.ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        android.content.ClipData clip = android.content.ClipData.newPlainText(label, text);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            android.os.PersistableBundle extras = new android.os.PersistableBundle();
            extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
            clip.getDescription().setExtras(extras);
        }
        cm.setPrimaryClip(clip);
        android.widget.Toast.makeText(c, "Copied", android.widget.Toast.LENGTH_SHORT).show();
    }

    /** True if the caller was sent to a PIN gate (and should wait for it). */
    static boolean gateIfLocked(android.app.Activity a, Lock lock, int request) {
        if (!lock.gateActive(a)) return false;
        a.startActivityForResult(lock.pinGate(a), request);
        return true;
    }

    static Intent view(Context c, Class<?> cls) { return new Intent(c, cls); }

    /** A dialog with one input per hint. {@code onOk} gets the trimmed values. */
    static void form(android.app.Activity host, String title, String[] hints, String[] initial,
                     String okLabel, java.util.function.Consumer<String[]> onOk) {
        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(UiKit.dialogBackground(host));
        UiKit.clipRounded(host, root, UiKit.R_MD);
        root.setPadding(dp(host, 4), 32, dp(host, 4), dp(host, UiKit.R_MD));
        root.addView(UiKit.dialogTitle(host, title));
        EditText[] fields = new EditText[hints.length];
        for (int i = 0; i < hints.length; i++) {
            fields[i] = input(host, hints[i], null);
            if (initial != null && initial[i] != null) fields[i].setText(initial[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(host, 16), dp(host, 4), dp(host, 16), dp(host, 4));
            root.addView(fields[i], lp);
        }
        android.widget.FrameLayout scrim = UiKit.wrapScrim(host, root, 0.9f);
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(
                host, UiKit.dialogTheme()).setView(scrim).create();
        TextView ok = button(host, okLabel, true, () -> {
            String[] out = new String[fields.length];
            for (int i = 0; i < out.length; i++) out[i] = fields[i].getText().toString().trim();
            dialog.dismiss();
            onOk.accept(out);
        });
        TextView cancel = button(host, "Cancel", false, dialog::dismiss);
        root.addView(buttonBar(host, ok, cancel));
        UiKit.finishCentered(dialog, scrim);
        UiKit.focusAndShowKeyboard(host, fields[0]);
    }

    /** A dialog listing installed apps with a search box; {@code onPick} gets the package name. */
    static void pickApp(android.app.Activity host, String title, java.util.function.Consumer<String> onPick) {
        android.content.pm.PackageManager pm = host.getPackageManager();
        java.util.List<String[]> apps = new java.util.ArrayList<>();   // {label, package}
        android.content.Intent main = new android.content.Intent(android.content.Intent.ACTION_MAIN)
                .addCategory(android.content.Intent.CATEGORY_LAUNCHER);
        for (android.content.pm.ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
            if (ri.activityInfo.packageName.equals(host.getPackageName())) continue;
            apps.add(new String[]{ri.loadLabel(pm).toString(), ri.activityInfo.packageName});
        }
        apps.sort((a, b) -> a[0].compareToIgnoreCase(b[0]));

        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(UiKit.dialogBackground(host));
        UiKit.clipRounded(host, root, UiKit.R_MD);
        root.setPadding(dp(host, 4), 32, dp(host, 4), dp(host, UiKit.R_MD));
        root.addView(UiKit.dialogTitle(host, title));
        LinearLayout list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        android.widget.ScrollView scroll = new android.widget.ScrollView(host);
        scroll.addView(list);
        android.app.AlertDialog[] dialog = new android.app.AlertDialog[1];
        Runnable[] fill = new Runnable[1];
        EditText q = input(host, "Search apps", onChange(() -> fill[0].run()));
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(-1, -2);
        qp.setMargins(dp(host, 16), dp(host, 4), dp(host, 16), dp(host, 8));
        root.addView(q, qp);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, dp(host, 320)));
        fill[0] = () -> {
            list.removeAllViews();
            String f = TextMatch.fold(q.getText().toString()).trim();
            for (String[] a : apps) {
                if (!f.isEmpty() && !TextMatch.fold(a[0]).contains(f)) continue;
                list.addView(row(host, a[0], null, null, v -> { dialog[0].dismiss(); onPick.accept(a[1]); }));
            }
        };
        fill[0].run();
        android.widget.FrameLayout scrim = UiKit.wrapScrim(host, root, 0.92f);
        dialog[0] = new android.app.AlertDialog.Builder(host, UiKit.dialogTheme()).setView(scrim).create();
        UiKit.finishCentered(dialog[0], scrim);
    }

    static String appLabel(Context c, String pkg) {
        try {
            android.content.pm.PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }
}
