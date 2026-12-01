/*
 * File:     ReportDao.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Aggregate SQL queries behind the Progress Report screen.
 */
package com.example.weighttracking.data.db;

import androidx.room.Dao;
import androidx.room.Query;

import java.util.List;

/**
 * Weekly and monthly summaries computed by SQLite with GROUP BY.
 *
 * Version 3.0 could not do this in SQL at all, because its dates were
 * display text. With ISO-8601 dates, SQLite's own date functions group the
 * rows: date(entry_date, 'weekday 0', '-6 days') moves each date to the
 * Monday of its week, and strftime('%Y-%m', entry_date) to its month. Only
 * the summary rows (one per week or month) leave the database, instead of
 * every weigh-in.
 *
 * The change from one period to the next is computed in Java, because the
 * LAG() window function needs SQLite 3.25, and API 26 devices ship 3.18.
 */
@Dao
public interface ReportDao {

    @Query("SELECT date(entry_date, 'weekday 0', '-6 days') AS period,"
            + " COUNT(*) AS entries, AVG(weight_value) AS average,"
            + " MIN(weight_value) AS minimum, MAX(weight_value) AS maximum"
            + " FROM weights WHERE user_id = :userId"
            + " GROUP BY period ORDER BY period DESC")
    List<PeriodSummary> weekly(long userId);

    @Query("SELECT strftime('%Y-%m', entry_date) AS period,"
            + " COUNT(*) AS entries, AVG(weight_value) AS average,"
            + " MIN(weight_value) AS minimum, MAX(weight_value) AS maximum"
            + " FROM weights WHERE user_id = :userId"
            + " GROUP BY period ORDER BY period DESC")
    List<PeriodSummary> monthly(long userId);

    /** The first weigh-in by date; one index lookup, no sort. */
    @Query("SELECT weight_value FROM weights WHERE user_id = :userId"
            + " ORDER BY entry_date ASC LIMIT 1")
    Double firstWeight(long userId);

    /** The latest weigh-in by date; one index lookup, no sort. */
    @Query("SELECT weight_value FROM weights WHERE user_id = :userId"
            + " ORDER BY entry_date DESC LIMIT 1")
    Double latestWeight(long userId);
}
