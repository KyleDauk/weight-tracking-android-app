/*
 * File:     MeasurementEntity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Room entity for the measurements table.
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
 * One waist and hip measurement. Several per day are allowed, so the
 * (user_id, measure_date) index is not unique; it serves the per-user,
 * date-ordered list and the cascading delete.
 */
@Entity(tableName = "measurements",
        foreignKeys = @ForeignKey(entity = UserEntity.class,
                parentColumns = "_id", childColumns = "user_id",
                onDelete = ForeignKey.CASCADE),
        indices = @Index(name = "idx_measurements_user_date",
                value = {"user_id", "measure_date"}))
public class MeasurementEntity {

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "_id")
    public long id;

    @ColumnInfo(name = "user_id")
    public long userId;

    @ColumnInfo(name = "waist_inches")
    public double waistInches;

    @ColumnInfo(name = "hip_inches")
    public double hipInches;

    @NonNull
    @ColumnInfo(name = "measure_date")
    public LocalDate measureDate = LocalDate.of(1970, 1, 1);
}
