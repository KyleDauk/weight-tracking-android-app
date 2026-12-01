/*
 * File:     DateFormats.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Version 2.0 added this class in Enhancement One.
 * Purpose:  The single definition of how dates are shown and typed, and
 *           the conversion from display text to sortable LocalDate keys.
 */
package com.example.weighttracking.domain;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Formats and parses the dates stored with weight and measurement entries.
 *
 * Version 3.0 changes:
 *   - Converts stored text such as "Jul 27, 2026" into a java.time
 *     LocalDate. LocalDate compares chronologically, so it can be the key of
 *     the date-ordered index in WeightHistory. The text itself sorts
 *     alphabetically ("Aug" before "Jul"), which is why version 1.0 could
 *     not order entries by date.
 *   - Uses one shared DateTimeFormatter. Unlike SimpleDateFormat, it is
 *     immutable and thread-safe, so version 2.0's "new formatter on every
 *     call" (an allocation per call on the background thread) is no longer
 *     needed.
 *
 * Version 4.0 (Enhancement Three): the database now stores ISO-8601 text
 * through the Room Converters class, and the version 3 migration uses
 * parseLocalDate to convert every older row. This class is now used only
 * for what the user sees and types.
 */
public final class DateFormats {

    /** Display and storage pattern, for example "Jul 27, 2026". */
    public static final String DISPLAY_PATTERN = "MMM d, uuuu";

    /**
     * STRICT resolution rejects impossible dates such as "Feb 30, 2026"
     * instead of silently rolling them into March.
     */
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter
            .ofPattern(DISPLAY_PATTERN, Locale.US)
            .withResolverStyle(ResolverStyle.STRICT);

    private DateFormats() {
    }

    /** Formats a calendar day for display and storage. */
    public static String format(LocalDate date) {
        return FORMATTER.format(date);
    }

    /** Formats a java.util.Date (from a date picker) in the device time zone. */
    public static String format(Date date) {
        return format(toLocalDate(date));
    }

    /**
     * Parses stored text into a LocalDate.
     *
     * @return the date, or null when the text is null or not an exact match
     */
    public static LocalDate parseLocalDate(String text) {
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim(), FORMATTER);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /**
     * Parses stored text into a java.util.Date at local midnight, for the
     * date pickers.
     *
     * @return the date, or null when the text does not parse
     */
    public static Date parse(String text) {
        LocalDate date = parseLocalDate(text);
        return date == null ? null
                : Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    /** The calendar day of a java.util.Date in the device time zone. */
    public static LocalDate toLocalDate(Date date) {
        return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }

    /** The calendar day of a Calendar, read field by field (no time zone math). */
    public static LocalDate toLocalDate(Calendar calendar) {
        return LocalDate.of(calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH) + 1,
                calendar.get(Calendar.DAY_OF_MONTH));
    }

    /** Today's date for a clock reading, in the device time zone. */
    public static LocalDate today(Clock clock) {
        return java.time.Instant.ofEpochMilli(clock.nowMillis())
                .atZone(ZoneId.systemDefault()).toLocalDate();
    }
}
