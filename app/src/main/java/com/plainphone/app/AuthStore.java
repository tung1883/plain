package com.plainphone.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The authenticator's accounts: one JSON file, {@code files/authenticator.json}, whose secrets are
 * each sealed with {@link SecretBox}. The file holds names, algorithm and sealed secrets only, so
 * a copy of it alone gives no codes.
 */
final class AuthStore {

    private AuthStore() {}

    /** An account with its secret in the clear, in memory only. */
    static final class Account {
        String id = UUID.randomUUID().toString();
        OtpUri uri = new OtpUri();

        String code(long unixSeconds) {
            byte[] key = Base32.decode(uri.secret);
            if (key == null) return "";
            return Totp.code(key, unixSeconds, uri.period, uri.algorithm, uri.digits);
        }
    }

    /** Seals and opens one string; the app uses the Keystore, tests use a fixed key. */
    interface Sealer {
        String seal(String plain) throws GeneralSecurityException;
        String open(String sealed) throws GeneralSecurityException;
    }

    static final Sealer KEYSTORE = new Sealer() {
        public String seal(String plain) throws GeneralSecurityException { return SecretBox.sealString(plain); }
        public String open(String sealed) throws GeneralSecurityException { return SecretBox.openString(sealed); }
    };

    private static File file(Context c) { return new File(c.getFilesDir(), "authenticator.json"); }

    static synchronized List<Account> load(Context c) {
        File f = file(c);
        if (!f.exists()) return new ArrayList<>();
        try {
            return fromJson(new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8), KEYSTORE);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    static synchronized boolean save(Context c, List<Account> accounts) {
        try {
            File f = file(c);
            File tmp = new File(f.getPath() + ".tmp");
            java.nio.file.Files.write(tmp.toPath(), toJson(accounts, KEYSTORE).getBytes(StandardCharsets.UTF_8));
            return tmp.renameTo(f) || (f.delete() && tmp.renameTo(f));
        } catch (Exception e) {
            return false;
        }
    }

    // --- JSON (pure) -------------------------------------------------------------

    static String toJson(List<Account> accounts, Sealer sealer) throws JSONException, GeneralSecurityException {
        JSONArray arr = new JSONArray();
        for (Account a : accounts) {
            JSONObject o = new JSONObject();
            o.put("id", a.id);
            o.put("issuer", a.uri.issuer);
            o.put("account", a.uri.account);
            o.put("secret", sealer.seal(a.uri.secret));
            o.put("algorithm", a.uri.algorithm);
            o.put("digits", a.uri.digits);
            o.put("period", a.uri.period);
            arr.put(o);
        }
        return new JSONObject().put("version", 1).put("accounts", arr).toString();
    }

    static List<Account> fromJson(String json, Sealer sealer) throws JSONException {
        List<Account> out = new ArrayList<>();
        JSONArray arr = new JSONObject(json).optJSONArray("accounts");
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            try {
                Account a = new Account();
                a.id = o.optString("id", a.id);
                a.uri.issuer = o.optString("issuer");
                a.uri.account = o.optString("account");
                a.uri.secret = sealer.open(o.getString("secret"));
                a.uri.algorithm = o.optString("algorithm", "SHA1");
                a.uri.digits = o.optInt("digits", 6);
                a.uri.period = o.optInt("period", 30);
                if (a.uri.valid()) out.add(a);
            } catch (GeneralSecurityException | IllegalArgumentException skip) {
                // an account whose secret cannot be opened is left out, not shown with a wrong code
            }
        }
        return out;
    }

    // --- export / import (pure) -----------------------------------------------------

    /** Every account as a list of otpauth links, sealed with the passphrase. */
    static byte[] export(List<Account> accounts, char[] passphrase) throws GeneralSecurityException, JSONException {
        JSONArray arr = new JSONArray();
        for (Account a : accounts) arr.put(a.uri.toUri());
        byte[] plain = new JSONObject().put("plain-authenticator", 1).put("links", arr).toString()
                .getBytes(StandardCharsets.UTF_8);
        return SecretBox.sealWithPassphrase(passphrase, plain);
    }

    /** Throws {@link GeneralSecurityException} for a wrong passphrase or a damaged file. */
    static List<Account> importFile(byte[] file, char[] passphrase) throws GeneralSecurityException {
        byte[] plain = SecretBox.openWithPassphrase(passphrase, file);
        try {
            JSONArray arr = new JSONObject(new String(plain, StandardCharsets.UTF_8)).getJSONArray("links");
            List<Account> out = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                OtpUri u = OtpUri.parse(arr.getString(i));
                if (u == null) continue;
                Account a = new Account();
                a.uri = u;
                out.add(a);
            }
            return out;
        } catch (JSONException e) {
            throw new GeneralSecurityException("not an authenticator export");
        }
    }

    /** Adds {@code incoming} to {@code into}, skipping an account that is already there. Returns how many were added. */
    static int merge(List<Account> into, List<Account> incoming) {
        int added = 0;
        for (Account n : incoming) {
            boolean have = false;
            for (Account a : into) {
                if (a.uri.secret.equals(n.uri.secret) && a.uri.issuer.equals(n.uri.issuer)
                        && a.uri.account.equals(n.uri.account)) { have = true; break; }
            }
            if (!have) { into.add(n); added++; }
        }
        return added;
    }

    /** Accounts whose title contains every word of {@code query}, case-insensitive. */
    static List<Account> filter(List<Account> all, String query) {
        String[] words = query == null ? new String[0] : query.toLowerCase(java.util.Locale.ROOT).trim().split("\\s+");
        List<Account> out = new ArrayList<>();
        for (Account a : all) {
            String t = a.uri.title().toLowerCase(java.util.Locale.ROOT);
            boolean ok = true;
            for (String w : words) if (!w.isEmpty() && !t.contains(w)) { ok = false; break; }
            if (ok) out.add(a);
        }
        return out;
    }

    /** Best match for a typed name like "github" (used by the keyboard command): title contains it, shortest first. */
    static List<Account> matching(List<Account> all, String name) {
        List<Account> out = filter(all, name);
        out.sort((x, y) -> x.uri.title().length() - y.uri.title().length());
        return out;
    }
}
