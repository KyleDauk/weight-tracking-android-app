/*
 * File:     UserStore.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Version 2.0 added this interface in Enhancement One.
 * Purpose:  The storage operations AuthService needs, and the account record
 *           they return.
 */
package com.example.weighttracking.security;

/**
 * Account storage as seen by the authentication logic.
 *
 * AuthService depends on this interface rather than on DatabaseHelper, so the
 * lockout and hash-upgrade rules can be unit tested against an in-memory
 * implementation with no Android framework involved. RoomUserStore is the
 * production implementation (DatabaseHelper until version 3.0).
 */
public interface UserStore {

    /** Returns the account with this exact username, or null if none exists. */
    UserRecord findByUsername(String username);

    /**
     * Returns the account with this id, or null. Version 4.0 uses it to
     * confirm the signed-in user's password before deleting the account.
     */
    UserRecord findById(long userId);

    /**
     * Inserts a new account.
     *
     * @return the new row id, or -1 when the username is already taken
     */
    long insertUser(String username, String passwordHash, String saltHex, int hashVersion);

    /** Replaces the stored hash, salt, and hash version for one account. */
    void updatePasswordHash(long userId, String passwordHash, String saltHex, int hashVersion);

    /** Stores the running failure count and, when locking, the unlock time. */
    void recordFailedAttempts(long userId, int failedAttempts, long lockedUntilMillis);

    /** Resets the failure count and removes any lock after a good login. */
    void clearFailedAttempts(long userId);

    /** One row of the users table, read-only. */
    final class UserRecord {
        public final long id;
        public final String username;
        public final String passwordHash;
        /** Null for version 1.0 accounts, which had no salt. */
        public final String saltHex;
        public final int hashVersion;
        public final int failedAttempts;
        /** Epoch milliseconds; 0 means the account is not locked. */
        public final long lockedUntilMillis;

        public UserRecord(long id, String username, String passwordHash, String saltHex,
                          int hashVersion, int failedAttempts, long lockedUntilMillis) {
            this.id = id;
            this.username = username;
            this.passwordHash = passwordHash;
            this.saltHex = saltHex;
            this.hashVersion = hashVersion;
            this.failedAttempts = failedAttempts;
            this.lockedUntilMillis = lockedUntilMillis;
        }
    }
}
