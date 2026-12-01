/*
 * File:     ProfileEntity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Room entity for the profile table.
 */
package com.example.weighttracking.data.db;

import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Optional profile details; at most one row per user. The version 1.0
 * phone_number column is gone: schema version 3 rebuilds this table
 * without it, completing the removal that version 2 could only start.
 */
@Entity(tableName = "profile",
        foreignKeys = @ForeignKey(entity = UserEntity.class,
                parentColumns = "_id", childColumns = "user_id",
                onDelete = ForeignKey.CASCADE),
        indices = @Index(value = "user_id", unique = true))
public class ProfileEntity {

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "_id")
    public long id;

    @ColumnInfo(name = "user_id")
    public long userId;

    @Nullable
    @ColumnInfo(name = "display_name")
    public String displayName;

    @Nullable
    @ColumnInfo(name = "sex")
    public String sex;

    @Nullable
    @ColumnInfo(name = "birth_year")
    public Integer birthYear;

    @Nullable
    @ColumnInfo(name = "birth_month")
    public Integer birthMonth;

    @Nullable
    @ColumnInfo(name = "birth_day")
    public Integer birthDay;

    @Nullable
    @ColumnInfo(name = "training_goal")
    public String trainingGoal;

    @Nullable
    @ColumnInfo(name = "height_inches")
    public Double heightInches;
}
