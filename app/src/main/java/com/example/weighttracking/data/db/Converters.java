/*
 * File:     Converters.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Room type converter between java.time.LocalDate and ISO-8601 text.
 */
package com.example.weighttracking.data.db;

import androidx.room.TypeConverter;

import java.time.LocalDate;

/**
 * Stores every date as ISO-8601 text, for example "2026-11-05".
 *
 * Versions 1.0 to 3.0 stored the display text ("Nov 5, 2026"), which SQL
 * compares alphabetically, so "Aug" sorted before "Jul" and ORDER BY,
 * BETWEEN, and GROUP BY on dates gave wrong answers. ISO-8601 text sorts in
 * the same order as the dates it represents, so the database itself can now
 * order, range-filter, index, and group by date. Display formatting stays in
 * DateFormats, at the edge of the app.
 */
public class Converters {

    @TypeConverter
    public static String fromLocalDate(LocalDate date) {
        return date == null ? null : date.toString();
    }

    @TypeConverter
    public static LocalDate toLocalDate(String iso) {
        return iso == null ? null : LocalDate.parse(iso);
    }
}
