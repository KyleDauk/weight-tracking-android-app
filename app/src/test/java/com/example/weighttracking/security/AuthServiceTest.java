/*
 * File:     AuthServiceTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Version 2.0 added this test class in Enhancement One.
 * Purpose:  Unit tests for registration, login, lockout, and legacy hash
 *           upgrade.
 */
package com.example.weighttracking.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.weighttracking.FakeClock;
import com.example.weighttracking.domain.InputValidator;
import com.example.weighttracking.security.AuthService.Status;

import org.junit.Before;
import org.junit.Test;

import java.security.SecureRandom;

public class AuthServiceTest {

    /** SHA-256("Password1"), as stored by version 1.0. */
    private static final String LEGACY_HASH =
            "19513fdc9da4fb72a4a05eb66917548d3c90ff94d5419e1f2363eea89dfee1dd";

    private InMemoryUserStore store;
    private FakeClock clock;
    private AuthService auth;

    @Before
    public void setUp() {
        store = new InMemoryUserStore();
        clock = new FakeClock();
        auth = new AuthService(store, new PasswordHasher(1_000, new SecureRandom()), clock);
    }

    // ---------- registration ----------

    @Test
    public void registerStoresSaltedPbkdf2HashNotThePassword() {
        AuthService.Result r = auth.register("JohnDoe", "Password1");
        assertEquals(Status.SUCCESS, r.status);

        UserStore.UserRecord saved = store.findByUsername("JohnDoe");
        assertEquals(PasswordHasher.VERSION_PBKDF2, saved.hashVersion);
        assertNotNull(saved.saltHex);
        assertEquals(32, saved.saltHex.length());
        assertTrue(!saved.passwordHash.contains("Password1"));
    }

    @Test
    public void registerRejectsDuplicateUsername() {
        auth.register("JohnDoe", "Password1");
        assertEquals(Status.USERNAME_TAKEN, auth.register("JohnDoe", "Different9").status);
    }

    @Test
    public void registerEnforcesPasswordPolicy() {
        AuthService.Result shortPw = auth.register("JohnDoe", "abc1");
        assertEquals(Status.WEAK_PASSWORD, shortPw.status);
        assertEquals(InputValidator.Problem.PASSWORD_TOO_SHORT, shortPw.problem);

        AuthService.Result noDigit = auth.register("JohnDoe", "Password");
        assertEquals(InputValidator.Problem.PASSWORD_NEEDS_LETTER_AND_DIGIT, noDigit.problem);
    }

    @Test
    public void registerEnforcesUsernameFormat() {
        AuthService.Result r = auth.register("a b", "Password1");
        assertEquals(Status.INVALID_USERNAME, r.status);
    }

    @Test
    public void emptyFieldsAreRejectedBeforeAnyWork() {
        assertEquals(Status.EMPTY_FIELDS, auth.logIn("", "Password1").status);
        assertEquals(Status.EMPTY_FIELDS, auth.logIn("JohnDoe", "").status);
        assertEquals(Status.EMPTY_FIELDS, auth.register("  ", "Password1").status);
    }

    // ---------- login ----------

    @Test
    public void correctPasswordLogsIn() {
        long id = auth.register("JohnDoe", "Password1").userId;
        AuthService.Result r = auth.logIn("JohnDoe", "Password1");
        assertEquals(Status.SUCCESS, r.status);
        assertEquals(id, r.userId);
    }

    @Test
    public void unknownUserAndWrongPasswordLookTheSame() {
        auth.register("JohnDoe", "Password1");
        assertEquals(Status.INVALID_CREDENTIALS, auth.logIn("Nobody", "Password1").status);
        assertEquals(Status.INVALID_CREDENTIALS, auth.logIn("JohnDoe", "Wrong1234").status);
    }

    // ---------- lockout ----------

    @Test
    public void fiveFailuresLockTheAccountForFifteenMinutes() {
        auth.register("JohnDoe", "Password1");
        for (int i = 0; i < 4; i++) {
            assertEquals(Status.INVALID_CREDENTIALS, auth.logIn("JohnDoe", "Wrong1234").status);
        }
        AuthService.Result fifth = auth.logIn("JohnDoe", "Wrong1234");
        assertEquals(Status.LOCKED_OUT, fifth.status);
        assertEquals(FakeClock.START + AuthService.LOCKOUT_MILLIS, fifth.lockedUntilMillis);

        // Even the correct password is refused while locked.
        assertEquals(Status.LOCKED_OUT, auth.logIn("JohnDoe", "Password1").status);

        clock.advanceMinutes(14);
        assertEquals(Status.LOCKED_OUT, auth.logIn("JohnDoe", "Password1").status);

        clock.advanceMinutes(1);
        assertEquals(Status.SUCCESS, auth.logIn("JohnDoe", "Password1").status);
    }

