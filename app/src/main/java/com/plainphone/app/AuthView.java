package com.plainphone.app;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * The authenticator: codes with a countdown, search, tap to copy, add by QR or key, rename,
 * delete, encrypted export and import. One view, hosted by {@link AuthActivity} in Minimal and by
 * {@link AuthPanel} in a Stage window. Covered by the codes lock when it is on.
 */
final class AuthView extends FrameLayout {

    private static final String PICK_TAG = "auth-import";
    private static final String SCAN_TAG = "auth-scan";

    private final Activity host;
    private final LinearLayout list;
    private final EditText search;
    private final TextView empty;
    private final LockGate gate;
    private final Handler tick = new Handler(Looper.getMainLooper());
    private List<AuthStore.Account> accounts = new ArrayList<>();
    private final List<Binding> bound = new ArrayList<>();
    private boolean scanWanted;

    private static final class Binding {
        AuthStore.Account account;
        TextView code, left;
    }

    AuthView(Activity host) {
        super(host);
        this.host = host;
        LinearLayout col = new LinearLayout(host);
        col.setOrientation(LinearLayout.VERTICAL);

        search = FeatureUi.input(host, "Search accounts", FeatureUi.onChange(this::render));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.setMargins(FeatureUi.dp(host, 12), FeatureUi.dp(host, 8), FeatureUi.dp(host, 12), FeatureUi.dp(host, 4));
        col.addView(search, sp);

        list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        empty = FeatureUi.text(host, "No accounts yet. Tap Add to scan the QR code a site shows you.", 15, Skin.cur().dim);
        empty.setPadding(FeatureUi.dp(host, 20), FeatureUi.dp(host, 24), FeatureUi.dp(host, 20), FeatureUi.dp(host, 12));
        ScrollView scroll = new ScrollView(host);
        scroll.addView(list, new ViewGroup.LayoutParams(-1, -2));
        col.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        col.addView(FeatureUi.buttonBar(host,
                FeatureUi.button(host, "Add", true, this::addMenu),
                FeatureUi.button(host, "Export", false, this::export),
                FeatureUi.button(host, "Import", false, () -> FilePickActivity.start(host, PICK_TAG, "*/*"))));
        addView(col, new LayoutParams(-1, -1));

        gate = new LockGate(host, "Tap to unlock the codes", () ->
                host.startActivity(Lock.CODES.pinGate(host)));
        gate.setVisibility(GONE);
        addView(gate, new LayoutParams(-1, -1));
        reload();
    }

    // --- lifecycle, called by the host --------------------------------------------

    /** The host is in front: re-check the lock, take anything a scan or file pick left, start the clock. */
    void onShown() {
        refreshGate();
        pollResults();
        tick.removeCallbacks(ticker);
        tick.post(ticker);
    }

