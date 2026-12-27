package com.plainphone.app;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * AES-256-GCM sealing for secrets at rest: authenticator secrets, notification history and the
 * account number. The key lives in the Android Keystore and cannot be exported. The framing is
 * {@code 0x01 || nonce(12) || ciphertext+tag}; {@link #seal(SecretKey, byte[])} and
 * {@link #open(SecretKey, byte[])} take the key so they can be tested without a device.
 *
 * <p>For files that leave the phone, {@link #sealWithPassphrase} derives the key from a passphrase
 * with {@link VaultCrypto#deriveKey} and prefixes the salt.
 */
final class SecretBox {

    private SecretBox() {}

    private static final String ALIAS = "plain_secret_box_v1";
    private static final int NONCE = 12;
    private static final int TAG_BITS = 128;
    private static final byte VERSION = 1;
    private static final byte VERSION_PASS = 2;
    private static final int SALT = 16;
    private static final int ITERATIONS = 200_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    // --- framing (pure) ------------------------------------------------

    static byte[] seal(SecretKey key, byte[] plain) throws GeneralSecurityException {
        // The cipher makes the nonce itself: the Android Keystore refuses one we supply.
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key);
        byte[] nonce = c.getIV();
        if (nonce == null || nonce.length != NONCE) throw new GeneralSecurityException("unexpected nonce size");
        byte[] ct = c.doFinal(plain);
        byte[] out = new byte[1 + NONCE + ct.length];
        out[0] = VERSION;
        System.arraycopy(nonce, 0, out, 1, NONCE);
        System.arraycopy(ct, 0, out, 1 + NONCE, ct.length);
        return out;
    }

    static byte[] open(SecretKey key, byte[] sealed) throws GeneralSecurityException {
        if (sealed == null || sealed.length < 1 + NONCE + 16 || sealed[0] != VERSION) {
            throw new GeneralSecurityException("not a sealed value");
        }
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, Arrays.copyOfRange(sealed, 1, 1 + NONCE)));
        return c.doFinal(sealed, 1 + NONCE, sealed.length - 1 - NONCE);
    }

    // --- passphrase files (pure) -----------------------------------------

    static byte[] sealWithPassphrase(char[] passphrase, byte[] plain) throws GeneralSecurityException {
        byte[] salt = new byte[SALT];
        RANDOM.nextBytes(salt);
        byte[] raw = VaultCrypto.deriveKey(passphrase, salt, ITERATIONS);
        try {
            byte[] inner = seal(new SecretKeySpec(raw, "AES"), plain);
            byte[] out = new byte[1 + SALT + inner.length];
            out[0] = VERSION_PASS;
            System.arraycopy(salt, 0, out, 1, SALT);
            System.arraycopy(inner, 0, out, 1 + SALT, inner.length);
            return out;
        } finally {
            Arrays.fill(raw, (byte) 0);
        }
    }

    /** Throws if the passphrase is wrong or the data was changed. */
    static byte[] openWithPassphrase(char[] passphrase, byte[] sealed) throws GeneralSecurityException {
        if (sealed == null || sealed.length < 1 + SALT + 1 + NONCE + 16 || sealed[0] != VERSION_PASS) {
            throw new GeneralSecurityException("not a passphrase file");
        }
        byte[] salt = Arrays.copyOfRange(sealed, 1, 1 + SALT);
        byte[] raw = VaultCrypto.deriveKey(passphrase, salt, ITERATIONS);
        try {
            return open(new SecretKeySpec(raw, "AES"), Arrays.copyOfRange(sealed, 1 + SALT, sealed.length));
        } finally {
            Arrays.fill(raw, (byte) 0);
        }
    }

    // --- Keystore-backed ---------------------------------------------------

    static byte[] seal(byte[] plain) throws GeneralSecurityException {
        return seal(keystoreKey(), plain);
    }

    static byte[] open(byte[] sealed) throws GeneralSecurityException {
        return open(keystoreKey(), sealed);
    }

    static String sealString(String s) throws GeneralSecurityException {
        return android.util.Base64.encodeToString(seal(s.getBytes(StandardCharsets.UTF_8)), android.util.Base64.NO_WRAP);
    }

    static String openString(String b64) throws GeneralSecurityException {
        return new String(open(android.util.Base64.decode(b64, android.util.Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }

    private static SecretKey keystoreKey() throws GeneralSecurityException {
        try {
            KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            if (ks.containsAlias(ALIAS)) {
                return ((KeyStore.SecretKeyEntry) ks.getEntry(ALIAS, null)).getSecretKey();
            }
            KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build());
            return gen.generateKey();
        } catch (java.io.IOException e) {
            throw new GeneralSecurityException(e);
        }
    }
}
