/*
 * File:     UserDao.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Room queries for accounts, used by RoomUserStore.
 */
package com.example.weighttracking.data.db;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

/** Account reads and writes. Every statement uses bound parameters. */
@Dao
public interface UserDao {

    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    UserEntity findByUsername(String username);

    @Query("SELECT * FROM users WHERE _id = :id")
    UserEntity findById(long id);

    /** @return the new row id, or -1 when the username is already taken */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insert(UserEntity user);

    @Query("UPDATE users SET password_hash = :hash, salt = :salt, hash_version = :hashVersion"
            + " WHERE _id = :id")
    int updatePasswordHash(long id, String hash, String salt, int hashVersion);

    @Query("UPDATE users SET failed_attempts = :failedAttempts, locked_until = :lockedUntil"
            + " WHERE _id = :id")
    int recordFailedAttempts(long id, int failedAttempts, long lockedUntil);

    /**
     * Deletes the account. ON DELETE CASCADE removes the user's weights,
     * goal, measurements, and profile in the same statement.
     */
    @Query("DELETE FROM users WHERE _id = :id")
    int delete(long id);
}
