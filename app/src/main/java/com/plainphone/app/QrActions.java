package com.plainphone.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.provider.ContactsContract;
import android.provider.Settings;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * What to do with a QR code read by the general scanner. Things Plain already handles go to their own
 * screens (the authenticator, Money). Everything else shows what it is first and asks: a link is never
 * opened, nor a number dialled, without a tap.
 */
final class QrActions {

    private QrActions() {}

    /** {@code onDone} runs when the user is finished (so the scanner can close). */
    static void handle(Activity a, String raw, Runnable onDone) {
        String t = raw.trim();
        switch (QrRouter.classify(t)) {
            case AUTH:
            case AUTH_EXPORT:
                QrScanActivity.pending = t;
                QrScanActivity.pendingTag = "auth-scan";
                a.startActivity(new Intent(a, AuthActivity.class));
                onDone.run();
                return;
            case VIETQR:
                QrScanActivity.pending = t;
                QrScanActivity.pendingTag = "money-scan";
                a.startActivity(new Intent(a, MoneyActivity.class));
                onDone.run();
                return;
            case PAYMENT: {
                EmvQr.Info i = EmvQr.parseUpi(t) != null ? EmvQr.parseUpi(t) : EmvQr.parse(t);
                menu(a, "Payment code", EmvQr.describe(i) + "\n\nPlain does not pay. Send it to a bank or wallet app and check the details there.",
                        new String[]{"Send to app", "Copy the code"}, new Runnable[]{
                                () -> sendToApp(a, t, null, null),
                                () -> DeviceSearch.copyText(a, "Payment code", t)}, onDone);
                return;
            }
            case URL:
                menu(a, "Link", "Goes to " + QrRouter.hostOf(t) + "\n" + t, new String[]{"Open it", "Copy"}, new Runnable[]{
                        () -> view(a, Uri.parse(t)), () -> DeviceSearch.copyText(a, "Link", t)}, onDone);
                return;
            case WIFI: {
                QrRouter.Wifi w = QrRouter.parseWifi(t);
                if (w == null) { text(a, t, onDone); return; }
                menu(a, "Wi-Fi " + w.ssid, (w.password.isEmpty() ? "Open network" : "Password: " + w.password) + (w.hidden ? "\nHidden network" : ""),
                        new String[]{"Copy password", "Open Wi-Fi settings"}, new Runnable[]{
                                () -> FeatureUi.copySensitive(a, "Wi-Fi password", w.password),
                                () -> a.startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS))}, onDone);
                return;
            }
            case PHONE: {
                String n = QrRouter.numberOf(t);
                menu(a, "Phone number", n, new String[]{"Call", "Message", "Copy"}, new Runnable[]{
                        () -> view(a, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(n)))),
                        () -> view(a, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(n)))),
                        () -> DeviceSearch.copyText(a, "Number", n)}, onDone);
                return;
            }
            case SMS: {
                String n = QrRouter.numberOf(t);
                menu(a, "Text message", n + "\n" + t, new String[]{"Open messages", "Copy number"}, new Runnable[]{
                        () -> view(a, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(n)))),
                        () -> DeviceSearch.copyText(a, "Number", n)}, onDone);
                return;
            }
            case EMAIL: {
                String addr = QrRouter.numberOf(t);
                menu(a, "Email", addr, new String[]{"Write an email", "Copy address"}, new Runnable[]{
                        () -> view(a, new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + addr))),
                        () -> DeviceSearch.copyText(a, "Email", addr)}, onDone);
                return;
            }
            case GEO:
                menu(a, "Place", t, new String[]{"Show on a map", "Copy"}, new Runnable[]{
                        () -> view(a, Uri.parse(t)), () -> DeviceSearch.copyText(a, "Place", t)}, onDone);
                return;
            case CONTACT: {
                QrRouter.Contact c = QrRouter.parseContact(t);
                menu(a, c.name.isEmpty() ? "Contact" : c.name, (c.phone.isEmpty() ? "" : c.phone + "\n") + (c.email.isEmpty() ? "" : c.email),
                        new String[]{"Add to contacts", "Copy"}, new Runnable[]{() -> {
                            Intent i = new Intent(ContactsContract.Intents.Insert.ACTION).setType(ContactsContract.RawContacts.CONTENT_TYPE)
                                    .putExtra(ContactsContract.Intents.Insert.NAME, c.name)
                                    .putExtra(ContactsContract.Intents.Insert.PHONE, c.phone)
                                    .putExtra(ContactsContract.Intents.Insert.EMAIL, c.email)
                                    .putExtra(ContactsContract.Intents.Insert.COMPANY, c.org);
                            view(a, i);
                        }, () -> DeviceSearch.copyText(a, "Contact", t)}, onDone);
                return;
            }
            default:
                text(a, t, onDone);
        }
    }

    /** Another app takes the payment: open any app you choose, share the QR as a picture, or copy a number. */
    static void sendToApp(Activity a, String raw, String copyLabel, String copyValue) {
        String saved = MoneyAccount.bankApp(a);
        List<String> labels = new ArrayList<>();
        List<VaultUi.Choice> acts = new ArrayList<>();
        if (saved != null && a.getPackageManager().getLaunchIntentForPackage(saved) != null) {
            labels.add("Open " + FeatureUi.appLabel(a, saved));
            acts.add(() -> launch(a, saved));
        }
        if (saved != null && acceptsPicture(a, saved)) {
            labels.add("Send the QR picture to " + FeatureUi.appLabel(a, saved));
            acts.add(() -> sendPicture(a, raw, saved));
        }
        labels.add("Choose an app to open");
        acts.add(() -> FeatureUi.pickApp(a, "Which app?", pkg -> {
            MoneyAccount.setBankApp(a, pkg);
            if (acceptsPicture(a, pkg)) {
                VaultUi.menu(a, FeatureUi.appLabel(a, pkg), new String[]{"Send the QR picture to it", "Just open it"},
                        new VaultUi.Choice[]{() -> sendPicture(a, raw, pkg), () -> launch(a, pkg)});
            } else {
                launch(a, pkg);
            }
        }));
        labels.add("Share the QR as a picture");
        acts.add(() -> shareQr(a, raw));
        if (copyValue != null) { labels.add("Copy " + copyLabel); acts.add(() -> DeviceSearch.copyText(a, "Copied", copyValue)); }
        VaultUi.menu(a, "Send to", labels.toArray(new String[0]), acts.toArray(new VaultUi.Choice[0]));
    }

    /** Whether the app takes a shared picture. Many bank and wallet apps do not; the list of those that do is the phone's, not mine. */
    static boolean acceptsPicture(Activity a, String pkg) {
        Intent probe = new Intent(Intent.ACTION_SEND).setType("image/png").setPackage(pkg);
        return !a.getPackageManager().queryIntentActivities(probe, 0).isEmpty();
    }

    static void sendPicture(Activity a, String raw, String pkg) {
        try {
            java.io.File f = qrFile(a, raw);
            android.net.Uri uri = PlainFileProvider.uriFor(a.getPackageName() + ".files", f);
            Intent i = new Intent(Intent.ACTION_SEND).setType("image/png").setPackage(pkg)
                    .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(a, "That app did not take the picture", Toast.LENGTH_SHORT).show();
        }
    }

    private static java.io.File qrFile(Activity a, String raw) throws java.io.IOException {
        boolean[][] m = QrCodec.encode(raw);
        int scale = Math.max(4, 512 / m.length), n = m.length * scale;
        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(
                QrCodec.toPixels(m, scale, 0xFF000000, 0xFFFFFFFF), n, n, android.graphics.Bitmap.Config.ARGB_8888);
        java.io.File dir = new java.io.File(a.getCacheDir(), "export");
        dir.mkdirs();
        java.io.File f = new java.io.File(dir, "qr.png");
        try (java.io.FileOutputStream os = new java.io.FileOutputStream(f)) { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, os); }
        return f;
    }

    private static void launch(Activity a, String pkg) {
        Intent i = a.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return;
        try { GatedLaunch.start(a, i); } catch (Exception e) { Toast.makeText(a, "Could not open it", Toast.LENGTH_SHORT).show(); }
    }

    static void shareQr(Activity a, String raw) {
        try {
            boolean[][] m = QrCodec.encode(raw);
            int scale = Math.max(4, 512 / m.length), n = m.length * scale;
            android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(
                    QrCodec.toPixels(m, scale, 0xFF000000, 0xFFFFFFFF), n, n, android.graphics.Bitmap.Config.ARGB_8888);
            java.io.File dir = new java.io.File(a.getCacheDir(), "export");
            dir.mkdirs();
            java.io.File f = new java.io.File(dir, "qr.png");
            try (java.io.FileOutputStream os = new java.io.FileOutputStream(f)) { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, os); }
            DeviceSearch.shareFile(a, f);
        } catch (Exception e) {
            Toast.makeText(a, "Could not make the picture", Toast.LENGTH_SHORT).show();
        }
    }

    private static void text(Activity a, String t, Runnable onDone) {
        menu(a, "Text", t.length() > 400 ? t.substring(0, 400) + "..." : t, new String[]{"Copy", "Search the web"}, new Runnable[]{
                () -> DeviceSearch.copyText(a, "QR text", t),
                () -> view(a, Uri.parse("https://duckduckgo.com/?q=" + Uri.encode(t)))}, onDone);
    }

    private static void view(Activity a, Uri uri) { view(a, new Intent(Intent.ACTION_VIEW, uri)); }

    private static void view(Activity a, Intent i) {
        try { GatedLaunch.start(a, i); }
        catch (Exception e) { Toast.makeText(a, "No app can do that", Toast.LENGTH_SHORT).show(); }
    }

    private static void menu(Activity a, String title, String detail, String[] labels, Runnable[] acts, Runnable onDone) {
        List<String> l = new ArrayList<>(java.util.Arrays.asList(labels));
        List<String> d = new ArrayList<>();
        for (int i = 0; i < l.size(); i++) d.add(i == 0 ? detail : null);
        VaultUi.Choice[] c = new VaultUi.Choice[acts.length + 1];
        for (int i = 0; i < acts.length; i++) { final Runnable r = acts[i]; c[i] = () -> { r.run(); onDone.run(); }; }
        l.add("Close");
        d.add(null);
        c[acts.length] = onDone::run;
        VaultUi.menu(a, title, l.toArray(new String[0]), d.toArray(new String[0]), c);
    }
}
