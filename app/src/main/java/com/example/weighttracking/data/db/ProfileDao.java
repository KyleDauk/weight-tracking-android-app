/*
 * File:     ProfileDao.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Room queries for the optional profile.
 */
package com.example.weighttracking.data.db;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

@Dao
public interface ProfileDao {

    @Query("SELECT * FROM profile WHERE user_id = :userId")
    ProfileEntity forUser(long userId);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    long insert(ProfileEntity profile);

    /** Matches on the primary key of the row read by forUser. */
    @Update
    int update(ProfileEntity profile);

    @Query("UPDATE profile SET height_inches = :heightInches WHERE user_id = :userId")
    int updateHeight(long userId, double heightInches);
}
