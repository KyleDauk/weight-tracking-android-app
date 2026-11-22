/*
 * File:     PasswordHasherTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  Unit tests for PBKDF2 hashing, salts, and legacy verification.
 */
package com.example.weighttracking.security;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.security.SecureRandom;

public class PasswordHasherTest {

    /** Few iterations so the suite is fast; one test below uses the real count. */
    private final PasswordHasher hasher = new PasswordHasher(1_000, new SecureRandom());

    @Test
    public void defaultIterationCountMatchesOwaspRecommendation() {
        assertEquals(600_000, PasswordHasher.DEFAULT_ITERATIONS);
        assertEquals(600_000, new PasswordHasher().getIterations());
    }

    @Test
    public void saltIsSixteenRandomBytes() {
        byte[] a = hasher.newSalt();
        byte[] b = hasher.newSalt();
        assertEquals(16, a.length);
        assertNotEquals(PasswordHasher.toHex(a), PasswordHasher.toHex(b));
    }

    @Test
    public void hashIs256BitsAndVerifies() {
        byte[] salt = hasher.newSalt();
        String hash = hasher.hash("Password1", salt);
        assertEquals(64, hash.length()); // 32 bytes as hex
        assertTrue(hasher.verify("Password1", PasswordHasher.toHex(salt), hash));
    }

    @Test
    public void wrongPasswordDoesNotVerify() {
        byte[] salt = hasher.newSalt();
        String hash = hasher.hash("Password1", salt);
        assertFalse(hasher.verify("Password2", PasswordHasher.toHex(salt), hash));
        assertFalse(hasher.verify("password1", PasswordHasher.toHex(salt), hash));
    }

    @Test
    public void samePasswordWithDifferentSaltsGivesDifferentHashes() {
        String first = hasher.hash("Password1", hasher.newSalt());
        String second = hasher.hash("Password1", hasher.newSalt());
        assertNotEquals("Salts must make identical passwords hash differently", first, second);
    }

    @Test
    public void malformedStoredValuesFailClosed() {
        assertFalse(hasher.verify("Password1", "not-hex", "abcd"));
        assertFalse(hasher.verify("Password1", null, null));
    }

    @Test
    public void legacySha256HashFromVersionOneVerifies() {
        // SHA-256("Password1"), exactly as version 1.0 stored it.
        String legacy = "19513fdc9da4fb72a4a05eb66917548d3c90ff94d5419e1f2363eea89dfee1dd";
        assertTrue(hasher.verifyLegacy("Password1", legacy));
        assertTrue(hasher.verifyLegacy("Password1", legacy.toUpperCase()));
        assertFalse(hasher.verifyLegacy("Password2", legacy));
        assertFalse(hasher.verifyLegacy("Password1", null));
    }

    @Test
    public void productionIterationCountStillVerifies() {
        PasswordHasher real = new PasswordHasher();
        byte[] salt = real.newSalt();
        String hash = real.hash("Password1", salt);
        assertTrue(real.verify("Password1", PasswordHasher.toHex(salt), hash));
    }

    @Test
    public void hexRoundTrip() {
        byte[] bytes = {0, 1, 15, 16, (byte) 0x7f, (byte) 0x80, (byte) 0xff};
        assertEquals("00010f107f80ff", PasswordHasher.toHex(bytes));
        assertArrayEquals(bytes, PasswordHasher.fromHex("00010f107f80ff"));
        assertNull(PasswordHasher.fromHex("abc"));
        assertNull(PasswordHasher.fromHex("zz"));
    }
}
