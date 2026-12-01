/*
 * File:     WeightDao.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Room queries for weigh-ins.
 */
package com.example.weighttracking.data.db;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.time.LocalDate;
import java.util.List;

/**
 * Weight reads and writes. Every statement filters on user_id, so a wrong
 * row id can never reach another user's data, and every filter is served
 * by idx_weights_user_date.
 */
@Dao
public interface WeightDao {

    /** Every entry for one user, in date order straight from the index. */
    @Query("SELECT * FROM weights WHERE user_id = :userId ORDER BY entry_date")
    List<WeightEntity> forUser(long userId);

    /** Dates already logged, so an import can skip them. */
    @Query("SELECT entry_date FROM weights WHERE user_id = :userId")
    List<LocalDate> datesForUser(long userId);

    /** Fails with a constraint error on a second entry for the same day. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    long insert(WeightEntity entry);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insertAll(List<WeightEntity> entries);

    @Query("UPDATE weights SET entry_date = :date, weight_value = :value"
            + " WHERE _id = :id AND user_id = :userId")
    int update(long userId, long id, LocalDate date, double value);

    @Query("DELETE FROM weights WHERE _id = :id AND user_id = :userId")
    int delete(long userId, long id);
}
