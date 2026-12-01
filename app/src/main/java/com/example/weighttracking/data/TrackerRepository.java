/*
 * File:     TrackerRepository.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Version 2.0 added this interface in Enhancement One.
 * Purpose:  The data operations ViewModels may request, with asynchronous
 *           results.
 */
package com.example.weighttracking.data;

import com.example.weighttracking.domain.csv.WeightCsv;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.time.LocalDate;
import java.util.List;

/**
 * Single source of truth for weight, goal, measurement, and profile data.
 *
 * ViewModels depend on this interface, not on SQLite. That has two benefits:
 *   1. Unit tests give each ViewModel an in-memory fake, so screen logic is
 *      tested without a device or database.
 *   2. Enhancement Three replaced the SQLite implementation with Room
 *      (RoomTrackerRepository) without changing any existing ViewModel or
 *      Activity, which is what this interface was designed for.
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

    /** What the pre-save check found about a new or edited weight. */
    enum EntryCheck {
        /** Nothing unusual; save it. */
        OK,
        /** Another entry already exists on this date. */
        DUPLICATE_DATE,
        /** Far from recent history; ask the user to confirm before saving. */
        LIKELY_TYPO
    }

    /** All entries, newest first by date, with the change column. */
    void loadWeights(long userId, Callback<List<WeightEntry>> callback);

    /**
     * Grid rows, goal card, and trend card for the main screen in one call.
     *
     * @param today     the current date
     * @param rangeDays days to show, ending today; 0 for all history
     */
    void loadDashboard(long userId, LocalDate today, int rangeDays,
                       Callback<Dashboard> callback);

    /**
     * Checks a weight before it is saved: one entry per date, and a
     * confirmation for values that look like typing mistakes.
     *
     * @param entryId the row being edited, or -1 when adding
     */
    void checkEntry(long userId, long entryId, LocalDate date, double value,
                    Callback<EntryCheck> callback);

    /** The latest weight by date; delivers null when nothing has been logged. */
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

    // ---------- reports, export, import, account (version 4.0) ----------

    /** Weekly or monthly averages, minimums, and maximums, computed in SQL. */
    void loadReport(long userId, ProgressReport.Period period,
                    Callback<ProgressReport> callback);

    /** Where an export is written. Opened on the background thread. */
    interface TextSink {
        Writer open() throws IOException;
    }

    /** Where an import is read from. Opened on the background thread. */
    interface TextSource {
        Reader open() throws IOException;
    }

    /** Writes the weight history as CSV; delivers the number of rows. */
    void exportCsv(long userId, TextSink sink, Callback<Integer> callback);

    /**
     * Validates a CSV file and inserts every accepted row in one
     * transaction. Delivers what was accepted and what was rejected.
     */
    void importCsv(long userId, TextSource source, LocalDate today,
                   Callback<WeightCsv.ParseResult> callback);

    /**
     * Deletes the account and every row that belongs to it. The caller
     * confirms the password first.
     */
    void deleteAccount(long userId, Callback<Void> callback);

    /**
     * Forgets any data held in memory. Called at logout and session timeout
     * so one user's health data never stays cached after they leave.
     */
    void clearCache();
}
