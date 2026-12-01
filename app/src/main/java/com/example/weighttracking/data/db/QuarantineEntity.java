/*
 * File:     QuarantineEntity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Room entity for rows set aside by the version 3 migration.
 */
package com.example.weighttracking.data.db;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * A row from an older database that breaks a version 3 rule: a date that
 * cannot be read, a weight outside 50 to 1,000 lb, a second entry on the
 * same day, or a row whose user no longer exists.
 *
 * Versions 1.0 and 2.0 accepted such rows. Dropping them during the upgrade
 * would silently destroy health data, and refusing to upgrade would lock
 * the user out of the app on every launch. Copying them here keeps the
 * evidence while the new tables stay clean. Account deletion removes a
 * user's quarantined rows too.
 */
@Entity(tableName = "migration_quarantine",
        indices = @Index(value = "user_id"))
public class QuarantineEntity {

    /** Why a row was set aside. Stored as the enum name. */
    public static final String UNREADABLE_DATE = "UNREADABLE_DATE";
    public static final String OUT_OF_RANGE = "OUT_OF_RANGE";
    public static final String DUPLICATE_DATE = "DUPLICATE_DATE";
    public static final String NO_SUCH_USER = "NO_SUCH_USER";

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "_id")
    public long id;

    @NonNull
    @ColumnInfo(name = "source_table")
    public String sourceTable = "";

    @Nullable
    @ColumnInfo(name = "original_id")
    public Long originalId;

    @Nullable
    @ColumnInfo(name = "user_id")
    public Long userId;

    @Nullable
    @ColumnInfo(name = "raw_date")
    public String rawDate;

    @Nullable
    @ColumnInfo(name = "raw_value")
    public Double rawValue;

    @NonNull
    @ColumnInfo(name = "reason")
    public String reason = "";
}
