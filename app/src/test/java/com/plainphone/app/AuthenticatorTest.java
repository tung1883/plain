package com.plainphone.app;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import javax.crypto.spec.SecretKeySpec;

import org.junit.Test;

public class AuthenticatorTest {

    private static final byte[] SHA1_KEY = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] SHA256_KEY = "12345678901234567890123456789012".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] SHA512_KEY =
            "1234567890123456789012345678901234567890123456789012345678901234".getBytes(StandardCharsets.US_ASCII);

    @Test
    public void rfc6238Vectors() {
        long[] t = {59L, 1111111109L, 1111111111L, 1234567890L, 2000000000L, 20000000000L};
        String[] sha1 = {"94287082", "07081804", "14050471", "89005924", "69279037", "65353130"};
        String[] sha256 = {"46119246", "68084774", "67062674", "91819424", "90698825", "77737706"};
        String[] sha512 = {"90693936", "25091201", "99943326", "93441116", "38618901", "47863826"};
        for (int i = 0; i < t.length; i++) {
            assertEquals(sha1[i], Totp.code(SHA1_KEY, t[i], 30, "SHA1", 8));
            assertEquals(sha256[i], Totp.code(SHA256_KEY, t[i], 30, "SHA256", 8));
            assertEquals(sha512[i], Totp.code(SHA512_KEY, t[i], 30, "SHA512", 8));
        }
    }

    @Test
    public void rfc4226CounterVectors() {
        String[] expected = {"755224", "287082", "359152", "969429", "338314", "254676", "287922", "162583", "399871", "520489"};
        for (int i = 0; i < expected.length; i++) assertEquals(expected[i], Totp.hotp(SHA1_KEY, i, "SHA1", 6));
    }

    @Test
    public void secondsLeftCountsDownFromThePeriod() {
        assertEquals(30, Totp.secondsLeft(60, 30));
        assertEquals(1, Totp.secondsLeft(89, 30));
        assertEquals(15, Totp.secondsLeft(45, 30));
    }

    @Test
    public void base32RoundTripsAndForgives() {
        assertEquals("MZXW6YTBOI", Base32.encode("foobar".getBytes(StandardCharsets.US_ASCII)));
        assertArrayEquals("foobar".getBytes(StandardCharsets.US_ASCII), Base32.decode("mzxw 6ytb-oi======"));
        assertNull(Base32.decode("not base32 1"));
        assertNull(Base32.decode(""));
        byte[] all = new byte[256];
        for (int i = 0; i < 256; i++) all[i] = (byte) i;
        assertArrayEquals(all, Base32.decode(Base32.encode(all)));
    }

    @Test
    public void parsesAnOtpauthLink() {
        OtpUri u = OtpUri.parse("otpauth://totp/GitHub:me%40x.com?secret=jbsw y3dp-ehpk3pxp&issuer=GitHub&digits=8&period=60&algorithm=SHA256");
        assertNotNull(u);
        assertEquals("GitHub", u.issuer);
        assertEquals("me@x.com", u.account);
        assertEquals("JBSWY3DPEHPK3PXP", u.secret);
        assertEquals(8, u.digits);
        assertEquals(60, u.period);
        assertEquals("SHA256", u.algorithm);
        assertEquals("GitHub: me@x.com", u.title());
    }

    @Test
    public void rejectsBadLinks() {
        assertNull(OtpUri.parse("https://example.com"));
        assertNull(OtpUri.parse("otpauth://hotp/x?secret=JBSWY3DPEHPK3PXP"));
        assertNull(OtpUri.parse("otpauth://totp/x"));
        assertNull(OtpUri.parse("otpauth://totp/x?secret=!!!"));
        assertNull(OtpUri.parse("otpauth://totp/x?secret=JBSWY3DPEHPK3PXP&digits=12"));
        assertNull(OtpUri.parse(null));
    }

    @Test
    public void linkRoundTrips() {
        OtpUri u = OtpUri.parse("otpauth://totp/Ex%20Co:a%20b?secret=JBSWY3DPEHPK3PXP&issuer=Ex%20Co&period=45");
        OtpUri again = OtpUri.parse(u.toUri());
        assertEquals(u.issuer, again.issuer);
        assertEquals(u.account, again.account);
        assertEquals(u.secret, again.secret);
        assertEquals(45, again.period);
    }

    // --- Google Authenticator export ---------------------------------------

    private static void varint(ByteArrayOutputStream o, long v) {
        while (v >= 0x80) { o.write((int) ((v & 0x7F) | 0x80)); v >>>= 7; }
        o.write((int) v);
    }

    private static void bytesField(ByteArrayOutputStream o, int field, byte[] v) {
        varint(o, (field << 3) | 2);
        varint(o, v.length);
        o.write(v, 0, v.length);
    }

    private static void intField(ByteArrayOutputStream o, int field, int v) {
        varint(o, field << 3);
        varint(o, v);
    }

    private static byte[] account(byte[] secret, String name, String issuer, int algo, int digits, int type) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        bytesField(o, 1, secret);
        bytesField(o, 2, name.getBytes(StandardCharsets.UTF_8));
        bytesField(o, 3, issuer.getBytes(StandardCharsets.UTF_8));
        intField(o, 4, algo);
        intField(o, 5, digits);
        intField(o, 6, type);
        return o.toByteArray();
    }

    @Test
    public void readsAGoogleExport() {
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        bytesField(payload, 1, account(SHA1_KEY, "Acme:ann@acme.io", "Acme", 1, 1, 2));
        bytesField(payload, 1, account(new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10}, "bob", "", 2, 2, 2));
        bytesField(payload, 1, account(new byte[]{9, 9, 9, 9, 9}, "counter", "X", 1, 1, 1));   // HOTP: skipped
        intField(payload, 2, 1);   // version
        intField(payload, 3, 1);   // batch size
        String link = "otpauth-migration://offline?data="
                + java.net.URLEncoder.encode(java.util.Base64.getEncoder().encodeToString(payload.toByteArray()), StandardCharsets.UTF_8);

        assertTrue(OtpMigration.isMigration(link));
        List<OtpUri> got = OtpMigration.parse(link);
        assertNotNull(got);
        assertEquals(2, got.size());
        assertEquals("Acme", got.get(0).issuer);
        assertEquals("ann@acme.io", got.get(0).account);
        assertEquals(Base32.encode(SHA1_KEY), got.get(0).secret);
        assertEquals("SHA1", got.get(0).algorithm);
        assertEquals(6, got.get(0).digits);
        assertEquals("bob", got.get(1).account);
        assertEquals("SHA256", got.get(1).algorithm);
        assertEquals(8, got.get(1).digits);
    }

    @Test
    public void badExportIsNull() {
        assertNull(OtpMigration.parse("otpauth-migration://offline?data=%%%"));
        assertNull(OtpMigration.parse("otpauth-migration://offline"));
        assertNull(OtpMigration.parse("hello"));
    }

    // --- SecretBox ------------------------------------------------------------

    @Test
    public void secretBoxRoundTripsAndDetectsChange() throws Exception {
        SecretKeySpec key = new SecretKeySpec(new byte[32], "AES");
        byte[] plain = "JBSWY3DPEHPK3PXP".getBytes(StandardCharsets.UTF_8);
        byte[] sealed = SecretBox.seal(key, plain);
        assertFalse(java.util.Arrays.equals(plain, sealed));
        assertArrayEquals(plain, SecretBox.open(key, sealed));
        assertFalse("nonce must differ", java.util.Arrays.equals(sealed, SecretBox.seal(key, plain)));
        sealed[sealed.length - 1] ^= 1;
        try {
            SecretBox.open(key, sealed);
            fail("tampered data must not open");
        } catch (java.security.GeneralSecurityException expected) { }
        try {
            SecretBox.open(key, new byte[5]);
            fail("short data must not open");
        } catch (java.security.GeneralSecurityException expected) { }
    }

    @Test
    public void passphraseFileNeedsTheRightPassphrase() throws Exception {
        byte[] plain = "{\"accounts\":[]}".getBytes(StandardCharsets.UTF_8);
        byte[] sealed = SecretBox.sealWithPassphrase("correct horse".toCharArray(), plain);
        assertArrayEquals(plain, SecretBox.openWithPassphrase("correct horse".toCharArray(), sealed));
        try {
            SecretBox.openWithPassphrase("wrong".toCharArray(), sealed);
            fail("wrong passphrase must not open");
        } catch (java.security.GeneralSecurityException expected) { }
    }

    // --- AuthStore ---------------------------------------------------------------

    private static final AuthStore.Sealer TEST_SEALER = new AuthStore.Sealer() {
        final SecretKeySpec key = new SecretKeySpec(new byte[32], "AES");
        public String seal(String plain) throws java.security.GeneralSecurityException {
            return java.util.Base64.getEncoder().encodeToString(SecretBox.seal(key, plain.getBytes(StandardCharsets.UTF_8)));
        }
        public String open(String sealed) throws java.security.GeneralSecurityException {
            return new String(SecretBox.open(key, java.util.Base64.getDecoder().decode(sealed)), StandardCharsets.UTF_8);
        }
    };

    private static AuthStore.Account acct(String issuer, String name, String secret) {
        AuthStore.Account a = new AuthStore.Account();
        a.uri.issuer = issuer;
        a.uri.account = name;
        a.uri.secret = secret;
        return a;
    }

    @Test
    public void storeKeepsSecretsOutOfTheFile() throws Exception {
        List<AuthStore.Account> in = new java.util.ArrayList<>();
        in.add(acct("GitHub", "me", "JBSWY3DPEHPK3PXP"));
        String json = AuthStore.toJson(in, TEST_SEALER);
        assertFalse(json.contains("JBSWY3DPEHPK3PXP"));
        List<AuthStore.Account> out = AuthStore.fromJson(json, TEST_SEALER);
        assertEquals(1, out.size());
        assertEquals("JBSWY3DPEHPK3PXP", out.get(0).uri.secret);
        assertEquals(in.get(0).id, out.get(0).id);
    }

    @Test
    public void exportDeleteImportRestoresAccounts() throws Exception {
        List<AuthStore.Account> accounts = new java.util.ArrayList<>();
        accounts.add(acct("GitHub", "me", "JBSWY3DPEHPK3PXP"));
        AuthStore.Account b = acct("Bank", "ann", Base32.encode(SHA256_KEY));
        b.uri.algorithm = "SHA256";
        b.uri.digits = 8;
        accounts.add(b);
        byte[] file = AuthStore.export(accounts, "pass".toCharArray());
        assertFalse(new String(file, StandardCharsets.ISO_8859_1).contains("JBSWY3DPEHPK3PXP"));

        List<AuthStore.Account> restored = new java.util.ArrayList<>();   // after "delete"
        assertEquals(2, AuthStore.merge(restored, AuthStore.importFile(file, "pass".toCharArray())));
        assertEquals("JBSWY3DPEHPK3PXP", restored.get(0).uri.secret);
        assertEquals(8, restored.get(1).uri.digits);
        assertEquals(accounts.get(1).code(59), restored.get(1).code(59));
        assertEquals(0, AuthStore.merge(restored, AuthStore.importFile(file, "pass".toCharArray())));
    }

    @Test
    public void filterAndMatchByName() {
        List<AuthStore.Account> all = new java.util.ArrayList<>();
        all.add(acct("GitHub", "me@x.com", "JBSWY3DPEHPK3PXP"));
        all.add(acct("GitHub Enterprise", "me@corp.com", "JBSWY3DPEHPK3PXP"));
        all.add(acct("Google", "me@x.com", "JBSWY3DPEHPK3PXP"));
        assertEquals(2, AuthStore.filter(all, "github").size());
        assertEquals(1, AuthStore.filter(all, "git corp").size());
        assertEquals(3, AuthStore.filter(all, "").size());
        assertEquals("GitHub", AuthStore.matching(all, "git").get(0).uri.issuer);
    }

    @Test
    public void qrRoundTrips() {
        String link = "otpauth://totp/GitHub:me%40x.com?secret=JBSWY3DPEHPK3PXP&issuer=GitHub";
        boolean[][] m = QrCodec.encode(link);
        int[] px = QrCodec.toPixels(m, 4, 0xFF000000, 0xFFFFFFFF);
        int n = m.length * 4;
        assertEquals(link, QrCodec.decodePixels(px, n, n));
        assertNull(QrCodec.decodePixels(new int[100 * 100], 100, 100));
    }
}
