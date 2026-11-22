/*
 * File:     PasswordHasher.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  Salted, slow password hashing with PBKDF2 and constant-time
 *           comparison, plus verification of legacy version 1.0 hashes.
 */
package com.example.weighttracking.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Derives and checks password hashes.
 *
 * Version 1.0 stored an unsalted SHA-256 of each password. SHA-256 is built
 * to be fast, so an attacker who copies the database can test billions of
 * guesses per second, and with no salt two users with the same password
 * have the same hash, which makes precomputed (rainbow table) attacks work.
 *
 * Version 2.0 uses PBKDF2 with HMAC-SHA256, a 16-byte random salt per user,
 * and 600,000 iterations, the current OWASP Password Storage Cheat Sheet
 * recommendation for this algorithm. The iteration count makes each guess
 * cost roughly a second of work, and the salt makes every user's hash unique.
 *
 * Hashes are compared with MessageDigest.isEqual, which takes the same time
 * whether the first or the last byte differs, so response timing does not
 * reveal how close a guess was. String.equals in version 1.0 returned at the
 * first mismatch.
 *
 * Values are stored as lowercase hex so they fit the existing TEXT columns
 * and remain readable in a database inspector.
 */
public final class PasswordHasher {

    /** hash_version value for version 1.0's unsalted SHA-256 hashes. */
    public static final int VERSION_LEGACY_SHA256 = 1;

    /** hash_version value for PBKDF2 hashes written by this class. */
    public static final int VERSION_PBKDF2 = 2;

    /** OWASP-recommended iteration count for PBKDF2-HMAC-SHA256. */
    public static final int DEFAULT_ITERATIONS = 600_000;

    public static final int SALT_BYTES = 16;
    public static final int KEY_BITS = 256;

    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";

    /** Fixed salt used only to burn time for usernames that do not exist. */
    private static final byte[] DUMMY_SALT = new byte[SALT_BYTES];

    private final int iterations;
    private final SecureRandom random;

    /** Production hasher with the OWASP iteration count. */
    public PasswordHasher() {
        this(DEFAULT_ITERATIONS, new SecureRandom());
    }

    /**
     * Lets unit tests use a small iteration count so the suite runs in
     * seconds. Production code always uses the no-argument constructor.
     */
    public PasswordHasher(int iterations, SecureRandom random) {
        if (iterations < 1) {
            throw new IllegalArgumentException("iterations must be positive");
        }
        this.iterations = iterations;
        this.random = random;
    }

    public int getIterations() {
        return iterations;
    }

    /** A new random salt from a cryptographically secure generator. */
    public byte[] newSalt() {
        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);
        return salt;
    }

    /** Derives the PBKDF2 hash of a password with the given salt, as hex. */
    public String hash(String password, byte[] salt) {
        return toHex(derive(password, salt));
    }

    /**
     * Checks a password against a stored PBKDF2 hash.
     *
     * @param saltHex     the user's salt as stored
     * @param expectedHex the user's hash as stored
     */
    public boolean verify(String password, String saltHex, String expectedHex) {
        byte[] salt = fromHex(saltHex);
        byte[] expected = fromHex(expectedHex);
        if (salt == null || expected == null) {
            return false;
        }
        byte[] actual = derive(password, salt);
        return MessageDigest.isEqual(actual, expected);
    }

    /**
     * Checks a password against a version 1.0 unsalted SHA-256 hash. Used
     * exactly once per legacy account: on the first successful login,
     * AuthService replaces the legacy hash with a PBKDF2 hash.
     */
    public boolean verifyLegacy(String password, String legacyHex) {
        if (legacyHex == null) {
            return false;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] actual = digest.digest(password.getBytes(StandardCharsets.UTF_8));
            byte[] expected = fromHex(legacyHex.toLowerCase(java.util.Locale.US));
            return expected != null && MessageDigest.isEqual(actual, expected);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 is required on every Android device", e);
        }
    }

    /**
     * Performs one full derivation and discards the result. Called when a
     * login names a username that does not exist, so that "no such user"
     * takes as long as "wrong password" and timing cannot be used to find
     * out which usernames are registered.
     */
    public void burnTime(String password) {
        derive(password, DUMMY_SALT);
    }

    private byte[] derive(String password, byte[] salt) {
        char[] chars = password.toCharArray();
        PBEKeySpec spec = new PBEKeySpec(chars, salt, iterations, KEY_BITS);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            return factory.generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(ALGORITHM + " is required on API 26 and later", e);
        } finally {
            // Clear the copies of the password this method created.
            spec.clearPassword();
            Arrays.fill(chars, '\0');
        }
    }

    // ---------- hex encoding (java.util.HexFormat needs API 34) ----------

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    public static String toHex(byte[] bytes) {
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = HEX[v >>> 4];
            out[i * 2 + 1] = HEX[v & 0x0F];
        }
        return new String(out);
    }

    /** Decodes lowercase or uppercase hex; returns null for malformed input. */
    public static byte[] fromHex(String hex) {
        if (hex == null || hex.length() % 2 != 0) {
            return null;
        }
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            int high = Character.digit(hex.charAt(i * 2), 16);
            int low = Character.digit(hex.charAt(i * 2 + 1), 16);
            if (high < 0 || low < 0) {
                return null;
            }
            out[i] = (byte) ((high << 4) | low);
        }
        return out;
    }
}
