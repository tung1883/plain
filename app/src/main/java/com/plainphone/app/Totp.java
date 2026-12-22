package com.plainphone.app;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** RFC 6238 time-based one-time passwords (and the RFC 4226 counter code under them). */
final class Totp {

    private Totp() {}

    /** The code for a time-step {@code counter}. {@code algorithm} is SHA1, SHA256 or SHA512. */
    static String hotp(byte[] secret, long counter, String algorithm, int digits) {
        try {
            String mac = "Hmac" + algorithm.toUpperCase(java.util.Locale.ROOT);
            Mac m = Mac.getInstance(mac);
            m.init(new SecretKeySpec(secret, mac));
            byte[] h = m.doFinal(ByteBuffer.allocate(8).putLong(counter).array());
            int off = h[h.length - 1] & 0x0F;
            int bin = ((h[off] & 0x7F) << 24) | ((h[off + 1] & 0xFF) << 16)
                    | ((h[off + 2] & 0xFF) << 8) | (h[off + 3] & 0xFF);
            long mod = 1;
            for (int i = 0; i < digits; i++) mod *= 10;
            String s = Long.toString(bin % mod);
            StringBuilder sb = new StringBuilder();
            for (int i = s.length(); i < digits; i++) sb.append('0');
            return sb.append(s).toString();
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("unsupported algorithm " + algorithm, e);
        }
    }

    static String code(byte[] secret, long unixSeconds, int period, String algorithm, int digits) {
        return hotp(secret, Math.floorDiv(unixSeconds, (long) period), algorithm, digits);
    }

    /** Seconds until the current code changes: 1..period. */
    static int secondsLeft(long unixSeconds, int period) {
        return period - (int) Math.floorMod(unixSeconds, (long) period);
    }
}
