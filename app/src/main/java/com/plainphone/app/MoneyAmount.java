package com.plainphone.app;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads and writes đồng amounts the way people type them: {@code 35k}, {@code 1.2tr}, {@code 1tr2},
 * {@code 45.000}, {@code 45,000đ}, {@code 2 triệu}. Whole đồng only (no coins). Used by the money
 * screen, search capture and the keyboard commands.
 */
final class MoneyAmount {

    private MoneyAmount() {}

    private static final Pattern WITH_UNIT = Pattern.compile(
            "^(\\d+(?:[.,]\\d+)?)(k|nghin|ngan|tr|m|trieu|ty|b)(\\d+)?$");
    private static final Pattern GROUPED = Pattern.compile("^\\d{1,3}(?:[.,]\\d{3})+$");
    private static final Pattern PLAIN = Pattern.compile("^\\d+$");

    /** The amount in đồng, or -1 if the text is not an amount. Zero is not an amount. */
    static long parse(String text) {
        if (text == null) return -1;
        String s = fold(text);
        s = s.replaceAll("(vnd|dong|d)$", "").trim();
        if (s.isEmpty()) return -1;
        Matcher m = WITH_UNIT.matcher(s);
        if (m.matches()) {
            double unit = unit(m.group(2));
            String num = m.group(1).replace(',', '.');
            double base;
            try { base = Double.parseDouble(num); } catch (NumberFormatException e) { return -1; }
            if (m.group(3) != null) {
                // "1tr2" = 1.2tr, "35k5" = 35.5k
                try { base += Double.parseDouble("0." + m.group(3)); } catch (NumberFormatException e) { return -1; }
            }
            long v = Math.round(base * unit);
            return v > 0 ? v : -1;
        }
        if (GROUPED.matcher(s).matches()) {
            long v = Long.parseLong(s.replaceAll("[.,]", ""));
            return v > 0 ? v : -1;
        }
        if (PLAIN.matcher(s).matches()) {
            try {
                long v = Long.parseLong(s);
                return v > 0 ? v : -1;
            } catch (NumberFormatException e) { return -1; }
        }
        return -1;
    }

    private static double unit(String u) {
        switch (u) {
            case "k": case "nghin": case "ngan": return 1_000d;
            case "tr": case "m": case "trieu": return 1_000_000d;
            default: return 1_000_000_000d;
        }
    }

    /** Lower case, no accents, no spaces. */
    private static String fold(String s) {
        String d = java.text.Normalizer.normalize(s.toLowerCase(java.util.Locale.ROOT).replace('đ', 'd'),
                java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return d.replaceAll("\\s+", "");
    }

    /** "35.000đ" */
    static String format(long dong) {
        String digits = Long.toString(Math.abs(dong));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) sb.append('.');
            sb.append(digits.charAt(i));
        }
        return (dong < 0 ? "-" : "") + sb + "đ";
    }

    /** Splits "35k coffee" or "coffee 35k" into the amount and the rest. Returns null if no amount is in it. */
    static Parsed split(String text) {
        if (text == null) return null;
        String[] words = text.trim().split("\\s+");
        for (int i = 0; i < words.length; i++) {
            // "2 triệu": a number followed by a unit word is one amount
            if (i + 1 < words.length && words[i + 1].matches("(?iu)k|nghìn|nghin|ngàn|ngan|tr|m|triệu|trieu|tỷ|ty|b")) {
                long joined = parse(words[i] + words[i + 1]);
                if (joined > 0) return new Parsed(joined, without(words, i, i + 1));
            }
            long v = parse(words[i]);
            if (v > 0) return new Parsed(v, without(words, i, i));
        }
        return null;
    }

    private static String without(String[] words, int from, int to) {
        StringBuilder rest = new StringBuilder();
        for (int j = 0; j < words.length; j++) if (j < from || j > to) rest.append(words[j]).append(' ');
        return rest.toString().trim();
    }

    static final class Parsed {
        final long amount;
        final String rest;
        Parsed(long amount, String rest) { this.amount = amount; this.rest = rest; }
    }
}