    @Test
    public void successfulLoginResetsTheFailureCount() {
        auth.register("JohnDoe", "Password1");
        for (int i = 0; i < 4; i++) {
            auth.logIn("JohnDoe", "Wrong1234");
        }
        auth.logIn("JohnDoe", "Password1");
        assertEquals(0, store.findByUsername("JohnDoe").failedAttempts);

        // A fresh run of four failures should not lock.
        for (int i = 0; i < 4; i++) {
            assertEquals(Status.INVALID_CREDENTIALS, auth.logIn("JohnDoe", "Wrong1234").status);
        }
    }

    @Test
    public void expiredLockStartsAFreshCount() {
        auth.register("JohnDoe", "Password1");
        for (int i = 0; i < 5; i++) {
            auth.logIn("JohnDoe", "Wrong1234");
        }
        clock.advanceMinutes(16);
        // One wrong guess after the lock expires is failure 1, not failure 6.
        assertEquals(Status.INVALID_CREDENTIALS, auth.logIn("JohnDoe", "Wrong1234").status);
        assertEquals(1, store.findByUsername("JohnDoe").failedAttempts);
    }

    // ---------- legacy upgrade ----------

    @Test
    public void legacyAccountLogsInAndIsUpgradedToPbkdf2() {
        long id = store.addLegacyUser("JohnDoe", LEGACY_HASH);

        AuthService.Result r = auth.logIn("JohnDoe", "Password1");
        assertEquals(Status.SUCCESS, r.status);
        assertEquals(id, r.userId);

        UserStore.UserRecord upgraded = store.findByUsername("JohnDoe");
        assertEquals(PasswordHasher.VERSION_PBKDF2, upgraded.hashVersion);
        assertNotNull(upgraded.saltHex);
        assertTrue(!LEGACY_HASH.equals(upgraded.passwordHash));

        // And the upgraded hash still works.
        assertEquals(Status.SUCCESS, auth.logIn("JohnDoe", "Password1").status);
    }

    @Test
    public void legacyAccountWithWrongPasswordIsNotUpgraded() {
        store.addLegacyUser("JohnDoe", LEGACY_HASH);
        assertEquals(Status.INVALID_CREDENTIALS, auth.logIn("JohnDoe", "Wrong1234").status);
        assertEquals(PasswordHasher.VERSION_LEGACY_SHA256,
                store.findByUsername("JohnDoe").hashVersion);
    }

    @Test
    public void oversizedPasswordIsRejectedWithoutHashing() {
        auth.register("JohnDoe", "Password1");
        StringBuilder huge = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            huge.append("a1");
        }
        assertEquals(Status.INVALID_CREDENTIALS, auth.logIn("JohnDoe", huge.toString()).status);
    }

    // ---------- password confirmation (version 4.0) ----------

    @Test
    public void confirmPasswordAcceptsOnlyTheSignedInUsersPassword() {
        long id = auth.register("JohnDoe", "Password1").userId;
        assertEquals(Status.SUCCESS, auth.confirmPassword(id, "Password1").status);
        assertEquals(Status.INVALID_CREDENTIALS, auth.confirmPassword(id, "Password2").status);
        assertEquals(Status.EMPTY_FIELDS, auth.confirmPassword(id, "").status);
        assertEquals(Status.INVALID_CREDENTIALS, auth.confirmPassword(999, "Password1").status);
    }

    @Test
    public void confirmPasswordFailuresCountTowardTheLockout() {
        long id = auth.register("JohnDoe", "Password1").userId;
        for (int i = 0; i < AuthService.MAX_FAILED_ATTEMPTS; i++) {
            auth.confirmPassword(id, "Wrong1234");
        }
        assertEquals("Guessing on the delete screen locks the account too",
                Status.LOCKED_OUT, auth.confirmPassword(id, "Password1").status);
        assertEquals(Status.LOCKED_OUT, auth.logIn("JohnDoe", "Password1").status);
    }
}
