package com.example.weighttracking;

/**
 * A single weight reading.
 *
 * Produced by {@link DatabaseHelper#getAllWeights} reading from the weights
 * table; the change field is recalculated on every read rather than stored,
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
