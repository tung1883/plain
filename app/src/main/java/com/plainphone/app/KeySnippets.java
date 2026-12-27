package com.plainphone.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;

/** Short saved texts for the keyboard's ";name" commands. */
final class KeySnippets {

    private KeySnippets() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("key_snippets", Context.MODE_PRIVATE);
    }

    static Map<String, String> all(Context c) {
        Map<String, String> out = new TreeMap<>();
        try {
            JSONObject o = new JSONObject(prefs(c).getString("all", "{}"));
            for (Iterator<String> i = o.keys(); i.hasNext(); ) {
                String k = i.next();
                out.put(k, o.optString(k));
            }
        } catch (JSONException ignored) { }
        return out;
    }

    static void put(Context c, String name, String text) {
        Map<String, String> all = all(c);
        all.put(name, text);
        write(c, all);
    }

    static void remove(Context c, String name) {
        Map<String, String> all = all(c);
        if (all.remove(name) != null) write(c, all);
    }

    private static void write(Context c, Map<String, String> all) {
        JSONObject o = new JSONObject();
        try { for (Map.Entry<String, String> e : all.entrySet()) o.put(e.getKey(), e.getValue()); }
        catch (JSONException ignored) { }
        prefs(c).edit().putString("all", o.toString()).apply();
    }
}
