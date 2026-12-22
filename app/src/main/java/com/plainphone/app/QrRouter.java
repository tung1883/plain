package com.plainphone.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Decides what a scanned QR code is about, and reads the parts of the kinds that carry several fields. */
final class QrRouter {

    private QrRouter() {}

    enum Kind { AUTH, AUTH_EXPORT, VIETQR, PAYMENT, WIFI, URL, PHONE, SMS, EMAIL, GEO, CONTACT, TEXT }

    static Kind classify(String raw) {
        if (raw == null) return Kind.TEXT;
        String t = raw.trim();
        String l = t.toLowerCase(Locale.ROOT);
        if (OtpMigration.isMigration(t)) return Kind.AUTH_EXPORT;
        if (l.startsWith("otpauth://totp/")) return Kind.AUTH;
        if (VietQr.checksumOk(t) && VietQr.decode(t) != null) return Kind.VIETQR;
        if (EmvQr.parseUpi(t) != null || EmvQr.parse(t) != null) return Kind.PAYMENT;
        if (l.startsWith("wifi:")) return Kind.WIFI;
        if (l.startsWith("tel:")) return Kind.PHONE;
        if (l.startsWith("smsto:") || l.startsWith("sms:")) return Kind.SMS;
        if (l.startsWith("mailto:") || l.startsWith("matmsg:")) return Kind.EMAIL;
        if (l.startsWith("geo:")) return Kind.GEO;
        if (l.startsWith("begin:vcard")) return Kind.CONTACT;
        if ((l.startsWith("http://") || l.startsWith("https://")) && !t.contains(" ")) return Kind.URL;
        return Kind.TEXT;
    }

    // --- Wi-Fi: WIFI:T:WPA;S:name;P:secret;H:false;; with \ before ; : , " \ ----------------------

    static final class Wifi {
        String ssid = "", password = "", security = "";
        boolean hidden;
    }

    static Wifi parseWifi(String raw) {
        String t = raw.trim();
        if (!t.regionMatches(true, 0, "WIFI:", 0, 5)) return null;
        Wifi w = new Wifi();
        String body = t.substring(5);
        List<String> parts = splitEscaped(body, ';');
        boolean any = false;
        for (String p : parts) {
            int c = p.indexOf(':');
            if (c <= 0) continue;
            String k = p.substring(0, c).toUpperCase(Locale.ROOT), v = unescape(p.substring(c + 1));
            switch (k) {
                case "S": w.ssid = v; any = true; break;
                case "P": w.password = v; break;
                case "T": w.security = v; break;
                case "H": w.hidden = v.equalsIgnoreCase("true"); break;
                default: break;
            }
        }
        return any ? w : null;
    }

    private static List<String> splitEscaped(String s, char sep) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) { cur.append(c).append(s.charAt(++i)); continue; }
            if (c == sep) { out.add(cur.toString()); cur.setLength(0); } else cur.append(c);
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    private static String unescape(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) c = s.charAt(++i);
            sb.append(c);
        }
        return sb.toString();
    }

    // --- contact card ----------------------------------------------------------------------------------

    static final class Contact {
        String name = "", phone = "", email = "", org = "";
    }

    static Contact parseContact(String raw) {
        Contact c = new Contact();
        for (String line : raw.split("\\r?\\n")) {
            int colon = line.indexOf(':');
            if (colon < 0) continue;
            String key = line.substring(0, colon).toUpperCase(Locale.ROOT);
            String val = line.substring(colon + 1).trim();
            String base = key.contains(";") ? key.substring(0, key.indexOf(';')) : key;
            if (base.equals("FN") && c.name.isEmpty()) c.name = val;
            else if (base.equals("N") && c.name.isEmpty()) {
                String[] n = val.split(";", -1);
                c.name = ((n.length > 1 ? n[1] : "") + " " + n[0]).trim();
            } else if (base.equals("TEL") && c.phone.isEmpty()) c.phone = val;
            else if (base.equals("EMAIL") && c.email.isEmpty()) c.email = val;
            else if (base.equals("ORG") && c.org.isEmpty()) c.org = val.replace(";", " ").trim();
        }
        return c;
    }

    /** The host of a link, shown big so a look-alike address is easier to spot. */
    static String hostOf(String url) {
        try {
            String h = java.net.URI.create(url.trim()).getHost();
            return h == null ? url : h;
        } catch (IllegalArgumentException e) {
            return url;
        }
    }

    /** "tel:+84 912" or "sms:0912?body=hi" to the number part. */
    static String numberOf(String raw) {
        String t = raw.trim();
        int c = t.indexOf(':');
        String rest = c >= 0 ? t.substring(c + 1) : t;
        int q = rest.indexOf('?');
        int s = rest.indexOf(';');
        int end = q >= 0 ? q : rest.length();
        if (s >= 0 && s < end) end = s;
        return rest.substring(0, end).trim();
    }
}
