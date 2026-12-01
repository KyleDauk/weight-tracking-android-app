/*
 * File:     WeightEntry.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Earlier: 2.0 (Enhancement One) and 1.0 (CS 360, Mobile
 *           Architecture and Programming, August 2026).
 * Purpose:  Immutable model for one weight reading.
 */
package com.example.weighttracking.data;

/**
 * A single weight reading.
 *
 * Produced by
 * {@link com.example.weighttracking.domain.analytics.WeightHistory#rowsNewestFirst}
 * from the weights table; the change field is recalculated on every read rather than stored,
 * so it never goes stale after an add or delete.
 */
public class WeightEntry {

    private final long id;
    private final String entryDate;
    private final double weightValue;
    private final Double changeFromPrevious;

    public WeightEntry(long id, String entryDate, double weightValue, Double changeFromPrevious) {
        this.id = id;
        this.entryDate = entryDate;
        this.weightValue = weightValue;
        this.changeFromPrevious = changeFromPrevious;
    }

    public long getId() {
        return id;
    }

    public String getEntryDate() {
        return entryDate;
    }

    public double getWeightValue() {
        return weightValue;
    }

    /** Null for the oldest entry, which has nothing to compare against. */
    public Double getChangeFromPrevious() {
        return changeFromPrevious;
    }
}
