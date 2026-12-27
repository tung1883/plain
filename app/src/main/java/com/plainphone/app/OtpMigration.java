package com.plainphone.app;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the {@code otpauth-migration://offline?data=...} link of Google Authenticator's "Export
 * accounts" QR. The data is a base64 protobuf: a list of accounts (field 1), each with the secret
 * (1, bytes), name (2), issuer (3), algorithm (4), digits (5) and type (6). Only the few fields
 * needed are read, by hand.
 */
final class OtpMigration {

    private OtpMigration() {}

    static boolean isMigration(String text) {
        return text != null && text.trim().regionMatches(true, 0, "otpauth-migration://", 0, 20);
    }

    /** The time-based accounts in the link, or null if the link cannot be read. */
    static List<OtpUri> parse(String text) {
        if (!isMigration(text)) return null;
        String t = text.trim();
        int at = t.indexOf("data=");
        if (at < 0) return null;
        String data = t.substring(at + 5);
        int amp = data.indexOf('&');
        if (amp >= 0) data = data.substring(0, amp);
        try {
            data = java.net.URLDecoder.decode(data.replace("+", "%2B"), "UTF-8");
            return decode(java.util.Base64.getMimeDecoder().decode(data));
        } catch (Exception e) {
            return null;
        }
    }

    static List<OtpUri> decode(byte[] bytes) {
        List<OtpUri> out = new ArrayList<>();
        int[] pos = {0};
        while (pos[0] < bytes.length) {
            int tag = (int) varint(bytes, pos);
            int field = tag >>> 3, wire = tag & 7;
            if (field == 1 && wire == 2) {
                byte[] sub = lengthDelimited(bytes, pos);
                OtpUri u = account(sub);
                if (u != null) out.add(u);
            } else {
                skip(bytes, pos, wire);
            }
        }
        return out;
    }

    private static OtpUri account(byte[] b) {
        int[] pos = {0};
        byte[] secret = null;
        String name = "", issuer = "";
        int algo = 1, digits = 1, type = 2;
        while (pos[0] < b.length) {
            int tag = (int) varint(b, pos);
            int field = tag >>> 3, wire = tag & 7;
            if (wire == 2) {
                byte[] v = lengthDelimited(b, pos);
                if (field == 1) secret = v;
                else if (field == 2) name = new String(v, StandardCharsets.UTF_8);
                else if (field == 3) issuer = new String(v, StandardCharsets.UTF_8);
            } else if (wire == 0) {
                long v = varint(b, pos);
                if (field == 4) algo = (int) v;
                else if (field == 5) digits = (int) v;
                else if (field == 6) type = (int) v;
            } else {
                skip(b, pos, wire);
            }
        }
        if (secret == null || type == 1) return null;   // type 1 is counter-based (HOTP): not supported
        OtpUri u = new OtpUri();
        int colon = name.indexOf(':');
        if (colon >= 0 && issuer.isEmpty()) { issuer = name.substring(0, colon).trim(); name = name.substring(colon + 1).trim(); }
        else if (colon >= 0 && name.substring(0, colon).trim().equals(issuer)) name = name.substring(colon + 1).trim();
        u.issuer = issuer;
        u.account = name;
        u.secret = Base32.encode(secret);
        u.algorithm = algo == 2 ? "SHA256" : algo == 3 ? "SHA512" : "SHA1";
        u.digits = digits == 2 ? 8 : 6;
        return u.valid() ? u : null;
    }

    private static long varint(byte[] b, int[] pos) {
        long v = 0;
        int shift = 0;
        while (pos[0] < b.length) {
            int x = b[pos[0]++] & 0xFF;
            v |= (long) (x & 0x7F) << shift;
            if ((x & 0x80) == 0) return v;
            shift += 7;
            if (shift > 63) break;
        }
        throw new IllegalArgumentException("bad varint");
    }

    private static byte[] lengthDelimited(byte[] b, int[] pos) {
        int len = (int) varint(b, pos);
        if (len < 0 || pos[0] + len > b.length) throw new IllegalArgumentException("bad length");
        byte[] out = java.util.Arrays.copyOfRange(b, pos[0], pos[0] + len);
        pos[0] += len;
        return out;
    }

    private static void skip(byte[] b, int[] pos, int wire) {
        switch (wire) {
            case 0: varint(b, pos); break;
            case 1: pos[0] += 8; break;
            case 2: lengthDelimited(b, pos); break;
            case 5: pos[0] += 4; break;
            default: throw new IllegalArgumentException("bad wire type");
        }
        if (pos[0] > b.length) throw new IllegalArgumentException("truncated");
    }
}
