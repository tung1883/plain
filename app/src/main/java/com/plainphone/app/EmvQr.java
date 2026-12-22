package com.plainphone.app;

import java.util.Locale;
import java.util.Map;

/**
 * Any EMVCo merchant-presented payment QR (the standard behind VietQR, VNPay, PromptPay, PayNow, QRIS,
 * DuitNow, KHQR and most wallets): checksum checked, then the plain facts shown: who is asking to be
 * paid, how much, in what currency. Also UPI links. It only reads: Plain never pays, and it does not
 * pretend to know a scheme it does not recognise.
 */
final class EmvQr {

    private EmvQr() {}

    static final class Info {
        String scheme = "";       // "" when the scheme is not one this knows by name
        String guid = "";
        String merchant = "";
        String city = "";
        String country = "";
        String currency = "";     // ISO code, or the numeric code when unknown
        long amountMinor;         // not used for display; see amountText
        String amountText = "";   // as in the code ("50000", "12.50"), "" when the payer enters it
        String reference = "";
        boolean upi;
        String payee = "";        // UPI address
    }

    static String currencyOf(String numeric) {
        switch (numeric == null ? "" : numeric) {
            case "704": return "VND";
            case "764": return "THB";
            case "702": return "SGD";
            case "360": return "IDR";
            case "458": return "MYR";
            case "116": return "KHR";
            case "608": return "PHP";
            case "356": return "INR";
            case "840": return "USD";
            case "978": return "EUR";
            case "156": return "CNY";
            default: return numeric == null ? "" : numeric;
        }
    }

    /** Schemes recognised by the identifier inside their merchant account field. */
    static String schemeOf(String guid) {
        String g = guid == null ? "" : guid.toUpperCase(Locale.ROOT);
        if (g.equals("A000000727")) return "VietQR (NAPAS)";
        if (g.startsWith("A00000067701")) return "PromptPay";
        if (g.startsWith("SG.PAYNOW")) return "PayNow";
        if (g.startsWith("ID.CO.QRIS")) return "QRIS";
        if (g.startsWith("A000000615")) return "UnionPay";
        return "";
    }

    /** The facts in an EMV payment QR, or null if the text is not one (or its checksum fails). */
    static Info parse(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (!VietQr.checksumOk(t)) return null;
        Map<String, String> top = VietQr.tlv(t);
        if (top == null || !"01".equals(top.get("00"))) return null;
        Info i = new Info();
        for (int tag = 2; tag <= 51; tag++) {
            String k = String.format(Locale.ROOT, "%02d", tag);
            String v = top.get(k);
            if (v == null) continue;
            Map<String, String> sub = VietQr.tlv(v);
            if (sub == null || sub.get("00") == null) continue;
            i.guid = sub.get("00");
            i.scheme = schemeOf(i.guid);
            break;
        }
        i.currency = currencyOf(top.get("53"));
        i.country = top.getOrDefault("58", "");
        i.merchant = top.getOrDefault("59", "");
        i.city = top.getOrDefault("60", "");
        i.amountText = top.getOrDefault("54", "");
        Map<String, String> extra = top.get("62") == null ? null : VietQr.tlv(top.get("62"));
        if (extra != null) i.reference = extra.getOrDefault("08", extra.getOrDefault("05", ""));
        return i;
    }

    /** upi://pay?pa=name@bank&pn=Name&am=10&cu=INR&tn=note */
    static Info parseUpi(String text) {
        if (text == null || !text.trim().toLowerCase(Locale.ROOT).startsWith("upi://pay")) return null;
        Map<String, String> q = query(text.trim());
        String pa = q.get("pa");
        if (pa == null || pa.isEmpty()) return null;
        Info i = new Info();
        i.upi = true;
        i.scheme = "UPI";
        i.payee = pa;
        i.merchant = q.getOrDefault("pn", "");
        i.amountText = q.getOrDefault("am", "");
        i.currency = q.getOrDefault("cu", "INR");
        i.reference = q.getOrDefault("tn", "");
        return i;
    }

    private static Map<String, String> query(String url) {
        Map<String, String> out = new java.util.HashMap<>();
        int qm = url.indexOf('?');
        if (qm < 0) return out;
        for (String pair : url.substring(qm + 1).split("&")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            try {
                out.put(pair.substring(0, eq), java.net.URLDecoder.decode(pair.substring(eq + 1).replace("+", "%2B"), "UTF-8"));
            } catch (java.io.UnsupportedEncodingException | IllegalArgumentException ignored) { }
        }
        return out;
    }

    /** Lines for a result screen. */
    static String describe(Info i) {
        StringBuilder sb = new StringBuilder();
        if (!i.scheme.isEmpty()) sb.append(i.scheme).append('\n');
        if (!i.merchant.isEmpty()) sb.append("To: ").append(i.merchant).append(i.city.isEmpty() ? "" : ", " + i.city).append('\n');
        if (!i.payee.isEmpty()) sb.append("Address: ").append(i.payee).append('\n');
        sb.append(i.amountText.isEmpty() ? "Amount: you enter it in the app" : "Amount: " + i.amountText + " " + i.currency).append('\n');
        if (!i.reference.isEmpty()) sb.append("Note: ").append(i.reference).append('\n');
        if (i.scheme.isEmpty() && !i.upi && !i.guid.isEmpty()) sb.append("Scheme id: ").append(i.guid).append('\n');
        return sb.toString().trim();
    }
}
