package com.plainphone.app;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Backs {@link KeyCommands} with the real stores and carries out the tapped suggestion. Text is
 * inserted through the {@link KeyboardRoot.Host}; a picture needs {@link Output#sendImage}.
 */
final class KeyCommandRunner implements KeyCommands.Source {

    /** What the keyboard service gives the runner to put things in the field. */
    interface Output {
        void insert(String text);
        void deleteBefore(int n);
        /** Commit a picture; false if the field would not take it. */
        boolean sendImage(File png);
        void copyImage(File png);
        void startActivity(Intent intent);
    }

    private final Context ctx;
    private final Output out;

    KeyCommandRunner(Context ctx, Output out) {
        this.ctx = ctx;
        this.out = out;
    }

    // --- source -----------------------------------------------------------------------------

    private List<String[]> accountCache = new ArrayList<>();
    private long accountCacheAt;

    /** Read at most every few seconds: this is asked on every key while a command is being typed. */
    @Override
    public List<String[]> accounts() {
        long now = System.currentTimeMillis();
        if (now - accountCacheAt > 3000) {
            List<String[]> list = new ArrayList<>();
            for (AuthStore.Account a : AuthStore.load(ctx)) list.add(new String[]{a.id, a.uri.title()});
            accountCache = list;
            accountCacheAt = now;
        }
        return accountCache;
    }

    @Override public boolean codesLocked() { return Lock.CODES.gateActive(ctx); }
    @Override public boolean moneyLocked() { return Lock.MONEY.gateActive(ctx); }
    @Override public boolean accountSet() { return MoneyAccount.load(ctx).set(); }
    @Override public Map<String, String> snippets() { return KeySnippets.all(ctx); }

    @Override
    public List<String[]> flows() {
        List<String[]> list = new ArrayList<>();
        for (AutoScript s : AutoStore.all(ctx)) if (!s.command.isEmpty()) list.add(new String[]{s.id, s.command, s.name});
        return list;
    }

    // --- run -----------------------------------------------------------------------------------

    /** Carries out {@code s}; {@code typed} is the command text to remove once the result is in. */
    void run(KeyCommands.Suggestion s, String typed) {
        switch (s.kind) {
            case COMPLETE:
                out.deleteBefore(typed.length());
                out.insert(s.text);
                break;
            case SNIPPET:
                out.deleteBefore(typed.length());
                out.insert(s.text);
                break;
            case OTP_CODE: {
                if (Lock.CODES.gateActive(ctx)) { unlock(Lock.CODES); return; }
                for (AuthStore.Account a : AuthStore.load(ctx)) {
                    if (a.id.equals(s.text)) {
                        String code = a.code(System.currentTimeMillis() / 1000);
                        if (code.isEmpty()) return;
                        out.deleteBefore(typed.length());
                        out.insert(code);
                        return;
                    }
                }
                break;
            }
            case QR_IMAGE: {
                if (Lock.MONEY.gateActive(ctx)) { unlock(Lock.MONEY); return; }
                MoneyAccount mine = MoneyAccount.load(ctx);
                if (!mine.set()) return;
                File png = qrFile(VietQr.encode(mine.bin, mine.number, false, s.amount, s.arg, mine.name));
                if (png == null) { toast("Could not make the picture"); return; }
                if (out.sendImage(png)) {
                    out.deleteBefore(typed.length());   // only now that the picture is in
                } else {
                    out.copyImage(png);
                    toast("This field takes no pictures. Copied: paste it where it can go.");
                }
                break;
            }
            case SPEND:
                if (Lock.MONEY.gateActive(ctx)) { unlock(Lock.MONEY); return; }
                Ledger.add(ctx, s.amount, s.arg, null, "keyboard");
                out.deleteBefore(typed.length());
                toast("Recorded " + MoneyAmount.format(s.amount));
                break;
            case ADD_SUB: {
                if (Lock.MONEY.gateActive(ctx)) { unlock(Lock.MONEY); return; }
                Subscriptions.Sub sub = Subscriptions.parseCommand(s.text);
                if (sub == null) return;
                Subscriptions.add(ctx, sub);
                SubReminder.schedule(ctx);
                out.deleteBefore(typed.length());
                toast("Added " + sub.name);
                break;
            }
            case SAVE_SNIPPET:
                KeySnippets.put(ctx, s.arg, s.text);
                out.deleteBefore(typed.length());
                toast("Saved ;" + s.arg);
                break;
            case DELETE_SNIPPET:
                KeySnippets.remove(ctx, s.arg);
                out.deleteBefore(typed.length());
                toast("Forgot ;" + s.arg);
                break;
            case FLOW:
                out.startActivity(new Intent(ctx, AutoScriptActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra(AutoScriptActivity.EXTRA_ID, s.text)
                        .putExtra(AutoScriptActivity.EXTRA_ARGS, s.arg)
                        .putExtra(AutoScriptActivity.EXTRA_RUN, true));
                out.deleteBefore(typed.length());
                break;
            case UNLOCK:
                unlock("codes".equals(s.text) ? Lock.CODES : Lock.MONEY);
                break;
            default:
                break;
        }
    }

    private void unlock(Lock lock) {
        out.startActivity(lock.pinGate(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private void toast(String s) { Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show(); }

    /** A PNG of the code in the shared cache folder, or null. */
    private File qrFile(String text) {
        boolean[][] modules = QrCodec.encode(text);
        if (modules == null) return null;
        try {
            int scale = Math.max(4, 512 / modules.length);
            int n = modules.length * scale;
            Bitmap bmp = Bitmap.createBitmap(QrCodec.toPixels(modules, scale, Color.BLACK, Color.WHITE), n, n, Bitmap.Config.ARGB_8888);
            File dir = new File(ctx.getCacheDir(), PlainFileProvider.ATTACH_DIR);
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) f.delete();
            if (!dir.isDirectory() && !dir.mkdirs()) return null;
            File png = new File(dir, "payment-qr.png");
            try (FileOutputStream os = new FileOutputStream(png)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
            }
            return png;
        } catch (Exception e) {
            return null;
        }
    }
}
