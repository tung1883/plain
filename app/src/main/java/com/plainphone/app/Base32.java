package com.plainphone.app;

import java.io.ByteArrayOutputStream;

/** RFC 4648 base32, as used by one-time-password secrets. Tolerant of spaces, dashes, case and padding. */
final class Base32 {

    private Base32() {}

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    /** Decodes; returns null if the text holds a character outside the alphabet. */
    static byte[] decode(String text) {
        if (text == null) return null;
        String s = text.replaceAll("[\\s-]", "").replaceAll("=+$", "").toUpperCase(java.util.Locale.ROOT);
        if (s.isEmpty()) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int buffer = 0, bits = 0;
        for (int i = 0; i < s.length(); i++) {
            int v = ALPHABET.indexOf(s.charAt(i));
            if (v < 0) return null;
            buffer = (buffer << 5) | v;
            bits += 5;
            if (bits >= 8) {
                bits -= 8;
                out.write((buffer >> bits) & 0xFF);
                buffer &= (1 << bits) - 1;
            }
        }
        return out.toByteArray();
    }

    static String encode(byte[] data) {
        StringBuilder sb = new StringBuilder();
        int buffer = 0, bits = 0;
        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xFF);
            bits += 8;
            while (bits >= 5) {
                bits -= 5;
                sb.append(ALPHABET.charAt((buffer >> bits) & 31));
                buffer &= (1 << bits) - 1;
            }
        }
        if (bits > 0) sb.append(ALPHABET.charAt((buffer << (5 - bits)) & 31));
        return sb.toString();
    }
}
