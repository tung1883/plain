package com.plainphone.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns a map style into a dark one by flipping the lightness of every colour in it. */
final class MapDark {

    private MapDark() {}

    private static final Pattern HEX = Pattern.compile("^#([0-9a-fA-F]{6}|[0-9a-fA-F]{3})$");
    private static final Pattern RGB = Pattern.compile("^rgba?\\(\\s*(\\d+)\\s*,\\s*(\\d+)\\s*,\\s*(\\d+)\\s*(?:,\\s*([0-9.]+)\\s*)?\\)$");
    private static final Pattern HSL = Pattern.compile("^hsla?\\(\\s*([0-9.]+)\\s*,\\s*([0-9.]+)%\\s*,\\s*([0-9.]+)%\\s*(?:,\\s*([0-9.]+)\\s*)?\\)$");

    static String apply(String styleJson) {
        try {
            JSONObject style = new JSONObject(styleJson);
            JSONArray layers = style.getJSONArray("layers");
            for (int i = 0; i < layers.length(); i++) {
                JSONObject layer = layers.getJSONObject(i);
                for (String group : new String[]{"paint"}) {
                    JSONObject paint = layer.optJSONObject(group);
                    if (paint == null) continue;
                    java.util.Iterator<String> keys = paint.keys();
                    java.util.List<String> names = new java.util.ArrayList<>();
                    while (keys.hasNext()) names.add(keys.next());
                    for (String k : names) {
                        if (k.endsWith("color")) paint.put(k, walk(paint.get(k)));
                    }
                }
            }
            return style.toString();
        } catch (Exception e) {
            return styleJson;   // unreadable style: leave the map as it was
        }
    }

    private static Object walk(Object v) throws Exception {
        if (v instanceof String) return flip((String) v);
        if (v instanceof JSONArray) {
            JSONArray a = (JSONArray) v, out = new JSONArray();
            for (int i = 0; i < a.length(); i++) out.put(walk(a.get(i)));
            return out;
        }
        if (v instanceof JSONObject) {
            JSONObject o = (JSONObject) v, out = new JSONObject();
            java.util.Iterator<String> keys = o.keys();
            while (keys.hasNext()) { String k = keys.next(); out.put(k, walk(o.get(k))); }
            return out;
        }
        return v;
    }

    /** A colour with its lightness mirrored, kept off pure black and white; anything else is left alone. */
    static String flip(String c) {
        double r, g, b, a = 1;
        Matcher m = HEX.matcher(c);
        if (m.matches()) {
            String h = m.group(1);
            if (h.length() == 3) h = "" + h.charAt(0) + h.charAt(0) + h.charAt(1) + h.charAt(1) + h.charAt(2) + h.charAt(2);
            r = Integer.parseInt(h.substring(0, 2), 16) / 255.0;
            g = Integer.parseInt(h.substring(2, 4), 16) / 255.0;
            b = Integer.parseInt(h.substring(4, 6), 16) / 255.0;
        } else if ((m = RGB.matcher(c)).matches()) {
            r = Integer.parseInt(m.group(1)) / 255.0;
            g = Integer.parseInt(m.group(2)) / 255.0;
            b = Integer.parseInt(m.group(3)) / 255.0;
            if (m.group(4) != null) a = Double.parseDouble(m.group(4));
        } else if ((m = HSL.matcher(c)).matches()) {
            double[] rgb = hslToRgb(Double.parseDouble(m.group(1)) / 360, Double.parseDouble(m.group(2)) / 100, Double.parseDouble(m.group(3)) / 100);
            r = rgb[0]; g = rgb[1]; b = rgb[2];
            if (m.group(4) != null) a = Double.parseDouble(m.group(4));
        } else {
            return c;
        }
        double[] hsl = rgbToHsl(r, g, b);
        double l = Math.max(0.07, Math.min(0.93, 1 - hsl[2]));
        double s = hsl[1] * 0.85;
        double[] out = hslToRgb(hsl[0], s, l);
        return String.format(java.util.Locale.US, "rgba(%d,%d,%d,%.3f)", Math.round(out[0] * 255), Math.round(out[1] * 255), Math.round(out[2] * 255), a);
    }

    private static double[] rgbToHsl(double r, double g, double b) {
        double max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        double l = (max + min) / 2, h = 0, s = 0, d = max - min;
        if (d > 1e-9) {
            s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
            if (max == r) h = ((g - b) / d + (g < b ? 6 : 0)) / 6;
            else if (max == g) h = ((b - r) / d + 2) / 6;
            else h = ((r - g) / d + 4) / 6;
        }
        return new double[]{h, s, l};
    }

    private static double[] hslToRgb(double h, double s, double l) {
        if (s < 1e-9) return new double[]{l, l, l};
        double q = l < 0.5 ? l * (1 + s) : l + s - l * s, p = 2 * l - q;
        return new double[]{hue(p, q, h + 1.0 / 3), hue(p, q, h), hue(p, q, h - 1.0 / 3)};
    }

    private static double hue(double p, double q, double t) {
        if (t < 0) t += 1;
        if (t > 1) t -= 1;
        if (t < 1.0 / 6) return p + (q - p) * 6 * t;
        if (t < 0.5) return q;
        if (t < 2.0 / 3) return p + (q - p) * (2.0 / 3 - t) * 6;
        return p;
    }
}
