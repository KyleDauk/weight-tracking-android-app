package com.example.weighttracking;

/**
 * One dated set of body measurements.
 *
 * The Project One proposal identifies a recomposition user who "cares less
 * about the scale number and more about how their measurements and BMI shift
 * over months." Storing measurements as dated records rather than as a single
 * current snapshot is what makes that shift visible.
 *
 * Produced by {@link DatabaseHelper#getAllMeasurements} reading from the
 * measurements table: (id, user_id, waist_inches, hip_inches, measure_date).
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
