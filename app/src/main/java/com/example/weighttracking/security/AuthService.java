/*
 * File:     AuthService.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Version 2.0 added this class in Enhancement One.
 * Purpose:  Account creation and login: validation, salted hashing, account
 *           lockout, and transparent upgrade of legacy password hashes.
 */
package com.example.weighttracking.security;

import com.example.weighttracking.domain.Clock;
import com.example.weighttracking.domain.InputValidator;

/**
 * Business rules for signing up and signing in.
 *
 * Version 1.0 placed these rules in LoginActivity and DatabaseHelper, mixed
 * with UI and SQL code. Moving them here gives one class that can be read
 * and tested on its own. Every method is synchronous and slow by design
 * (PBKDF2), so callers must run it on a background thread; LoginViewModel
 * does this through an Executor.
 *
 * Lockout policy: five consecutive failed logins lock the account for 15
 * minutes. While locked, the password is not checked at all, so a correct
 * guess during the lock window cannot be detected by an attacker. The
 * counter resets after a successful login or when a lock expires.
 */
public final class AuthService {

    public static final int MAX_FAILED_ATTEMPTS = 5;
    public static final long LOCKOUT_MILLIS = 15L * 60L * 1000L;

    /** Every way a request can finish. The UI maps each to a message. */
    public enum Status {
        SUCCESS,
        EMPTY_FIELDS,
        INVALID_CREDENTIALS,
        LOCKED_OUT,
        USERNAME_TAKEN,
        INVALID_USERNAME,
        WEAK_PASSWORD
    }

    /** The outcome of a login or registration attempt. */
    public static final class Result {
        public final Status status;
        /** The signed-in user's id when status is SUCCESS, otherwise -1. */
        public final long userId;
        /** When status is LOCKED_OUT, the time the lock ends. */
        public final long lockedUntilMillis;
        /** When status is WEAK_PASSWORD or INVALID_USERNAME, the exact rule broken. */
        public final InputValidator.Problem problem;

        private Result(Status status, long userId, long lockedUntilMillis,
                       InputValidator.Problem problem) {
            this.status = status;
            this.userId = userId;
            this.lockedUntilMillis = lockedUntilMillis;
            this.problem = problem;
        }

        static Result success(long userId) {
            return new Result(Status.SUCCESS, userId, 0, InputValidator.Problem.NONE);
        }

        static Result failure(Status status) {
            return new Result(status, -1, 0, InputValidator.Problem.NONE);
        }

        static Result locked(long until) {
            return new Result(Status.LOCKED_OUT, -1, until, InputValidator.Problem.NONE);
        }

        static Result invalid(Status status, InputValidator.Problem problem) {
            return new Result(status, -1, 0, problem);
        }
    }

    private final UserStore store;
    private final PasswordHasher hasher;
    private final Clock clock;

    /** Dependencies are passed in (constructor injection) so tests can
     *  supply an in-memory store, a fast hasher, and a controllable clock. */
    public AuthService(UserStore store, PasswordHasher hasher, Clock clock) {
        this.store = store;
        this.hasher = hasher;
        this.clock = clock;
    }

    /**
     * Creates an account after checking the username format and password
     * policy. The password is stored only as a PBKDF2 hash with a new salt.
     */
    public Result register(String username, String password) {
        if (isBlank(username) || password == null || password.isEmpty()) {
            return Result.failure(Status.EMPTY_FIELDS);
        }
        InputValidator.Problem usernameProblem = InputValidator.checkUsername(username);
        if (usernameProblem != InputValidator.Problem.NONE) {
            return Result.invalid(Status.INVALID_USERNAME, usernameProblem);
        }
        InputValidator.Problem passwordProblem = InputValidator.checkNewPassword(password);
        if (passwordProblem != InputValidator.Problem.NONE) {
            return Result.invalid(Status.WEAK_PASSWORD, passwordProblem);
        }

        byte[] salt = hasher.newSalt();
        String hash = hasher.hash(password, salt);
        long id = store.insertUser(username, hash, PasswordHasher.toHex(salt),
                PasswordHasher.VERSION_PBKDF2);
        if (id == -1) {
            return Result.failure(Status.USERNAME_TAKEN);
        }
        return Result.success(id);
    }

    /**
     * Checks a login. See the class comment for the lockout rules.
     *
     * The same INVALID_CREDENTIALS status is returned for an unknown
     * username and for a wrong password, and both paths perform one full
     * hash, so neither the message nor the timing reveals which usernames
     * exist.
     */
    public Result logIn(String username, String password) {
        if (isBlank(username) || password == null || password.isEmpty()) {
            return Result.failure(Status.EMPTY_FIELDS);
        }
        if (password.length() > InputValidator.MAX_PASSWORD_LENGTH) {
            // No stored password can be this long, so skip the expensive hash.
            return Result.failure(Status.INVALID_CREDENTIALS);
        }

        UserStore.UserRecord user = store.findByUsername(username);
        if (user == null) {
            hasher.burnTime(password);
            return Result.failure(Status.INVALID_CREDENTIALS);
        }

        long now = clock.nowMillis();
        if (user.lockedUntilMillis > now) {
            return Result.locked(user.lockedUntilMillis);
        }

        if (passwordMatches(user, password)) {
            upgradeLegacyHashIfNeeded(user, password);
            if (user.failedAttempts > 0 || user.lockedUntilMillis > 0) {
                store.clearFailedAttempts(user.id);
            }
            return Result.success(user.id);
        }

        return recordFailure(user, now);
    }

    /**
     * Re-checks the signed-in user's password before a destructive action
     * (version 4.0: account deletion). It applies exactly the logIn rules,
     * including the failure count and lockout, so a phone left unlocked
     * cannot be used to guess the password faster here than on the login
     * screen.
     */
    public Result confirmPassword(long userId, String password) {
        UserStore.UserRecord user = store.findById(userId);
        if (user == null) {
            return Result.failure(Status.INVALID_CREDENTIALS);
        }
        return logIn(user.username, password);
    }

    private boolean passwordMatches(UserStore.UserRecord user, String password) {
        if (user.hashVersion == PasswordHasher.VERSION_PBKDF2) {
            return hasher.verify(password, user.saltHex, user.passwordHash);
        }
        return hasher.verifyLegacy(password, user.passwordHash);
    }

    /**
     * Version 1.0 accounts have unsalted SHA-256 hashes. The plaintext
     * password is only available at the moment the user types it, so this
     * is the one point where the hash can be replaced. After this runs once,
     * the weak hash no longer exists in the database.
     */
    private void upgradeLegacyHashIfNeeded(UserStore.UserRecord user, String password) {
        if (user.hashVersion == PasswordHasher.VERSION_PBKDF2) {
            return;
        }
        byte[] salt = hasher.newSalt();
        store.updatePasswordHash(user.id, hasher.hash(password, salt),
                PasswordHasher.toHex(salt), PasswordHasher.VERSION_PBKDF2);
    }

    private Result recordFailure(UserStore.UserRecord user, long now) {
        // An expired lock starts a fresh count rather than carrying over.
        boolean lockExpired = user.lockedUntilMillis > 0 && user.lockedUntilMillis <= now;
        int attempts = (lockExpired ? 0 : user.failedAttempts) + 1;

        if (attempts >= MAX_FAILED_ATTEMPTS) {
            long until = now + LOCKOUT_MILLIS;
            store.recordFailedAttempts(user.id, 0, until);
            return Result.locked(until);
        }
        store.recordFailedAttempts(user.id, attempts, 0);
        return Result.failure(Status.INVALID_CREDENTIALS);
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