    void onHidden() {
        tick.removeCallbacks(ticker);
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (hasWindowFocus) onShown();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        onHidden();
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            updateCodes();
            tick.postDelayed(this, 1000);
        }
    };

    private void refreshGate() {
        boolean locked = Lock.CODES.gateActive(host);
        gate.setVisibility(locked ? VISIBLE : GONE);
        if (!locked && Lock.CODES.isLocked(host)) Lock.CODES.keepUnlocked(host);
    }

    private void pollResults() {
        if (gate.getVisibility() == VISIBLE) return;
        String scanned = QrScanActivity.take(SCAN_TAG);
        if (scanned != null) handleScanned(scanned);
        FilePickActivity.Picked file = FilePickActivity.take(PICK_TAG);
        if (file != null) importFile(file.bytes);
    }

    // --- list --------------------------------------------------------------------------

    private void reload() {
        accounts = AuthStore.load(host);
        render();
    }

    private void render() {
        list.removeAllViews();
        bound.clear();
        List<AuthStore.Account> shown = AuthStore.filter(accounts, search.getText().toString());
        if (shown.isEmpty()) {
            empty.setText(accounts.isEmpty() ? "No accounts yet. Tap Add to scan the QR code a site shows you."
                    : "Nothing matches.");
            list.addView(empty);
            return;
        }
        for (AuthStore.Account a : shown) list.addView(card(a));
        updateCodes();
    }

    private View card(AuthStore.Account a) {
        Context c = host;
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(FeatureUi.dp(c, 16), FeatureUi.dp(c, 10), FeatureUi.dp(c, 16), FeatureUi.dp(c, 10));
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(FeatureUi.text(c, a.uri.title(), 13.5f, Skin.cur().dim));
        TextView code = FeatureUi.text(c, "", 30, Skin.cur().ink);
        code.setTypeface(android.graphics.Typeface.MONOSPACE);
        code.setLetterSpacing(0.04f);
        col.addView(code);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView left = FeatureUi.text(c, "", 15, Skin.cur().dim);
        row.addView(left);

        row.setBackground(FeatureUi.row(c, "", null, null, v -> {}).getBackground());
        row.setOnClickListener(v -> {
            FeatureUi.copySensitive(c, "Code", a.code(System.currentTimeMillis() / 1000));
        });
        row.setOnLongClickListener(v -> { accountMenu(a); return true; });
        Binding b = new Binding();
        b.account = a;
        b.code = code;
        b.left = left;
        bound.add(b);
        return row;
    }

    private void updateCodes() {
        long now = System.currentTimeMillis() / 1000;
        for (Binding b : bound) {
            String code = b.account.code(now);
            int mid = code.length() / 2;
            b.code.setText(code.length() > 1 ? code.substring(0, mid) + " " + code.substring(mid) : code);
            int left = Totp.secondsLeft(now, b.account.uri.period);
            b.left.setText(left + "s");
            b.left.setTextColor(left <= 5 ? Tone.text(0xFFFF6B6B) : Skin.cur().dim);
        }
    }

    private void accountMenu(AuthStore.Account a) {
        VaultUi.menu(host, a.uri.title(), new String[]{"Copy code", "Rename", "Delete"}, new VaultUi.Choice[]{
                () -> FeatureUi.copySensitive(host, "Code", a.code(System.currentTimeMillis() / 1000)),
                () -> FeatureUi.form(host, "Rename", new String[]{"Service", "Account"},
                        new String[]{a.uri.issuer, a.uri.account}, "Save", v -> {
                            a.uri.issuer = v[0];
                            a.uri.account = v[1];
                            persist();
                            render();
                        }),
                () -> VaultUi.confirm(host, "Delete " + a.uri.title() + "?",
                        "You will no longer get codes for it here. Make sure you can still sign in to that site another way.",
                        "Delete", () -> { accounts.remove(a); persist(); render(); }, "Cancel", null)});
    }

    private void persist() {
        if (!AuthStore.save(host, accounts)) {
            Toast.makeText(host, "Could not save the accounts", Toast.LENGTH_LONG).show();
        }
    }

    // --- adding ------------------------------------------------------------------------

    private void addMenu() {
        VaultUi.menu(host, "Add an account", new String[]{"Scan a QR code", "Type a key"}, new String[]{
                "From a site, or Google Authenticator's export", "The secret key a site shows you"
        }, new VaultUi.Choice[]{
                () -> QrScanActivity.start(host, SCAN_TAG, "Point the camera at the QR code a site shows you"),
                () -> FeatureUi.form(host, "Add an account", new String[]{"Service (e.g. GitHub)", "Account (e.g. you@mail.com)",
                        "Secret key"}, null, "Add", v -> {
                    OtpUri u = new OtpUri();
                    u.issuer = v[0];
                    u.account = v[1];
                    u.secret = v[2].replaceAll("[\\s-]", "").toUpperCase(java.util.Locale.ROOT);
                    if (u.secret.isEmpty() || !u.valid() || (u.issuer.isEmpty() && u.account.isEmpty())) {
                        Toast.makeText(host, "Enter a name and a valid base32 key", Toast.LENGTH_LONG).show();
                        return;
                    }
                    add(java.util.Collections.singletonList(u));
                })});
    }

    private void handleScanned(String text) {
        if (OtpMigration.isMigration(text)) {
            List<OtpUri> got = OtpMigration.parse(text);
            if (got == null || got.isEmpty()) {
                Toast.makeText(host, "Could not read that export", Toast.LENGTH_LONG).show();
            } else {
                add(got);
            }
            return;
        }
        OtpUri one = OtpUri.parse(text);
        if (one == null) {
            Toast.makeText(host, "That is not an authenticator QR code", Toast.LENGTH_LONG).show();
            return;
        }
        add(java.util.Collections.singletonList(one));
    }

    private void add(List<OtpUri> uris) {
        List<AuthStore.Account> incoming = new ArrayList<>();
        for (OtpUri u : uris) {
            AuthStore.Account a = new AuthStore.Account();
            a.uri = u;
            incoming.add(a);
        }
        int added = AuthStore.merge(accounts, incoming);
        persist();
        render();
        Toast.makeText(host, added == 0 ? "Already added"
                : added == 1 ? "Added. Check the code works before you remove your old app."
                : "Added " + added + " accounts. Check each works before you remove your old app.", Toast.LENGTH_LONG).show();
    }

    // --- export / import -------------------------------------------------------------------

    private void export() {
        if (accounts.isEmpty()) {
            Toast.makeText(host, "Nothing to export", Toast.LENGTH_SHORT).show();
            return;
        }
        UiKit.textPrompt(host, "Choose a passphrase for the file", "", "Export", pass -> {
            try {
                byte[] data = AuthStore.export(accounts, pass.toCharArray());
                java.io.File dir = new java.io.File(host.getCacheDir(), "export");
                dir.mkdirs();
                java.io.File f = new java.io.File(dir, "plain-authenticator.plainauth");
                java.nio.file.Files.write(f.toPath(), data);
                DeviceSearch.shareFile(host, f);
            } catch (Exception e) {
                Toast.makeText(host, "Could not export", Toast.LENGTH_LONG).show();
            }
        });
    }

    private void importFile(byte[] data) {
        UiKit.textPrompt(host, "Passphrase of the file", "", "Import", pass -> {
            try {
                List<AuthStore.Account> got = AuthStore.importFile(data, pass.toCharArray());
                int added = AuthStore.merge(accounts, got);
                persist();
                render();
                Toast.makeText(host, "Added " + added + " of " + got.size() + " accounts", Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                Toast.makeText(host, "Wrong passphrase, or not an export from Plain", Toast.LENGTH_LONG).show();
            }
        });
    }
}
