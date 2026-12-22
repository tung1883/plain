package com.plainphone.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

/** "My account" for payment QR codes: bank BIN, number and name, sealed with {@link SecretBox}. */
final class MoneyAccount {

    String bin = "";
    String number = "";
    String name = "";

    boolean set() { return !bin.isEmpty() && !number.isEmpty(); }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("money", Context.MODE_PRIVATE);
    }

    static MoneyAccount load(Context c) {
        MoneyAccount a = new MoneyAccount();
        String sealed = prefs(c).getString("account", null);
        if (sealed == null) return a;
        try {
            JSONObject o = new JSONObject(SecretBox.openString(sealed));
            a.bin = o.optString("bin");
            a.number = o.optString("number");
            a.name = o.optString("name");
        } catch (Exception e) {
            return new MoneyAccount();
        }
        return a;
    }

    boolean save(Context c) {
        try {
            String json = new JSONObject().put("bin", bin).put("number", number).put("name", name).toString();
            prefs(c).edit().putString("account", SecretBox.sealString(json)).apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static void clear(Context c) { prefs(c).edit().remove("account").apply(); }

    /** The app chosen to open for paying, or null. */
    static String bankApp(Context c) { return prefs(c).getString("bank_app", null); }

    static void setBankApp(Context c, String pkg) { prefs(c).edit().putString("bank_app", pkg).apply(); }

    /** Set once the owner has checked a generated QR in their bank app. */
    static boolean verified(Context c) { return prefs(c).getBoolean("verified", false); }

    static void setVerified(Context c, boolean v) { prefs(c).edit().putBoolean("verified", v).apply(); }
}
