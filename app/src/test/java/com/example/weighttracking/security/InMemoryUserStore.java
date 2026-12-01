/*
 * File:     InMemoryUserStore.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Version 2.0 added this class in Enhancement One.
 * Purpose:  Test double for UserStore that keeps accounts in a map.
 */
package com.example.weighttracking.security;

import java.util.HashMap;
import java.util.Map;

/** Behaves like the users table, without SQLite. */
public class InMemoryUserStore implements UserStore {

    private final Map<String, UserRecord> byName = new HashMap<>();
    private long nextId = 1;

    @Override
    public UserRecord findByUsername(String username) {
        return byName.get(username);
    }

    @Override
    public UserRecord findById(long userId) {
        for (UserRecord r : byName.values()) {
            if (r.id == userId) {
                return r;
            }
        }
        return null;
    }

    @Override
    public long insertUser(String username, String passwordHash, String saltHex, int hashVersion) {
        if (byName.containsKey(username)) {
            return -1;
        }
        long id = nextId++;
        byName.put(username, new UserRecord(id, username, passwordHash, saltHex,
                hashVersion, 0, 0));
        return id;
    }

    @Override
    public void updatePasswordHash(long userId, String passwordHash, String saltHex,
                                   int hashVersion) {
        UserRecord old = byId(userId);
        byName.put(old.username, new UserRecord(old.id, old.username, passwordHash, saltHex,
                hashVersion, old.failedAttempts, old.lockedUntilMillis));
    }

    @Override
    public void recordFailedAttempts(long userId, int failedAttempts, long lockedUntilMillis) {
        UserRecord old = byId(userId);
        byName.put(old.username, new UserRecord(old.id, old.username, old.passwordHash,
                old.saltHex, old.hashVersion, failedAttempts, lockedUntilMillis));
    }

    @Override
    public void clearFailedAttempts(long userId) {
        recordFailedAttempts(userId, 0, 0);
    }

    /** Adds an account exactly as version 1.0 stored it (unsalted SHA-256). */
    public long addLegacyUser(String username, String sha256Hex) {
        long id = nextId++;
        byName.put(username, new UserRecord(id, username, sha256Hex, null,
                PasswordHasher.VERSION_LEGACY_SHA256, 0, 0));
        return id;
    }

    private UserRecord byId(long id) {
        for (UserRecord r : byName.values()) {
            if (r.id == id) {
                return r;
            }
        }
        throw new IllegalArgumentException("No user " + id);
    }
}
