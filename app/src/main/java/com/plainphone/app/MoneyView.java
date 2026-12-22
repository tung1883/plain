package com.plainphone.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * Money: a month of spending, payment QR codes (read one, make one) and subscriptions. Plain never
 * pays: "Open bank" only starts the bank app. One view for the Minimal screen and the Stage window.
 */
final class MoneyView extends FrameLayout {

    private static final String SCAN_TAG = "money-scan";
    private static final String[] TABS = {"Month", "Pay", "Subscriptions"};

    private final Activity host;
    private final LinearLayout tabs;
    private final LinearLayout body;
    private final LockGate gate;
    private int tab;
    private YearMonth month = YearMonth.now();
    private VietQr.Payment scanned;
    private String scannedRaw;
    private List<VietQr.Bank> banks;

    MoneyView(Activity host) {
        super(host);
        this.host = host;
        LinearLayout col = new LinearLayout(host);
        col.setOrientation(LinearLayout.VERTICAL);
        tabs = new LinearLayout(host);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(FeatureUi.dp(host, 12), FeatureUi.dp(host, 8), FeatureUi.dp(host, 12), FeatureUi.dp(host, 4));
        col.addView(tabs);
        body = new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(host);
        scroll.addView(body, new ViewGroup.LayoutParams(-1, -2));
        col.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        addView(col, new LayoutParams(-1, -1));
        gate = new LockGate(host, "Tap to unlock Money", () -> host.startActivity(Lock.MONEY.pinGate(host)));
        gate.setVisibility(GONE);
        addView(gate, new LayoutParams(-1, -1));
        render();
    }

