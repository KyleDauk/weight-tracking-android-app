/*
 * File:     DateFormats.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  The single definition of how dates are written and read.
 */
package com.example.weighttracking.domain;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Formats and parses the dates stored with weight and measurement entries.
 *
 * Version 1.0 repeated the pattern "MMM d, yyyy" in four places across three
 * Activities. If one copy had changed, entries written by one screen would no
 * longer parse on another. Keeping the pattern here removes that risk.
 *
 * SimpleDateFormat is not thread-safe, and the Repository now runs on a
 * background thread, so a new formatter is created per call instead of being
 * shared through a static field.
 *
 * Note: dates are still stored as display text in this enhancement. Moving
 * storage to sortable ISO-8601 values is part of Enhancement Two
 * (algorithms and data structures), which needs date ordering for trend
 * analysis.
 */
public final class DateFormats {

    /** Display and storage pattern, for example "Jul 27, 2026". */
    public static final String DISPLAY_PATTERN = "MMM d, yyyy";

    private DateFormats() {
    }

    /** Formats a date for display and storage. */
    public static String format(Date date) {
        return newFormatter().format(date);
    }

    /**
     * Parses text produced by {@link #format(Date)}.
     *
     * @return the parsed date, or null when the text is null or does not
     *         match the pattern exactly
     */
    public static Date parse(String text) {
        if (text == null) {
            return null;
        }
        try {
            return newFormatter().parse(text.trim());
        } catch (ParseException e) {
            return null;
        }
    }

    private static SimpleDateFormat newFormatter() {
        SimpleDateFormat format = new SimpleDateFormat(DISPLAY_PATTERN, Locale.US);
        // Strict parsing: "Feb 30, 2026" is rejected instead of silently
        // becoming March 2.
        format.setLenient(false);
        return format;
    }
}
