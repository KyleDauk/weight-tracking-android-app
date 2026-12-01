/*
 * File:     GoalDao.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Room queries for the goal weight.
 */
package com.example.weighttracking.data.db;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

@Dao
public interface GoalDao {

    /** The goal, or null when none is set. */
    @Query("SELECT goal_weight FROM goals WHERE user_id = :userId")
    Double goalFor(long userId);

    @Query("UPDATE goals SET goal_weight = :goal WHERE user_id = :userId")
    int update(long userId, double goal);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    long insert(GoalEntity goal);
}
