/*
 * File:     SqliteTrackerRepository.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  TrackerRepository backed by SQLite, running every query on a
 *           background thread and returning results on the main thread.
 */
package com.example.weighttracking.data;

import android.util.Log;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;

/**
 * Production repository.
 *
 * In version 1.0 every query ran on the main (UI) thread. Android draws a
 * frame about every 16 ms, so any query slower than that makes the screen
 * stutter, and after 5 seconds Android shows "App isn't responding". Here
 * each call is handed to a background executor, and the result is handed
 * back to the main thread, where it is safe to update views.
 *
 * Failures are no longer silent: a write that changes 0 rows or returns -1
 * becomes a failed Result, and the ViewModel shows an error message.
 */
public final class SqliteTrackerRepository implements TrackerRepository {

    private static final String TAG = "TrackerRepository";

    private final DatabaseHelper db;
    private final Executor io;
    private final Executor main;

    /**
     * @param io   runs database work (a single background thread in the app)
     * @param main delivers results (posts to the main Looper in the app)
     */
    public SqliteTrackerRepository(DatabaseHelper db, Executor io, Executor main) {
        this.db = db;
        this.io = io;
        this.main = main;
    }

    @Override
    public void loadWeights(long userId, Callback<List<WeightEntry>> callback) {
        run(() -> db.getAllWeights(userId), callback);
    }

    @Override
    public void loadLatestWeight(long userId, Callback<Double> callback) {
        run(() -> db.getLatestWeight(userId), callback);
    }

    @Override
    public void addWeight(long userId, String date, double value, Callback<Long> callback) {
        run(() -> requireId(db.addWeight(userId, date, value), "add weight"), callback);
    }

    @Override
    public void updateWeight(long userId, long entryId, String date, double value,
                             Callback<Void> callback) {
        run(() -> requireRow(db.updateWeight(userId, entryId, date, value), "update weight"),
                callback);
    }

    @Override
    public void deleteWeight(long userId, long entryId, Callback<Void> callback) {
        run(() -> requireRow(db.deleteWeight(userId, entryId), "delete weight"), callback);
    }

    @Override
    public void loadGoal(long userId, Callback<Double> callback) {
        run(() -> db.getGoal(userId), callback);
    }

    @Override
    public void saveGoal(long userId, double goal, Callback<Void> callback) {
        run(() -> requireTrue(db.setGoal(userId, goal), "save goal"), callback);
    }

    @Override
    public void loadMeasurements(long userId, Callback<List<MeasurementEntry>> callback) {
        run(() -> db.getAllMeasurements(userId), callback);
    }

    @Override
    public void addMeasurement(long userId, String date, double waist, double hip,
                               Callback<Long> callback) {
        run(() -> requireId(db.addMeasurement(userId, date, waist, hip), "add measurement"),
                callback);
    }

    @Override
    public void deleteMeasurement(long userId, long measurementId, Callback<Void> callback) {
        run(() -> requireRow(db.deleteMeasurement(userId, measurementId), "delete measurement"),
                callback);
    }

    @Override
    public void loadProfile(long userId, Callback<UserProfile> callback) {
        run(() -> db.getProfile(userId), callback);
    }

    @Override
    public void saveProfile(long userId, UserProfile profile, Callback<Void> callback) {
        run(() -> requireTrue(db.saveProfile(userId, profile), "save profile"), callback);
    }

    @Override
    public void saveHeight(long userId, double heightInches, Callback<Void> callback) {
        run(() -> requireTrue(db.setHeight(userId, heightInches), "save height"), callback);
    }

    // ---------- threading and error handling ----------

    /**
     * Runs work on the io executor and delivers the outcome on the main
     * executor. Any exception (including SQLiteException) becomes a failed
     * Result, so a database error cannot crash the background thread or
     * leave the UI waiting forever.
     */
    private <T> void run(Callable<T> work, Callback<T> callback) {
        io.execute(() -> {
            Result<T> result;
            try {
                result = Result.success(work.call());
            } catch (Exception e) {
                // Log the operation, not the data: values may be health data.
                Log.e(TAG, "Repository operation failed", e);
                result = Result.failure(e);
            }
            final Result<T> delivered = result;
            main.execute(() -> callback.onComplete(delivered));
        });
    }

    private static Long requireId(long id, String operation) {
        if (id == -1) {
            throw new IllegalStateException(operation + " was not saved");
        }
        return id;
    }

    private static Void requireRow(int rows, String operation) {
        if (rows < 1) {
            throw new IllegalStateException(operation + " matched no row for this user");
        }
        return null;
    }

    private static Void requireTrue(boolean ok, String operation) {
        if (!ok) {
            throw new IllegalStateException(operation + " was not saved");
        }
        return null;
    }
}