    void onShown() {
        boolean locked = Lock.MONEY.gateActive(host);
        gate.setVisibility(locked ? VISIBLE : GONE);
        if (locked) return;
        if (Lock.MONEY.isLocked(host)) Lock.MONEY.keepUnlocked(host);
        String text = QrScanActivity.take(SCAN_TAG);
        if (text != null) {
            VietQr.Payment p = VietQr.decode(text);
            if (p == null) {
                Toast.makeText(host, VietQr.checksumOk(text) ? "That QR is not a bank transfer code"
                        : "That is not a VietQR payment code, or it is damaged", Toast.LENGTH_LONG).show();
            } else {
                scanned = p;
                scannedRaw = text;
                tab = 1;
                render();
            }
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (hasWindowFocus) onShown();
    }

    private List<VietQr.Bank> banks() {
        if (banks == null) {
            try (java.io.InputStream in = host.getAssets().open("money/banks.json")) {
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                banks = VietQr.parseBanks(out.toString("UTF-8"));
            } catch (java.io.IOException e) {
                banks = new ArrayList<>();
            }
        }
        return banks;
    }

    private String bankName(String bin) {
        VietQr.Bank b = VietQr.findBank(banks(), bin);
        return b == null ? "Bank " + bin : b.shortName;
    }

    // --- frame -----------------------------------------------------------------------------

    private void render() {
        tabs.removeAllViews();
        for (int i = 0; i < TABS.length; i++) {
            final int at = i;
            TextView t = FeatureUi.button(host, TABS[i], i == tab, () -> { tab = at; render(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = FeatureUi.dp(host, 8);
            tabs.addView(t, lp);
        }
        body.removeAllViews();
        if (tab == 0) renderMonth();
        else if (tab == 1) renderPay();
        else renderSubs();
    }

    // --- month ---------------------------------------------------------------------------------

    private void renderMonth() {
        List<Ledger.Entry> all = Ledger.load(host);
        Ledger.Month m = Ledger.month(all, month, ZoneId.systemDefault());

        LinearLayout nav = new LinearLayout(host);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setPadding(FeatureUi.dp(host, 12), FeatureUi.dp(host, 8), FeatureUi.dp(host, 12), 0);
        nav.addView(FeatureUi.button(host, "<", false, () -> { month = month.minusMonths(1); render(); }));
        TextView title = FeatureUi.text(host, month.getMonth().getDisplayName(java.time.format.TextStyle.FULL,
                java.util.Locale.getDefault()) + " " + month.getYear(), 17, Skin.cur().ink);
        title.setGravity(Gravity.CENTER);
        nav.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        nav.addView(FeatureUi.button(host, ">", false, () -> { month = month.plusMonths(1); render(); }));
        body.addView(nav);

        TextView total = FeatureUi.text(host, MoneyAmount.format(m.total), 34, Skin.cur().ink);
        total.setPadding(FeatureUi.dp(host, 16), FeatureUi.dp(host, 12), FeatureUi.dp(host, 16), 0);
        body.addView(total);
        body.addView(FeatureUi.text(host, m.entries.size() + " entries", 13, Skin.cur().dim),
                pad(16, 0));
        MoneyBars bars = new MoneyBars(host);
        bars.setValues(m.perDay);
        body.addView(bars, new LinearLayout.LayoutParams(-1, -2));

        body.addView(FeatureUi.buttonBar(host,
                FeatureUi.button(host, "Add", true, () -> addEntry(null, 0)),
                FeatureUi.button(host, "Export CSV", false, this::exportCsv)));

        List<NotifParsers.Pending> toConfirm = NotifParsers.pending(host);
        if (!toConfirm.isEmpty()) {
            body.addView(FeatureUi.caption(host, "To confirm"));
            for (NotifParsers.Pending p : toConfirm) {
                body.addView(FeatureUi.row(host, MoneyAmount.format(p.amount),
                        ("subscription".equals(p.direction) ? "Subscription: " : "") + p.note + "  ·  tap to answer",
                        null, v -> VaultUi.menu(host, MoneyAmount.format(p.amount) + "  " + p.note,
                                new String[]{"Yes, record it", "No, dismiss"}, new VaultUi.Choice[]{
                                        () -> { NotifParsers.accept(host, p); render(); },
                                        () -> { NotifParsers.remove(host, p.id); render(); }})));
            }
        }

        boolean shots = ScreenshotScanner.enabled(host);
        body.addView(FeatureUi.row(host, "Read payment screenshots",
                "Finds finished transfers in new screenshots and adds them to \"To confirm\". Read on this phone; nothing is recorded until you tap.",
                shots ? "On" : "Off", v -> {
                    if (shots) { ScreenshotScanner.setEnabled(host, false, false); render(); return; }
                    VaultUi.menu(host, "Read screenshots from", new String[]{"Now on", "The last 30 days too"}, new VaultUi.Choice[]{
                            () -> { ScreenshotScanner.setEnabled(host, true, false); SearchJobs.startScreenshots(host); render(); },
                            () -> { ScreenshotScanner.setEnabled(host, true, true); SearchJobs.startScreenshots(host); render(); }});
                }));

        if (!m.perCategory.isEmpty()) {
            body.addView(FeatureUi.caption(host, "By category"));
            List<java.util.Map.Entry<String, Long>> cats = new ArrayList<>(m.perCategory.entrySet());
            cats.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
            for (java.util.Map.Entry<String, Long> e : cats) {
                body.addView(FeatureUi.row(host, e.getKey(), null, MoneyAmount.format(e.getValue()), null));
            }
        }
        if (!m.entries.isEmpty()) {
            body.addView(FeatureUi.caption(host, "Entries"));
            java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern("d MMM HH:mm");
            for (Ledger.Entry e : m.entries) {
                String when = Instant.ofEpochMilli(e.time).atZone(ZoneId.systemDefault()).format(f);
                body.addView(FeatureUi.row(host, e.note.isEmpty() ? e.category : e.note,
                        when + "  ·  " + e.category, MoneyAmount.format(e.amount), v -> entryMenu(e)));
            }
        }
    }

    private void addEntry(String presetNote, long presetAmount) {
        FeatureUi.form(host, "Spent", new String[]{"Amount (35k, 1.2tr, 45.000)", "What for"},
                new String[]{presetAmount > 0 ? Long.toString(presetAmount) : "", presetNote == null ? "" : presetNote},
                "Save", v -> {
                    long amount = MoneyAmount.parse(v[0]);
                    if (amount < 0) {
                        Toast.makeText(host, "That is not an amount", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Ledger.add(host, amount, v[1], null, "hand");
                    render();
                });
    }

    private void entryMenu(Ledger.Entry e) {
        VaultUi.menu(host, MoneyAmount.format(e.amount), new String[]{"Change category", "Delete"}, new VaultUi.Choice[]{
                () -> VaultUi.menu(host, "Category", Ledger.CATEGORIES, categoryChoices(e)),
                () -> VaultUi.confirm(host, "Delete this entry?", null, "Delete", () -> {
                    List<Ledger.Entry> all = Ledger.load(host);
                    all.removeIf(x -> x.id.equals(e.id));
                    Ledger.save(host, all);
                    render();
                }, "Cancel", null)});
    }

    private VaultUi.Choice[] categoryChoices(Ledger.Entry e) {
        VaultUi.Choice[] c = new VaultUi.Choice[Ledger.CATEGORIES.length];
        for (int i = 0; i < c.length; i++) {
            final String cat = Ledger.CATEGORIES[i];
            c[i] = () -> {
                List<Ledger.Entry> all = Ledger.load(host);
                for (Ledger.Entry x : all) if (x.id.equals(e.id)) x.category = cat;
                Ledger.save(host, all);
                render();
            };
        }
        return c;
    }

    private void exportCsv() {
        try {
            java.io.File dir = new java.io.File(host.getCacheDir(), "export");
            dir.mkdirs();
            java.io.File f = new java.io.File(dir, "plain-spending.csv");
            java.nio.file.Files.write(f.toPath(), Ledger.csv(Ledger.load(host), ZoneId.systemDefault())
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            DeviceSearch.shareFile(host, f);
        } catch (Exception e) {
            Toast.makeText(host, "Could not export", Toast.LENGTH_LONG).show();
        }
    }

    // --- pay ------------------------------------------------------------------------------------------

    private void renderPay() {
        body.addView(FeatureUi.buttonBar(host,
                FeatureUi.button(host, "Scan a payment QR", true,
                        () -> QrScanActivity.start(host, SCAN_TAG, "Point the camera at a VietQR code"))));
        if (scanned != null) {
            VietQr.Payment p = scanned;
            body.addView(FeatureUi.caption(host, "Scanned"));
            body.addView(FeatureUi.row(host, p.name.isEmpty() ? "(no name in the code)" : p.name, "To", null, null));
            body.addView(FeatureUi.row(host, bankName(p.bin), p.toCard ? "Card " + p.account : "Account " + p.account, null, null));
            body.addView(FeatureUi.row(host, p.amount > 0 ? MoneyAmount.format(p.amount) : "Amount not in the code",
                    p.note.isEmpty() ? null : p.note, null, null));
            body.addView(FeatureUi.buttonBar(host,
                    FeatureUi.button(host, "Send to app", true, () -> sendToApp(p)),
                    FeatureUi.button(host, "Record as spent", false, () -> addEntry(p.note.isEmpty() ? p.name : p.note, p.amount))));
            body.addView(FeatureUi.text(host, "Plain does not pay. Send it to your bank or wallet app and check the name and amount there.",
                    12.5f, Skin.cur().dim), pad(16, 4));
        }

        body.addView(FeatureUi.caption(host, "My account"));
        MoneyAccount mine = MoneyAccount.load(host);
        if (!mine.set()) {
            body.addView(FeatureUi.row(host, "Set up my account", "Bank and number, kept sealed on this phone", null,
                    v -> editAccount(mine)));
        } else {
            body.addView(FeatureUi.row(host, bankName(mine.bin) + "  " + mine.number,
                    mine.name.isEmpty() ? null : mine.name, "Edit", v -> editAccount(mine)));
            if (!MoneyAccount.verified(host)) {
                body.addView(FeatureUi.text(host, "Before you share a code, scan the one below with your bank app and check "
                        + "that it shows your own name. Then tap the line underneath.", 12.5f, Skin.cur().dim), pad(16, 4));
            }
            QrView qr = new QrView(host);
            qr.setText(VietQr.encode(mine.bin, mine.number, false, 0, "", mine.name));
            LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(-2, -2);
            qp.gravity = Gravity.CENTER_HORIZONTAL;
            qp.topMargin = FeatureUi.dp(host, 8);
            body.addView(qr, qp);
            if (!MoneyAccount.verified(host)) {
                body.addView(FeatureUi.row(host, "My bank app showed my name", "Tap once you have checked", null, v -> {
                    MoneyAccount.setVerified(host, true);
                    render();
                }));
            } else {
                body.addView(FeatureUi.buttonBar(host,
                        FeatureUi.button(host, "Ask for an amount", false, () -> askAmountQr(mine)),
                        FeatureUi.button(host, "Remove", false, () -> VaultUi.confirm(host, "Remove my account?", null,
                                "Remove", () -> { MoneyAccount.clear(host); MoneyAccount.setVerified(host, false); render(); },
                                "Cancel", null))));
            }
        }
    }

    private void editAccount(MoneyAccount a) {
        List<VietQr.Bank> list = banks();
        String[] names = new String[list.size()];
        VaultUi.Choice[] picks = new VaultUi.Choice[list.size()];
        for (int i = 0; i < names.length; i++) {
            final VietQr.Bank b = list.get(i);
            names[i] = b.shortName;
            picks[i] = () -> FeatureUi.form(host, b.shortName, new String[]{"Account number", "Name on the account"},
                    new String[]{a.bin.equals(b.bin) ? a.number : "", a.name}, "Save", v -> {
                        String number = v[0].replaceAll("\\s", "");
                        if (!number.matches("\\d{6,19}")) {
                            Toast.makeText(host, "An account number is 6 to 19 digits", Toast.LENGTH_LONG).show();
                            return;
                        }
                        MoneyAccount n = new MoneyAccount();
                        n.bin = b.bin;
                        n.number = number;
                        n.name = VietQr.ascii(v[1], 25).toUpperCase(java.util.Locale.ROOT);
                        if (n.save(host)) { MoneyAccount.setVerified(host, false); render(); }
                        else Toast.makeText(host, "Could not save", Toast.LENGTH_LONG).show();
                    });
        }
        VaultUi.menu(host, "Which bank?", names, picks);
    }

    private void askAmountQr(MoneyAccount mine) {
        FeatureUi.form(host, "Ask for an amount", new String[]{"Amount (blank = any)", "Note"}, null, "Show code", v -> {
            long amount = v[0].isEmpty() ? 0 : MoneyAmount.parse(v[0]);
            if (amount < 0) {
                Toast.makeText(host, "That is not an amount", Toast.LENGTH_SHORT).show();
                return;
            }
            QrView qr = new QrView(host);
            qr.setText(VietQr.encode(mine.bin, mine.number, false, amount, v[1], mine.name));
            LinearLayout box = new LinearLayout(host);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            box.setPadding(FeatureUi.dp(host, 16), FeatureUi.dp(host, 16), FeatureUi.dp(host, 16), FeatureUi.dp(host, 16));
            box.setBackground(UiKit.dialogBackground(host));
            box.addView(qr);
            box.addView(FeatureUi.text(host, amount > 0 ? MoneyAmount.format(amount) : "Any amount", 18, Skin.cur().ink));
            android.app.AlertDialog d = new android.app.AlertDialog.Builder(host, R.style.Theme_PlainPhone_RoundedDialog)
                    .setView(box).create();
            box.setOnClickListener(x -> d.dismiss());
            d.show();
        });
    }

    /**
     * Takes the payment to another app. There is no standard way to pre-fill a payment in another app, so
     * Plain only starts the app (any app: a bank, ShopeePay, MoMo, ZaloPay) or hands over the QR as a picture
     * or the account number as text; the amount and name are then checked and typed in that app.
     */
    private void sendToApp(VietQr.Payment p) {
        QrActions.sendToApp(host, scannedRaw != null ? scannedRaw
                : VietQr.encode(p.bin, p.account, p.toCard, p.amount, p.note, p.name), "account number " + p.account, p.account);
    }

    private void startBank(Intent launch) {
        try { GatedLaunch.start(host, launch); }
        catch (Exception e) { Toast.makeText(host, "Could not open it", Toast.LENGTH_SHORT).show(); }
    }

    // --- subscriptions -------------------------------------------------------------------------------------

    private void renderSubs() {
        List<Subscriptions.Sub> subs = Subscriptions.load(host);
        LocalDate today = LocalDate.now();
        TextView total = FeatureUi.text(host, MoneyAmount.format(Subscriptions.monthlyTotal(subs)) + " / month", 28, Skin.cur().ink);
        total.setPadding(FeatureUi.dp(host, 16), FeatureUi.dp(host, 14), FeatureUi.dp(host, 16), FeatureUi.dp(host, 4));
        body.addView(total);
        body.addView(FeatureUi.buttonBar(host, FeatureUi.button(host, "Add", true, () -> addSub(null))));
        if (subs.isEmpty()) {
            body.addView(FeatureUi.text(host, "No subscriptions yet.", 15, Skin.cur().dim), pad(16, 8));
            return;
        }
        List<Subscriptions.Sub> sorted = new ArrayList<>(subs);
        sorted.sort((a, b) -> Subscriptions.next(a, today).compareTo(Subscriptions.next(b, today)));
        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern("d MMM");
        for (Subscriptions.Sub s : sorted) {
            LocalDate n = Subscriptions.next(s, today);
            long days = java.time.temporal.ChronoUnit.DAYS.between(today, n);
            String when = days == 0 ? "today" : days == 1 ? "tomorrow" : n.format(f) + " (in " + days + " days)";
            body.addView(FeatureUi.row(host, s.name, "Renews " + when + "  ·  " + s.period.name().toLowerCase(java.util.Locale.ROOT),
                    MoneyAmount.format(s.price), v -> subMenu(s)));
        }
        body.addView(FeatureUi.text(host, "Reminders come a few days before a renewal.", 12.5f, Skin.cur().dim), pad(16, 8));
    }

    private void addSub(Subscriptions.Sub existing) {
        Subscriptions.Sub s = existing;
        FeatureUi.form(host, s == null ? "Add a subscription" : "Edit",
                new String[]{"Name", "Price per period (260k)", "Day of month it renews"},
                s == null ? null : new String[]{s.name, Long.toString(s.price), Integer.toString(s.day)}, "Save", v -> {
                    long price = MoneyAmount.parse(v[1]);
                    int day;
                    try { day = Integer.parseInt(v[2]); } catch (NumberFormatException e) { day = 0; }
                    if (v[0].isEmpty() || price < 0 || day < 1 || day > 31) {
                        Toast.makeText(host, "Enter a name, a price and a day from 1 to 31", Toast.LENGTH_LONG).show();
                        return;
                    }
                    List<Subscriptions.Sub> all = Subscriptions.load(host);
                    Subscriptions.Sub target = null;
                    if (existing != null) for (Subscriptions.Sub x : all) if (x.id.equals(existing.id)) target = x;
                    if (target == null) { target = new Subscriptions.Sub(); all.add(target); }
                    target.name = v[0];
                    target.price = price;
                    target.day = day;
                    Subscriptions.save(host, all);
                    SubReminder.schedule(host);
                    render();
                });
    }

    private void subMenu(Subscriptions.Sub s) {
        VaultUi.menu(host, s.name, new String[]{"Edit", "Yearly instead of monthly", "Delete"}, new VaultUi.Choice[]{
                () -> addSub(s),
                () -> {
                    List<Subscriptions.Sub> all = Subscriptions.load(host);
                    for (Subscriptions.Sub x : all) {
                        if (!x.id.equals(s.id)) continue;
                        x.period = x.period == Subscriptions.Period.YEARLY ? Subscriptions.Period.MONTHLY : Subscriptions.Period.YEARLY;
                        x.month = LocalDate.now().getMonthValue();
                    }
                    Subscriptions.save(host, all);
                    render();
                },
                () -> VaultUi.confirm(host, "Delete " + s.name + "?", null, "Delete", () -> {
                    List<Subscriptions.Sub> all = Subscriptions.load(host);
                    all.removeIf(x -> x.id.equals(s.id));
                    Subscriptions.save(host, all);
                    render();
                }, "Cancel", null)});
    }

    private LinearLayout.LayoutParams pad(int h, int v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(FeatureUi.dp(host, h), FeatureUi.dp(host, v), FeatureUi.dp(host, h), FeatureUi.dp(host, v));
        return lp;
    }
}
