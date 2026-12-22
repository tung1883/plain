package com.plainphone.app;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;

/** One authenticator account, as written in an {@code otpauth://totp/...} link. */
final class OtpUri {

    String issuer = "";
    String account = "";
    String secret = "";          // base32, upper-case, no spaces
    String algorithm = "SHA1";
    int digits = 6;
    int period = 30;

    /** Parses a link; returns null if it is not a usable time-based account. */
    static OtpUri parse(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (!t.regionMatches(true, 0, "otpauth://totp/", 0, 15)) return null;
        String rest = t.substring(15);
        String label = rest, query = "";
        int q = rest.indexOf('?');
        if (q >= 0) { label = rest.substring(0, q); query = rest.substring(q + 1); }
        OtpUri u = new OtpUri();
        label = dec(label);
        int colon = label.indexOf(':');
        if (colon >= 0) {
            u.issuer = label.substring(0, colon).trim();
            u.account = label.substring(colon + 1).trim();
        } else {
            u.account = label.trim();
        }
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq < 0) continue;
            String k = pair.substring(0, eq).toLowerCase(java.util.Locale.ROOT);
            String v = dec(pair.substring(eq + 1));
            switch (k) {
                case "secret": u.secret = v.replaceAll("[\\s-]", "").toUpperCase(java.util.Locale.ROOT); break;
                case "issuer": if (!v.isEmpty()) u.issuer = v.trim(); break;
                case "algorithm": u.algorithm = v.toUpperCase(java.util.Locale.ROOT).replace("-", ""); break;
                case "digits": u.digits = intOr(v, 6); break;
                case "period": u.period = intOr(v, 30); break;
                default: break;
            }
        }
        return u.valid() ? u : null;
    }

    boolean valid() {
        byte[] key = Base32.decode(secret);
        return key != null && key.length > 0
                && (algorithm.equals("SHA1") || algorithm.equals("SHA256") || algorithm.equals("SHA512"))
                && (digits >= 6 && digits <= 8) && period >= 1 && period <= 300;
    }

    /** A link other authenticator apps can read. */
    String toUri() {
        String label = issuer.isEmpty() ? enc(account) : enc(issuer) + ":" + enc(account);
        StringBuilder sb = new StringBuilder("otpauth://totp/").append(label)
                .append("?secret=").append(secret);
        if (!issuer.isEmpty()) sb.append("&issuer=").append(enc(issuer));
        if (!algorithm.equals("SHA1")) sb.append("&algorithm=").append(algorithm);
        if (digits != 6) sb.append("&digits=").append(digits);
        if (period != 30) sb.append("&period=").append(period);
        return sb.toString();
    }

    /** "GitHub: me@x.com", or whichever half is present. */
    String title() {
        if (issuer.isEmpty()) return account;
        if (account.isEmpty()) return issuer;
        return issuer + ": " + account;
    }

    private static int intOr(String v, int fallback) {
        try { return Integer.parseInt(v.trim()); } catch (NumberFormatException e) { return fallback; }
    }

    private static String dec(String s) {
        try { return URLDecoder.decode(s.replace("+", "%2B"), "UTF-8"); }
        catch (UnsupportedEncodingException | IllegalArgumentException e) { return s; }
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8").replace("+", "%20"); }
        catch (UnsupportedEncodingException e) { return s; }
    }
}
