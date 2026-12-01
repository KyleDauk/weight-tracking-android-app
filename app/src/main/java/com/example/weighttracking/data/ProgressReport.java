/*
 * File:     ProgressReport.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  The weekly or monthly summary shown on the Progress Report
 *           screen, built from the SQL GROUP BY results.
 */
package com.example.weighttracking.data;

import com.example.weighttracking.data.db.PeriodSummary;
import com.example.weighttracking.domain.DateFormats;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class ProgressReport {

    public enum Period {
        WEEKLY, MONTHLY
    }

    /** One week or month. */
    public static final class Row {
        /** "Nov 16, 2026" (the Monday) for a week, "November 2026" for a month. */
        public final String label;
        public final int entries;
        public final double average;
        public final double minimum;
        public final double maximum;
        /** Average minus the previous period's average; null for the first. */
        public final Double changeFromPrevious;

        Row(String label, int entries, double average, double minimum, double maximum,
            Double changeFromPrevious) {
            this.label = label;
            this.entries = entries;
            this.average = average;
            this.minimum = minimum;
            this.maximum = maximum;
            this.changeFromPrevious = changeFromPrevious;
        }
    }

    private static final DateTimeFormatter MONTH =
            DateTimeFormatter.ofPattern("MMMM uuuu", Locale.US);

    public final Period period;
    /** Newest period first. */
    public final List<Row> rows;
    /** Latest weight minus first weight by date; null with fewer than one entry. */
    public final Double totalChange;

    private ProgressReport(Period period, List<Row> rows, Double totalChange) {
        this.period = period;
        this.rows = Collections.unmodifiableList(rows);
        this.totalChange = totalChange;
    }

    /**
     * @param newestFirst one summary per period from ReportDao
     * @param first       the first weight by date, or null
     * @param latest      the latest weight by date, or null
     */
    public static ProgressReport from(Period period, List<PeriodSummary> newestFirst,
                                      Double first, Double latest) {
        List<Row> rows = new ArrayList<>(newestFirst.size());
        for (int i = 0; i < newestFirst.size(); i++) {
            PeriodSummary s = newestFirst.get(i);
            // The list is newest first, so the previous period is the next item.
            Double change = i + 1 < newestFirst.size()
                    ? s.average - newestFirst.get(i + 1).average
                    : null;
            rows.add(new Row(label(period, s.period), s.entries, s.average, s.minimum,
                    s.maximum, change));
        }
        Double total = (first == null || latest == null) ? null : latest - first;
        return new ProgressReport(period, rows, total);
    }

    private static String label(Period period, String key) {
        return period == Period.WEEKLY
                ? DateFormats.format(LocalDate.parse(key))
                : YearMonth.parse(key).format(MONTH);
    }
}
