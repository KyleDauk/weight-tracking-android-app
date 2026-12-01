/*
 * File:     MeasurementEntry.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Earlier: 2.0 (Enhancement One) and 1.0 (CS 360, Mobile
 *           Architecture and Programming, August 2026).
 * Purpose:  Immutable model for one dated set of body measurements.
 */
package com.example.weighttracking.data;

/**
 * One dated set of body measurements.
 *
 * The Project One proposal identifies a recomposition user who "cares less
 * about the scale number and more about how their measurements and BMI shift
 * over months." Storing measurements as dated records rather than as a single
 * current snapshot is what makes that shift visible.
 *
 * Produced by
 * {@link com.example.weighttracking.data.RoomTrackerRepository#loadMeasurements}
 * reading from the measurements table: (id, user_id, waist_inches, hip_inches, measure_date).
 * Height is not part of this table since it is a property of the profile
 * rather than of any one measurement; it lives on {@link UserProfile}
 * instead.
 */
public class MeasurementEntry {

    private final long id;
    private final String measureDate;
    private final double waistInches;
    private final double hipInches;
    private final Double waistChange;

    public MeasurementEntry(long id, String measureDate, double waistInches,
                            double hipInches, Double waistChange) {
        this.id = id;
        this.measureDate = measureDate;
        this.waistInches = waistInches;
        this.hipInches = hipInches;
        this.waistChange = waistChange;
    }

    public long getId() {
        return id;
    }

    public String getMeasureDate() {
        return measureDate;
    }

    public double getWaistInches() {
        return waistInches;
    }

    public double getHipInches() {
        return hipInches;
    }

    /** Null for the oldest record, which has nothing to compare against. */
    public Double getWaistChange() {
        return waistChange;
    }
}
