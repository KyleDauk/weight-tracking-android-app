/*
 * File:     UserEntity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Room entity for the users table.
 */
package com.example.weighttracking.data.db;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * One account. The authentication columns were added in schema version 2
 * (Enhancement One). The unique index replaces version 1.0's column-level
 * UNIQUE so Room can verify it.
 */
@Entity(tableName = "users",
        indices = {@Index(value = "username", unique = true)})
public class UserEntity {

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "_id")
    public long id;

    @NonNull
    @ColumnInfo(name = "username")
    public String username = "";

    @NonNull
    @ColumnInfo(name = "password_hash")
    public String passwordHash = "";

    /** Null only for version 1.0 accounts that have not logged in since. */
    @Nullable
    @ColumnInfo(name = "salt")
    public String salt;

    @ColumnInfo(name = "hash_version")
    public int hashVersion;

    @ColumnInfo(name = "failed_attempts")
    public int failedAttempts;

    /** Epoch milliseconds; 0 means not locked. */
    @ColumnInfo(name = "locked_until")
    public long lockedUntil;
}
