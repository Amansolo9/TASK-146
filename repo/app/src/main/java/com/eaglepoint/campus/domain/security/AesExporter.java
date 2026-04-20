package com.eaglepoint.campus.domain.security;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.security.SecureRandom;
import java.security.spec.KeySpec;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * AES-256-GCM export encryption. File format:
 *   magic "CSRM1" | salt[16] | iv[12] | ciphertext|tag
 * Key derived via PBKDF2-HMAC-SHA256, 200k iters from administrator-provided passphrase.
 */
public final class AesExporter {
    private static final byte[] MAGIC = new byte[] {'C','S','R','M','1'};
    private static final int ITER = 200_000;
    private static final int KEY_BITS = 256;
    private static final int IV_LEN = 12;
    private static final int SALT_LEN = 16;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RNG = new SecureRandom();

    public static void encryptTo(byte[] plaintext, char[] passphrase, OutputStream out) throws Exception {
        byte[] salt = new byte[SALT_LEN]; RNG.nextBytes(salt);
        byte[] iv = new byte[IV_LEN]; RNG.nextBytes(iv);
        SecretKey key = deriveKey(passphrase, salt);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        byte[] ct = c.doFinal(plaintext);
        out.write(MAGIC);
        out.write(salt);
        out.write(iv);
        out.write(ct);
        out.flush();
    }

    public static byte[] decrypt(byte[] file, char[] passphrase) throws Exception {
        if (file.length < MAGIC.length + SALT_LEN + IV_LEN + 16) throw new IllegalArgumentException("bad file");
        for (int i = 0; i < MAGIC.length; i++) if (file[i] != MAGIC[i]) throw new IllegalArgumentException("bad magic");
        byte[] salt = new byte[SALT_LEN];
        byte[] iv = new byte[IV_LEN];
        System.arraycopy(file, MAGIC.length, salt, 0, SALT_LEN);
        System.arraycopy(file, MAGIC.length + SALT_LEN, iv, 0, IV_LEN);
        int ctOff = MAGIC.length + SALT_LEN + IV_LEN;
        byte[] ct = new byte[file.length - ctOff];
        System.arraycopy(file, ctOff, ct, 0, ct.length);
        SecretKey key = deriveKey(passphrase, salt);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        return c.doFinal(ct);
    }

    private static SecretKey deriveKey(char[] pw, byte[] salt) throws Exception {
        SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        KeySpec spec = new PBEKeySpec(pw, salt, ITER, KEY_BITS);
        byte[] dk = skf.generateSecret(spec).getEncoded();
        return new SecretKeySpec(dk, "AES");
    }

    private AesExporter() {}
}
