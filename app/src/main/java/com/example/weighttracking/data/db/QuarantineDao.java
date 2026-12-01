/*
 * File:     QuarantineDao.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Room queries for rows set aside by the version 3 migration.
 */
package com.example.weighttracking.data.db;

import androidx.room.Dao;
import androidx.room.Query;

@Dao
public interface QuarantineDao {

    @Query("SELECT COUNT(*) FROM migration_quarantine")
    int count();

    @Query("SELECT COUNT(*) FROM migration_quarantine WHERE reason = :reason")
    int countWithReason(String reason);

    /** Part of account deletion; quarantined rows have no foreign key. */
    @Query("DELETE FROM migration_quarantine WHERE user_id = :userId")
    int deleteForUser(long userId);
}
