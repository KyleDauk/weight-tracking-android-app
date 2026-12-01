/*
 * File:     Dashboard.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures)
 * Purpose:  Everything the main screen shows, produced in one background
 *           step: grid rows for the selected range, the goal card, and the
 *           trend card.
 */
package com.example.weighttracking.data;

import com.example.weighttracking.domain.GoalSummary;
import com.example.weighttracking.domain.analytics.TrendReport;

import java.util.Collections;
import java.util.List;

/** Immutable snapshot for WeightGridViewModel. */
public final class Dashboard {

    /** Rows in the selected range, newest first by date. */
    public final List<WeightEntry> rows;
    /** Goal card, based on the latest entry by date across all history. */
    public final GoalSummary summary;
    public final TrendReport trend;
    /** Entries across all history, so the screen can tell "no data at all"
     *  apart from "nothing in this range". */
    public final int totalEntries;

    public Dashboard(List<WeightEntry> rows, GoalSummary summary, TrendReport trend,
                     int totalEntries) {
        this.rows = Collections.unmodifiableList(rows);
        this.summary = summary;
        this.trend = trend;
        this.totalEntries = totalEntries;
    }
}
