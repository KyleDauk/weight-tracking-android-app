/*
 * File:     SqliteTrackerRepository.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures).
 *           Version 2.0 added this class in Enhancement One.
 * Purpose:  TrackerRepository backed by SQLite, running every query on a
 *           background thread and returning results on the main thread.
 *           Version 3.0 adds an in-memory, date-ordered WeightHistory cache
 *           so the main screen is served without re-reading the table.
 *
 *           Weight operations, n = entries, k = entries in range:
 *             first load after login ..... O(n log n) (one table read)
 *             each later screen refresh .. O(log n + k), no SQL query
 *             add / edit / delete ........ one SQL write + O(log n) update
 */
package com.example.weighttracking.data;

import android.util.Log;

import com.example.weighttracking.domain.DateFormats;
import com.example.weighttracking.domain.GoalSummary;
import com.example.weighttracking.domain.analytics.OutlierDetector;
import com.example.weighttracking.domain.analytics.TrendAnalyzer;
import com.example.weighttracking.domain.analytics.WeightHistory;

import java.time.LocalDate;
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
 *
 * <h2>Weight cache (version 3.0)</h2>
 * Version 2.0 re-read and re-sorted every weight row each time the main
 * screen resumed: O(n) rows from SQLite every time the user came back from
 * any other screen. Now the first request after login reads the table once
 * and builds a {@link WeightHistory}. Every later read is answered from
 * that tree, and every add, edit, or delete is written to SQLite first and
 * then applied to the tree in O(log n), so the two never disagree.
 *
 * The cache is only ever touched on the single io thread, so it needs no
 * locks, and it holds one user at a time. {@link #clearCache()} is queued
 * on the same thread at logout and timeout, so it runs after any pending
 * work and nothing is left in memory for the next user.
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

    // ---------- weight cache (io thread only) ----------

    private WeightHistory history;
    private long historyUserId = -1;

    /**
     * Returns the cached history for this user, building it on first use.
     * Building costs one O(n) table read plus n tree inserts, O(n log n).
     */
    private WeightHistory historyFor(long userId) {
        if (history == null || historyUserId != userId) {
            WeightHistory built = new WeightHistory();
            for (WeightEntry row : db.getWeightRows(userId)) {
                built.put(row.getId(), dateOf(row.getEntryDate()), row.getWeightValue());
            }
            history = built;
            historyUserId = userId;
        }
        return history;
    }

    /**
     * Stored text to LocalDate. Every stored date was written by
     * DateFormats, so a failure means a corrupted row; it is logged and
     * placed at the earliest possible date rather than dropped, so the
     * user can still see and fix it.
     */
    private static LocalDate dateOf(String stored) {
        LocalDate date = DateFormats.parseLocalDate(stored);
        if (date == null) {
            Log.w(TAG, "Unreadable stored date; showing it as the oldest entry");
            return LocalDate.of(1970, 1, 1);
        }
        return date;
    }

    @Override
    public void loadWeights(long userId, Callback<List<WeightEntry>> callback) {
        run(() -> historyFor(userId).rowsNewestFirst(null, null), callback);
    }

    @Override
    public void loadDashboard(long userId, LocalDate today, int rangeDays,
                              Callback<Dashboard> callback) {
        run(() -> {
            WeightHistory h = historyFor(userId);
            Double goal = db.getGoal(userId);
            LocalDate from = rangeDays > 0 ? today.minusDays(rangeDays - 1L) : null;
            WeightHistory.Point latest = h.latest();
            return new Dashboard(
                    h.rowsNewestFirst(from, null),
                    GoalSummary.of(latest == null ? null : latest.weight, goal),
                    TrendAnalyzer.analyze(h, today, rangeDays, goal),
                    h.size());
        }, callback);
    }

    @Override
    public void checkEntry(long userId, long entryId, LocalDate date, double value,
                           Callback<EntryCheck> callback) {
        run(() -> {
            WeightHistory h = historyFor(userId);
            if (h.hasEntryOn(date, entryId)) {
                return EntryCheck.DUPLICATE_DATE;
            }
            return OutlierDetector.isLikelyTypo(h, entryId, date, value)
                    ? EntryCheck.LIKELY_TYPO : EntryCheck.OK;
        }, callback);
    }

    @Override
    public void loadLatestWeight(long userId, Callback<Double> callback) {
        run(() -> {
            WeightHistory.Point latest = historyFor(userId).latest();
            return latest == null ? null : latest.weight;
        }, callback);
    }

    @Override
    public void addWeight(long userId, String date, double value, Callback<Long> callback) {
        run(() -> {
            long id = requireId(db.addWeight(userId, date, value), "add weight");
            // Write-through: SQLite first, then the tree, O(log n).
            historyFor(userId).put(id, dateOf(date), value);
            return id;
        }, callback);
    }

    @Override
    public void updateWeight(long userId, long entryId, String date, double value,
                             Callback<Void> callback) {
        run(() -> {
            requireRow(db.updateWeight(userId, entryId, date, value), "update weight");
            // put() moves the node if the date changed: O(log n).
            historyFor(userId).put(entryId, dateOf(date), value);
            return null;
        }, callback);
    }

    @Override
    public void deleteWeight(long userId, long entryId, Callback<Void> callback) {
        run(() -> {
            requireRow(db.deleteWeight(userId, entryId), "delete weight");
            historyFor(userId).remove(entryId);
            return null;
        }, callback);
    }

    @Override
    public void clearCache() {
        io.execute(() -> {
            history = null;
            historyUserId = -1;
        });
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
