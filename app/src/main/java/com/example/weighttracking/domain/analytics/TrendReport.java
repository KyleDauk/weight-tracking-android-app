/*
 * File:     TrendReport.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures)
 * Purpose:  Immutable result of TrendAnalyzer.analyze for the trend card.
 */
package com.example.weighttracking.domain.analytics;

import java.time.LocalDate;

/** What the trend card on the main screen shows. */
public final class TrendReport {

    /** Which message the card should show under the numbers. */
    public enum Status {
        /** Fewer than two readings on different days in the last 30 days. */
        NOT_ENOUGH_DATA,
        /** A trend exists, but there is no goal to project toward. */
        NO_GOAL,
        /** The latest reading is at or below the goal. */
        GOAL_REACHED,
        /** The trend is level (under about 0.07 lb per week). */
        FLAT,
        /** Above the goal and trending upward. */
        MOVING_AWAY,
        /** On pace, but the goal is more than two years away. */
        BEYOND_HORIZON,
        /** On pace; {@link #projectedGoalDate} is set. */
        ON_TRACK
    }

    /** Readings in the selected range. */
    public final int entriesInRange;
    /** 7-day moving average at the newest reading in range, or null. */
    public final Double movingAverage;
    /** Pounds per week from the 30-day regression, or null. */
    public final Double weeklyRate;
    /** Estimated goal date, only when status is ON_TRACK. */
    public final LocalDate projectedGoalDate;
    public final Status status;

    public TrendReport(int entriesInRange, Double movingAverage, Double weeklyRate,
                       LocalDate projectedGoalDate, Status status) {
        this.entriesInRange = entriesInRange;
        this.movingAverage = movingAverage;
        this.weeklyRate = weeklyRate;
        this.projectedGoalDate = projectedGoalDate;
        this.status = status;
    }
}
