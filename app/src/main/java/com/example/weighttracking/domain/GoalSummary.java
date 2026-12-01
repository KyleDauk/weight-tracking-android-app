/*
 * File:     GoalSummary.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures).
 *           Version 2.0 added this class in Enhancement One.
 * Purpose:  The goal card's content, computed from the weight list and the
 *           goal without any Android dependency.
 */
package com.example.weighttracking.domain;

import com.example.weighttracking.data.WeightEntry;

import java.util.List;

/**
 * What the goal card on the main screen should say.
 *
 * Version 1.0 computed this inside WeightGridActivity.updateSummary(), mixed
 * with TextView calls, so the rule could only be checked by running the app.
 * As a plain value class it is computed by the ViewModel and unit tested.
 */
public final class GoalSummary {

    public enum Status {
        /** No goal saved yet. */
        NO_GOAL,
        /** A goal exists but nothing has been logged to compare against it. */
        NO_ENTRIES,
        /** The latest weight is at or below the goal. */
        REACHED,
        /** The latest weight is above the goal; see {@link #remaining}. */
        REMAINING
    }

    /** Most recent weight, or null when there are no entries. */
    public final Double latest;
    /** Goal weight, or null when none is set. */
    public final Double goal;
    public final Status status;
    /** Pounds still to lose; 0 unless status is REMAINING. */
    public final double remaining;

    private GoalSummary(Double latest, Double goal, Status status, double remaining) {
        this.latest = latest;
        this.goal = goal;
        this.status = status;
        this.remaining = remaining;
    }

    /**
     * @param newestFirst weight entries with the most recent first, as the
     *                    repository returns them
     * @param goal        the goal weight, or null when none is set
     */
    public static GoalSummary from(List<WeightEntry> newestFirst, Double goal) {
        Double latest = (newestFirst == null || newestFirst.isEmpty())
                ? null : newestFirst.get(0).getWeightValue();

        if (goal == null) {
            return new GoalSummary(latest, null, Status.NO_GOAL, 0);
        }
        if (latest == null) {
            return new GoalSummary(null, goal, Status.NO_ENTRIES, 0);
        }
        if (isGoalReached(latest, goal)) {
            return new GoalSummary(latest, goal, Status.REACHED, 0);
        }
        return new GoalSummary(latest, goal, Status.REMAINING, latest - goal);
    }

    /**
     * Goal card from the latest weight directly. Used with WeightHistory,
     * whose latest() is O(log n) and already chronological, so the screen
     * no longer needs the full list just to read its first element.
     *
     * @param latest the latest weight by date, or null when none
     * @param goal   the goal weight, or null when none is set
     */
    public static GoalSummary of(Double latest, Double goal) {
        if (goal == null) {
            return new GoalSummary(latest, null, Status.NO_GOAL, 0);
        }
        if (latest == null) {
            return new GoalSummary(null, goal, Status.NO_ENTRIES, 0);
        }
        if (isGoalReached(latest, goal)) {
            return new GoalSummary(latest, goal, Status.REACHED, 0);
        }
        return new GoalSummary(latest, goal, Status.REMAINING, latest - goal);
    }

    /** The single definition of "goal reached", shared with AddWeightViewModel. */
    public static boolean isGoalReached(double weight, Double goal) {
        return goal != null && weight <= goal;
    }
}
