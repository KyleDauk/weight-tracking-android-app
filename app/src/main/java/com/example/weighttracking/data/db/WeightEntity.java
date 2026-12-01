/*
 * File:     WeightEntity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Room entity for the weights table.
 */
package com.example.weighttracking.data.db;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.time.LocalDate;

/**
 * One weigh-in.
 *
 * The composite unique index on (user_id, entry_date) does three jobs:
 *   1. It enforces one entry per user per day in the database, not only in
 *      the app, so no code path can create a duplicate.
 *   2. Every per-user query (WHERE user_id = ?) becomes an index SEARCH
 *      instead of a full table SCAN.
 *   3. Rows come out of the index already in date order, so
 *      ORDER BY entry_date needs no extra sort.
 * It also covers the foreign key column, which SQLite needs to cascade a
 * delete without scanning the table.
 *
 * The 50 to 1,000 lb range and the ISO date format are enforced by
 * triggers (see Schema), because Room cannot declare CHECK constraints.
 */
@Entity(tableName = "weights",
        foreignKeys = @ForeignKey(entity = UserEntity.class,
                parentColumns = "_id", childColumns = "user_id",
                onDelete = ForeignKey.CASCADE),
        indices = @Index(name = "idx_weights_user_date",
                value = {"user_id", "entry_date"}, unique = true))
public class WeightEntity {

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "_id")
    public long id;

    @ColumnInfo(name = "user_id")
    public long userId;

    @NonNull
    @ColumnInfo(name = "entry_date")
    public LocalDate entryDate = LocalDate.of(1970, 1, 1);

    @ColumnInfo(name = "weight_value")
    public double weightValue;

    /** A new row; Room assigns the id on insert. */
    public static WeightEntity of(long userId, LocalDate date, double weight) {
        WeightEntity e = new WeightEntity();
        e.userId = userId;
        e.entryDate = date;
        e.weightValue = weight;
        return e;
    }
}
