/*
 * File:     MeasurementDao.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Room queries for waist and hip measurements.
 */
package com.example.weighttracking.data.db;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface MeasurementDao {

    /**
     * Newest first by date. Version 3.0 ordered by _id (insertion order),
     * because the stored display text could not be sorted; ISO-8601 dates
     * make ORDER BY measure_date correct.
     */
    @Query("SELECT * FROM measurements WHERE user_id = :userId"
            + " ORDER BY measure_date DESC, _id DESC")
    List<MeasurementEntity> forUserNewestFirst(long userId);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    long insert(MeasurementEntity measurement);

    @Query("DELETE FROM measurements WHERE _id = :id AND user_id = :userId")
    int delete(long userId, long id);
}
