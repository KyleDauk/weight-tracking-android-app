/*
 * File:     RoomUserStore.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  The UserStore that AuthService uses, backed by Room.
 */
package com.example.weighttracking.data;

import com.example.weighttracking.data.db.AppDatabase;
import com.example.weighttracking.data.db.UserEntity;
import com.example.weighttracking.security.UserStore;

import java.util.function.Supplier;

/**
 * Replaces DatabaseHelper as AuthService's storage. Because AuthService
 * depends only on the UserStore interface (an Enhancement One decision), the
 * lockout, hashing, and legacy-upgrade rules did not change at all when the
 * storage moved to Room.
 *
 * The database is supplied lazily, so it is opened (and, in the app,
 * decrypted) on the background thread at the first login, not on the main
 * thread when the app starts.
 */
public final class RoomUserStore implements UserStore {

    private final Supplier<AppDatabase> database;

    public RoomUserStore(Supplier<AppDatabase> database) {
        this.database = database;
    }

    @Override
    public UserRecord findByUsername(String username) {
        return toRecord(database.get().userDao().findByUsername(username));
    }

    @Override
    public UserRecord findById(long userId) {
        return toRecord(database.get().userDao().findById(userId));
    }

    @Override
    public long insertUser(String username, String passwordHash, String saltHex, int hashVersion) {
        UserEntity user = new UserEntity();
        user.username = username;
        user.passwordHash = passwordHash;
        user.salt = saltHex;
        user.hashVersion = hashVersion;
        // IGNORE on the unique username index returns -1 instead of
        // throwing, which also closes the check-then-insert race.
        return database.get().userDao().insert(user);
    }

    @Override
    public void updatePasswordHash(long userId, String passwordHash, String saltHex,
                                   int hashVersion) {
        database.get().userDao().updatePasswordHash(userId, passwordHash, saltHex, hashVersion);
    }

    @Override
    public void recordFailedAttempts(long userId, int failedAttempts, long lockedUntilMillis) {
        database.get().userDao().recordFailedAttempts(userId, failedAttempts, lockedUntilMillis);
    }

    @Override
    public void clearFailedAttempts(long userId) {
        recordFailedAttempts(userId, 0, 0);
    }

    private static UserRecord toRecord(UserEntity u) {
        if (u == null) {
            return null;
        }
        return new UserRecord(u.id, u.username, u.passwordHash, u.salt,
                u.hashVersion, u.failedAttempts, u.lockedUntil);
    }
}
