/*
 * File:     GoalEntity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Room entity for the goals table.
 */
package com.example.weighttracking.data.db;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** The goal weight; at most one row per user (unique index on user_id). */
@Entity(tableName = "goals",
        foreignKeys = @ForeignKey(entity = UserEntity.class,
                parentColumns = "_id", childColumns = "user_id",
                onDelete = ForeignKey.CASCADE),
        indices = @Index(value = "user_id", unique = true))
public class GoalEntity {

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "_id")
    public long id;

    @ColumnInfo(name = "user_id")
    public long userId;

    @ColumnInfo(name = "goal_weight")
    public double goalWeight;
}
