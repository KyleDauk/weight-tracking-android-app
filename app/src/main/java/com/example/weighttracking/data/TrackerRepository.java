/*
 * File:     TrackerRepository.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  The data operations ViewModels may request, with asynchronous
 *           results.
 */
package com.example.weighttracking.data;

import java.util.List;

/**
 * Single source of truth for weight, goal, measurement, and profile data.
 *
 * ViewModels depend on this interface, not on SQLite. That has two benefits:
 *   1. Unit tests give each ViewModel an in-memory fake, so screen logic is
 *      tested without a device or database.
 *   2. Enhancement Three can replace the SQLite implementation with Room
 *      without changing any ViewModel or Activity.
 *
 * Every call returns immediately and delivers its {@link Result} to the
 * callback later on the main thread. Every call takes the signed-in user's
 * id, so no operation can reach another user's rows.
 */
public interface TrackerRepository {

    /** Receives the outcome of one repository call on the main thread. */
    interface Callback<T> {
        void onComplete(Result<T> result);
    }

    /** Either a value or the error that prevented it. */
    final class Result<T> {
        private final T value;
        private final Exception error;

        private Result(T value, Exception error) {
            this.value = value;
            this.error = error;
        }

        public static <T> Result<T> success(T value) {
            return new Result<>(value, null);
        }

        public static <T> Result<T> failure(Exception error) {
            return new Result<>(null, error);
        }

        public boolean isSuccess() {
            return error == null;
        }

        /** The value; may be null on success when "nothing" is a valid answer. */
        public T getValue() {
            return value;
        }

        public Exception getError() {
            return error;
        }
    }

    // ---------- weights and goal ----------

    void loadWeights(long userId, Callback<List<WeightEntry>> callback);

    /** Delivers null when nothing has been logged. */
    void loadLatestWeight(long userId, Callback<Double> callback);

    void addWeight(long userId, String date, double value, Callback<Long> callback);

    void updateWeight(long userId, long entryId, String date, double value,
                      Callback<Void> callback);

    void deleteWeight(long userId, long entryId, Callback<Void> callback);

    /** Delivers null when no goal has been set. */
    void loadGoal(long userId, Callback<Double> callback);

    void saveGoal(long userId, double goal, Callback<Void> callback);

    // ---------- measurements ----------

    void loadMeasurements(long userId, Callback<List<MeasurementEntry>> callback);

    void addMeasurement(long userId, String date, double waist, double hip,
                        Callback<Long> callback);

    void deleteMeasurement(long userId, long measurementId, Callback<Void> callback);

    // ---------- profile ----------

    void loadProfile(long userId, Callback<UserProfile> callback);

    void saveProfile(long userId, UserProfile profile, Callback<Void> callback);

    void saveHeight(long userId, double heightInches, Callback<Void> callback);
}
