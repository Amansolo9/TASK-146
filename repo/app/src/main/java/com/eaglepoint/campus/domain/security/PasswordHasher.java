package com.eaglepoint.campus.domain.security;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Local PBKDF2-HMAC-SHA256 hasher. No plaintext storage. Format: pbkdf2$iter$saltB64$hashB64.
 */
public final class PasswordHasher {
    private static final int ITER = 120_000;
    private static final int KEY_LEN = 256;
    private static final SecureRandom RNG = new SecureRandom();

    public static String hash(String password) {
        byte[] salt = new byte[16];
        RNG.nextBytes(salt);
        byte[] dk = pbkdf2(password.toCharArray(), salt, ITER, KEY_LEN);
        return "pbkdf2$" + ITER + "$" + b64(salt) + "$" + b64(dk);
    }

    public static boolean verify(String password, String stored) {
        try {
            String[] parts = stored.split("\\$");
            if (parts.length != 4 || !parts[0].equals("pbkdf2")) return false;
            int iter = Integer.parseInt(parts[1]);
            byte[] salt = decodeB64(parts[2]);
            byte[] expected = decodeB64(parts[3]);
            byte[] dk = pbkdf2(password.toCharArray(), salt, iter, expected.length * 8);
            return constEq(dk, expected);
        } catch (Exception e) { return false; }
    }

    private static byte[] pbkdf2(char[] pwd, byte[] salt, int iter, int keyLenBits) {
        try {
            SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            KeySpec spec = new PBEKeySpec(pwd, salt, iter, keyLenBits);
            return skf.generateSecret(spec).getEncoded();
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    private static boolean constEq(byte[] a, byte[] b) {
        if (a.length != b.length) return false;
        int r = 0; for (int i = 0; i < a.length; i++) r |= a[i] ^ b[i]; return r == 0;
    }

    private static String b64(byte[] b) { return android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP); }
    private static byte[] decodeB64(String s) { return android.util.Base64.decode(s, android.util.Base64.NO_WRAP); }

    /** SHA-256 hex for asset snapshot hashing. */
    public static String sha256Hex(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte x : h) sb.append(String.format("%02x", x));
            return sb.toString();
        } catch (NoSuchAlgorithmException | java.io.UnsupportedEncodingException e) { throw new RuntimeException(e); }
    }

    private PasswordHasher() {}
}
